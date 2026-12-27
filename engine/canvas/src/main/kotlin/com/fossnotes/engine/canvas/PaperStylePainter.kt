package com.fossnotes.engine.canvas

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PdfInversionMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Separated per-page inversion policy so canvas paper, PDF pages/tiles, pre-existing strokes,
 * and rich elements can be inverted independently without corrupting active pen colors.
 */
data class PageInversionPolicy(
    val invertPaperBg: Boolean = false,
    val invertPdfBg: Boolean = false,
    val invertExistingInk: Boolean = false,
    val invertRichContent: Boolean = false,
) {
    val isDarkBackground: Boolean get() = invertPaperBg || invertPdfBg

    val cacheKey: Int
        get() = (if (invertPaperBg) 1 else 0) or
            (if (invertPdfBg) 2 else 0) or
            (if (invertExistingInk) 4 else 0) or
            (if (invertRichContent) 8 else 0)

    companion object {
        val NONE = PageInversionPolicy()
    }
}

/** Clean-room vector painter for notebook paper styles + chroma-safe dark-mode color & PDF inversion. */
object PaperStylePainter {

    fun shouldInvertForDarkMode(paperBgColorArgb: Int, darkInversionEnabled: Boolean): Boolean {
        if (!darkInversionEnabled) return false
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(paperBgColorArgb, hsl)
        return hsl[2] >= 0.5f
    }

    /**
     * Resolves independent inversion flags for a notebook or PDF page based on the user's
     * [CanvasInversionMode] and [PdfInversionMode].
     */
    fun resolvePageInversion(
        page: PageModel,
        canvasMode: CanvasInversionMode,
        pdfMode: PdfInversionMode,
    ): PageInversionPolicy {
        val isLightPaper = shouldInvertForDarkMode(page.paperTheme.backgroundColorArgb, true)
        if (page.pdfPageIndex >= 0) {
            val effectivePdf = when (pdfMode) {
                PdfInversionMode.FOLLOW_CANVAS -> when (canvasMode) {
                    CanvasInversionMode.OFF -> PdfInversionMode.OFF
                    CanvasInversionMode.BACKGROUND_ONLY -> PdfInversionMode.BACKGROUND_ONLY
                    CanvasInversionMode.FULL_SMART -> PdfInversionMode.BACKGROUND_AND_ANNOTATIONS
                }
                else -> pdfMode
            }
            return when (effectivePdf) {
                PdfInversionMode.OFF, PdfInversionMode.FOLLOW_CANVAS -> PageInversionPolicy.NONE
                PdfInversionMode.BACKGROUND_ONLY -> PageInversionPolicy(
                    invertPaperBg = isLightPaper,
                    invertPdfBg = true,
                    invertExistingInk = false,
                    invertRichContent = false,
                )
                PdfInversionMode.BACKGROUND_AND_ANNOTATIONS -> PageInversionPolicy(
                    invertPaperBg = isLightPaper,
                    invertPdfBg = true,
                    invertExistingInk = true,
                    invertRichContent = true,
                )
            }
        }

        return when (canvasMode) {
            CanvasInversionMode.OFF -> PageInversionPolicy.NONE
            CanvasInversionMode.BACKGROUND_ONLY -> PageInversionPolicy(
                invertPaperBg = isLightPaper,
                invertPdfBg = false,
                invertExistingInk = false,
                invertRichContent = false,
            )
            CanvasInversionMode.FULL_SMART -> PageInversionPolicy(
                invertPaperBg = isLightPaper,
                invertPdfBg = false,
                invertExistingInk = isLightPaper,
                invertRichContent = isLightPaper,
            )
        }
    }

    /**
     * Inverts perceived lightness while preserving RGB chroma and hue.
     * Critically prevents near-white or neutral colors (whose HSL saturation explodes near L=1)
     * from turning green or tinted when lightness is inverted.
     */
    fun invertColorPreservingHue(colorArgb: Int): Int {
        val alpha = Color.alpha(colorArgb)
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val chroma = max(r, max(g, b)) - min(r, min(g, b))

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)
        val newL = (1f - hsl[2]).coerceIn(0.08f, 0.94f)

