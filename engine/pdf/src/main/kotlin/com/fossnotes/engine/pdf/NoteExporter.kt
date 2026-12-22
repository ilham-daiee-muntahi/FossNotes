package com.fossnotes.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.fossnotes.core.model.ExportFormat
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.WatermarkConfig
import com.fossnotes.engine.ink.StrokeMaskEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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
 * - Standard vector PDF (paper template, PDF background, vector strokes/shapes/tables/text/quotes/images, outlines, margins, watermark)
 * - Flattened PDF (rasterized high-DPI bitmap pages)
 * - JPEG (single image or ZIP archive)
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
                FileOutputStream(outputFile).use { fos ->
                    FossNotesArchiveCodec.writeArchive(filteredPayload, fos)
                }
            }

            ExportFormat.STANDARD_PDF -> {
                exportStandardVectorPdf(context, payload, selectedPages, options, outputFile)
            }

            ExportFormat.FLATTENED_PDF -> {
                exportFlattenedPdf(context, payload, selectedPages, options, outputFile, pageBitmapProvider)
            }

            ExportFormat.JPEG -> {
                exportJpeg(context, payload, selectedPages, options, outputFile, pageBitmapProvider)
            }
        }
        return outputFile
    }

    private fun exportStandardVectorPdf(
        context: Context,
        payload: FossNotesArchivePayload,
        selectedPages: List<PageModel>,
        options: ExportOptions,
        outputFile: File,
    ) {
        PdfDocumentEngine.ensureInitialized(context)
        val visibleLayers = payload.layers.filter { it.visible }.mapTo(HashSet()) { it.id }
        val sourcePdfFile = payload.meta.pdfFilePath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }

        PDDocument().use { doc ->
            val pdfPagesById = LinkedHashMap<String, PDPage>()
            for (page in selectedPages) {
                val (baseW, baseH) = page.resolvedSize()
                val ml = if (options.includeExtendedMargins) page.marginLeftPx else 0f
                val mt = if (options.includeExtendedMargins) page.marginTopPx else 0f
                val mr = if (options.includeExtendedMargins) page.marginRightPx else 0f
                val mb = if (options.includeExtendedMargins) page.marginBottomPx else 0f
                val totalW = baseW + ml + mr
                val totalH = baseH + mt + mb

                // Convert FossNotes page coordinates (~150dpi px) to PDF points (72dpi) via 0.48 scale
                val scale = 0.48f
                val pdfW = totalW * scale
                val pdfH = totalH * scale
                val pdPage = PDPage(PDRectangle(pdfW, pdfH))
                doc.addPage(pdPage)
                pdfPagesById[page.id] = pdPage

                PDPageContentStream(doc, pdPage).use { cs ->
                    if (options.withBackground) {
                        drawPaperBackgroundPdf(cs, page, pdfW, pdfH, ml * scale, mt * scale, baseW * scale, baseH * scale, scale)
                        if (sourcePdfFile != null && page.pdfPageIndex >= 0) {
                            val pdfBmp = PdfDocumentEngine.renderPdfPageBitmap(sourcePdfFile, page.pdfPageIndex, 1400)
                            if (pdfBmp != null) {
                                val pdImg = JPEGFactory.createFromImage(doc, pdfBmp, 0.90f)
                                val drawY = pdfH - (mt + baseH) * scale
                                cs.drawImage(pdImg, ml * scale, drawY, baseW * scale, baseH * scale)
                                pdfBmp.recycle()
                            }
                        }
                    }

                    if (options.withElements) {
                        val elOffsetX = if (options.includeExtendedMargins) 0f else -page.marginLeftPx
                        val elOffsetY = if (options.includeExtendedMargins) 0f else -page.marginTopPx
                        val rich = payload.richElementsByPage[page.id] ?: PageRichElements()
                        drawRichElementsPdf(doc, cs, rich, visibleLayers, pdfH, elOffsetX, elOffsetY, scale)

                        val strokes = payload.strokesByPage[page.id].orEmpty()
                            .filter { visibleLayers.isEmpty() || it.layerId in visibleLayers }
                        drawStrokesVectorPdf(cs, strokes, pdfH, elOffsetX, elOffsetY, scale)
                    }

                    if (options.watermark.enabled && options.watermark.text.isNotBlank()) {
                        drawWatermarkPdf(cs, options.watermark, pdfW, pdfH)
                    }
                }
            }

            if (options.withOutline && payload.outlines.isNotEmpty()) {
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
            doc.save(outputFile)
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
            for (page in selectedPages) {
                val bmp = pageBitmapProvider?.invoke(
                    page,
                    options.withBackground,
                    options.withElements,
                    options.includeExtendedMargins,
                )
                val (w, h) = if (options.includeExtendedMargins) page.resolvedSizeWithMargins() else page.resolvedSize()
                val pdfW = w * 0.48f
                val pdfH = h * 0.48f
                val pdPage = PDPage(PDRectangle(pdfW, pdfH))
                doc.addPage(pdPage)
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
            doc.save(outputFile)
        }
    }

    private fun exportJpeg(
        context: Context,
        payload: FossNotesArchivePayload,
        selectedPages: List<PageModel>,
        options: ExportOptions,
        outputFile: File,
        pageBitmapProvider: ((PageModel, Boolean, Boolean, Boolean) -> Bitmap?)?,
    ) {
        if (selectedPages.size <= 1) {
            val page = selectedPages.firstOrNull() ?: return
            val bmp = pageBitmapProvider?.invoke(
                page,
                options.withBackground,
                options.withElements,
                options.includeExtendedMargins,
            ) ?: Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            FileOutputStream(outputFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            bmp.recycle()
        } else {
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
                selectedPages.forEachIndexed { idx, page ->
                    val bmp = pageBitmapProvider?.invoke(
                        page,
                        options.withBackground,
                        options.withElements,
                        options.includeExtendedMargins,
                    ) ?: Bitmap.createBitmap(1240, 1754, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                    zos.putNextEntry(ZipEntry("page_${idx + 1}.jpg"))
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, zos)
                    zos.closeEntry()
                    bmp.recycle()
                }
            }
        }
    }

    private fun drawPaperBackgroundPdf(
        cs: PDPageContentStream,
        page: PageModel,
        pdfW: Float,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        contentW: Float,
        contentH: Float,
        scale: Float,
    ) {
        val bg = page.paperTheme.backgroundColorArgb
        cs.setNonStrokingColor(Color.red(bg), Color.green(bg), Color.blue(bg))
        cs.addRect(0f, 0f, pdfW, pdfH)
        cs.fill()

        val lc = page.paperTheme.lineColorArgb
        cs.setStrokingColor(Color.red(lc), Color.green(lc), Color.blue(lc))
        cs.setLineWidth(0.5f)
        val spacing = (page.paperTheme.spacingPx * scale).coerceAtLeast(10f)
        when (page.paperTheme.style) {
            PaperStyle.RULED, PaperStyle.CORNELL -> {
                var y = offsetY + spacing * 2f
                while (y < offsetY + contentH - spacing) {
                    val py = pdfH - y
                    cs.moveTo(offsetX, py)
                    cs.lineTo(offsetX + contentW, py)
                    cs.stroke()
                    y += spacing
                }
            }
            PaperStyle.SQUARE_GRID -> {
                var y = offsetY + spacing
                while (y < offsetY + contentH) {
                    val py = pdfH - y
                    cs.moveTo(offsetX, py)
                    cs.lineTo(offsetX + contentW, py)
                    cs.stroke()
                    y += spacing
                }
                var x = offsetX + spacing
                while (x < offsetX + contentW) {
                    cs.moveTo(x, pdfH - offsetY)
                    cs.lineTo(x, pdfH - (offsetY + contentH))
                    cs.stroke()
                    x += spacing
                }
            }
            else -> Unit
        }
    }

    private fun drawRichElementsPdf(
        doc: PDDocument,
        cs: PDPageContentStream,
        rich: PageRichElements,
        visibleLayers: Set<String>,
        pdfH: Float,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
    ) {
        // Quotes / highlights
        for (q in rich.quotes) {
            cs.saveGraphicsState()
            if (q.kind == QuoteMarkupKind.HIGHLIGHT) {
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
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

        // Images
        for (img in rich.images) {
            if (visibleLayers.isNotEmpty() && img.layerId !in visibleLayers) continue
            if (img.filePath.isNotBlank()) {
                val f = File(img.filePath)
                if (f.exists()) {
                    val bmp = runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
                    if (bmp != null) {
                        val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                        val x = (img.x + offsetX) * scale
                        val y = pdfH - (img.y + img.height + offsetY) * scale
                        cs.drawImage(pdImg, x, y, img.width * scale, img.height * scale)
                        bmp.recycle()
                    }
                }
            }
        }

        // Shapes
        for (shape in rich.shapes) {
            if (visibleLayers.isNotEmpty() && shape.layerId !in visibleLayers) continue
            val sx = (shape.startX + offsetX) * scale
            val sy = pdfH - (shape.startY + offsetY) * scale
            val ex = (shape.endX + offsetX) * scale
            val ey = pdfH - (shape.endY + offsetY) * scale
            cs.setStrokingColor(Color.red(shape.strokeColorArgb), Color.green(shape.strokeColorArgb), Color.blue(shape.strokeColorArgb))
            cs.setLineWidth((shape.strokeWidth * scale).coerceAtLeast(0.75f))
            when (shape.kind) {
                ShapeKind.LINE -> {
                    cs.moveTo(sx, sy)
                    cs.lineTo(ex, ey)
                    cs.stroke()
                }
                ShapeKind.ARROW -> {
                    cs.moveTo(sx, sy)
                    cs.lineTo(ex, ey)
                    cs.stroke()
                    val angle = kotlin.math.atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    val headLen = maxOf(8f, shape.strokeWidth * scale * 4.2f)
                    val ax1 = ex - (headLen * cos(angle - 0.52)).toFloat()
                    val ay1 = ey - (headLen * sin(angle - 0.52)).toFloat()
                    val ax2 = ex - (headLen * cos(angle + 0.52)).toFloat()
                    val ay2 = ey - (headLen * sin(angle + 0.52)).toFloat()
                    cs.moveTo(ex, ey)
                    cs.lineTo(ax1, ay1)
                    cs.moveTo(ex, ey)
                    cs.lineTo(ax2, ay2)
                    cs.stroke()
                }
                ShapeKind.RECTANGLE, ShapeKind.STUDY_TAPE -> {
                    val rx = minOf(sx, ex)
                    val ry = minOf(sy, ey)
                    val rw = kotlin.math.abs(ex - sx)
                    val rh = kotlin.math.abs(ey - sy)
                    if (Color.alpha(shape.fillColorArgb) > 0 && !shape.tapeRevealed) {
                        cs.setNonStrokingColor(Color.red(shape.fillColorArgb), Color.green(shape.fillColorArgb), Color.blue(shape.fillColorArgb))
                        cs.addRect(rx, ry, rw, rh)
                        cs.fill()
                    }
                    cs.addRect(rx, ry, rw, rh)
                    cs.stroke()
                }
                ShapeKind.ELLIPSE -> {
                    val cx = (sx + ex) * 0.5f
                    val cy = (sy + ey) * 0.5f
                    val rx = kotlin.math.abs(ex - sx) * 0.5f
                    val ry = kotlin.math.abs(ey - sy) * 0.5f
                    val k = 0.5522848f
                    val ox = rx * k
                    val oy = ry * k
                    fun traceEllipse() {
                        cs.moveTo(cx + rx, cy)
                        cs.curveTo(cx + rx, cy + oy, cx + ox, cy + ry, cx, cy + ry)
                        cs.curveTo(cx - ox, cy + ry, cx - rx, cy + oy, cx - rx, cy)
                        cs.curveTo(cx - rx, cy - oy, cx - ox, cy - ry, cx, cy - ry)
                        cs.curveTo(cx + ox, cy - ry, cx + rx, cy - oy, cx + rx, cy)
                        cs.closePath()
                    }
                    if (Color.alpha(shape.fillColorArgb) > 0) {
                        cs.setNonStrokingColor(Color.red(shape.fillColorArgb), Color.green(shape.fillColorArgb), Color.blue(shape.fillColorArgb))
                        traceEllipse()
                        cs.fill()
                    }
                    traceEllipse()
                    cs.stroke()
                }
                ShapeKind.TRIANGLE -> {
                    val topX = (sx + ex) * 0.5f
                    cs.moveTo(topX, maxOf(sy, ey))
                    cs.lineTo(minOf(sx, ex), minOf(sy, ey))
                    cs.lineTo(maxOf(sx, ex), minOf(sy, ey))
                    cs.closePath()
                    cs.stroke()
                }
                ShapeKind.DOUBLE_ARROW -> {
                    cs.moveTo(sx, sy)
                    cs.lineTo(ex, ey)
                    cs.stroke()
                    val headLen = maxOf(8f, shape.strokeWidth * scale * 4.2f)
                    val a1 = kotlin.math.atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                    cs.moveTo(ex, ey)
                    cs.lineTo(ex - (headLen * cos(a1 - 0.52)).toFloat(), ey - (headLen * sin(a1 - 0.52)).toFloat())
                    cs.moveTo(ex, ey)
                    cs.lineTo(ex - (headLen * cos(a1 + 0.52)).toFloat(), ey - (headLen * sin(a1 + 0.52)).toFloat())
                    val a2 = kotlin.math.atan2((sy - ey).toDouble(), (sx - ex).toDouble())
                    cs.moveTo(sx, sy)
                    cs.lineTo(sx - (headLen * cos(a2 - 0.52)).toFloat(), sy - (headLen * sin(a2 - 0.52)).toFloat())
                    cs.moveTo(sx, sy)
                    cs.lineTo(sx - (headLen * cos(a2 + 0.52)).toFloat(), sy - (headLen * sin(a2 + 0.52)).toFloat())
                    cs.stroke()
                }
                ShapeKind.DIAMOND -> {
                    val cx = (sx + ex) * 0.5f
                    val cy = (sy + ey) * 0.5f
                    cs.moveTo(cx, maxOf(sy, ey))
                    cs.lineTo(maxOf(sx, ex), cy)
                    cs.lineTo(cx, minOf(sy, ey))
                    cs.lineTo(minOf(sx, ex), cy)
                    cs.closePath()
                    cs.stroke()
                }
                ShapeKind.CURVED_LINE, ShapeKind.PLUS, ShapeKind.PENTAGON, ShapeKind.TRAPEZOID,
                ShapeKind.CLOUD, ShapeKind.STAR, ShapeKind.HEART,
                ShapeKind.CUBE_3D, ShapeKind.CYLINDER_3D, ShapeKind.CONE_3D,
                ShapeKind.HEMISPHERE_TOP_3D, ShapeKind.HEMISPHERE_BOTTOM_3D,
                -> {
                    val rx = minOf(sx, ex)
                    val ry = minOf(sy, ey)
                    val rw = kotlin.math.abs(ex - sx)
                    val rh = kotlin.math.abs(ey - sy)
                    cs.addRect(rx, ry, rw, rh)
                    cs.stroke()
                }
            }
        }

        // Tables
        for (table in rich.tables) {
            if (visibleLayers.isNotEmpty() && table.layerId !in visibleLayers) continue
            val tx = (table.x + offsetX) * scale
            val tyTop = pdfH - (table.y + offsetY) * scale
            val tw = table.width * scale
            val th = table.height * scale
            val rowH = th / table.rows.coerceAtLeast(1)
            val colW = tw / table.cols.coerceAtLeast(1)
            cs.setStrokingColor(Color.red(table.borderColorArgb), Color.green(table.borderColorArgb), Color.blue(table.borderColorArgb))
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
            for (r in 0 until table.rows) {
                for (c in 0 until table.cols) {
                    val cellText = table.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                    if (cellText.isNotEmpty()) {
                        drawSafePdfText(cs, cellText, tx + c * colW + 4f, tyTop - (r + 1) * rowH + 6f, 9f, 0xFF1A1C1E.toInt(), false)
                    }
                }
            }
        }

        // Text boxes
        for (tb in rich.textBoxes) {
            if (visibleLayers.isNotEmpty() && tb.layerId !in visibleLayers) continue
            val x = (tb.x + offsetX) * scale
            val topY = pdfH - (tb.y + offsetY) * scale
            val fontSize = (tb.fontSizeSp * scale * 1.15f).coerceIn(7f, 48f)
            val lines = tb.text.lines()
            var cursorY = topY - fontSize
            for (line in lines) {
                drawSafePdfText(cs, line, x + 4f, cursorY, fontSize, tb.textColorArgb, tb.isBold)
                cursorY -= fontSize * tb.lineSpacingMult
            }
        }
    }

    private fun drawStrokesVectorPdf(
        cs: PDPageContentStream,
        strokes: List<RawStrokeData>,
        pdfH: Float,
        ml: Float,
        mt: Float,
        scale: Float,
    ) {
        for (stroke in strokes) {
            val segments = StrokeMaskEngine.extractVisibleSubStrokes(stroke)
            if (segments.isEmpty()) continue
            val isHl = stroke.isHighlighter()
            cs.saveGraphicsState()
            if (isHl) {
                val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = 0.38f }
                cs.setGraphicsStateParameters(gs)
            }
            cs.setStrokingColor(Color.red(stroke.brushColorArgb), Color.green(stroke.brushColorArgb), Color.blue(stroke.brushColorArgb))
            cs.setLineWidth((stroke.brushSize * scale).coerceAtLeast(0.6f))
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)
            for (seg in segments) {
                if (seg.size < 2) continue
                val p0 = stroke.transform.mapPoint(seg[0].x, seg[0].y)
                cs.moveTo((p0.x + ml) * scale, pdfH - (p0.y + mt) * scale)
                for (i in 1 until seg.size) {
                    val pt = stroke.transform.mapPoint(seg[i].x, seg[i].y)
                    cs.lineTo((pt.x + ml) * scale, pdfH - (pt.y + mt) * scale)
                }
                cs.stroke()
            }
            cs.restoreGraphicsState()
        }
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
    ) {
        val safe = sanitizePdfAscii(text)
        if (safe.isEmpty()) return
        cs.beginText()
        cs.setNonStrokingColor(Color.red(colorArgb), Color.green(colorArgb), Color.blue(colorArgb))
        cs.setFont(if (bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, size)
        cs.newLineAtOffset(x, y)
        cs.showText(safe)
        cs.endText()
    }

    private fun sanitizePdfAscii(input: String): String =
        input.map { ch -> if (ch.code in 32..126) ch else ' ' }.joinToString("")
}
