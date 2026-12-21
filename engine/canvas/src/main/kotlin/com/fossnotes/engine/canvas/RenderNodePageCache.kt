package com.fossnotes.engine.canvas

import android.graphics.Bitmap
import android.graphics.Canvas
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
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.engine.ink.InkStrokeAdapter
import kotlin.math.ceil

/**
 * Hardware-accelerated API 29+ RenderNode display-list cache per page.
 * Renders paper template + extended margins + optional PDF page bitmap + rich elements + committed ink.
 */
class RenderNodePageCache(
    private val maxEntries: Int = 12,
) {
    private data class CacheKey(
        val pageId: String,
        val layerMask: Long,
        val darkInvert: Boolean,
        val zoomBucket: Float,
    )

    private class CachedEntry(
        val node: RenderNode,
        val cachedZoom: Float,
        val contentVersion: Long,
    )

    private val lru = object : LinkedHashMap<CacheKey, CachedEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, CachedEntry>?): Boolean {
            if (size > maxEntries) {
                eldest?.value?.node?.discardDisplayList()
                return true
            }
            return false
        }
    }

    private val strokeCache = HashMap<String, CachedStrokeRenderables>()

    private data class CachedStrokeRenderables(
        val masksHash: Int,
        val colorArgb: Int,
        val strokes: List<Stroke>,
    )

    private var pageVersions = HashMap<String, Long>()
    private val matrixScratch = Matrix()
    private val canvasRenderer: CanvasStrokeRenderer by lazy { CanvasStrokeRenderer.create() }
    private val marginGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x3378909C
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }

    fun invalidatePage(pageId: String) {
        pageVersions[pageId] = (pageVersions[pageId] ?: 0L) + 1L
        val iter = lru.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (e.key.pageId == pageId) {
                e.value.node.discardDisplayList()
                iter.remove()
            }
        }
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
        visibleLayerIds: Set<String>,
        layerOrder: List<String>,
        layerVisibilityMask: Long,
        screenOffsetX: Float,
        screenOffsetY: Float,
        currentZoom: Float,
        darkInvert: Boolean,
    ) {
        val (pageW, pageH) = page.resolvedSizeWithMargins()
        if (!canvas.isHardwareAccelerated) {
            canvas.save()
            canvas.translate(screenOffsetX, screenOffsetY)
            canvas.scale(currentZoom, currentZoom)
            drawPageDirect(
                canvas, pageW, pageH, page, strokes, richElements, pdfPageBitmap,
                visibleLayerIds, layerOrder, darkInvert,
            )
            canvas.restore()
            return
        }

        val bucket = quantizeZoom(currentZoom)
        val version = pageVersions[page.id] ?: 0L
        val key = CacheKey(page.id, layerVisibilityMask, darkInvert, bucket)
        var entry = lru[key]
        if (entry == null || entry.contentVersion != version) {
            entry?.node?.discardDisplayList()
            val node = RenderNode("FossNotesPage_${page.id}")
            val recW = ceil(pageW * bucket).toInt().coerceAtLeast(1)
            val recH = ceil(pageH * bucket).toInt().coerceAtLeast(1)
            node.setPosition(0, 0, recW, recH)
            val rc = node.beginRecording(recW, recH)
            try {
                rc.scale(bucket, bucket)
                drawPageDirect(
                    rc, pageW, pageH, page, strokes, richElements, pdfPageBitmap,
                    visibleLayerIds, layerOrder, darkInvert,
                )
            } finally {
                node.endRecording()
            }
            entry = CachedEntry(node = node, cachedZoom = bucket, contentVersion = version)
            lru[key] = entry
        }

        canvas.save()
        canvas.translate(screenOffsetX, screenOffsetY)
        val scaleRatio = currentZoom / entry.cachedZoom
        canvas.scale(scaleRatio, scaleRatio)
        canvas.drawRenderNode(entry.node)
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
        visibleLayerIds: Set<String>,
        layerOrder: List<String>,
        darkInvert: Boolean,
        withBackground: Boolean = true,
        withElements: Boolean = true,
    ) {
        if (withBackground) {
            PaperStylePainter.drawPaperBackground(canvas, pageW, pageH, page.paperTheme, darkInvert)
            val (baseW, baseH) = page.resolvedSize()
            if (pdfPageBitmap != null && !pdfPageBitmap.isRecycled) {
                val dest = RectF(
                    page.marginLeftPx,
                    page.marginTopPx,
                    page.marginLeftPx + baseW,
                    page.marginTopPx + baseH,
                )
                canvas.drawBitmap(pdfPageBitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            if (page.hasExtendedMargins()) {
                canvas.drawRect(
                    page.marginLeftPx,
                    page.marginTopPx,
                    page.marginLeftPx + baseW,
                    page.marginTopPx + baseH,
                    marginGuidePaint,
                )
            }
        }

        if (!withElements) return

        RichElementPainter.drawAll(canvas, richElements, visibleLayerIds, darkInvert)

        val orderMap = HashMap<String, Int>(layerOrder.size)
        layerOrder.forEachIndexed { idx, id -> orderMap[id] = idx }

        val grouped = strokes
            .filter { visibleLayerIds.isEmpty() || it.layerId in visibleLayerIds }
            .sortedWith(compareBy({ orderMap[it.layerId] ?: Int.MAX_VALUE }, { it.creationTimeMs }))

        for (raw in grouped) {
            val effectiveColor = if (darkInvert) {
                PaperStylePainter.invertColorPreservingHue(raw.brushColorArgb)
            } else {
                raw.brushColorArgb
            }
            val cached = strokeCache[raw.id]
            val masksHash = raw.masks.hashCode()
            val renderables = if (cached != null && cached.masksHash == masksHash && cached.colorArgb == effectiveColor) {
                cached.strokes
            } else {
                val built = InkStrokeAdapter.buildRenderableStrokes(raw, overrideColorArgb = effectiveColor)
                strokeCache[raw.id] = CachedStrokeRenderables(masksHash, effectiveColor, built)
                built
            }
            matrixScratch.setValues(raw.transform.toMatrix9())
            for (inkStroke in renderables) {
                canvasRenderer.draw(canvas = canvas, stroke = inkStroke, strokeToScreenTransform = matrixScratch)
            }
        }
    }

    private fun quantizeZoom(zoom: Float): Float = when {
        zoom <= 0.7f -> 0.5f
        zoom <= 1.5f -> 1.0f
        zoom <= 3.0f -> 2.0f
        else -> 3.0f
    }

    companion object {
        fun computeTransformMatrix(transform: DisplayTransform): Matrix = Matrix().apply {
            setValues(transform.toMatrix9())
        }
    }
}
