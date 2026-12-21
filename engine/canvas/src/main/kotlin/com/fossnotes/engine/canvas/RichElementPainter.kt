package com.fossnotes.engine.canvas

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Renders rich non-ink elements (PDF highlights/underlines, images, stickers, shapes,
 * study occlusion tape, tables, formatted text boxes, and bidirectional link snips)
 * directly in page coordinates.
 */
object RichElementPainter {

    private val bitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 24
    }

    fun clearBitmapCache() {
        synchronized(bitmapCache) {
            bitmapCache.clear()
        }
    }

    fun drawAll(
        canvas: Canvas,
        elements: PageRichElements,
        visibleLayerIds: Set<String>,
        darkInvert: Boolean,
    ) {
        for (q in elements.quotes) {
            drawQuote(canvas, q)
        }
        for (img in elements.images) {
            if (visibleLayerIds.isEmpty() || img.layerId in visibleLayerIds) {
                drawImageOrSticker(canvas, img)
            }
        }
        for (shape in elements.shapes) {
            if (visibleLayerIds.isEmpty() || shape.layerId in visibleLayerIds) {
                drawShape(canvas, shape, darkInvert)
            }
        }
        for (table in elements.tables) {
            if (visibleLayerIds.isEmpty() || table.layerId in visibleLayerIds) {
                drawTable(canvas, table, darkInvert)
            }
        }
        for (tb in elements.textBoxes) {
            if (visibleLayerIds.isEmpty() || tb.layerId in visibleLayerIds) {
                drawTextBox(canvas, tb, darkInvert)
            }
        }
        for (link in elements.dualLinks) {
            drawDualLink(canvas, link)
        }
    }

    private fun drawQuote(canvas: Canvas, quote: QuoteMarkupItem) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (r in quote.rects) {
            when (quote.kind) {
                QuoteMarkupKind.HIGHLIGHT -> {
                    paint.style = Paint.Style.FILL
                    paint.color = (quote.colorArgb and 0x00FFFFFF) or 0x55000000
                    canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, 4f, 4f, paint)
                }
                QuoteMarkupKind.UNDERLINE -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 4f
                    paint.color = (quote.colorArgb and 0x00FFFFFF) or 0xFF000000.toInt()
                    canvas.drawLine(r.left, r.bottom, r.right, r.bottom, paint)
                }
                QuoteMarkupKind.STRIKETHROUGH -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3.5f
                    paint.color = (quote.colorArgb and 0x00FFFFFF) or 0xFF000000.toInt()
                    val cy = (r.top + r.bottom) * 0.5f
                    canvas.drawLine(r.left, cy, r.right, cy, paint)
                }
            }
        }
    }

    private fun drawImageOrSticker(canvas: Canvas, item: ImageItem) {
        canvas.save()
        val cx = item.x + item.width * 0.5f
        val cy = item.y + item.height * 0.5f
        if (item.rotationDeg != 0f) {
            canvas.rotate(item.rotationDeg, cx, cy)
        }
        val dest = RectF(item.x, item.y, item.x + item.width, item.y + item.height)
        if (item.isSticker && item.stickerEmoji.isNotEmpty() && item.filePath.isBlank()) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x16000000
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(dest, 18f, 18f, bgPaint)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = min(item.width, item.height) * 0.62f
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(item.stickerEmoji, cx, baseline, textPaint)
        } else if (item.filePath.isNotBlank()) {
            val bmp = loadBitmapCached(item.filePath)
            if (bmp != null) {
                canvas.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
            } else {
                val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFE8EDF5.toInt()
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(dest, 12f, 12f, placeholder)
            }
        }
        canvas.restore()
    }

    fun drawShape(canvas: Canvas, shape: ShapeItem, darkInvert: Boolean) {
        val strokeColor = if (darkInvert) PaperStylePainter.invertColorPreservingHue(shape.strokeColorArgb) else shape.strokeColorArgb
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = shape.strokeWidth.coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (shape.isDashed) pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f)
        }
        val left = min(shape.startX, shape.endX)
        val top = min(shape.startY, shape.endY)
        val right = max(shape.startX, shape.endX)
        val bottom = max(shape.startY, shape.endY)

        when (shape.kind) {
            ShapeKind.LINE -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
            }
            ShapeKind.ARROW -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
                val angle = atan2((shape.endY - shape.startY).toDouble(), (shape.endX - shape.startX).toDouble())
                val headLen = max(18f, shape.strokeWidth * 4.2f)
                val x1 = shape.endX - (headLen * cos(angle - 0.52)).toFloat()
                val y1 = shape.endY - (headLen * sin(angle - 0.52)).toFloat()
                val x2 = shape.endX - (headLen * cos(angle + 0.52)).toFloat()
                val y2 = shape.endY - (headLen * sin(angle + 0.52)).toFloat()
                canvas.drawLine(shape.endX, shape.endY, x1, y1, strokePaint)
                canvas.drawLine(shape.endX, shape.endY, x2, y2, strokePaint)
            }
            ShapeKind.RECTANGLE -> {
                if (Color.alpha(shape.fillColorArgb) > 0) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = shape.fillColorArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawRect(left, top, right, bottom, fillPaint)
                }
                canvas.drawRect(left, top, right, bottom, strokePaint)
            }
            ShapeKind.ELLIPSE -> {
                val oval = RectF(left, top, right, bottom)
                if (Color.alpha(shape.fillColorArgb) > 0) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = shape.fillColorArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawOval(oval, fillPaint)
                }
                canvas.drawOval(oval, strokePaint)
            }
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo((left + right) * 0.5f, top)
                    lineTo(left, bottom)
                    lineTo(right, bottom)
                    close()
                }
                if (Color.alpha(shape.fillColorArgb) > 0) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = shape.fillColorArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawPath(path, fillPaint)
                }
                canvas.drawPath(path, strokePaint)
            }
            ShapeKind.STUDY_TAPE -> {
                val rect = RectF(left, top, right, bottom)
                val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = if (shape.tapeRevealed) {
                        (shape.fillColorArgb and 0x00FFFFFF) or 0x28000000
                    } else {
                        if (Color.alpha(shape.fillColorArgb) > 0) shape.fillColorArgb else 0xF0FFCA28.toInt()
                    }
                }
                canvas.drawRoundRect(rect, 8f, 8f, tapePaint)
                if (!shape.tapeRevealed) {
                    val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0x33000000
                        strokeWidth = 3f
                    }
                    var sx = left + 14f
                    while (sx < right - 6f) {
                        canvas.drawLine(sx, top + 4f, sx - 10f, bottom - 4f, stripePaint)
                        sx += 22f
                    }
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xAA795548.toInt()
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    if (shape.tapeRevealed) pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                }
                canvas.drawRoundRect(rect, 8f, 8f, border)
            }
        }
    }

    private fun drawTable(canvas: Canvas, table: TableItem, darkInvert: Boolean) {
        val rows = table.rows.coerceAtLeast(1)
        val cols = table.cols.coerceAtLeast(1)
        val rowH = table.height / rows
        val colW = table.width / cols

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) 0xFF2B3544.toInt() else table.headerColorArgb
            style = Paint.Style.FILL
        }
        canvas.drawRect(table.x, table.y, table.x + table.width, table.y + rowH, headerBg)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) 0xFF8A94A6.toInt() else table.borderColorArgb
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        for (r in 0..rows) {
            val y = table.y + r * rowH
            canvas.drawLine(table.x, y, table.x + table.width, y, borderPaint)
        }
        for (c in 0..cols) {
            val x = table.x + c * colW
            canvas.drawLine(x, table.y, x, table.y + table.height, borderPaint)
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) 0xFFECEFF4.toInt() else 0xFF1A1C1E.toInt()
            textSize = (rowH * 0.36f).coerceIn(14f, 26f)
        }
        for (r in 0 until rows) {
            textPaint.isFakeBoldText = r == 0
            for (c in 0 until cols) {
                val value = table.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                if (value.isNotEmpty()) {
                    val cellX = table.x + c * colW + 8f
                    val cellY = table.y + r * rowH + rowH * 0.64f
                    val maxChars = textPaint.breakText(value, true, (colW - 16f).coerceAtLeast(12f), null)
                    canvas.drawText(value, 0, maxChars, cellX, cellY, textPaint)
                }
            }
        }
    }

    private fun drawTextBox(canvas: Canvas, tb: TextBoxItem, darkInvert: Boolean) {
        val rect = RectF(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height)
        if (Color.alpha(tb.backgroundColorArgb) > 0) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tb.backgroundColorArgb
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, 10f, 10f, bgPaint)
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x334A78C2
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        canvas.drawRoundRect(rect, 10f, 10f, framePaint)

        val style = when {
            tb.isBold && tb.isItalic -> Typeface.BOLD_ITALIC
            tb.isBold -> Typeface.BOLD
            tb.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) PaperStylePainter.invertColorPreservingHue(tb.textColorArgb) else tb.textColorArgb
            textSize = (tb.fontSizeSp * 1.45f).coerceIn(14f, 84f)
            typeface = BundledFontRegistry.resolve(tb.fontFamily, style)
            isUnderlineText = tb.isUnderline
        }
        val align = when (tb.alignment) {
            TextAlignment.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val innerWidth = (tb.width - 16f).toInt().coerceAtLeast(32)
        val layout = StaticLayout.Builder.obtain(tb.text, 0, tb.text.length, textPaint, innerWidth)
            .setAlignment(align)
            .setLineSpacing(0f, tb.lineSpacingMult.coerceIn(0.8f, 2.5f))
            .build()
        canvas.save()
        canvas.translate(tb.x + 8f, tb.y + 8f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawDualLink(canvas: Canvas, link: DualLinkItem) {
        val card = RectF(link.targetX, link.targetY, link.targetX + link.targetWidth, link.targetY + link.targetHeight)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF3F7FD.toInt()
            style = Paint.Style.FILL
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1976D2.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(card, 14f, 14f, bg)
        if (link.snippetPath.isNotBlank()) {
            val bmp = loadBitmapCached(link.snippetPath)
            if (bmp != null) {
                val imgRect = RectF(card.left + 6f, card.top + 32f, card.right - 6f, card.bottom - 6f)
                canvas.drawBitmap(bmp, null, imgRect, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        canvas.drawRoundRect(card, 14f, 14f, border)
        val pill = RectF(card.left + 6f, card.top + 4f, card.right - 6f, card.top + 28f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1976D2.toInt() }
        canvas.drawRoundRect(pill, 8f, 8f, pillPaint)
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            isFakeBoldText = true
        }
        canvas.drawText("⇄ ${link.label}", pill.left + 8f, pill.top + 18f, txt)
    }

    private fun loadBitmapCached(path: String): Bitmap? {
        synchronized(bitmapCache) {
            bitmapCache[path]?.let { if (!it.isRecycled) return it }
        }
        val file = File(path)
        if (!file.exists()) return null
        val bmp = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        synchronized(bitmapCache) {
            bitmapCache[path] = bmp
        }
        return bmp
    }
}
