package com.fossnotes.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.fossnotes.core.model.ExportFormat
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.WatermarkConfig
import com.fossnotes.engine.ink.StrokeMaskEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

object ExportScopeResolver {
    fun resolvePageIndices(
        totalPages: Int,
        currentPageIndex: Int,
        options: ExportOptions,
    ): List<Int> {
        if (totalPages <= 0) return emptyList()
        return when (options.scope) {
            ExportScope.SINGLE_PAGE -> listOf(currentPageIndex.coerceIn(0, totalPages - 1))
            ExportScope.SELECTED_PAGES -> options.selectedPageIndices
                .filter { it in 0 until totalPages }
                .sorted()
                .ifEmpty { listOf(currentPageIndex.coerceIn(0, totalPages - 1)) }
            ExportScope.ALL_PAGES -> (0 until totalPages).toList()
        }
    }
}

/**
 * Multi-format exporter supporting:
 * - Standard vector PDF (all paper templates, per-page rotated PDF backgrounds, full 2D/3D shapes,
 *   vector strokes with full ARGB alpha + dash/dot + 1pt dots, images with rotation/flip/opacity/stickers,
 *   word-wrapped & Unicode-safe text boxes, styled tables, outlines, margins, watermarks)
 * - Flattened PDF (high-DPI rasterized pages + outlines + watermark)
 * - PNG / JPEG (single image or ZIP archive + watermark)
 * - Native `.fossnote` archive
 */
object NoteExporter {
    fun export(
        context: Context,
        payload: FossNotesArchivePayload,
        currentPageIndex: Int,
        options: ExportOptions,
        outputFile: File,
        pageBitmapProvider: ((PageModel, Boolean, Boolean, Boolean) -> Bitmap?)? = null,
    ): File {
        outputFile.parentFile?.mkdirs()
        val targetIndices = ExportScopeResolver.resolvePageIndices(payload.pages.size, currentPageIndex, options)
        val selectedPages = targetIndices.mapNotNull { payload.pages.getOrNull(it) }

        when (options.format) {
            ExportFormat.NATIVE_FOSSNOTES -> {
                val filteredPayload = if (selectedPages.size == payload.pages.size) {
                    payload
                } else {
                    val pageIds = selectedPages.map { it.id }.toSet()
                    payload.copy(
                        pages = selectedPages,
                        content = payload.content.copy(orderedPageIds = selectedPages.map { it.id }),
                        strokesByPage = payload.strokesByPage.filterKeys { it in pageIds },
                        richElementsByPage = payload.richElementsByPage.filterKeys { it in pageIds },
                        outlines = payload.outlines.filter { it.pageId in pageIds },
                    )
                }
                val (sanitizedPayload, mediaSources, pdfSources) = sanitizeForStandaloneNativeExport(context, filteredPayload)
                FileOutputStream(outputFile).use { fos ->
                    FossNotesArchiveCodec.writeArchiveStreaming(
                        payload = sanitizedPayload,
                        output = fos,
                        mediaFileSources = mediaSources,
                        pdfFileSources = pdfSources,
                    )
                }
            }

            ExportFormat.STANDARD_PDF -> {
                exportStandardVectorPdf(context, payload, selectedPages, options, outputFile)
            }

            ExportFormat.FLATTENED_PDF -> {
                exportFlattenedPdf(context, payload, selectedPages, options, outputFile, pageBitmapProvider)
            }

            ExportFormat.PNG -> {
                exportImages(selectedPages, options, outputFile, pageBitmapProvider, Bitmap.CompressFormat.PNG, "png", 100)
            }

            ExportFormat.JPEG -> {
                exportImages(selectedPages, options, outputFile, pageBitmapProvider, Bitmap.CompressFormat.JPEG, "jpg", 92)
            }
        }
        return outputFile
    }

    private fun isLayerVisible(layerId: String, visibleLayers: Set<String>): Boolean =
        visibleLayers.isEmpty() || layerId.isBlank() || layerId in visibleLayers

    private fun exportStandardVectorPdf(
        context: Context,
        payload: FossNotesArchivePayload,
        selectedPages: List<PageModel>,
        options: ExportOptions,
        outputFile: File,
    ) {
        PdfDocumentEngine.ensureInitialized(context)
        val visibleLayers = payload.layers.filter { it.visible }.mapTo(HashSet()) { it.id }

        PDDocument().use { doc ->
            val pdfPagesById = LinkedHashMap<String, PDPage>()
            for (page in selectedPages) {
                val (baseW, baseH) = page.resolvedSize()
                val rich = payload.richElementsByPage[page.id] ?: PageRichElements()
                val visibleStrokes = payload.strokesByPage[page.id].orEmpty()
                    .filter { isLayerVisible(it.layerId, visibleLayers) }

                val isInfinitePage = page.paperSpec.isInfinite
                val (contentOriginX, contentOriginY, totalW, totalH, ml, mt) = if (isInfinitePage) {
                    val b = computeInfiniteContentBounds(visibleStrokes, rich, visibleLayers, baseW, baseH, page.paperSpec.isVerticalScroll)
                    InfiniteExportLayout(b.left, b.top, b.width, b.height, 0f, 0f)
                } else {
                    val mLeft = if (options.includeExtendedMargins) page.marginLeftPx else 0f
                    val mTop = if (options.includeExtendedMargins) page.marginTopPx else 0f
                    val mRight = if (options.includeExtendedMargins) page.marginRightPx else 0f
                    val mBottom = if (options.includeExtendedMargins) page.marginBottomPx else 0f
                    InfiniteExportLayout(0f, 0f, baseW + mLeft + mRight, baseH + mTop + mBottom, mLeft, mTop)
                }

                val scale = 0.48f
                val pdfW = (totalW * scale).coerceAtLeast(100f)
                val pdfH = (totalH * scale).coerceAtLeast(100f)
                val pdPage = PDPage(PDRectangle(pdfW, pdfH))
                doc.addPage(pdPage)
                pdfPagesById[page.id] = pdPage

                PDPageContentStream(doc, pdPage).use { cs ->
                    if (options.withBackground) {
                        drawPaperBackgroundPdf(
                            cs = cs,
                            page = page,
                            pdfW = pdfW,
                            pdfH = pdfH,
                            originX = ml * scale,
                            originY = mt * scale,
                            innerW = baseW * scale,
                            innerH = baseH * scale,
                            scale = scale,
                        )
                        val pdfPath = page.resolvedPdfPath(payload.meta.pdfFilePath)
                        val sourcePdfFile = pdfPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
                        if (sourcePdfFile != null && page.pdfPageIndex >= 0) {
                            val rawPdfBmp = PdfDocumentEngine.renderPdfPageBitmap(sourcePdfFile, page.pdfPageIndex, 1400)
                            if (rawPdfBmp != null) {
                                val finalBmp = rotateBitmapIfNeeded(rawPdfBmp, page.rotation.degrees)
                                val pdImg = JPEGFactory.createFromImage(doc, finalBmp, 0.90f)
                                val drawY = pdfH - (mt + baseH) * scale
                                cs.drawImage(pdImg, ml * scale, drawY, baseW * scale, baseH * scale)
                                if (finalBmp !== rawPdfBmp) finalBmp.recycle()
                                rawPdfBmp.recycle()
                            }
                        }
                    }

                    if (options.withElements) {
                        val elOffsetX = if (isInfinitePage) -contentOriginX else if (options.includeExtendedMargins) 0f else -page.marginLeftPx
                        val elOffsetY = if (isInfinitePage) -contentOriginY else if (options.includeExtendedMargins) 0f else -page.marginTopPx
                        val isExportPageDark = isColorDark(page.paperTheme.backgroundColorArgb) && page.pdfPageIndex < 0
                        val layerOrder = payload.layers.sortedBy { it.sortOrder }.map { it.id }
                        drawUnifiedElementsPdf(
                            doc = doc,
                            cs = cs,
                            strokes = visibleStrokes,
                            rich = rich,
                            visibleLayers = visibleLayers,
                            layerOrder = layerOrder,
                            pdfH = pdfH,
                            offsetX = elOffsetX,
                            offsetY = elOffsetY,
                            scale = scale,
                            exportPageIsDark = isExportPageDark,
                        )
                    }

                    if (options.watermark.enabled && options.watermark.text.isNotBlank()) {
                        drawWatermarkPdf(cs, options.watermark, pdfW, pdfH)
                    }
                }
            }

            attachPdfOutlines(doc, payload, pdfPagesById, options.withOutline)
            doc.save(outputFile)
        }
    }

