package com.fossnotes.engine.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderNode
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PageRotation
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.engine.ink.BrushRegistry
import com.fossnotes.engine.ink.InkStrokeAdapter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * High-DPI clipped PDF viewport tile rendered on demand when zoomed in (>1.35x up to 10x)
 * so text PDFs stay razor-sharp without allocating multi-hundred-MB full-page bitmaps.
 */
data class PdfZoomTile(
    val pageId: String,
    val pdfPageIndex: Int,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
    val zoomLevel: Float,
    val bitmap: Bitmap,
)

/**
 * Hardware-accelerated API 29+ RenderNode display-list cache per page.
 * Renders paper template + extended margins + rotated PDF page bitmap + crisp zoom tile +
 * rich elements + committed ink with thread-safe stroke caching, live texture binding,
 * and Audio-Synced Ink Replay dimming/illumination.
 */
class RenderNodePageCache(
    private val maxEntries: Int = 12,
) {
    private class CachedEntry(
        val node: RenderNode,
        val cachedZoom: Float,
        val contentVersion: Long,
        val layerMask: Long,
        val inversionKey: Int,
        val pdfBitmapIdentity: Int,
        val exclusionHash: Int,
    )

    private val lru = object : LinkedHashMap<String, CachedEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean {
            if (size > maxEntries) {
                eldest?.value?.node?.discardDisplayList()
                return true
            }
            return false
        }
    }

    private val strokeCache = ConcurrentHashMap<String, CachedStrokeRenderables>()

    private data class CachedStrokeRenderables(
        val masksHash: Int,
        val colorArgb: Int,
        val strokes: List<Stroke>,
    )

    private val pageVersions = ConcurrentHashMap<String, Long>()
    private val canvasRenderer: CanvasStrokeRenderer by lazy {
        CanvasStrokeRenderer.create(BrushRegistry.textureBitmapStore())
    }
    private val bitmapFilterPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pdfDarkInvertPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PaperStylePainter.createPdfDarkInvertColorFilter()
    }
    private val marginZonePaintLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFEEF1F6.toInt()
        style = Paint.Style.FILL
    }
    private val marginZonePaintDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1E242D.toInt()
        style = Paint.Style.FILL
    }
    private val marginGuidePaintLight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x8864748B.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }
    private val marginGuidePaintDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x9994A3B8.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
    }

    fun invalidatePage(pageId: String) {
        pageVersions[pageId] = (pageVersions[pageId] ?: 0L) + 1L
        lru.remove(pageId)?.node?.discardDisplayList()
    }

    fun invalidateStroke(strokeId: String) {
        strokeCache.remove(strokeId)
    }

    fun clearStrokeCache() {
        strokeCache.clear()
    }

    fun trimMemory() {
        for (entry in lru.values) {
            entry.node.discardDisplayList()
        }
        lru.clear()
    }

    fun drawPage(
        canvas: Canvas,
        page: PageModel,
        strokes: List<RawStrokeData>,
        richElements: PageRichElements = PageRichElements(),
        pdfPageBitmap: Bitmap? = null,
        pdfZoomTile: PdfZoomTile? = null,
        visibleLayerIds: Set<String>,
        layerOrder: List<String>,
        layerVisibilityMask: Long,
        screenOffsetX: Float,
        screenOffsetY: Float,
        currentZoom: Float,
        inversionPolicy: PageInversionPolicy = PageInversionPolicy.NONE,
        bypassRenderNodeCache: Boolean = false,
        audioSyncOffsets: Map<String, Long>? = null,
        audioPlayheadMs: Long = -1L,
        hiddenTextBoxTextId: String? = null,
        hiddenTableCell: Triple<String, Int, Int>? = null,
        excludedStrokeIds: Set<String> = emptySet(),
        excludedShapeIds: Set<String> = emptySet(),
        excludedTextBoxIds: Set<String> = emptySet(),
        excludedImageIds: Set<String> = emptySet(),
    ) {
        val (pageW, pageH) = page.resolvedSizeWithMargins()
        val safePdfBmp = pdfPageBitmap?.takeIf { !it.isRecycled }
        val safeZoomTile = pdfZoomTile?.takeIf { !it.bitmap.isRecycled && it.pdfPageIndex == page.pdfPageIndex }
        val audioSyncActive = audioSyncOffsets != null && audioSyncOffsets.isNotEmpty() && audioPlayheadMs >= 0L
        val inlineEditActive = hiddenTextBoxTextId != null || hiddenTableCell != null

        // When zoomed in with a crisp PDF tile (or >2.2x zoom where quantized RenderNode would blur ink/text),
        // or while typing inline on the document, draw directly to the hardware canvas.
        if (!canvas.isHardwareAccelerated || bypassRenderNodeCache || audioSyncActive || inlineEditActive || safeZoomTile != null || currentZoom > 2.2f) {
            canvas.save()
            canvas.translate(screenOffsetX, screenOffsetY)
            canvas.scale(currentZoom, currentZoom)
            drawPageDirect(
                canvas = canvas,
                pageW = pageW,
                pageH = pageH,
                page = page,
                strokes = strokes,
                richElements = richElements,
                pdfPageBitmap = safePdfBmp,
                pdfZoomTile = safeZoomTile,
                visibleLayerIds = visibleLayerIds,
                layerOrder = layerOrder,
                inversionPolicy = inversionPolicy,
                audioSyncOffsets = audioSyncOffsets,
                audioPlayheadMs = audioPlayheadMs,
                canvasScale = currentZoom,
                hiddenTextBoxTextId = hiddenTextBoxTextId,
                hiddenTableCell = hiddenTableCell,
                excludedStrokeIds = excludedStrokeIds,
                excludedShapeIds = excludedShapeIds,
                excludedTextBoxIds = excludedTextBoxIds,
                excludedImageIds = excludedImageIds,
            )
            canvas.restore()
            return
        }

        val bucket = quantizeZoom(currentZoom)
        val version = pageVersions[page.id] ?: 0L
        val pdfIdentity = if (safePdfBmp != null) System.identityHashCode(safePdfBmp) else 0
        val invKey = inversionPolicy.cacheKey
        val exclHash = if (excludedStrokeIds.isEmpty() && excludedShapeIds.isEmpty() && excludedTextBoxIds.isEmpty() && excludedImageIds.isEmpty()) {
            0
        } else {
            ((excludedStrokeIds.hashCode() * 31 + excludedShapeIds.hashCode()) * 31 + excludedTextBoxIds.hashCode()) * 31 + excludedImageIds.hashCode()
        }
        var entry = lru[page.id]

        val needsRecord = entry == null ||
            !entry.node.hasDisplayList() ||
            entry.contentVersion != version ||
            entry.layerMask != layerVisibilityMask ||
            entry.inversionKey != invKey ||
            entry.pdfBitmapIdentity != pdfIdentity ||
            entry.exclusionHash != exclHash ||
            entry.cachedZoom != bucket

        if (needsRecord) {
            entry?.node?.discardDisplayList()
            val node = RenderNode("FossNotesPage_${page.id}")
            val recW = ceil(pageW * bucket).toInt().coerceAtLeast(1)
            val recH = ceil(pageH * bucket).toInt().coerceAtLeast(1)
            node.setPosition(0, 0, recW, recH)
            val rc = node.beginRecording(recW, recH)
            try {
                rc.scale(bucket, bucket)
                drawPageDirect(
                    canvas = rc,
                    pageW = pageW,
                    pageH = pageH,
                    page = page,
                    strokes = strokes,
                    richElements = richElements,
                    pdfPageBitmap = safePdfBmp,
                    pdfZoomTile = null,
                    visibleLayerIds = visibleLayerIds,
                    layerOrder = layerOrder,
                    inversionPolicy = inversionPolicy,
                    canvasScale = bucket,
                    excludedStrokeIds = excludedStrokeIds,
                    excludedShapeIds = excludedShapeIds,
                    excludedTextBoxIds = excludedTextBoxIds,
                    excludedImageIds = excludedImageIds,
                )
            } finally {
                node.endRecording()
            }
            entry = CachedEntry(
                node = node,
                cachedZoom = bucket,
                contentVersion = version,
                layerMask = layerVisibilityMask,
                inversionKey = invKey,
                pdfBitmapIdentity = pdfIdentity,
                exclusionHash = exclHash,
            )
            lru[page.id] = entry
        }

        canvas.save()
        canvas.translate(screenOffsetX, screenOffsetY)
        val scaleRatio = currentZoom / entry!!.cachedZoom
        canvas.scale(scaleRatio, scaleRatio)
        canvas.drawRenderNode(entry.node)
        canvas.restore()
    }

    /**
     * Direct world-space rendering for 2D Infinite and Vertical Scroll canvases.
     * Bypasses finite-dimension RenderNode clipping so strokes and rich elements at any
     * coordinate (including negative X/Y or arbitrarily far down) render seamlessly.
     */
    fun drawInfinitePage(
        canvas: Canvas,
        page: PageModel,
        strokes: List<RawStrokeData>,
        richElements: PageRichElements = PageRichElements(),
        visibleLayerIds: Set<String>,
        layerOrder: List<String>,
        screenOffsetX: Float,
        screenOffsetY: Float,
        currentZoom: Float,
        visibleWorldRect: com.fossnotes.core.model.Rect2D,
        isVerticalScroll: Boolean,
        inversionPolicy: PageInversionPolicy = PageInversionPolicy.NONE,
        audioSyncOffsets: Map<String, Long>? = null,
        audioPlayheadMs: Long = -1L,
        hiddenTextBoxTextId: String? = null,
        hiddenTableCell: Triple<String, Int, Int>? = null,
        excludedStrokeIds: Set<String> = emptySet(),
        excludedShapeIds: Set<String> = emptySet(),
        excludedTextBoxIds: Set<String> = emptySet(),
        excludedImageIds: Set<String> = emptySet(),
    ) {
        val (pageW, _) = page.resolvedSizeWithMargins()
        val cullRect = visibleWorldRect.expanded(240f)
        canvas.save()
        canvas.translate(screenOffsetX, screenOffsetY)
        canvas.scale(currentZoom, currentZoom)

        if (isVerticalScroll) {
            // Subtle side borders for the infinite vertical strip
            val stripTop = maxOf(0f, cullRect.top)
            val stripBottom = maxOf(stripTop + 1f, cullRect.bottom)
            PaperStylePainter.drawTiledPaperBackground(
                canvas = canvas,
                worldLeft = 0f,
                worldTop = stripTop,
                worldRight = pageW,
                worldBottom = stripBottom,
                theme = page.paperTheme,
                darkInvert = inversionPolicy.invertPaperBg,
                zoom = currentZoom,
                isVerticalScroll = true,
                verticalPageWidth = pageW,
            )
            val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (inversionPolicy.isDarkBackground) 0x554A5568 else 0x33000000
                style = Paint.Style.STROKE
                strokeWidth = (1.5f / currentZoom.coerceAtLeast(0.1f)).coerceIn(1f, 3f)
            }
            canvas.drawLine(0f, stripTop, 0f, stripBottom, edgePaint)
            canvas.drawLine(pageW, stripTop, pageW, stripBottom, edgePaint)
            if (stripTop <= 1f) {
                canvas.drawLine(0f, 0f, pageW, 0f, edgePaint)
            }
        } else {
            PaperStylePainter.drawTiledPaperBackground(
                canvas = canvas,
                worldLeft = cullRect.left,
                worldTop = cullRect.top,
                worldRight = cullRect.right,
                worldBottom = cullRect.bottom,
                theme = page.paperTheme,
                darkInvert = inversionPolicy.invertPaperBg,
                zoom = currentZoom,
                isVerticalScroll = false,
            )
        }

        val visibleStrokes = if (strokes.size > 40) {
            strokes.filter { it.computeWorldBounds().intersects(cullRect) }
        } else {
            strokes
        }
        drawUnifiedCanvasElements(
            canvas = canvas,
            strokes = visibleStrokes,
            richElements = richElements,
            visibleLayerIds = visibleLayerIds,
            layerOrder = layerOrder,
            inversionPolicy = inversionPolicy,
            audioSyncOffsets = audioSyncOffsets,
            audioPlayheadMs = audioPlayheadMs,
            canvasScale = currentZoom,
            hiddenTextBoxTextId = hiddenTextBoxTextId,
            hiddenTableCell = hiddenTableCell,
            excludedStrokeIds = excludedStrokeIds,
            excludedShapeIds = excludedShapeIds,
            excludedTextBoxIds = excludedTextBoxIds,
            excludedImageIds = excludedImageIds,
        )
        canvas.restore()
    }

    fun drawPageDirect(
        canvas: Canvas,
        pageW: Float,
        pageH: Float,
        page: PageModel,
        strokes: List<RawStrokeData>,
        richElements: PageRichElements = PageRichElements(),
        pdfPageBitmap: Bitmap? = null,
        pdfZoomTile: PdfZoomTile? = null,
        visibleLayerIds: Set<String>,
        layerOrder: List<String>,
        inversionPolicy: PageInversionPolicy = PageInversionPolicy.NONE,
        withBackground: Boolean = true,
        withElements: Boolean = true,
        audioSyncOffsets: Map<String, Long>? = null,
        audioPlayheadMs: Long = -1L,
        canvasScale: Float = 1f,
        hiddenTextBoxTextId: String? = null,
        hiddenTableCell: Triple<String, Int, Int>? = null,
        excludedStrokeIds: Set<String> = emptySet(),
        excludedShapeIds: Set<String> = emptySet(),
        excludedTextBoxIds: Set<String> = emptySet(),
        excludedImageIds: Set<String> = emptySet(),
    ) {
        if (withBackground) {
            val (baseW, baseH) = page.resolvedSize()
            if (page.hasExtendedMargins()) {
                // Extended margins seamlessly follow the page's active paper template & color theme
                PaperStylePainter.drawPaperBackground(
                    canvas = canvas,
                    width = pageW,
                    height = pageH,
                    theme = page.paperTheme,
                    darkInvert = inversionPolicy.invertPaperBg,
                    originX = page.marginLeftPx,
                    originY = page.marginTopPx,
                    innerWidth = baseW,
                    innerHeight = baseH,
                )
            } else {
                PaperStylePainter.drawPaperBackground(canvas, pageW, pageH, page.paperTheme, inversionPolicy.invertPaperBg)
            }

            val safeTile = pdfZoomTile?.takeIf { !it.bitmap.isRecycled && it.pdfPageIndex == page.pdfPageIndex }
            if ((pdfPageBitmap != null && !pdfPageBitmap.isRecycled) || safeTile != null) {
                val pdfPaint = if (inversionPolicy.invertPdfBg) pdfDarkInvertPaint else bitmapFilterPaint
                val cx = page.marginLeftPx + baseW * 0.5f
                val cy = page.marginTopPx + baseH * 0.5f
                val rot = page.rotation
                if (rot == PageRotation.DEG_0) {
                    if (pdfPageBitmap != null && !pdfPageBitmap.isRecycled) {
                        val dest = RectF(
                            page.marginLeftPx,
                            page.marginTopPx,
                            page.marginLeftPx + baseW,
                            page.marginTopPx + baseH,
                        )
                        canvas.drawBitmap(pdfPageBitmap, null, dest, pdfPaint)
                    }
                    if (safeTile != null) {
                        val tileDest = RectF(
                            page.marginLeftPx + safeTile.normLeft * baseW,
                            page.marginTopPx + safeTile.normTop * baseH,
                            page.marginLeftPx + safeTile.normRight * baseW,
                            page.marginTopPx + safeTile.normBottom * baseH,
                        )
                        canvas.drawBitmap(safeTile.bitmap, null, tileDest, pdfPaint)
                    }
                } else {
                    val (unrotW, unrotH) = page.paperSpec.resolvedSize(page.orientation, PageRotation.DEG_0)
                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(rot.degrees.toFloat())
                    if (pdfPageBitmap != null && !pdfPageBitmap.isRecycled) {
                        val dest = RectF(-unrotW * 0.5f, -unrotH * 0.5f, unrotW * 0.5f, unrotH * 0.5f)
                        canvas.drawBitmap(pdfPageBitmap, null, dest, pdfPaint)
                    }
                    if (safeTile != null) {
                        val tileDest = RectF(
                            -unrotW * 0.5f + safeTile.normLeft * unrotW,
                            -unrotH * 0.5f + safeTile.normTop * unrotH,
                            -unrotW * 0.5f + safeTile.normRight * unrotW,
                            -unrotH * 0.5f + safeTile.normBottom * unrotH,
                        )
                        canvas.drawBitmap(safeTile.bitmap, null, tileDest, pdfPaint)
                    }
                    canvas.restore()
                }
            }
            if (page.hasExtendedMargins() && page.pdfPageIndex >= 0) {
                // Keep a subtle dashed outline marking the original PDF page boundary inside extended margins
                canvas.drawRect(
                    page.marginLeftPx,
                    page.marginTopPx,
                    page.marginLeftPx + baseW,
                    page.marginTopPx + baseH,
                    if (inversionPolicy.isDarkBackground) marginGuidePaintDark else marginGuidePaintLight,
                )
            }
        }

        if (!withElements) return

        drawUnifiedCanvasElements(
            canvas = canvas,
            strokes = strokes,
            richElements = richElements,
            visibleLayerIds = visibleLayerIds,
            layerOrder = layerOrder,
            inversionPolicy = inversionPolicy,
            audioSyncOffsets = audioSyncOffsets,
            audioPlayheadMs = audioPlayheadMs,
            canvasScale = canvasScale,
            hiddenTextBoxTextId = hiddenTextBoxTextId,
            hiddenTableCell = hiddenTableCell,
            excludedStrokeIds = excludedStrokeIds,
            excludedShapeIds = excludedShapeIds,
            excludedTextBoxIds = excludedTextBoxIds,
            excludedImageIds = excludedImageIds,
        )
    }

    private sealed class RenderableCanvasEntry(
        val layerRank: Int,
        val zOrder: Long,
        val tieBreak: Int,
    ) {
        class StrokeEntry(val raw: RawStrokeData, layerRank: Int) : RenderableCanvasEntry(layerRank, raw.effectiveZOrder(), 5)
        class ImageEntry(val item: com.fossnotes.core.model.ImageItem, layerRank: Int) : RenderableCanvasEntry(layerRank, item.effectiveZOrder(), 1)
        class ShapeEntry(val item: com.fossnotes.core.model.ShapeItem, layerRank: Int) : RenderableCanvasEntry(layerRank, item.effectiveZOrder(), 2)
        class TableEntry(val item: com.fossnotes.core.model.TableItem, layerRank: Int) : RenderableCanvasEntry(layerRank, item.effectiveZOrder(), 3)
        class TextBoxEntry(val item: com.fossnotes.core.model.TextBoxItem, layerRank: Int) : RenderableCanvasEntry(layerRank, item.effectiveZOrder(), 4)
        class DualLinkEntry(val item: com.fossnotes.core.model.DualLinkItem, layerRank: Int) : RenderableCanvasEntry(layerRank, item.effectiveZOrder(), 6)
    }

    /**
     * Renders PDF quote markups at the base, followed by all strokes, images, shapes, tables,
     * text boxes, and dual links interleaved strictly by (Layer Order, effectiveZOrder) so items
     * placed later (or brought to front) always render on top of earlier items in the same layer.
     */
    fun drawUnifiedCanvasElements(
        canvas: Canvas,
        strokes: List<RawStrokeData>,
        richElements: PageRichElements,
        visibleLayerIds: Set<String> = emptySet(),
        layerOrder: List<String> = emptyList(),
        inversionPolicy: PageInversionPolicy = PageInversionPolicy.NONE,
        audioSyncOffsets: Map<String, Long>? = null,
        audioPlayheadMs: Long = -1L,
        canvasScale: Float = 1f,
        hiddenTextBoxTextId: String? = null,
        hiddenTableCell: Triple<String, Int, Int>? = null,
        excludedStrokeIds: Set<String> = emptySet(),
        excludedShapeIds: Set<String> = emptySet(),
        excludedTextBoxIds: Set<String> = emptySet(),
        excludedImageIds: Set<String> = emptySet(),
    ) {
        for (q in richElements.quotes) {
            RichElementPainter.drawQuote(canvas, q, inversionPolicy.effectiveDarkCanvas)
        }

        val orderMap = HashMap<String, Int>(layerOrder.size)
        layerOrder.forEachIndexed { idx, id -> orderMap[id] = idx }
        fun layerVisible(layerId: String): Boolean =
            visibleLayerIds.isEmpty() || layerId.isEmpty() || layerId in visibleLayerIds
        fun rankFor(layerId: String): Int = orderMap[layerId] ?: Int.MAX_VALUE

        val totalCap = strokes.size +
            richElements.images.size +
            richElements.shapes.size +
            richElements.tables.size +
            richElements.textBoxes.size +
            richElements.dualLinks.size
        if (totalCap == 0) return

        val entries = ArrayList<RenderableCanvasEntry>(totalCap)
        for (raw in strokes) {
            if (raw.id !in excludedStrokeIds && layerVisible(raw.layerId)) {
                entries.add(RenderableCanvasEntry.StrokeEntry(raw, rankFor(raw.layerId)))
            }
        }
        for (img in richElements.images) {
            if (img.id !in excludedImageIds && layerVisible(img.layerId)) {
                entries.add(RenderableCanvasEntry.ImageEntry(img, rankFor(img.layerId)))
            }
        }
        for (shape in richElements.shapes) {
            if (shape.id !in excludedShapeIds && layerVisible(shape.layerId)) {
                entries.add(RenderableCanvasEntry.ShapeEntry(shape, rankFor(shape.layerId)))
            }
        }
        for (table in richElements.tables) {
            if (layerVisible(table.layerId)) {
                entries.add(RenderableCanvasEntry.TableEntry(table, rankFor(table.layerId)))
            }
        }
        for (tb in richElements.textBoxes) {
            if (tb.id !in excludedTextBoxIds && layerVisible(tb.layerId)) {
                entries.add(RenderableCanvasEntry.TextBoxEntry(tb, rankFor(tb.layerId)))
            }
        }
        val topLayerRank = if (layerOrder.isEmpty()) Int.MAX_VALUE else (layerOrder.size - 1)
        for (link in richElements.dualLinks) {
            entries.add(RenderableCanvasEntry.DualLinkEntry(link, topLayerRank))
        }

        entries.sortWith(compareBy<RenderableCanvasEntry>({ it.layerRank }, { it.zOrder }, { it.tieBreak }))

        val localMatrix = Matrix()
        val inkScreenMatrix = Matrix()
        val safeCanvasScale = canvasScale.coerceAtLeast(0.1f)
        val syncActive = audioSyncOffsets != null && audioSyncOffsets.isNotEmpty() && audioPlayheadMs >= 0L

        for (entry in entries) {
            when (entry) {
                is RenderableCanvasEntry.StrokeEntry -> drawSingleStroke(
                    canvas = canvas,
                    raw = entry.raw,
                    inversionPolicy = inversionPolicy,
                    syncActive = syncActive,
                    audioSyncOffsets = audioSyncOffsets,
                    audioPlayheadMs = audioPlayheadMs,
                    safeCanvasScale = safeCanvasScale,
                    localMatrix = localMatrix,
                    inkScreenMatrix = inkScreenMatrix,
                )
                is RenderableCanvasEntry.ImageEntry ->
                    RichElementPainter.drawImageOrSticker(canvas, entry.item, inversionPolicy.effectiveDarkCanvas)
                is RenderableCanvasEntry.ShapeEntry ->
                    RichElementPainter.drawShape(canvas, entry.item, inversionPolicy)
                is RenderableCanvasEntry.TableEntry -> {
                    val skipCell = if (hiddenTableCell != null && hiddenTableCell.first == entry.item.id) {
                        hiddenTableCell.second to hiddenTableCell.third
                    } else {
                        null
                    }
                    RichElementPainter.drawTable(canvas, entry.item, inversionPolicy, skipCell)
                }
                is RenderableCanvasEntry.TextBoxEntry ->
                    RichElementPainter.drawTextBox(
                        canvas = canvas,
                        tb = entry.item,
                        policy = inversionPolicy,
                        hideText = hiddenTextBoxTextId == entry.item.id,
                    )
                is RenderableCanvasEntry.DualLinkEntry ->
                    RichElementPainter.drawDualLink(canvas, entry.item, inversionPolicy.effectiveDarkCanvas)
            }
        }
    }

    fun drawStrokesList(
        canvas: Canvas,
        strokes: List<RawStrokeData>,
        visibleLayerIds: Set<String> = emptySet(),
        layerOrder: List<String> = emptyList(),
        invertExistingInk: Boolean = false,
        inversionPolicy: PageInversionPolicy? = null,
        audioSyncOffsets: Map<String, Long>? = null,
        audioPlayheadMs: Long = -1L,
        canvasScale: Float = 1f,
        excludedStrokeIds: Set<String> = emptySet(),
    ) {
        val policy = inversionPolicy ?: PageInversionPolicy(
            invertPaperBg = invertExistingInk,
            invertExistingInk = invertExistingInk,
            effectiveDarkCanvas = invertExistingInk,
        )
        val orderMap = HashMap<String, Int>(layerOrder.size)
        layerOrder.forEachIndexed { idx, id -> orderMap[id] = idx }

        val grouped = strokes
            .filter {
                it.id !in excludedStrokeIds &&
                    (visibleLayerIds.isEmpty() || it.layerId.isEmpty() || it.layerId in visibleLayerIds)
            }
            .sortedWith(compareBy({ orderMap[it.layerId] ?: Int.MAX_VALUE }, { it.effectiveZOrder() }))

        val localMatrix = Matrix()
        val inkScreenMatrix = Matrix()
        val safeCanvasScale = canvasScale.coerceAtLeast(0.1f)
        val syncActive = audioSyncOffsets != null && audioSyncOffsets.isNotEmpty() && audioPlayheadMs >= 0L

        for (raw in grouped) {
            drawSingleStroke(
                canvas = canvas,
                raw = raw,
                inversionPolicy = policy,
                syncActive = syncActive,
                audioSyncOffsets = audioSyncOffsets,
                audioPlayheadMs = audioPlayheadMs,
                safeCanvasScale = safeCanvasScale,
                localMatrix = localMatrix,
                inkScreenMatrix = inkScreenMatrix,
            )
        }
    }

    private fun drawSingleStroke(
        canvas: Canvas,
        raw: RawStrokeData,
        inversionPolicy: PageInversionPolicy,
        syncActive: Boolean,
        audioSyncOffsets: Map<String, Long>?,
        audioPlayheadMs: Long,
        safeCanvasScale: Float,
        localMatrix: Matrix,
        inkScreenMatrix: Matrix,
    ) {
        var effectiveColor = PaperStylePainter.resolveElementColor(
            colorArgb = raw.brushColorArgb,
            drawnOnDark = raw.isDrawnOnDark(),
            policy = inversionPolicy,
            isHighlighter = raw.isHighlighter(),
            isRichElement = false,
        )
        var useCache = true
        if (syncActive) {
            val strokeOffsetMs = audioSyncOffsets?.get(raw.id)
            if (strokeOffsetMs != null && strokeOffsetMs > audioPlayheadMs) {
                val dimmedAlpha = (Color.alpha(effectiveColor) * 0.20f).toInt().coerceIn(22, 64)
                effectiveColor = Color.argb(
                    dimmedAlpha,
                    Color.red(effectiveColor),
                    Color.green(effectiveColor),
                    Color.blue(effectiveColor),
                )
                useCache = false
            }
        }

        val hasTransform = !raw.transform.isIdentity
        if (DynamicStrokeRenderer.shouldRenderDynamically(raw)) {
            if (hasTransform) {
                localMatrix.setValues(raw.transform.toMatrix9())
                canvas.save()
                canvas.concat(localMatrix)
            }
            DynamicStrokeRenderer.drawCommittedStroke(canvas, raw, effectiveColor)
            if (hasTransform) {
                canvas.restore()
            }
            return
        }

        val renderables = if (useCache) {
            val cached = strokeCache[raw.id]
            val masksHash = raw.masks.hashCode()
            if (cached != null && cached.masksHash == masksHash && cached.colorArgb == effectiveColor) {
                cached.strokes
            } else {
                val built = InkStrokeAdapter.buildRenderableStrokes(raw, overrideColorArgb = effectiveColor)
                strokeCache[raw.id] = CachedStrokeRenderables(masksHash, effectiveColor, built)
                built
            }
        } else {
            InkStrokeAdapter.buildRenderableStrokes(raw, overrideColorArgb = effectiveColor)
        }

        // Jetpack Ink's CanvasStrokeRenderer draws in the Canvas's current coordinate space and uses
        // strokeToScreenTransform only for shader derivatives / anti-aliasing, so we MUST concatenate
        // each stroke's DisplayTransform onto the Canvas before calling canvasRenderer.draw().
        if (hasTransform) {
            localMatrix.setValues(raw.transform.toMatrix9())
            canvas.save()
            canvas.concat(localMatrix)
            inkScreenMatrix.set(localMatrix)
            inkScreenMatrix.postScale(safeCanvasScale, safeCanvasScale)
        } else {
            inkScreenMatrix.setScale(safeCanvasScale, safeCanvasScale)
        }
        for (inkStroke in renderables) {
            canvasRenderer.draw(canvas = canvas, stroke = inkStroke, strokeToScreenTransform = inkScreenMatrix)
        }
        if (hasTransform) {
            canvas.restore()
        }
    }

    private fun quantizeZoom(zoom: Float): Float = when {
        zoom <= 0.45f -> 0.35f
        zoom <= 0.85f -> 0.65f
        zoom <= 1.5f -> 1.0f
        else -> 2.0f
    }

    companion object {
        fun computeTransformMatrix(transform: DisplayTransform): Matrix = Matrix().apply {
            setValues(transform.toMatrix9())
        }
    }
}
