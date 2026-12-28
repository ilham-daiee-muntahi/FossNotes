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

    fun evictBitmap(path: String) {
        if (path.isBlank()) return
        synchronized(bitmapCache) {
            bitmapCache.remove(path)
        }
    }

    private fun isLayerVisible(layerId: String, visibleLayerIds: Set<String>): Boolean =
        visibleLayerIds.isEmpty() || layerId.isEmpty() || layerId in visibleLayerIds

    fun drawAll(
        canvas: Canvas,
        elements: PageRichElements,
        visibleLayerIds: Set<String>,
        darkInvert: Boolean,
        hiddenTextBoxTextId: String? = null,
        hiddenTableCell: Triple<String, Int, Int>? = null,
        excludedShapeIds: Set<String> = emptySet(),
        excludedTextBoxIds: Set<String> = emptySet(),
        excludedImageIds: Set<String> = emptySet(),
        inversionPolicy: PageInversionPolicy? = null,
    ) {
        val policy = inversionPolicy ?: PageInversionPolicy(
            invertPaperBg = darkInvert,
            invertRichContent = darkInvert,
            effectiveDarkCanvas = darkInvert,
        )
        for (q in elements.quotes) {
            drawQuote(canvas, q, policy.effectiveDarkCanvas)
        }
        for (img in elements.images) {
            if (img.id !in excludedImageIds && isLayerVisible(img.layerId, visibleLayerIds)) {
                drawImageOrSticker(canvas, img, policy.effectiveDarkCanvas)
            }
        }
        for (shape in elements.shapes) {
            if (shape.id !in excludedShapeIds && isLayerVisible(shape.layerId, visibleLayerIds)) {
                drawShape(canvas, shape, policy)
            }
        }
        for (table in elements.tables) {
            if (isLayerVisible(table.layerId, visibleLayerIds)) {
                val skipCell = if (hiddenTableCell != null && hiddenTableCell.first == table.id) {
                    hiddenTableCell.second to hiddenTableCell.third
                } else {
                    null
                }
                drawTable(canvas, table, policy, skipCell)
            }
        }
        for (tb in elements.textBoxes) {
            if (tb.id !in excludedTextBoxIds && isLayerVisible(tb.layerId, visibleLayerIds)) {
                drawTextBox(canvas, tb, policy, hideText = hiddenTextBoxTextId == tb.id)
            }
        }
        for (link in elements.dualLinks) {
            drawDualLink(canvas, link, policy.effectiveDarkCanvas)
        }
    }

    fun drawQuote(canvas: Canvas, quote: QuoteMarkupItem, darkCanvas: Boolean = false) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val baseColor = if (darkCanvas) {
            PaperStylePainter.invertColorPreservingHue(
                quote.colorArgb,
                isHighlighter = quote.kind == QuoteMarkupKind.HIGHLIGHT,
            )
        } else {
            quote.colorArgb
        }
        for (r in quote.rects) {
            val isVerticalRun = (r.bottom - r.top) > (r.right - r.left) * 1.4f
            when (quote.kind) {
                QuoteMarkupKind.HIGHLIGHT -> {
                    paint.style = Paint.Style.FILL
                    paint.color = (baseColor and 0x00FFFFFF) or 0x55000000
                    canvas.drawRoundRect(r.left, r.top, r.right, r.bottom, 4f, 4f, paint)
                }
                QuoteMarkupKind.UNDERLINE -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 4f
                    paint.color = (baseColor and 0x00FFFFFF) or 0xFF000000.toInt()
                    if (isVerticalRun) {
                        canvas.drawLine(r.right, r.top, r.right, r.bottom, paint)
                    } else {
                        canvas.drawLine(r.left, r.bottom, r.right, r.bottom, paint)
                    }
                }
                QuoteMarkupKind.STRIKETHROUGH -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3.5f
                    paint.color = (baseColor and 0x00FFFFFF) or 0xFF000000.toInt()
                    if (isVerticalRun) {
                        val cx = (r.left + r.right) * 0.5f
                        canvas.drawLine(cx, r.top, cx, r.bottom, paint)
                    } else {
                        val cy = (r.top + r.bottom) * 0.5f
                        canvas.drawLine(r.left, cy, r.right, cy, paint)
                    }
                }
            }
        }
    }

    fun drawImageOrSticker(canvas: Canvas, item: ImageItem, darkCanvas: Boolean = false) {
        canvas.save()
        val cx = item.x + item.width * 0.5f
        val cy = item.y + item.height * 0.5f
        if (item.rotationDeg != 0f) {
            canvas.rotate(item.rotationDeg, cx, cy)
        }
        if (item.flipHorizontal || item.flipVertical) {
            canvas.scale(
                if (item.flipHorizontal) -1f else 1f,
                if (item.flipVertical) -1f else 1f,
                cx,
                cy,
            )
        }
        val alphaInt = (item.opacity.coerceIn(0.05f, 1f) * 255f).toInt()
        val dest = RectF(item.x, item.y, item.x + item.width, item.y + item.height)
        if (item.isSticker && item.stickerEmoji.isNotEmpty() && item.filePath.isBlank()) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (darkCanvas) 0x26FFFFFF else 0x16000000
                style = Paint.Style.FILL
                alpha = (alphaInt * (if (darkCanvas) 0.18f else 0.15f)).toInt()
            }
            canvas.drawRoundRect(dest, 18f, 18f, bgPaint)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = min(item.width, item.height) * 0.62f
                textAlign = Paint.Align.CENTER
                alpha = alphaInt
            }
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(item.stickerEmoji, cx, baseline, textPaint)
        } else if (item.filePath.isNotBlank()) {
            val bmp = loadBitmapCached(item.filePath)
            if (bmp != null) {
                val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt }
                canvas.drawBitmap(bmp, null, dest, p)
            } else {
                val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (darkCanvas) 0xFF282E38.toInt() else 0xFFE8EDF5.toInt()
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(dest, 12f, 12f, placeholder)
            }
        }
        canvas.restore()
    }

    fun drawShape(canvas: Canvas, shape: ShapeItem, policy: PageInversionPolicy) {
        val invertColors = PaperStylePainter.shouldInvertElementColor(
            drawnOnDark = shape.drawnOnDark,
            policy = policy,
            isRichElement = true,
        )
        drawShape(canvas, shape, darkInvert = invertColors)
    }

    fun drawShape(canvas: Canvas, shape: ShapeItem, darkInvert: Boolean) {
        val strokeColor = if (darkInvert && shape.kind != ShapeKind.STUDY_TAPE) {
            PaperStylePainter.invertColorPreservingHue(shape.strokeColorArgb)
        } else {
            shape.strokeColorArgb
        }
        val sw = shape.strokeWidth.coerceAtLeast(1.5f)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = sw
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            when (shape.lineStyle) {
                com.fossnotes.core.model.StrokeLineStyle.DASHED -> pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f)
                com.fossnotes.core.model.StrokeLineStyle.DOTTED -> pathEffect = DashPathEffect(floatArrayOf(2f, max(8f, sw * 2.4f)), 0f)
                com.fossnotes.core.model.StrokeLineStyle.SOLID -> if (shape.isDashed) pathEffect = DashPathEffect(floatArrayOf(16f, 10f), 0f)
            }
        }
        val hiddenEdgePaint = Paint(strokePaint).apply {
            alpha = (Color.alpha(strokeColor) * 0.55f).toInt().coerceIn(80, 200)
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val fillPaint = if (Color.alpha(shape.fillColorArgb) > 0) {
            val effectiveFill = if (darkInvert && shape.kind != ShapeKind.STUDY_TAPE) {
                PaperStylePainter.invertColorPreservingHue(shape.fillColorArgb)
            } else {
                shape.fillColorArgb
            }
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = effectiveFill
                style = Paint.Style.FILL
            }
        } else {
            null
        }
        val left = min(shape.startX, shape.endX)
        val top = min(shape.startY, shape.endY)
        val right = max(shape.startX, shape.endX)
        val bottom = max(shape.startY, shape.endY)
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f

        fun drawArrowHead(tipX: Float, tipY: Float, fromX: Float, fromY: Float) {
            val angle = atan2((tipY - fromY).toDouble(), (tipX - fromX).toDouble())
            val headLen = max(18f, sw * 4.2f)
            val x1 = tipX - (headLen * cos(angle - 0.52)).toFloat()
            val y1 = tipY - (headLen * sin(angle - 0.52)).toFloat()
            val x2 = tipX - (headLen * cos(angle + 0.52)).toFloat()
            val y2 = tipY - (headLen * sin(angle + 0.52)).toFloat()
            canvas.drawLine(tipX, tipY, x1, y1, strokePaint)
            canvas.drawLine(tipX, tipY, x2, y2, strokePaint)
        }

        fun drawPathFilledAndStroked(path: Path) {
            if (fillPaint != null) canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, strokePaint)
        }

        when (shape.kind) {
            ShapeKind.LINE -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
            }
            ShapeKind.ARROW -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
                drawArrowHead(shape.endX, shape.endY, shape.startX, shape.startY)
            }
            ShapeKind.DOUBLE_ARROW -> {
                canvas.drawLine(shape.startX, shape.startY, shape.endX, shape.endY, strokePaint)
                drawArrowHead(shape.endX, shape.endY, shape.startX, shape.startY)
                drawArrowHead(shape.startX, shape.startY, shape.endX, shape.endY)
            }
            ShapeKind.CURVED_LINE -> {
                val midX = (shape.startX + shape.endX) * 0.5f
                val midY = (shape.startY + shape.endY) * 0.5f
                val dx = shape.endX - shape.startX
                val dy = shape.endY - shape.startY
                val ctrlX = midX - dy * 0.35f
                val ctrlY = midY + dx * 0.35f
                val path = Path().apply {
                    moveTo(shape.startX, shape.startY)
                    quadTo(ctrlX, ctrlY, shape.endX, shape.endY)
                }
                canvas.drawPath(path, strokePaint)
            }
            ShapeKind.RECTANGLE -> {
                if (fillPaint != null) canvas.drawRect(left, top, right, bottom, fillPaint)
                canvas.drawRect(left, top, right, bottom, strokePaint)
            }
            ShapeKind.ELLIPSE -> {
                val oval = RectF(left, top, right, bottom)
                if (fillPaint != null) canvas.drawOval(oval, fillPaint)
                canvas.drawOval(oval, strokePaint)
            }
            ShapeKind.PLUS -> {
                val armW = w * 0.32f
                val armH = h * 0.32f
                val path = Path().apply {
                    moveTo(cx - armW * 0.5f, top)
                    lineTo(cx + armW * 0.5f, top)
                    lineTo(cx + armW * 0.5f, cy - armH * 0.5f)
                    lineTo(right, cy - armH * 0.5f)
                    lineTo(right, cy + armH * 0.5f)
                    lineTo(cx + armW * 0.5f, cy + armH * 0.5f)
                    lineTo(cx + armW * 0.5f, bottom)
                    lineTo(cx - armW * 0.5f, bottom)
                    lineTo(cx - armW * 0.5f, cy + armH * 0.5f)
                    lineTo(left, cy + armH * 0.5f)
                    lineTo(left, cy - armH * 0.5f)
                    lineTo(cx - armW * 0.5f, cy - armH * 0.5f)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(cx, top)
                    lineTo(left, bottom)
                    lineTo(right, bottom)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.DIAMOND -> {
                val path = Path().apply {
                    moveTo(cx, top)
                    lineTo(right, cy)
                    lineTo(cx, bottom)
                    lineTo(left, cy)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.PENTAGON -> {
                val path = Path()
                for (i in 0 until 5) {
                    val ang = Math.toRadians(-90.0 + i * 72.0)
                    val px = cx + (w * 0.5f) * cos(ang).toFloat()
                    val py = cy + (h * 0.5f) * sin(ang).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPathFilledAndStroked(path)
            }
            ShapeKind.TRAPEZOID -> {
                val inset = w * 0.2f
                val path = Path().apply {
                    moveTo(left + inset, top)
                    lineTo(right - inset, top)
                    lineTo(right, bottom)
                    lineTo(left, bottom)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.CLOUD -> {
                val path = Path().apply {
                    moveTo(left + w * 0.25f, bottom - h * 0.14f)
                    cubicTo(left - w * 0.04f, bottom - h * 0.14f, left - w * 0.02f, top + h * 0.42f, left + w * 0.2f, top + h * 0.42f)
                    cubicTo(left + w * 0.18f, top + h * 0.06f, left + w * 0.52f, top - h * 0.02f, left + w * 0.62f, top + h * 0.22f)
                    cubicTo(left + w * 0.82f, top + h * 0.08f, right + w * 0.04f, top + h * 0.36f, right - w * 0.1f, top + h * 0.56f)
                    cubicTo(right + w * 0.03f, bottom - h * 0.12f, right - w * 0.18f, bottom - h * 0.14f, right - w * 0.24f, bottom - h * 0.14f)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.STAR -> {
                val path = Path()
                for (i in 0 until 10) {
                    val ang = Math.toRadians(-90.0 + i * 36.0)
                    val radiusFactor = if (i % 2 == 0) 0.5f else 0.21f
                    val px = cx + w * radiusFactor * cos(ang).toFloat()
                    val py = cy + h * radiusFactor * sin(ang).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPathFilledAndStroked(path)
            }
            ShapeKind.HEART -> {
                val path = Path().apply {
                    moveTo(cx, bottom)
                    cubicTo(left - w * 0.06f, top + h * 0.62f, left, top + h * 0.08f, cx, top + h * 0.32f)
                    cubicTo(right, top + h * 0.08f, right + w * 0.06f, top + h * 0.62f, cx, bottom)
                    close()
                }
                drawPathFilledAndStroked(path)
            }
            ShapeKind.CUBE_3D -> {
                val dx = w * 0.26f
                val dy = h * 0.22f
                val frontLeft = left
                val frontTop = top + dy
                val frontRight = right - dx
                val frontBottom = bottom
                val backLeft = left + dx
                val backTop = top
                val backRight = right
                val backBottom = bottom - dy

                if (fillPaint != null) {
                    val hull = Path().apply {
                        moveTo(frontLeft, frontTop)
                        lineTo(backLeft, backTop)
                        lineTo(backRight, backTop)
                        lineTo(backRight, backBottom)
                        lineTo(frontRight, frontBottom)
                        lineTo(frontLeft, frontBottom)
                        close()
                    }
                    canvas.drawPath(hull, fillPaint)
                }
                // Hidden back edges (dashed)
                canvas.drawLine(backLeft, backTop, backLeft, backBottom, hiddenEdgePaint)
                canvas.drawLine(backLeft, backBottom, backRight, backBottom, hiddenEdgePaint)
                canvas.drawLine(backLeft, backBottom, frontLeft, frontBottom, hiddenEdgePaint)
                // Visible front face & top/right edges (solid)
                canvas.drawRect(frontLeft, frontTop, frontRight, frontBottom, strokePaint)
                canvas.drawLine(frontLeft, frontTop, backLeft, backTop, strokePaint)
                canvas.drawLine(frontRight, frontTop, backRight, backTop, strokePaint)
                canvas.drawLine(frontRight, frontBottom, backRight, backBottom, strokePaint)
                canvas.drawLine(backLeft, backTop, backRight, backTop, strokePaint)
                canvas.drawLine(backRight, backTop, backRight, backBottom, strokePaint)
            }
            ShapeKind.CYLINDER_3D -> {
                val ry = (h * 0.14f).coerceAtMost(w * 0.28f)
                val topOval = RectF(left, top, right, top + ry * 2f)
                val bottomOval = RectF(left, bottom - ry * 2f, right, bottom)
                if (fillPaint != null) {
                    val body = Path().apply {
                        addOval(topOval, Path.Direction.CW)
                        addRect(left, top + ry, right, bottom - ry, Path.Direction.CW)
                        addOval(bottomOval, Path.Direction.CW)
                    }
                    canvas.drawPath(body, fillPaint)
                }
                // Back half of bottom ellipse (dashed)
                canvas.drawArc(bottomOval, 180f, 180f, false, hiddenEdgePaint)
                // Visible top ellipse, sides, and front half of bottom ellipse
                canvas.drawOval(topOval, strokePaint)
                canvas.drawLine(left, top + ry, left, bottom - ry, strokePaint)
                canvas.drawLine(right, top + ry, right, bottom - ry, strokePaint)
                canvas.drawArc(bottomOval, 0f, 180f, false, strokePaint)
            }
            ShapeKind.CONE_3D -> {
                val ry = (h * 0.14f).coerceAtMost(w * 0.28f)
                val baseOval = RectF(left, bottom - ry * 2f, right, bottom)
                if (fillPaint != null) {
                    val conePath = Path().apply {
                        moveTo(cx, top)
                        lineTo(right, bottom - ry)
                        arcTo(baseOval, 0f, 180f, false)
                        close()
                    }
                    canvas.drawPath(conePath, fillPaint)
                }
                // Hidden rear rim of base (dashed)
                canvas.drawArc(baseOval, 180f, 180f, false, hiddenEdgePaint)
                // Visible slant edges & front rim
                canvas.drawLine(cx, top, left, bottom - ry, strokePaint)
                canvas.drawLine(cx, top, right, bottom - ry, strokePaint)
                canvas.drawArc(baseOval, 0f, 180f, false, strokePaint)
            }
            ShapeKind.HEMISPHERE_TOP_3D -> {
                // Upper dome with equatorial perspective ellipse (back arc dashed, front arc solid)
                val ry = (h * 0.22f).coerceAtMost(w * 0.26f)
                val eqY = bottom - ry
                val eqOval = RectF(left, eqY - ry, right, eqY + ry)
                val domeRect = RectF(left, top, right, eqY + (eqY - top))
                if (fillPaint != null) {
                    val domePath = Path().apply {
                        arcTo(domeRect, 180f, 180f, false)
                        arcTo(eqOval, 0f, 180f, false)
                        close()
                    }
                    canvas.drawPath(domePath, fillPaint)
                }
                canvas.drawArc(eqOval, 180f, 180f, false, hiddenEdgePaint)
                canvas.drawArc(domeRect, 180f, 180f, false, strokePaint)
                canvas.drawArc(eqOval, 0f, 180f, false, strokePaint)
            }
            ShapeKind.HEMISPHERE_BOTTOM_3D -> {
                // Inverted bowl with top rim ellipse (visible full ellipse + lower bowl arc)
                val ry = (h * 0.22f).coerceAtMost(w * 0.26f)
                val eqY = top + ry
                val eqOval = RectF(left, eqY - ry, right, eqY + ry)
                val bowlRect = RectF(left, eqY - (bottom - eqY), right, bottom)
                if (fillPaint != null) {
                    val bowlPath = Path().apply {
                        addOval(eqOval, Path.Direction.CW)
                        arcTo(bowlRect, 0f, 180f, false)
                        close()
                    }
                    canvas.drawPath(bowlPath, fillPaint)
                }
                canvas.drawArc(eqOval, 180f, 180f, false, hiddenEdgePaint)
                canvas.drawArc(eqOval, 0f, 180f, false, strokePaint)
                canvas.drawArc(bowlRect, 0f, 180f, false, strokePaint)
            }
            ShapeKind.STUDY_TAPE -> {
                val rect = RectF(left, top, right, bottom)
                val baseFill = if (Color.alpha(shape.fillColorArgb) > 0) shape.fillColorArgb else 0xF0FFCA28.toInt()
                val baseAlpha = Color.alpha(baseFill)
                val lum = 0.299f * Color.red(baseFill) + 0.587f * Color.green(baseFill) + 0.114f * Color.blue(baseFill)
                val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = if (shape.tapeRevealed) {
                        (baseFill and 0x00FFFFFF) or ((baseAlpha * 0.18f).toInt().coerceIn(22, 48) shl 24)
                    } else {
                        baseFill
                    }
                }
                canvas.drawRoundRect(rect, 8f, 8f, tapePaint)
                if (!shape.tapeRevealed) {
                    val stripeAlpha = (baseAlpha * 0.22f).toInt().coerceIn(18, 60)
                    val stripeRgb = if (lum < 90f) 0x00FFFFFF else 0x00000000
                    val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stripeRgb or (stripeAlpha shl 24)
                        strokeWidth = 3f
                    }
                    canvas.save()
                    canvas.clipRect(rect)
                    var sx = left + 14f
                    while (sx < right + 12f) {
                        canvas.drawLine(sx, top + 3f, sx - 10f, bottom - 3f, stripePaint)
                        sx += 22f
                    }
                    canvas.restore()
                }
                val borderAlpha = if (shape.tapeRevealed) {
                    (baseAlpha * 0.65f).toInt().coerceIn(80, 170)
                } else {
                    (baseAlpha * 0.72f).toInt().coerceIn(90, 190)
                }
                val borderRgb = if (lum < 70f) {
                    Color.rgb(
                        (Color.red(baseFill) + 90).coerceAtMost(255),
                        (Color.green(baseFill) + 90).coerceAtMost(255),
                        (Color.blue(baseFill) + 90).coerceAtMost(255),
                    ) and 0x00FFFFFF
                } else {
                    Color.rgb(
                        (Color.red(baseFill) * 0.65f).toInt(),
                        (Color.green(baseFill) * 0.65f).toInt(),
                        (Color.blue(baseFill) * 0.65f).toInt(),
                    ) and 0x00FFFFFF
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = borderRgb or (borderAlpha shl 24)
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    if (shape.tapeRevealed) pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
                }
                canvas.drawRoundRect(rect, 8f, 8f, border)
            }
        }
    }

    fun drawTable(
        canvas: Canvas,
        table: TableItem,
        policy: PageInversionPolicy,
        hiddenCell: Pair<Int, Int>? = null,
    ) {
        val invertColors = PaperStylePainter.shouldInvertElementColor(
            drawnOnDark = table.drawnOnDark,
            policy = policy,
            isRichElement = true,
        )
        drawTable(canvas, table, darkInvert = invertColors, hiddenCell = hiddenCell)
    }

    fun drawTable(
        canvas: Canvas,
        table: TableItem,
        darkInvert: Boolean,
        hiddenCell: Pair<Int, Int>? = null,
    ) {
        val rows = table.rows.coerceAtLeast(1)
        val cols = table.cols.coerceAtLeast(1)
        val rowH = table.height / rows
        val colW = table.width / cols

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) PaperStylePainter.invertColorPreservingHue(table.headerColorArgb) else table.headerColorArgb
            style = Paint.Style.FILL
        }
        canvas.drawRect(table.x, table.y, table.x + table.width, table.y + rowH, headerBg)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) PaperStylePainter.invertColorPreservingHue(table.borderColorArgb) else table.borderColorArgb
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

        val headerTypeface = BundledFontRegistry.resolve(table.fontFamily, Typeface.BOLD)
        val bodyTypeface = BundledFontRegistry.resolve(table.fontFamily, Typeface.NORMAL)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkInvert) PaperStylePainter.invertColorPreservingHue(table.textColorArgb) else table.textColorArgb
            textSize = (table.fontSizeSp * 1.25f).coerceIn(12f, max(16f, rowH * 0.56f))
        }
        for (r in 0 until rows) {
            textPaint.typeface = if (r == 0) headerTypeface else bodyTypeface
            val fm = textPaint.fontMetrics
            for (c in 0 until cols) {
                if (hiddenCell != null && hiddenCell.first == r && hiddenCell.second == c) continue
                val value = table.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                if (value.isNotEmpty()) {
                    val cellLeft = table.x + c * colW
                    val cellTop = table.y + r * rowH
                    val cellCenterY = cellTop + rowH * 0.5f
                    val baseline = cellCenterY - (fm.ascent + fm.descent) * 0.5f
                    val maxChars = textPaint.breakText(value, true, (colW - 14f).coerceAtLeast(12f), null)
                    canvas.save()
                    canvas.clipRect(cellLeft + 2f, cellTop + 2f, cellLeft + colW - 2f, cellTop + rowH - 2f)
                    canvas.drawText(value, 0, maxChars, cellLeft + 8f, baseline, textPaint)
                    canvas.restore()
                }
            }
        }
    }

    fun drawTextBox(
        canvas: Canvas,
        tb: TextBoxItem,
        policy: PageInversionPolicy,
        hideText: Boolean = false,
    ) {
        val invertColors = PaperStylePainter.shouldInvertElementColor(
            drawnOnDark = tb.drawnOnDark,
            policy = policy,
            isRichElement = true,
        )
        drawTextBox(canvas, tb, darkInvert = invertColors, hideText = hideText)
    }

    fun drawTextBox(
        canvas: Canvas,
        tb: TextBoxItem,
        darkInvert: Boolean,
        hideText: Boolean = false,
    ) {
        val rect = RectF(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height)
        val hasBg = Color.alpha(tb.backgroundColorArgb) > 0
        if (hasBg) {
            val effectiveBg = if (darkInvert) {
                PaperStylePainter.invertColorPreservingHue(tb.backgroundColorArgb)
            } else {
                tb.backgroundColorArgb
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = effectiveBg
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, 10f, 10f, bgPaint)
        }
        if (tb.attachmentFilePath.isNotBlank() || tb.text.isBlank()) {
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (tb.attachmentFilePath.isNotBlank()) 0xAA3E7BFA.toInt() else 0x884A78C2.toInt()
                style = Paint.Style.STROKE
                strokeWidth = if (tb.attachmentFilePath.isNotBlank()) 2f else 1.5f
                if (tb.attachmentFilePath.isBlank()) {
                    pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                }
            }
            canvas.drawRoundRect(rect, 10f, 10f, framePaint)
        }

        if (hideText) return

        val style = when {
            tb.isBold && tb.isItalic -> Typeface.BOLD_ITALIC
            tb.isBold -> Typeface.BOLD
            tb.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val isPlaceholder = tb.text.isBlank()
        val displayText = if (isPlaceholder) "Tap to edit" else tb.text
        val baseColor = if (darkInvert) PaperStylePainter.invertColorPreservingHue(tb.textColorArgb) else tb.textColorArgb
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPlaceholder) ((baseColor and 0x00FFFFFF) or 0x77000000) else baseColor
            textSize = (tb.fontSizeSp * 1.45f).coerceIn(14f, 84f)
            typeface = BundledFontRegistry.resolve(tb.fontFamily, style)
            isUnderlineText = tb.isUnderline && !isPlaceholder
        }
        val align = when (tb.alignment) {
            TextAlignment.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
        }
        val innerWidth = (tb.width - 16f).toInt().coerceAtLeast(32)
        val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, textPaint, innerWidth)
            .setAlignment(align)
            .setLineSpacing(0f, tb.lineSpacingMult.coerceIn(0.8f, 2.5f))
            .build()
        canvas.save()
        canvas.clipRect(rect)
        canvas.translate(tb.x + 8f, tb.y + 8f)
        layout.draw(canvas)
        canvas.restore()
    }

    fun drawDualLink(canvas: Canvas, link: DualLinkItem, darkCanvas: Boolean = false) {
        val card = RectF(link.targetX, link.targetY, link.targetX + link.targetWidth, link.targetY + link.targetHeight)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkCanvas) 0xFF1F2733.toInt() else 0xFFF3F7FD.toInt()
            style = Paint.Style.FILL
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkCanvas) 0xFF5B9BFF.toInt() else 0xFF1976D2.toInt()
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
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkCanvas) 0xFF2B6CE6.toInt() else 0xFF1976D2.toInt()
        }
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
        val bmp = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > 1600) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }.getOrNull() ?: return null
        synchronized(bitmapCache) {
            bitmapCache[path] = bmp
        }
        return bmp
    }
}