    private data class InfiniteExportLayout(
        val originX: Float,
        val originY: Float,
        val width: Float,
        val height: Float,
        val ml: Float,
        val mt: Float,
    )

    fun computeInfiniteContentBounds(
        strokes: List<RawStrokeData>,
        rich: PageRichElements,
        visibleLayers: Set<String>,
        fallbackW: Float,
        fallbackH: Float,
        isVerticalScroll: Boolean,
        paddingPx: Float = 80f,
    ): com.fossnotes.core.model.Rect2D {
        var bounds: com.fossnotes.core.model.Rect2D? = null
        fun expand(r: com.fossnotes.core.model.Rect2D) {
            bounds = bounds?.union(r) ?: r
        }
        for (s in strokes) {
            if (!isLayerVisible(s.layerId, visibleLayers)) continue
            if (s.points.isEmpty()) continue
            expand(s.computeWorldBounds())
        }
        for (tb in rich.textBoxes) {
            if (isLayerVisible(tb.layerId, visibleLayers)) expand(com.fossnotes.core.model.Rect2D(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height))
        }
        for (img in rich.images) {
            if (isLayerVisible(img.layerId, visibleLayers)) expand(com.fossnotes.core.model.Rect2D(img.x, img.y, img.x + img.width, img.y + img.height))
        }
        for (sh in rich.shapes) {
            if (isLayerVisible(sh.layerId, visibleLayers)) {
                expand(com.fossnotes.core.model.Rect2D(minOf(sh.startX, sh.endX), minOf(sh.startY, sh.endY), maxOf(sh.startX, sh.endX), maxOf(sh.startY, sh.endY)))
            }
        }
        for (tbl in rich.tables) {
            if (isLayerVisible(tbl.layerId, visibleLayers)) expand(com.fossnotes.core.model.Rect2D(tbl.x, tbl.y, tbl.x + tbl.width, tbl.y + tbl.height))
        }
        for (q in rich.quotes) {
            for (r in q.rects) expand(r)
        }
        val b = bounds ?: return com.fossnotes.core.model.Rect2D(0f, 0f, fallbackW, fallbackH)
        return if (isVerticalScroll) {
            com.fossnotes.core.model.Rect2D(
                left = 0f,
                top = 0f,
                right = fallbackW,
                bottom = maxOf(fallbackH * 0.5f, b.bottom + paddingPx),
            )
        } else {
            b.expanded(paddingPx)
        }
    }

