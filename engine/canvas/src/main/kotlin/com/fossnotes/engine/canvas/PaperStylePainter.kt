package com.fossnotes.engine.canvas

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme

/** Clean-room vector painter for notebook paper styles + HSL dark-mode color inversion. */
object PaperStylePainter {

    fun shouldInvertForDarkMode(paperBgColorArgb: Int, darkInversionEnabled: Boolean): Boolean {
        if (!darkInversionEnabled) return false
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(paperBgColorArgb, hsl)
        return hsl[2] >= 0.5f
    }

    fun invertColorPreservingHue(colorArgb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)
        hsl[2] = (1f - hsl[2]).coerceIn(0.08f, 0.94f)
        val alpha = Color.alpha(colorArgb)
        val rgb = ColorUtils.HSLToColor(hsl)
        return Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    fun drawPaperBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        theme: PaperTheme,
        darkInvert: Boolean,
    ) {
        val bgColor = if (darkInvert) 0xFF15181C.toInt() else theme.backgroundColorArgb
        val lineColor = if (darkInvert) 0xFF323942.toInt() else theme.lineColorArgb
        val accentColor = if (darkInvert) 0xFF8C5353.toInt() else theme.accentColorArgb

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = 2.2f
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }

        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val spacing = theme.spacingPx.coerceAtLeast(24f)
        when (theme.style) {
            PaperStyle.BLANK -> Unit
            PaperStyle.RULED -> drawRuled(canvas, width, height, spacing, linePaint, accentPaint)
            PaperStyle.SQUARE_GRID -> drawGrid(canvas, width, height, spacing, linePaint)
            PaperStyle.DOT_GRID -> drawDotGrid(canvas, width, height, spacing, dotPaint)
            PaperStyle.CORNELL -> drawCornell(canvas, width, height, spacing, linePaint, accentPaint)
            PaperStyle.TWO_COLUMN -> drawTwoColumn(canvas, width, height, spacing, linePaint, accentPaint)
            PaperStyle.MUSIC_STAFF -> drawMusicStaff(canvas, width, height, spacing, linePaint)
            PaperStyle.PLANNER -> drawPlanner(canvas, width, height, spacing, linePaint, accentPaint)
        }
    }

    private fun drawRuled(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint, accentPaint: Paint) {
        val topMargin = spacing * 2.5f
        val leftMargin = spacing * 2.0f
        var y = topMargin
        while (y < height - spacing * 0.5f) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        canvas.drawLine(leftMargin, 0f, leftMargin, height, accentPaint)
    }

    private fun drawGrid(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint) {
        var x = spacing
        while (x < width) {
            canvas.drawLine(x, 0f, x, height, linePaint)
            x += spacing
        }
        var y = spacing
        while (y < height) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
    }

    private fun drawDotGrid(canvas: Canvas, width: Float, height: Float, spacing: Float, dotPaint: Paint) {
        val radius = 2.6f
        var y = spacing
        while (y < height) {
            var x = spacing
            while (x < width) {
                canvas.drawCircle(x, y, radius, dotPaint)
                x += spacing
            }
            y += spacing
        }
    }

    private fun drawCornell(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint, accentPaint: Paint) {
        val headerY = height * 0.11f
        val footerY = height * 0.84f
        val cueX = width * 0.28f

        var y = headerY + spacing
        while (y < footerY) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        canvas.drawLine(0f, headerY, width, headerY, accentPaint)
        canvas.drawLine(0f, footerY, width, footerY, accentPaint)
        canvas.drawLine(cueX, headerY, cueX, footerY, accentPaint)
    }

    private fun drawTwoColumn(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint, accentPaint: Paint) {
        val midX = width * 0.5f
        val topMargin = spacing * 2.0f
        var y = topMargin
        while (y < height - spacing) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        canvas.drawLine(midX, 0f, midX, height, accentPaint)
    }

    private fun drawMusicStaff(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint) {
        val lineGap = (spacing * 0.28f).coerceAtLeast(10f)
        val groupGap = lineGap * 5f + spacing * 0.9f
        var startY = spacing * 2f
        val padX = spacing * 1.2f
        while (startY + lineGap * 4f < height - spacing) {
            for (i in 0..4) {
                val y = startY + i * lineGap
                canvas.drawLine(padX, y, width - padX, y, linePaint)
            }
            startY += groupGap
        }
    }

    private fun drawPlanner(canvas: Canvas, width: Float, height: Float, spacing: Float, linePaint: Paint, accentPaint: Paint) {
        val pad = spacing * 0.9f
        val headerBottom = height * 0.12f
        val midX = width * 0.56f
        val notesTop = height * 0.72f

        // Header banner line & divider
        canvas.drawRect(pad, pad, width - pad, headerBottom, accentPaint)
        canvas.drawLine(midX, headerBottom + pad * 0.4f, midX, notesTop - pad * 0.4f, accentPaint)
        canvas.drawLine(pad, notesTop, width - pad, notesTop, accentPaint)

        // Left column: time-block schedule lines
        var y = headerBottom + spacing
        while (y < notesTop - spacing * 0.4f) {
            canvas.drawLine(pad, y, midX - pad * 0.4f, y, linePaint)
            y += spacing
        }

        // Right column: task checklist with checkboxes
        val boxSize = (spacing * 0.36f).coerceIn(14f, 24f)
        var ty = headerBottom + spacing
        while (ty < notesTop - spacing * 0.4f) {
            val bx = midX + pad * 0.4f
            canvas.drawRect(bx, ty - boxSize, bx + boxSize, ty, linePaint)
            canvas.drawLine(bx + boxSize + 12f, ty, width - pad, ty, linePaint)
            ty += spacing
        }

        // Bottom notes section
        var ny = notesTop + spacing
        while (ny < height - pad) {
            canvas.drawLine(pad, ny, width - pad, ny, linePaint)
            ny += spacing
        }
    }
}
