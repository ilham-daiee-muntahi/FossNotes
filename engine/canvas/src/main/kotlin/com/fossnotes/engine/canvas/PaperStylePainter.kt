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
 * and rich elements can be inverted cleanly with symmetric light<->dark round-tripping.
 */
data class PageInversionPolicy(
    val invertPaperBg: Boolean = false,
    val invertPdfBg: Boolean = false,
    val invertExistingInk: Boolean = false,
    val invertRichContent: Boolean = false,
    val effectiveDarkCanvas: Boolean = invertPaperBg || invertPdfBg,
) {
    val isDarkBackground: Boolean get() = effectiveDarkCanvas

    val cacheKey: Int
        get() = (if (invertPaperBg) 1 else 0) or
            (if (invertPdfBg) 2 else 0) or
            (if (invertExistingInk) 4 else 0) or
            (if (invertRichContent) 8 else 0) or
            (if (effectiveDarkCanvas) 16 else 0)

    companion object {
        val NONE = PageInversionPolicy(effectiveDarkCanvas = false)
    }
}

/** Clean-room vector painter for notebook paper styles + chroma-safe dark-mode color & PDF inversion. */
object PaperStylePainter {

    fun isLightColor(colorArgb: Int): Boolean {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)
        return hsl[2] >= 0.5f
    }

    fun isNearBlack(colorArgb: Int): Boolean {
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val chroma = max(r, max(g, b)) - min(r, min(g, b))
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)
        return chroma < 0.10f && hsl[2] < 0.24f
    }

    fun isNearWhite(colorArgb: Int): Boolean {
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val chroma = max(r, max(g, b)) - min(r, min(g, b))
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)
        return chroma < 0.10f && hsl[2] > 0.82f
    }

    fun shouldInvertForDarkMode(paperBgColorArgb: Int, darkInversionEnabled: Boolean): Boolean {
        if (!darkInversionEnabled) return false
        return isLightColor(paperBgColorArgb)
    }

    /**
     * Resolves independent inversion flags for a notebook or PDF page based on the user's
     * [CanvasInversionMode] and [PdfInversionMode]. Handles both light and naturally dark paper themes.
     */
    fun resolvePageInversion(
        page: PageModel,
        canvasMode: CanvasInversionMode,
        pdfMode: PdfInversionMode,
    ): PageInversionPolicy {
        val isLightPaper = isLightColor(page.paperTheme.backgroundColorArgb)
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
                PdfInversionMode.OFF, PdfInversionMode.FOLLOW_CANVAS -> PageInversionPolicy(
                    invertPaperBg = false,
                    invertPdfBg = false,
                    invertExistingInk = false,
                    invertRichContent = false,
                    effectiveDarkCanvas = false,
                )
                PdfInversionMode.BACKGROUND_ONLY -> PageInversionPolicy(
                    invertPaperBg = isLightPaper,
                    invertPdfBg = true,
                    invertExistingInk = false,
                    invertRichContent = false,
                    effectiveDarkCanvas = true,
                )
                PdfInversionMode.BACKGROUND_AND_ANNOTATIONS -> PageInversionPolicy(
                    invertPaperBg = isLightPaper,
                    invertPdfBg = true,
                    invertExistingInk = true,
                    invertRichContent = true,
                    effectiveDarkCanvas = true,
                )
            }
        }

        return when (canvasMode) {
            CanvasInversionMode.OFF -> PageInversionPolicy(
                invertPaperBg = false,
                invertPdfBg = false,
                invertExistingInk = false,
                invertRichContent = false,
                effectiveDarkCanvas = !isLightPaper,
            )
            CanvasInversionMode.BACKGROUND_ONLY -> PageInversionPolicy(
                invertPaperBg = true,
                invertPdfBg = false,
                invertExistingInk = false,
                invertRichContent = false,
                effectiveDarkCanvas = isLightPaper,
            )
            CanvasInversionMode.FULL_SMART -> PageInversionPolicy(
                invertPaperBg = true,
                invertPdfBg = false,
                invertExistingInk = true,
                invertRichContent = true,
                effectiveDarkCanvas = isLightPaper,
            )
        }
    }

    /**
     * Determines whether an element's authored color should be inverted for the current canvas polarity.
     * - Elements authored on dark backgrounds stay literal on dark canvases, and symmetrically invert
     *   back to dark when displayed on a light canvas (including OFF mode and light PDF/PNG exports).
     * - Pre-existing light-authored elements invert on dark canvases when smart inversion is enabled.
     */
    fun shouldInvertElementColor(
        drawnOnDark: Boolean,
        policy: PageInversionPolicy,
        isRichElement: Boolean = false,
    ): Boolean {
        if (drawnOnDark && !policy.effectiveDarkCanvas) return true
        val smartAdapt = if (isRichElement) policy.invertRichContent else policy.invertExistingInk
        if (!drawnOnDark && policy.effectiveDarkCanvas && smartAdapt) return true
        return false
    }

    fun resolveElementColor(
        colorArgb: Int,
        drawnOnDark: Boolean,
        policy: PageInversionPolicy,
        isHighlighter: Boolean = false,
        isRichElement: Boolean = false,
    ): Int {
        if (!shouldInvertElementColor(drawnOnDark, policy, isRichElement)) return colorArgb
        return invertColorPreservingHue(colorArgb, isHighlighter = isHighlighter)
    }

    /**
     * Inverts perceived lightness while preserving RGB chroma and hue.
     * Critically prevents near-white or neutral colors (whose HSL saturation explodes near L=1)
     * from turning green or tinted when lightness is inverted, and keeps chromatic highlighters
     * vivid instead of turning muddy on dark backgrounds.
     */
    fun invertColorPreservingHue(colorArgb: Int, isHighlighter: Boolean = false): Int {
        val alpha = Color.alpha(colorArgb)
        if (alpha == 0) return colorArgb
        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val chroma = max(r, max(g, b)) - min(r, min(g, b))

        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(colorArgb, hsl)

        if (isHighlighter && chroma >= 0.14f) {
            // Keep chromatic highlighters bright and legible on dark canvas without muddy darkening
            hsl[2] = hsl[2].coerceIn(0.48f, 0.72f)
            val rgb = ColorUtils.HSLToColor(hsl)
            return Color.argb(alpha, Color.red(rgb), Color.green(rgb), Color.blue(rgb))
        }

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
     * Resolves (background, line, accent) colors for a [PaperTheme] when paper inversion is active.
     * Supports both light themes -> dark slate/tinted dark AND dark themes -> crisp light paper.
     */
    fun resolvePaperPalette(theme: PaperTheme, invertPaperBg: Boolean): Triple<Int, Int, Int> {
        if (!invertPaperBg) {
            return Triple(theme.backgroundColorArgb, theme.lineColorArgb, theme.accentColorArgb)
        }
        val wasLight = isLightColor(theme.backgroundColorArgb)
        if (wasLight) {
            val r = Color.red(theme.backgroundColorArgb) / 255f
            val g = Color.green(theme.backgroundColorArgb) / 255f
            val b = Color.blue(theme.backgroundColorArgb) / 255f
            val chroma = max(r, max(g, b)) - min(r, min(g, b))
            val bgColor = if (chroma < 0.03f) {
                0xFF15181C.toInt()
            } else {
                // Preserve subtle paper tint (Cream/Warm/Sage/Ice) in dark mode
                val hsl = FloatArray(3)
                ColorUtils.colorToHSL(theme.backgroundColorArgb, hsl)
                hsl[1] = (hsl[1] * 0.35f).coerceAtMost(0.28f)
                hsl[2] = 0.11f
                ColorUtils.HSLToColor(hsl)
            }
            val lineColor = 0xFF323942.toInt()
            val accentColor = 0xFF8C5353.toInt()
            return Triple(bgColor, lineColor, accentColor)
        } else {
            // Inverting a naturally dark paper theme (Dark Slate / Midnight) -> clean light paper
            val bgColor = 0xFFF8F9FB.toInt()
            val lineColor = 0xFFD0D7E2.toInt()
            val accentColor = 0xFFE57373.toInt()
            return Triple(bgColor, lineColor, accentColor)
        }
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

    /**
     * Draws a notebook paper background + template pattern across [0..width, 0..height].
     * When extended margins are active, pass [originX], [originY], [innerWidth], [innerHeight]
     * so lines, grids, dots, and template guides extend seamlessly into the margins while remaining
     * phase-locked to the inner page content.
     */
    fun drawPaperBackground(
        canvas: Canvas,
        width: Float,
        height: Float,
        theme: PaperTheme,
        darkInvert: Boolean,
        originX: Float = 0f,
        originY: Float = 0f,
        innerWidth: Float = width,
        innerHeight: Float = height,
    ) {
        val (bgColor, lineColor, accentColor) = resolvePaperPalette(theme, darkInvert)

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
            PaperStyle.RULED -> drawRuled(canvas, width, height, spacing, linePaint, accentPaint, originX, originY)
            PaperStyle.SQUARE_GRID -> drawGrid(canvas, width, height, spacing, linePaint, originX, originY)
            PaperStyle.DOT_GRID -> drawDotGrid(canvas, width, height, spacing, dotPaint, originX, originY)
            PaperStyle.CORNELL -> drawCornell(canvas, width, height, spacing, linePaint, accentPaint, originX, originY, innerWidth, innerHeight)
            PaperStyle.TWO_COLUMN -> drawTwoColumn(canvas, width, height, spacing, linePaint, accentPaint, originX, originY, innerWidth)
            PaperStyle.MUSIC_STAFF -> drawMusicStaff(canvas, width, height, spacing, linePaint, originX, originY)
            PaperStyle.PLANNER -> drawPlanner(canvas, width, height, spacing, linePaint, accentPaint, originX, originY, innerWidth, innerHeight)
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

        val (bgColor, lineColor, accentColor) = resolvePaperPalette(theme, darkInvert)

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

    private fun phaseStart(anchor: Float, spacing: Float, minCoord: Float): Float {
        val k = kotlin.math.ceil(((minCoord - anchor) / spacing).toDouble()).toFloat()
        return anchor + k * spacing
    }

    private fun drawRuled(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        accentPaint: Paint,
        originX: Float,
        originY: Float,
    ) {
        val anchorY = originY + spacing * 2.5f
        val minY = if (originY > 0.5f) spacing * 0.5f else anchorY
        var y = phaseStart(anchorY, spacing, minY)
        while (y < height - spacing * 0.5f) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        val leftMargin = originX + spacing * 2.0f
        canvas.drawLine(leftMargin, 0f, leftMargin, height, accentPaint)
    }

    private fun drawGrid(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        originX: Float,
        originY: Float,
    ) {
        var x = phaseStart(originX, spacing, 0.5f)
        while (x < width) {
            canvas.drawLine(x, 0f, x, height, linePaint)
            x += spacing
        }
        var y = phaseStart(originY, spacing, 0.5f)
        while (y < height) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
    }

    private fun drawDotGrid(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        dotPaint: Paint,
        originX: Float,
        originY: Float,
    ) {
        val radius = 2.6f
        val startX = phaseStart(originX, spacing, 0.5f)
        var y = phaseStart(originY, spacing, 0.5f)
        while (y < height) {
            var x = startX
            while (x < width) {
                canvas.drawCircle(x, y, radius, dotPaint)
                x += spacing
            }
            y += spacing
        }
    }

    private fun drawCornell(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        accentPaint: Paint,
        originX: Float,
        originY: Float,
        innerWidth: Float,
        innerHeight: Float,
    ) {
        val headerY = originY + innerHeight * 0.11f
        val footerY = originY + innerHeight * 0.84f
        val cueX = originX + innerWidth * 0.28f

        var y = headerY + spacing
        while (y < footerY) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        // Extend ruled lines into top/bottom extended margins if margins exist
        if (originY > spacing) {
            var ty = headerY - spacing
            while (ty > spacing * 0.5f) {
                canvas.drawLine(0f, ty, width, ty, linePaint)
                ty -= spacing
            }
        }
        if (height - (originY + innerHeight) > spacing) {
            var by = footerY + spacing
            while (by < height - spacing * 0.5f) {
                canvas.drawLine(0f, by, width, by, linePaint)
                by += spacing
            }
        }
        canvas.drawLine(0f, headerY, width, headerY, accentPaint)
        canvas.drawLine(0f, footerY, width, footerY, accentPaint)
        canvas.drawLine(cueX, headerY, cueX, footerY, accentPaint)
    }

    private fun drawTwoColumn(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        accentPaint: Paint,
        originX: Float,
        originY: Float,
        innerWidth: Float,
    ) {
        val midX = originX + innerWidth * 0.5f
        val anchorY = originY + spacing * 2.0f
        val minY = if (originY > 0.5f) spacing * 0.5f else anchorY
        var y = phaseStart(anchorY, spacing, minY)
        while (y < height - spacing * 0.5f) {
            canvas.drawLine(0f, y, width, y, linePaint)
            y += spacing
        }
        canvas.drawLine(midX, 0f, midX, height, accentPaint)
    }

    private fun drawMusicStaff(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        originX: Float,
        originY: Float,
    ) {
        val lineGap = (spacing * 0.28f).coerceAtLeast(10f)
        val groupGap = lineGap * 5f + spacing * 0.9f
        val anchorY = originY + spacing * 2f
        var startY = if (originY > groupGap) phaseStart(anchorY, groupGap, spacing * 0.5f) else anchorY
        val padX = if (originX > 0.5f) spacing * 0.5f else spacing * 1.2f
        while (startY + lineGap * 4f < height - spacing * 0.5f) {
            for (i in 0..4) {
                val y = startY + i * lineGap
                canvas.drawLine(padX, y, width - padX, y, linePaint)
            }
            startY += groupGap
        }
    }

    private fun drawPlanner(
        canvas: Canvas,
        width: Float,
        height: Float,
        spacing: Float,
        linePaint: Paint,
        accentPaint: Paint,
        originX: Float,
        originY: Float,
        innerWidth: Float,
        innerHeight: Float,
    ) {
        val pad = spacing * 0.9f
        val left = originX + pad
        val right = originX + innerWidth - pad
        val headerTop = originY + pad
        val headerBottom = originY + innerHeight * 0.12f
        val midX = originX + innerWidth * 0.56f
        val notesTop = originY + innerHeight * 0.72f
        val bottom = height - pad

        // Header banner line & divider
        canvas.drawRect(left, headerTop, right, headerBottom, accentPaint)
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

        // Bottom notes section (extends cleanly into extended bottom/side margins)
        var ny = notesTop + spacing
        while (ny < bottom) {
            canvas.drawLine(pad, ny, width - pad, ny, linePaint)
            ny += spacing
        }
    }
}