    private fun exportFlattenedPdf(
        context: Context,
        payload: FossNotesArchivePayload,
        selectedPages: List<PageModel>,
        options: ExportOptions,
        outputFile: File,
        pageBitmapProvider: ((PageModel, Boolean, Boolean, Boolean) -> Bitmap?)?,
    ) {
        PdfDocumentEngine.ensureInitialized(context)
        PDDocument().use { doc ->
            val pdfPagesById = LinkedHashMap<String, PDPage>()
            for (page in selectedPages) {
                val bmp = pageBitmapProvider?.invoke(
                    page,
                    options.withBackground,
                    options.withElements,
                    options.includeExtendedMargins,
                )
                val (w, h) = if (page.paperSpec.isInfinite && bmp != null && bmp.width > 0 && bmp.height > 0) {
                    bmp.width.toFloat() to bmp.height.toFloat()
                } else if (options.includeExtendedMargins) {
                    page.resolvedSizeWithMargins()
                } else {
                    page.resolvedSize()
                }
                val pdfW = w * 0.48f
                val pdfH = h * 0.48f
                val pdPage = PDPage(PDRectangle(pdfW, pdfH))
                doc.addPage(pdPage)
                pdfPagesById[page.id] = pdPage
                PDPageContentStream(doc, pdPage).use { cs ->
                    if (bmp != null) {
                        val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.92f)
                        cs.drawImage(pdImg, 0f, 0f, pdfW, pdfH)
                        bmp.recycle()
                    }
                    if (options.watermark.enabled && options.watermark.text.isNotBlank()) {
                        drawWatermarkPdf(cs, options.watermark, pdfW, pdfH)
                    }
                }
            }
            attachPdfOutlines(doc, payload, pdfPagesById, options.withOutline)
            doc.save(outputFile)
        }
    }

    private fun attachPdfOutlines(
        doc: PDDocument,
        payload: FossNotesArchivePayload,
        pdfPagesById: Map<String, PDPage>,
        withOutline: Boolean,
    ) {
        if (!withOutline || payload.outlines.isEmpty()) return
        val outlineRoot = PDDocumentOutline()
        doc.documentCatalog.documentOutline = outlineRoot
        for (entry in payload.outlines) {
            val targetPdPage = pdfPagesById[entry.pageId] ?: continue
            val item = PDOutlineItem().apply {
                title = entry.title
                destination = PDPageFitDestination().apply { page = targetPdPage }
            }
            outlineRoot.addLast(item)
        }
    }

    private fun exportImages(
        selectedPages: List<PageModel>,
        options: ExportOptions,
        outputFile: File,
        pageBitmapProvider: ((PageModel, Boolean, Boolean, Boolean) -> Bitmap?)?,
        format: Bitmap.CompressFormat,
        ext: String,
        quality: Int,
    ) {
        fun renderWithWatermark(page: PageModel): Bitmap {
            val raw = pageBitmapProvider?.invoke(
                page,
                options.withBackground,
                options.withElements,
                options.includeExtendedMargins,
            ) ?: Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            if (options.watermark.enabled && options.watermark.text.isNotBlank()) {
                val mutable = if (raw.isMutable) raw else raw.copy(Bitmap.Config.ARGB_8888, true).also { raw.recycle() }
                drawBitmapWatermark(mutable, options.watermark)
                return mutable
            }
            return raw
        }

        if (selectedPages.size <= 1) {
            val page = selectedPages.firstOrNull() ?: return
            val bmp = renderWithWatermark(page)
            FileOutputStream(outputFile).use { fos ->
                bmp.compress(format, quality, fos)
            }
            bmp.recycle()
        } else {
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
                selectedPages.forEachIndexed { idx, page ->
                    val bmp = renderWithWatermark(page)
                    zos.putNextEntry(ZipEntry("page_${idx + 1}.$ext"))
                    bmp.compress(format, quality, zos)
                    zos.closeEntry()
                    bmp.recycle()
                }
            }
        }
    }

    private fun drawBitmapWatermark(bitmap: Bitmap, watermark: WatermarkConfig) {
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((watermark.opacity.coerceIn(0.05f, 0.8f) * 255).toInt(), 120, 120, 120)
            textSize = if (watermark.tiled) bitmap.width * 0.042f else bitmap.width * 0.075f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val positions = if (watermark.tiled) {
            listOf(
                bitmap.width * 0.25f to bitmap.height * 0.22f,
                bitmap.width * 0.72f to bitmap.height * 0.22f,
                bitmap.width * 0.25f to bitmap.height * 0.52f,
                bitmap.width * 0.72f to bitmap.height * 0.52f,
                bitmap.width * 0.25f to bitmap.height * 0.82f,
                bitmap.width * 0.72f to bitmap.height * 0.82f,
            )
        } else {
            listOf(bitmap.width * 0.5f to bitmap.height * 0.5f)
        }
        for ((x, y) in positions) {
            canvas.save()
            canvas.rotate(watermark.rotationDeg, x, y)
            canvas.drawText(watermark.text, x, y, paint)
            canvas.restore()
        }
    }

    private fun rotateBitmapIfNeeded(bmp: Bitmap, rotationDeg: Int): Bitmap {
        val norm = ((rotationDeg % 360) + 360) % 360
        if (norm == 0) return bmp
        val m = AndroidMatrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun isColorDark(colorArgb: Int): Boolean {
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val l = (maxOf(r, g, b) + minOf(r, g, b)) * 0.5f
        return l < 0.5f
    }

    private fun resolveExportColor(colorArgb: Int, drawnOnDark: Boolean, exportPageIsDark: Boolean, isHighlighter: Boolean = false): Int {
        if (!drawnOnDark || exportPageIsDark) return colorArgb
        val alpha = Color.alpha(colorArgb)
        if (alpha == 0) return colorArgb
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val maxC = maxOf(r, g, b)
        val minC = minOf(r, g, b)
        val chroma = maxC - minC
        val hsl = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(colorArgb, hsl)
        if (isHighlighter && chroma >= 0.14f) return colorArgb
        val newL = (1f - hsl[2]).coerceIn(0.08f, 0.94f)
        if (chroma < 0.06f) {
            hsl[1] = 0f
        } else {
            val maxPossible = (1f - abs(2f * newL - 1f)).coerceAtLeast(0.001f)
            hsl[1] = (chroma / maxPossible).coerceIn(0f, hsl[1])
        }
        hsl[2] = newL
        val rgb = androidx.core.graphics.ColorUtils.HSLToColor(hsl)
        return Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    private fun phaseStartPdf(anchor: Float, spacing: Float, minCoord: Float): Float {
        val k = kotlin.math.ceil(((minCoord - anchor) / spacing).toDouble()).toFloat()
        return anchor + k * spacing
    }

    private fun drawPaperBackgroundPdf(
        cs: PDPageContentStream,
        page: PageModel,
        pdfW: Float,
        pdfH: Float,
        originX: Float,
        originY: Float,
        innerW: Float,
        innerH: Float,
        scale: Float,
    ) {
        val bg = page.paperTheme.backgroundColorArgb
        cs.setNonStrokingColor(Color.red(bg), Color.green(bg), Color.blue(bg))
        cs.addRect(0f, 0f, pdfW, pdfH)
        cs.fill()

        val lc = page.paperTheme.lineColorArgb
        val ac = page.paperTheme.accentColorArgb
        cs.setStrokingColor(Color.red(lc), Color.green(lc), Color.blue(lc))
        cs.setNonStrokingColor(Color.red(lc), Color.green(lc), Color.blue(lc))
        cs.setLineWidth(0.55f)
        val spacing = (page.paperTheme.spacingPx * scale).coerceAtLeast(10f)

        when (page.paperTheme.style) {
            PaperStyle.BLANK -> Unit
            PaperStyle.RULED -> {
                val anchorY = originY + spacing * 2.5f
                val minY = if (originY > 0.5f) spacing * 0.5f else anchorY
                var y = phaseStartPdf(anchorY, spacing, minY)
                while (y < pdfH - spacing * 0.5f) {
                    val py = pdfH - y
                    cs.moveTo(0f, py)
                    cs.lineTo(pdfW, py)
                    cs.stroke()
                    y += spacing
                }
                cs.setStrokingColor(Color.red(ac), Color.green(ac), Color.blue(ac))
                cs.setLineWidth(0.85f)
                val mx = originX + spacing * 2.0f
                cs.moveTo(mx, pdfH)
                cs.lineTo(mx, 0f)
                cs.stroke()
            }
            PaperStyle.SQUARE_GRID -> {
                var y = phaseStartPdf(originY, spacing, 0.5f)
                while (y < pdfH) {
                    val py = pdfH - y
                    cs.moveTo(0f, py)
                    cs.lineTo(pdfW, py)
                    cs.stroke()
                    y += spacing
                }
                var x = phaseStartPdf(originX, spacing, 0.5f)
                while (x < pdfW) {
                    cs.moveTo(x, pdfH)
                    cs.lineTo(x, 0f)
                    cs.stroke()
                    x += spacing
                }
            }
            PaperStyle.DOT_GRID -> {
                val r = 1.1f
                val startX = phaseStartPdf(originX, spacing, 0.5f)
                var y = phaseStartPdf(originY, spacing, 0.5f)
                while (y < pdfH) {
                    val py = pdfH - y
                    var x = startX
                    while (x < pdfW) {
                        cs.addRect(x - r, py - r, r * 2f, r * 2f)
                        cs.fill()
                        x += spacing
                    }
                    y += spacing
                }
            }
            PaperStyle.CORNELL -> {
                val headerY = originY + innerH * 0.11f
                val footerY = originY + innerH * 0.84f
                val cueX = originX + innerW * 0.28f
                var y = headerY + spacing
                while (y < footerY) {
                    val py = pdfH - y
                    cs.moveTo(0f, py)
                    cs.lineTo(pdfW, py)
                    cs.stroke()
                    y += spacing
                }
                if (originY > spacing) {
                    var ty = headerY - spacing
                    while (ty > spacing * 0.5f) {
                        val py = pdfH - ty
                        cs.moveTo(0f, py); cs.lineTo(pdfW, py); cs.stroke()
                        ty -= spacing
                    }
                }
                if (pdfH - (originY + innerH) > spacing) {
                    var by = footerY + spacing
                    while (by < pdfH - spacing * 0.5f) {
                        val py = pdfH - by
                        cs.moveTo(0f, py); cs.lineTo(pdfW, py); cs.stroke()
                        by += spacing
                    }
                }
                cs.setStrokingColor(Color.red(ac), Color.green(ac), Color.blue(ac))
                cs.setLineWidth(0.9f)
                cs.moveTo(0f, pdfH - headerY); cs.lineTo(pdfW, pdfH - headerY); cs.stroke()
                cs.moveTo(0f, pdfH - footerY); cs.lineTo(pdfW, pdfH - footerY); cs.stroke()
                cs.moveTo(cueX, pdfH - headerY); cs.lineTo(cueX, pdfH - footerY); cs.stroke()
            }
            PaperStyle.TWO_COLUMN -> {
                val anchorY = originY + spacing * 2.0f
                val minY = if (originY > 0.5f) spacing * 0.5f else anchorY
                var y = phaseStartPdf(anchorY, spacing, minY)
                while (y < pdfH - spacing * 0.5f) {
                    val py = pdfH - y
                    cs.moveTo(0f, py)
                    cs.lineTo(pdfW, py)
                    cs.stroke()
                    y += spacing
                }
                cs.setStrokingColor(Color.red(ac), Color.green(ac), Color.blue(ac))
                cs.setLineWidth(0.9f)
                val midX = originX + innerW * 0.5f
                cs.moveTo(midX, pdfH)
                cs.lineTo(midX, 0f)
                cs.stroke()
            }
            PaperStyle.MUSIC_STAFF -> {
                val lineGap = (spacing * 0.28f).coerceAtLeast(4.5f)
                val groupGap = lineGap * 5f + spacing * 0.9f
                val anchorY = originY + spacing * 2f
                var startY = if (originY > groupGap) phaseStartPdf(anchorY, groupGap, spacing * 0.5f) else anchorY
                val padX = if (originX > 0.5f) spacing * 0.5f else spacing * 1.2f
                while (startY + lineGap * 4f < pdfH - spacing * 0.5f) {
                    for (i in 0..4) {
                        val py = pdfH - (startY + i * lineGap)
                        cs.moveTo(padX, py)
                        cs.lineTo(pdfW - padX, py)
                        cs.stroke()
                    }
                    startY += groupGap
                }
            }
            PaperStyle.PLANNER -> {
                val pad = spacing * 0.9f
                val headerBottom = originY + innerH * 0.12f
                val midX = originX + innerW * 0.56f
                val notesTop = originY + innerH * 0.72f
                var y = headerBottom + spacing
                while (y < notesTop - spacing * 0.4f) {
                    val py = pdfH - y
                    cs.moveTo(pad, py)
                    cs.lineTo(midX - pad * 0.4f, py)
                    cs.stroke()
                    val bx = midX + pad * 0.4f
                    val boxSize = (spacing * 0.36f).coerceIn(6f, 12f)
                    cs.addRect(bx, py, boxSize, boxSize)
                    cs.stroke()
                    cs.moveTo(bx + boxSize + 5f, py)
                    cs.lineTo(pdfW - pad, py)
                    cs.stroke()
                    y += spacing
                }
                var ny = notesTop + spacing
                while (ny < pdfH - pad) {
                    val py = pdfH - ny
                    cs.moveTo(pad, py)
                    cs.lineTo(pdfW - pad, py)
                    cs.stroke()
                    ny += spacing
                }
                cs.setStrokingColor(Color.red(ac), Color.green(ac), Color.blue(ac))
                cs.setLineWidth(0.9f)
                cs.addRect(originX + pad, pdfH - headerBottom, innerW - pad * 2f, headerBottom - originY - pad)
                cs.stroke()
                cs.moveTo(midX, pdfH - (headerBottom + pad * 0.4f))
                cs.lineTo(midX, pdfH - (notesTop - pad * 0.4f))
                cs.stroke()
                cs.moveTo(pad, pdfH - notesTop)
                cs.lineTo(pdfW - pad, pdfH - notesTop)
                cs.stroke()
            }
        }
    }

    private sealed class PdfRenderEntry(
        val layerRank: Int,
        val zOrder: Long,
        val tieBreak: Int,
    ) {
        class StrokeEntry(val raw: RawStrokeData, layerRank: Int) : PdfRenderEntry(layerRank, raw.effectiveZOrder(), 5)
        class ImageEntry(val item: com.fossnotes.core.model.ImageItem, layerRank: Int) : PdfRenderEntry(layerRank, item.effectiveZOrder(), 1)
        class ShapeEntry(val item: com.fossnotes.core.model.ShapeItem, layerRank: Int) : PdfRenderEntry(layerRank, item.effectiveZOrder(), 2)
        class TableEntry(val item: com.fossnotes.core.model.TableItem, layerRank: Int) : PdfRenderEntry(layerRank, item.effectiveZOrder(), 3)
        class TextBoxEntry(val item: com.fossnotes.core.model.TextBoxItem, layerRank: Int) : PdfRenderEntry(layerRank, item.effectiveZOrder(), 4)
    }

    private fun drawUnifiedElementsPdf(
        doc: PDDocument,
        cs: PDPageContentStream,
        strokes: List<RawStrokeData>,
        rich: PageRichElements,
        visibleLayers: Set<String>,
        layerOrder: List<String>,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        exportPageIsDark: Boolean,
    ) {
        // Quotes / highlights at the base above the PDF page
        for (q in rich.quotes) {
            cs.saveGraphicsState()
            if (q.kind == QuoteMarkupKind.HIGHLIGHT) {
                val alpha = (Color.alpha(q.colorArgb) / 255f).coerceIn(0.15f, 0.7f)
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha }
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(Color.red(q.colorArgb), Color.green(q.colorArgb), Color.blue(q.colorArgb))
                for (r in q.rects) {
                    val x = (r.left + offsetX) * scale
                    val w = r.width * scale
                    val h = r.height * scale
                    val y = pdfH - (r.bottom + offsetY) * scale
                    cs.addRect(x, y, w, h)
                    cs.fill()
                }
            } else {
                cs.setStrokingColor(Color.red(q.colorArgb), Color.green(q.colorArgb), Color.blue(q.colorArgb))
                cs.setLineWidth(if (q.kind == QuoteMarkupKind.UNDERLINE) 2.2f else 1.8f)
                for (r in q.rects) {
                    val x0 = (r.left + offsetX) * scale
                    val x1 = (r.right + offsetX) * scale
                    val y = if (q.kind == QuoteMarkupKind.UNDERLINE) {
                        pdfH - (r.bottom + offsetY) * scale
                    } else {
                        pdfH - ((r.top + r.bottom) * 0.5f + offsetY) * scale
                    }
                    cs.moveTo(x0, y)
                    cs.lineTo(x1, y)
                    cs.stroke()
                }
            }
            cs.restoreGraphicsState()
        }

        val rankMap = HashMap<String, Int>(layerOrder.size)
        layerOrder.forEachIndexed { idx, id -> rankMap[id] = idx }
        fun rank(layerId: String) = rankMap[layerId] ?: Int.MAX_VALUE

        val entries = ArrayList<PdfRenderEntry>(
            strokes.size + rich.images.size + rich.shapes.size + rich.tables.size + rich.textBoxes.size,
        )
        for (s in strokes) {
            if (isLayerVisible(s.layerId, visibleLayers)) entries.add(PdfRenderEntry.StrokeEntry(s, rank(s.layerId)))
        }
        for (img in rich.images) {
            if (isLayerVisible(img.layerId, visibleLayers)) entries.add(PdfRenderEntry.ImageEntry(img, rank(img.layerId)))
        }
        for (sh in rich.shapes) {
            if (isLayerVisible(sh.layerId, visibleLayers)) entries.add(PdfRenderEntry.ShapeEntry(sh, rank(sh.layerId)))
        }
        for (tbl in rich.tables) {
            if (isLayerVisible(tbl.layerId, visibleLayers)) entries.add(PdfRenderEntry.TableEntry(tbl, rank(tbl.layerId)))
        }
        for (tb in rich.textBoxes) {
            if (isLayerVisible(tb.layerId, visibleLayers)) entries.add(PdfRenderEntry.TextBoxEntry(tb, rank(tb.layerId)))
        }
        entries.sortWith(compareBy<PdfRenderEntry>({ it.layerRank }, { it.zOrder }, { it.tieBreak }))

        for (entry in entries) {
            when (entry) {
                is PdfRenderEntry.StrokeEntry ->
                    drawSingleStrokeVectorPdf(cs, entry.raw, pdfH, offsetX, offsetY, scale, exportPageIsDark)
                is PdfRenderEntry.ImageEntry ->
                    drawImagePdf(doc, cs, entry.item, pdfH, offsetX, offsetY, scale)
                is PdfRenderEntry.ShapeEntry ->
                    drawShapePdf(cs, entry.item, pdfH, offsetX, offsetY, scale, exportPageIsDark)
                is PdfRenderEntry.TableEntry ->
                    drawTablePdf(cs, entry.item, pdfH, offsetX, offsetY, scale, exportPageIsDark)
                is PdfRenderEntry.TextBoxEntry ->
                    drawTextBoxPdf(doc, cs, entry.item, pdfH, offsetX, offsetY, scale, exportPageIsDark)
            }
        }
    }

    private fun drawImagePdf(
        doc: PDDocument,
        cs: PDPageContentStream,
        img: com.fossnotes.core.model.ImageItem,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
    ) {
        val rawBmp: Bitmap? = when {
            img.filePath.isNotBlank() && File(img.filePath).exists() ->
                runCatching { BitmapFactory.decodeFile(img.filePath) }.getOrNull()
            img.isSticker && img.stickerEmoji.isNotBlank() ->
                renderEmojiBitmap(img.stickerEmoji, (img.width.coerceIn(64f, 512f)).toInt())
            else -> null
        }
        if (rawBmp != null) {
            val transformedBmp = if (img.flipHorizontal || img.flipVertical) {
                val m = AndroidMatrix().apply {
                    postScale(if (img.flipHorizontal) -1f else 1f, if (img.flipVertical) -1f else 1f)
                }
                Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true)
            } else {
                rawBmp
            }
            val pdImg = if (transformedBmp.hasAlpha()) {
                LosslessFactory.createFromImage(doc, transformedBmp)
            } else {
                JPEGFactory.createFromImage(doc, transformedBmp, 0.90f)
            }
            val x = (img.x + offsetX) * scale
            val y = pdfH - (img.y + img.height + offsetY) * scale
            val w = img.width * scale
            val h = img.height * scale

            cs.saveGraphicsState()
            if (img.opacity < 0.99f) {
                cs.setGraphicsStateParameters(
                    PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = img.opacity.coerceIn(0.05f, 1f) },
                )
            }
            if (abs(img.rotationDeg) > 0.05f) {
                val cx = x + w * 0.5f
                val cy = y + h * 0.5f
                val rad = Math.toRadians((-img.rotationDeg).toDouble())
                cs.transform(Matrix.getTranslateInstance(cx, cy))
                cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
                cs.drawImage(pdImg, -w * 0.5f, -h * 0.5f, w, h)
            } else {
                cs.drawImage(pdImg, x, y, w, h)
            }
            cs.restoreGraphicsState()
            if (transformedBmp !== rawBmp) transformedBmp.recycle()
            rawBmp.recycle()
        }
    }

    private fun drawTablePdf(
        cs: PDPageContentStream,
        table: com.fossnotes.core.model.TableItem,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        exportPageIsDark: Boolean,
    ) {
        val headerColor = resolveExportColor(table.headerColorArgb, table.drawnOnDark, exportPageIsDark)
        val borderColor = resolveExportColor(table.borderColorArgb, table.drawnOnDark, exportPageIsDark)
        val textColor = resolveExportColor(table.textColorArgb, table.drawnOnDark, exportPageIsDark)
        val tx = (table.x + offsetX) * scale
        val tyTop = pdfH - (table.y + offsetY) * scale
        val tw = table.width * scale
        val th = table.height * scale
        val rowH = th / table.rows.coerceAtLeast(1)
        val colW = tw / table.cols.coerceAtLeast(1)

        if (Color.alpha(headerColor) > 0 && table.rows > 0) {
            cs.saveGraphicsState()
            val alpha = (Color.alpha(headerColor) / 255f).coerceIn(0.05f, 1f)
            cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha })
            cs.setNonStrokingColor(Color.red(headerColor), Color.green(headerColor), Color.blue(headerColor))
            cs.addRect(tx, tyTop - rowH, tw, rowH)
            cs.fill()
            cs.restoreGraphicsState()
        }

        cs.setStrokingColor(Color.red(borderColor), Color.green(borderColor), Color.blue(borderColor))
        cs.setLineWidth(0.75f)
        for (r in 0..table.rows) {
            val y = tyTop - r * rowH
            cs.moveTo(tx, y)
            cs.lineTo(tx + tw, y)
            cs.stroke()
        }
        for (c in 0..table.cols) {
            val x = tx + c * colW
            cs.moveTo(x, tyTop)
            cs.lineTo(x, tyTop - th)
            cs.stroke()
        }
        val cellFont = (table.fontSizeSp * scale * 0.95f).coerceIn(7f, 22f)
        for (r in 0 until table.rows) {
            for (c in 0 until table.cols) {
                val cellText = table.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                if (cellText.isNotEmpty()) {
                    drawSafePdfText(
                        cs = cs,
                        text = cellText,
                        x = tx + c * colW + 4f,
                        y = tyTop - (r + 1) * rowH + (rowH - cellFont) * 0.38f,
                        size = cellFont,
                        colorArgb = textColor,
                        bold = r == 0,
                    )
                }
            }
        }
    }

    private fun drawTextBoxPdf(
        doc: PDDocument,
        cs: PDPageContentStream,
        tb: com.fossnotes.core.model.TextBoxItem,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        exportPageIsDark: Boolean,
    ) {
        val bgColor = resolveExportColor(tb.backgroundColorArgb, tb.drawnOnDark, exportPageIsDark)
        val textColor = resolveExportColor(tb.textColorArgb, tb.drawnOnDark, exportPageIsDark)
        val x = (tb.x + offsetX) * scale
        val w = tb.width * scale
        val h = tb.height * scale
        val bottomY = pdfH - (tb.y + tb.height + offsetY) * scale
        val topY = pdfH - (tb.y + offsetY) * scale

        if (Color.alpha(bgColor) > 0) {
            cs.saveGraphicsState()
            val alpha = (Color.alpha(bgColor) / 255f).coerceIn(0.05f, 1f)
            cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha })
            cs.setNonStrokingColor(Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor))
            cs.addRect(x, bottomY, w, h)
            cs.fill()
            cs.restoreGraphicsState()
        }

        if (tb.text.isBlank()) return
        val hasNonAscii = tb.text.any { it.code !in 32..126 && it != '\n' && it != '\r' && it != '\t' }
        if (hasNonAscii) {
            val bmp = renderTextBoxUnicodeBitmap(tb.copy(textColorArgb = textColor, backgroundColorArgb = bgColor))
            if (bmp != null) {
                val pdImg = LosslessFactory.createFromImage(doc, bmp)
                cs.drawImage(pdImg, x, bottomY, w, h)
                bmp.recycle()
            }
        } else {
            val fontSize = (tb.fontSizeSp * scale * 1.15f).coerceIn(7f, 48f)
            val maxChars = ((w - 8f) / (fontSize * 0.56f)).toInt().coerceAtLeast(8)
            val wrapped = wrapAsciiLines(tb.text, maxChars)
            var cursorY = topY - fontSize - 3f
            for (line in wrapped) {
                if (cursorY < bottomY) break
                val estLineW = line.length * fontSize * 0.52f
                val drawX = when (tb.alignment) {
                    TextAlignment.START -> x + 4f
                    TextAlignment.CENTER -> x + ((w - estLineW) * 0.5f).coerceAtLeast(4f)
                    TextAlignment.END -> x + (w - estLineW - 4f).coerceAtLeast(4f)
                }
                drawSafePdfText(cs, line, drawX, cursorY, fontSize, textColor, tb.isBold, tb.isItalic)
                cursorY -= fontSize * tb.lineSpacingMult
            }
        }
    }

    private fun drawShapePdf(
        cs: PDPageContentStream,
        shape: com.fossnotes.core.model.ShapeItem,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        exportPageIsDark: Boolean = false,
    ) {
        val effStrokeColor = if (shape.kind == ShapeKind.STUDY_TAPE) {
            shape.strokeColorArgb
        } else {
            resolveExportColor(shape.strokeColorArgb, shape.drawnOnDark, exportPageIsDark)
        }
        val effFillColor = if (shape.kind == ShapeKind.STUDY_TAPE) {
            shape.fillColorArgb
        } else {
            resolveExportColor(shape.fillColorArgb, shape.drawnOnDark, exportPageIsDark)
        }
        val sx = (shape.startX + offsetX) * scale
        val sy = pdfH - (shape.startY + offsetY) * scale
        val ex = (shape.endX + offsetX) * scale
        val ey = pdfH - (shape.endY + offsetY) * scale
        val rx = minOf(sx, ex)
        val ry = minOf(sy, ey)
        val rw = abs(ex - sx)
        val rh = abs(ey - sy)
        val cx = rx + rw * 0.5f
        val cy = ry + rh * 0.5f

        cs.saveGraphicsState()
        val strokeAlpha = (Color.alpha(effStrokeColor) / 255f).coerceIn(0.05f, 1f)
        val fillAlpha = (Color.alpha(effFillColor) / 255f).coerceIn(0f, 1f)
        val gs = PDExtendedGraphicsState().apply {
            strokingAlphaConstant = strokeAlpha
            if (fillAlpha > 0f) nonStrokingAlphaConstant = fillAlpha
        }
        cs.setGraphicsStateParameters(gs)
        cs.setStrokingColor(Color.red(effStrokeColor), Color.green(effStrokeColor), Color.blue(effStrokeColor))
        if (fillAlpha > 0f) {
            cs.setNonStrokingColor(Color.red(effFillColor), Color.green(effFillColor), Color.blue(effFillColor))
        }
        val lineW = (shape.strokeWidth * scale).coerceAtLeast(0.75f)
        cs.setLineWidth(lineW)
        when (shape.lineStyle) {
            StrokeLineStyle.DASHED -> cs.setLineDashPattern(floatArrayOf(lineW * 4f, lineW * 3f), 0f)
            StrokeLineStyle.DOTTED -> cs.setLineDashPattern(floatArrayOf(lineW * 1.2f, lineW * 2.4f), 0f)
            StrokeLineStyle.SOLID -> if (shape.isDashed) cs.setLineDashPattern(floatArrayOf(lineW * 4f, lineW * 3f), 0f)
        }

        fun traceEllipsePath(ecX: Float, ecY: Float, erX: Float, erY: Float) {
            val k = 0.5522848f
            val ox = erX * k
            val oy = erY * k
            cs.moveTo(ecX + erX, ecY)
            cs.curveTo(ecX + erX, ecY + oy, ecX + ox, ecY + erY, ecX, ecY + erY)
            cs.curveTo(ecX - ox, ecY + erY, ecX - erX, ecY + oy, ecX - erX, ecY)
            cs.curveTo(ecX - erX, ecY - oy, ecX - ox, ecY - erY, ecX, ecY - erY)
            cs.curveTo(ecX + ox, ecY - erY, ecX + erX, ecY - oy, ecX + erX, ecY)
            cs.closePath()
        }

        fun fillAndStroke(trace: () -> Unit) {
            if (fillAlpha > 0f) {
                trace()
                cs.fill()
            }
            trace()
            cs.stroke()
        }

        when (shape.kind) {
            ShapeKind.LINE -> {
                cs.moveTo(sx, sy); cs.lineTo(ex, ey); cs.stroke()
            }
            ShapeKind.ARROW -> {
                cs.moveTo(sx, sy); cs.lineTo(ex, ey); cs.stroke()
                drawArrowHeadPdf(cs, sx, sy, ex, ey, maxOf(8f, lineW * 4.2f))
            }
            ShapeKind.DOUBLE_ARROW -> {
                cs.moveTo(sx, sy); cs.lineTo(ex, ey); cs.stroke()
                val headLen = maxOf(8f, lineW * 4.2f)
                drawArrowHeadPdf(cs, sx, sy, ex, ey, headLen)
                drawArrowHeadPdf(cs, ex, ey, sx, sy, headLen)
            }
            ShapeKind.CURVED_LINE -> {
                val ctrlX = cx
                val ctrlY = maxOf(sy, ey) + maxOf(12f, rh * 0.4f)
                cs.moveTo(sx, sy)
                cs.curveTo((sx + 2 * ctrlX) / 3f, (sy + 2 * ctrlY) / 3f, (ex + 2 * ctrlX) / 3f, (ey + 2 * ctrlY) / 3f, ex, ey)
                cs.stroke()
            }
            ShapeKind.RECTANGLE, ShapeKind.STUDY_TAPE -> {
                if (fillAlpha > 0f && !shape.tapeRevealed) {
                    cs.addRect(rx, ry, rw, rh); cs.fill()
                }
                cs.addRect(rx, ry, rw, rh); cs.stroke()
            }
            ShapeKind.ELLIPSE -> fillAndStroke { traceEllipsePath(cx, cy, rw * 0.5f, rh * 0.5f) }
            ShapeKind.TRIANGLE -> fillAndStroke {
                cs.moveTo(cx, ry + rh); cs.lineTo(rx, ry); cs.lineTo(rx + rw, ry); cs.closePath()
            }
            ShapeKind.DIAMOND -> fillAndStroke {
                cs.moveTo(cx, ry + rh); cs.lineTo(rx + rw, cy); cs.lineTo(cx, ry); cs.lineTo(rx, cy); cs.closePath()
            }
            ShapeKind.PLUS -> {
                cs.moveTo(cx, ry); cs.lineTo(cx, ry + rh)
                cs.moveTo(rx, cy); cs.lineTo(rx + rw, cy)
                cs.stroke()
            }
            ShapeKind.PENTAGON -> fillAndStroke {
                for (i in 0 until 5) {
                    val ang = Math.toRadians(90.0 + i * 72.0)
                    val px = cx + (rw * 0.5f * cos(ang)).toFloat()
                    val py = cy + (rh * 0.5f * sin(ang)).toFloat()
                    if (i == 0) cs.moveTo(px, py) else cs.lineTo(px, py)
                }
                cs.closePath()
            }
            ShapeKind.TRAPEZOID -> fillAndStroke {
                val inset = rw * 0.2f
                cs.moveTo(rx + inset, ry + rh)
                cs.lineTo(rx + rw - inset, ry + rh)
                cs.lineTo(rx + rw, ry)
                cs.lineTo(rx, ry)
                cs.closePath()
            }
            ShapeKind.STAR -> fillAndStroke {
                for (i in 0 until 10) {
                    val rad = if (i % 2 == 0) 0.5f else 0.21f
                    val ang = Math.toRadians(90.0 + i * 36.0)
                    val px = cx + (rw * rad * cos(ang)).toFloat()
                    val py = cy + (rh * rad * sin(ang)).toFloat()
                    if (i == 0) cs.moveTo(px, py) else cs.lineTo(px, py)
                }
                cs.closePath()
            }
            ShapeKind.HEART -> fillAndStroke {
                val topY = ry + rh
                cs.moveTo(cx, ry)
                cs.curveTo(rx - rw * 0.1f, ry + rh * 0.35f, rx, topY + rh * 0.05f, cx, ry + rh * 0.72f)
                cs.curveTo(rx + rw, topY + rh * 0.05f, rx + rw * 1.1f, ry + rh * 0.35f, cx, ry)
                cs.closePath()
            }
            ShapeKind.CLOUD -> fillAndStroke {
                val lobes = listOf(
                    Triple(rx + rw * 0.28f, cy, rw * 0.24f),
                    Triple(rx + rw * 0.50f, ry + rh * 0.62f, rw * 0.28f),
                    Triple(rx + rw * 0.72f, cy, rw * 0.24f),
                )
                lobes.forEach { (lx, ly, lr) -> traceEllipsePath(lx, ly, lr, minOf(lr, rh * 0.36f)) }
            }
            ShapeKind.CUBE_3D -> {
                val dx = rw * 0.26f
                val dy = rh * 0.22f
                val fw = rw - dx
                val fh = rh - dy
                // Front face
                cs.addRect(rx, ry, fw, fh); cs.stroke()
                // Visible top & right edges
                cs.moveTo(rx, ry + fh); cs.lineTo(rx + dx, ry + rh); cs.lineTo(rx + rw, ry + rh); cs.lineTo(rx + rw, ry + dy); cs.lineTo(rx + fw, ry)
                cs.moveTo(rx + fw, ry + fh); cs.lineTo(rx + rw, ry + rh)
                cs.stroke()
                // Hidden back edges dashed
                cs.setLineDashPattern(floatArrayOf(3f, 3f), 0f)
                cs.moveTo(rx + dx, ry + rh); cs.lineTo(rx + dx, ry + dy); cs.lineTo(rx + rw, ry + dy)
                cs.moveTo(rx + dx, ry + dy); cs.lineTo(rx, ry)
                cs.stroke()
            }
            ShapeKind.CYLINDER_3D -> {
                val erY = (rh * 0.14f).coerceAtLeast(3f)
                val erX = rw * 0.5f
                traceEllipsePath(cx, ry + rh - erY, erX, erY); cs.stroke()
                cs.moveTo(rx, ry + rh - erY); cs.lineTo(rx, ry + erY)
                cs.moveTo(rx + rw, ry + rh - erY); cs.lineTo(rx + rw, ry + erY)
                cs.stroke()
                traceEllipsePath(cx, ry + erY, erX, erY); cs.stroke()
            }
            ShapeKind.CONE_3D -> {
                val erY = (rh * 0.14f).coerceAtLeast(3f)
                val erX = rw * 0.5f
                cs.moveTo(cx, ry + rh); cs.lineTo(rx, ry + erY)
                cs.moveTo(cx, ry + rh); cs.lineTo(rx + rw, ry + erY)
                cs.stroke()
                traceEllipsePath(cx, ry + erY, erX, erY); cs.stroke()
            }
            ShapeKind.HEMISPHERE_TOP_3D, ShapeKind.HEMISPHERE_BOTTOM_3D -> {
                val erX = rw * 0.5f
                val erY = (rh * 0.22f).coerceAtLeast(3f)
                val baseY = if (shape.kind == ShapeKind.HEMISPHERE_TOP_3D) ry + erY else ry + rh - erY
                traceEllipsePath(cx, baseY, erX, erY); cs.stroke()
                val k = 0.5522848f
                val domeH = rh - erY
                val dir = if (shape.kind == ShapeKind.HEMISPHERE_TOP_3D) 1f else -1f
                cs.moveTo(rx, baseY)
                cs.curveTo(rx, baseY + dir * domeH * k, cx - erX * k, baseY + dir * domeH, cx, baseY + dir * domeH)
                cs.curveTo(cx + erX * k, baseY + dir * domeH, rx + rw, baseY + dir * domeH * k, rx + rw, baseY)
                cs.stroke()
            }
        }
        cs.restoreGraphicsState()
    }

    private fun drawArrowHeadPdf(cs: PDPageContentStream, sx: Float, sy: Float, ex: Float, ey: Float, headLen: Float) {
        val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
        cs.moveTo(ex, ey)
        cs.lineTo(ex - (headLen * cos(angle - 0.52)).toFloat(), ey - (headLen * sin(angle - 0.52)).toFloat())
        cs.moveTo(ex, ey)
        cs.lineTo(ex - (headLen * cos(angle + 0.52)).toFloat(), ey - (headLen * sin(angle + 0.52)).toFloat())
        cs.stroke()
    }

    private fun drawSingleStrokeVectorPdf(
        cs: PDPageContentStream,
        stroke: RawStrokeData,
        pdfH: Float,
        ml: Float,
        mt: Float,
        scale: Float,
        exportPageIsDark: Boolean,
    ) {
        val segments = StrokeMaskEngine.extractVisibleSubStrokes(stroke)
        if (segments.isEmpty()) return
        val isHl = stroke.isHighlighter()
        val effColor = resolveExportColor(
            colorArgb = stroke.brushColorArgb,
            drawnOnDark = stroke.isDrawnOnDark(),
            exportPageIsDark = exportPageIsDark,
            isHighlighter = isHl,
        )
        val rawAlpha = Color.alpha(effColor) / 255f
        val effectiveAlpha = when {
            isHl && rawAlpha >= 0.95f -> 0.38f
            else -> rawAlpha.coerceIn(0.05f, 1f)
        }
        cs.saveGraphicsState()
        if (effectiveAlpha < 0.99f) {
            val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = effectiveAlpha }
            cs.setGraphicsStateParameters(gs)
        }
        cs.setStrokingColor(Color.red(effColor), Color.green(effColor), Color.blue(effColor))
        val transformScale = ((stroke.transform.scaleXMagnitude + stroke.transform.scaleYMagnitude) * 0.5f)
            .coerceIn(0.15f, 8.0f)
        val widthPt = (stroke.brushSize * transformScale * scale).coerceAtLeast(0.6f)
        cs.setLineWidth(widthPt)
        cs.setLineCapStyle(1)
        cs.setLineJoinStyle(1)
        if (stroke.brushFamilyId == RawStrokeData.BRUSH_DASHED) {
            cs.setLineDashPattern(floatArrayOf(widthPt * 3.5f, widthPt * 2.5f), 0f)
        }
        for (seg in segments) {
            if (seg.isEmpty()) continue
            val p0 = stroke.transform.mapPoint(seg[0].x, seg[0].y)
            val x0 = (p0.x + ml) * scale
            val y0 = pdfH - (p0.y + mt) * scale
            cs.moveTo(x0, y0)
            if (seg.size == 1) {
                cs.lineTo(x0 + 0.25f, y0)
            } else {
                for (i in 1 until seg.size) {
                    val pt = stroke.transform.mapPoint(seg[i].x, seg[i].y)
                    cs.lineTo((pt.x + ml) * scale, pdfH - (pt.y + mt) * scale)
                }
            }
            cs.stroke()
        }
        cs.restoreGraphicsState()
    }

    private fun drawWatermarkPdf(
        cs: PDPageContentStream,
        watermark: WatermarkConfig,
        pdfW: Float,
        pdfH: Float,
    ) {
        val safeText = sanitizePdfAscii(watermark.text).trim()
        if (safeText.isBlank()) return
        cs.saveGraphicsState()
        val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = watermark.opacity.coerceIn(0.05f, 0.8f) }
        cs.setGraphicsStateParameters(gs)
        cs.setNonStrokingColor(120, 120, 120)
        val rad = Math.toRadians(watermark.rotationDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val positions = if (watermark.tiled) {
            listOf(
                pdfW * 0.2f to pdfH * 0.25f,
                pdfW * 0.65f to pdfH * 0.25f,
                pdfW * 0.2f to pdfH * 0.55f,
                pdfW * 0.65f to pdfH * 0.55f,
                pdfW * 0.2f to pdfH * 0.82f,
                pdfW * 0.65f to pdfH * 0.82f,
            )
        } else {
            listOf(pdfW * 0.35f to pdfH * 0.5f)
        }
        for ((x, y) in positions) {
            cs.beginText()
            cs.setFont(PDType1Font.HELVETICA_BOLD, if (watermark.tiled) 22f else 36f)
            cs.setTextMatrix(Matrix(cosA, sinA, -sinA, cosA, x, y))
            cs.showText(safeText)
            cs.endText()
        }
        cs.restoreGraphicsState()
    }

    private fun drawSafePdfText(
        cs: PDPageContentStream,
        text: String,
        x: Float,
        y: Float,
        size: Float,
        colorArgb: Int,
        bold: Boolean,
        italic: Boolean = false,
    ) {
        val safe = sanitizePdfAscii(text)
        if (safe.isEmpty()) return
        val font = when {
            bold && italic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
            bold -> PDType1Font.HELVETICA_BOLD
            italic -> PDType1Font.HELVETICA_OBLIQUE
            else -> PDType1Font.HELVETICA
        }
        cs.beginText()
        cs.setNonStrokingColor(Color.red(colorArgb), Color.green(colorArgb), Color.blue(colorArgb))
        cs.setFont(font, size)
        cs.newLineAtOffset(x, y)
        cs.showText(safe)
        cs.endText()
    }

    private fun wrapAsciiLines(text: String, maxCharsPerLine: Int): List<String> {
        val result = ArrayList<String>()
        for (rawLine in text.lines()) {
            if (rawLine.length <= maxCharsPerLine) {
                result.add(rawLine)
            } else {
                var remaining = rawLine
                while (remaining.length > maxCharsPerLine) {
                    val cut = remaining.lastIndexOf(' ', maxCharsPerLine).takeIf { it > 0 } ?: maxCharsPerLine
                    result.add(remaining.substring(0, cut).trimEnd())
                    remaining = remaining.substring(cut).trimStart()
                }
                if (remaining.isNotEmpty()) result.add(remaining)
            }
        }
        return result
    }

    private fun renderEmojiBitmap(emoji: String, sizePx: Int): Bitmap {
        val safe = sizePx.coerceIn(64, 512)
        val bmp = Bitmap.createBitmap(safe, safe, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = safe * 0.72f
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val baseline = safe * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(emoji, safe * 0.5f, baseline, paint)
        return bmp
    }

    private fun renderTextBoxUnicodeBitmap(tb: com.fossnotes.core.model.TextBoxItem): Bitmap? {
        val w = tb.width.toInt().coerceIn(64, 1600)
        val h = tb.height.toInt().coerceIn(32, 1600)
        return runCatching {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val style = when {
                tb.isBold && tb.isItalic -> Typeface.BOLD_ITALIC
                tb.isBold -> Typeface.BOLD
                tb.isItalic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tb.textColorArgb
                textSize = (tb.fontSizeSp * 1.6f).coerceIn(14f, 120f)
                typeface = Typeface.create(tb.fontFamily, style)
                isUnderlineText = tb.isUnderline
            }
            val align = when (tb.alignment) {
                TextAlignment.START -> Layout.Alignment.ALIGN_NORMAL
                TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
            }
            val layout = StaticLayout.Builder.obtain(tb.text, 0, tb.text.length, tp, (w - 16).coerceAtLeast(32))
                .setAlignment(align)
                .setLineSpacing(0f, tb.lineSpacingMult)
                .build()
            canvas.save()
            canvas.translate(8f, 8f)
            layout.draw(canvas)
            canvas.restore()
            bmp
        }.getOrNull()
    }

    private fun sanitizePdfAscii(input: String): String =
        input.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("")

    private fun sanitizeForStandaloneNativeExport(
        context: Context,
        payload: FossNotesArchivePayload,
    ): Triple<FossNotesArchivePayload, Map<String, File>, Map<String, File>> {
        val allowedMediaRoots = listOf("images", "synced_media", "snips", "stickers", "scans")
            .map { File(context.filesDir, it).canonicalFile }
        val allowedPdfRoot = File(context.filesDir, "pdfs").canonicalFile

        fun isInsideDir(file: File, dir: File): Boolean = runCatching {
            val fPath = file.canonicalFile.toPath()
            val dPath = dir.canonicalFile.toPath()
            fPath.startsWith(dPath) && fPath != dPath
        }.getOrDefault(false)

        val mediaSources = LinkedHashMap<String, File>()
        for (rich in payload.richElementsByPage.values) {
            for (img in rich.images) {
                if (img.filePath.isBlank()) continue
                val f = File(img.filePath)
                if (!f.exists() || !f.isFile || allowedMediaRoots.none { isInsideDir(f, it) }) continue
                val key = f.name
                if (FossNotesArchiveCodec.isSafeMediaFileName(key) && key !in mediaSources) {
                    mediaSources[key] = f
                }
            }
        }

        val pdfSources = LinkedHashMap<String, File>()
        val hexChars = "0123456789abcdef".toCharArray()
        val pathToRef = HashMap<String, String>()

        fun resolvePdfRef(rawPath: String): String {
            if (rawPath.isBlank()) return ""
            pathToRef[rawPath]?.let { return it }
            val f = File(rawPath)
            if (!f.exists() || !f.isFile || !isInsideDir(f, allowedPdfRoot)) return ""
            val shaName = runCatching {
                val md = java.security.MessageDigest.getInstance("SHA-256")
                val buf = ByteArray(64 * 1024)
                java.io.FileInputStream(f).use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        md.update(buf, 0, n)
                    }
                }
                val digest = md.digest()
                val chars = CharArray(digest.size * 2)
                for (i in digest.indices) {
                    val v = digest[i].toInt() and 0xFF
                    chars[i * 2] = hexChars[v ushr 4]
                    chars[i * 2 + 1] = hexChars[v and 0x0F]
                }
                "${String(chars)}.pdf"
            }.getOrNull() ?: return ""
            if (!FossNotesArchiveCodec.isSafePdfFileName(shaName)) return ""
            pdfSources.putIfAbsent(shaName, f)
            val ref = "${FossNotesArchiveCodec.PDF_REF_PREFIX}$shaName"
            pathToRef[rawPath] = ref
            return ref
        }

        val sanitizedMeta = payload.meta.copy(
            pdfFilePath = resolvePdfRef(payload.meta.pdfFilePath),
            thumbnailPath = "",
        )
        val sanitizedPages = payload.pages.map { p ->
            p.copy(
                sourcePdfPath = resolvePdfRef(p.sourcePdfPath),
                thumbnailPath = "",
            )
        }
        val sanitizedRich = payload.richElementsByPage.mapValues { (_, rich) ->
            rich.copy(
                images = rich.images.map { img ->
                    val base = img.filePath.substringAfterLast('/').substringAfterLast('\\')
                    img.copy(filePath = if (base in mediaSources) base else "")
                },
                textBoxes = rich.textBoxes.map { it.copy(attachmentFilePath = "") },
                dualLinks = rich.dualLinks.map { it.copy(snippetPath = "") },
            )
        }
        val sanitized = payload.copy(
            meta = sanitizedMeta,
            pages = sanitizedPages,
            richElementsByPage = sanitizedRich,
        )
        return Triple(sanitized, mediaSources, pdfSources)
    }
}