        if (chroma < 0.06f) {
            // Pure neutral / near-white / near-black: keep completely achromatic (S = 0)
            hsl[1] = 0f
        } else {
            // Preserve RGB chroma across the lightness flip so pale tints never over-saturate
            val maxPossibleChroma = (1f - abs(2f * newL - 1f)).coerceAtLeast(0.001f)
            hsl[1] = (chroma / maxPossibleChroma).coerceIn(0f, hsl[1])
        }
        hsl[2] = newL
        val rgb = ColorUtils.HSLToColor(hsl)
        return Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
    }

    /**
     * GPU-accelerated hue-preserving luminance-inversion filter for PDF pages and zoomed PDF tiles.
     * Maps pure white (#FFFFFF) -> sleek dark slate (#161616) and black text (#000000) -> crisp
     * off-white (#ECECEC) while preserving reds, blues, greens, and diagram hues.
     */
    fun createPdfDarkInvertColorFilter(): ColorMatrixColorFilter {
        // out_c = 22 + 0.84 * (255 + c - (2/3)*(R + G + B)) = 236.2 + 0.28*c - 0.56*other1 - 0.56*other2
        val matrix = ColorMatrix(
            floatArrayOf(
                0.28f, -0.56f, -0.56f, 0f, 236.2f,
                -0.56f, 0.28f, -0.56f, 0f, 236.2f,
                -0.56f, -0.56f, 0.28f, 0f, 236.2f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        return ColorMatrixColorFilter(matrix)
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

    /**
     * Seamless world-aligned tiled background for 2D Infinite and Vertical Scroll canvases.
     * Coordinates are snapped to multiples of [spacing] so grids/dots never shift while panning.
     */
    fun drawTiledPaperBackground(
        canvas: Canvas,
        worldLeft: Float,
        worldTop: Float,
        worldRight: Float,
        worldBottom: Float,
        theme: PaperTheme,
        darkInvert: Boolean,
        zoom: Float = 1f,
        isVerticalScroll: Boolean = false,
        verticalPageWidth: Float = 1240f,
    ) {
        val left = if (isVerticalScroll) 0f else worldLeft
        val right = if (isVerticalScroll) verticalPageWidth else worldRight
        val top = if (isVerticalScroll) maxOf(0f, worldTop) else worldTop
        val bottom = if (isVerticalScroll) maxOf(top + 1f, worldBottom) else worldBottom
        if (right <= left || bottom <= top) return

        val bgColor = if (darkInvert) 0xFF15181C.toInt() else theme.backgroundColorArgb
        val lineColor = if (darkInvert) 0xFF323942.toInt() else theme.lineColorArgb
        val accentColor = if (darkInvert) 0xFF8C5353.toInt() else theme.accentColorArgb

        val safeZoom = zoom.coerceAtLeast(0.1f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            strokeWidth = (1.5f / safeZoom).coerceIn(1.0f, 4.0f)
            style = Paint.Style.STROKE
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = (2.2f / safeZoom).coerceIn(1.4f, 5.0f)
            style = Paint.Style.STROKE
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor
            style = Paint.Style.FILL
        }

        canvas.drawRect(left, top, right, bottom, bgPaint)

        var spacing = theme.spacingPx.coerceAtLeast(24f)
        // Step up grid spacing smoothly when zoomed far out so thousands of lines/dots don't lag
        while (spacing * safeZoom < 10f && spacing < 1024f) {
            spacing *= 2f
        }

        when (theme.style) {
            PaperStyle.BLANK -> Unit
            PaperStyle.RULED -> {
                val startY = kotlin.math.floor(top / spacing) * spacing
                var y = startY
                while (y <= bottom) {
                    if (!isVerticalScroll || y >= spacing * 2.0f) {
                        canvas.drawLine(left, y, right, y, linePaint)
                    }
                    y += spacing
                }
                if (isVerticalScroll) {
                    val leftMargin = theme.spacingPx.coerceAtLeast(24f) * 2.0f
                    canvas.drawLine(leftMargin, top, leftMargin, bottom, accentPaint)
                }
            }
            PaperStyle.SQUARE_GRID -> {
                var x = kotlin.math.floor(left / spacing) * spacing
                while (x <= right) {
                    if (x >= left) canvas.drawLine(x, top, x, bottom, linePaint)
                    x += spacing
                }
                var y = kotlin.math.floor(top / spacing) * spacing
                while (y <= bottom) {
                    if (y >= top) canvas.drawLine(left, y, right, y, linePaint)
                    y += spacing
                }
            }
            PaperStyle.DOT_GRID -> {
                val radius = (2.6f / kotlin.math.sqrt(safeZoom)).coerceIn(1.8f, 6.0f)
                val startX = kotlin.math.floor(left / spacing) * spacing
                var y = kotlin.math.floor(top / spacing) * spacing
                while (y <= bottom) {
                    if (y >= top) {
                        var x = startX
                        while (x <= right) {
                            if (x >= left) canvas.drawCircle(x, y, radius, dotPaint)
                            x += spacing
                        }
                    }
                    y += spacing
                }
            }
            PaperStyle.CORNELL -> {
                var y = kotlin.math.floor(top / spacing) * spacing
                while (y <= bottom) {
                    if (y >= top) canvas.drawLine(left, y, right, y, linePaint)
                    y += spacing
                }
                val cueX = if (isVerticalScroll) verticalPageWidth * 0.28f else 0f
                if (cueX in left..right) {
                    canvas.drawLine(cueX, top, cueX, bottom, accentPaint)
                }
            }
            PaperStyle.TWO_COLUMN -> {
                var y = kotlin.math.floor(top / spacing) * spacing
                while (y <= bottom) {
                    if (y >= top) canvas.drawLine(left, y, right, y, linePaint)
                    y += spacing
                }
                val midX = if (isVerticalScroll) verticalPageWidth * 0.5f else 960f
                if (midX in left..right) {
                    canvas.drawLine(midX, top, midX, bottom, accentPaint)
                }
            }
            PaperStyle.MUSIC_STAFF -> {
                val baseSpacing = theme.spacingPx.coerceAtLeast(24f)
                val lineGap = (baseSpacing * 0.28f).coerceAtLeast(10f)
                val groupGap = lineGap * 5f + baseSpacing * 0.9f
                val padX = if (isVerticalScroll) baseSpacing * 1.2f else 0f
                var startY = kotlin.math.floor(top / groupGap) * groupGap
                while (startY <= bottom) {
                    for (i in 0..4) {
                        val y = startY + i * lineGap
                        if (y in top..bottom) {
                            canvas.drawLine(left + padX, y, right - padX, y, linePaint)
                        }
                    }
                    startY += groupGap
                }
            }
            PaperStyle.PLANNER -> {
                var y = kotlin.math.floor(top / spacing) * spacing
                while (y <= bottom) {
                    if (y >= top) canvas.drawLine(left, y, right, y, linePaint)
                    y += spacing
                }
                val midX = if (isVerticalScroll) verticalPageWidth * 0.56f else 960f
                if (midX in left..right) {
                    canvas.drawLine(midX, top, midX, bottom, accentPaint)
                }
            }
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
