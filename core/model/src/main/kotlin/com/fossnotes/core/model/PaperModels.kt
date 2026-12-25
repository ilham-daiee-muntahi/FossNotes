package com.fossnotes.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PaperOrientation {
    PORTRAIT,
    LANDSCAPE,
}

@Serializable
enum class PageRotation(val degrees: Int) {
    DEG_0(0),
    DEG_90(90),
    DEG_180(180),
    DEG_270(270);

    fun rotatedClockwise(): PageRotation = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromDegrees(deg: Int): PageRotation {
            val norm = ((deg % 360) + 360) % 360
            return entries.firstOrNull { it.degrees == norm } ?: DEG_0
        }
    }
}

@Serializable
enum class PaperStyle(val displayName: String) {
    BLANK("Blank"),
    RULED("Ruled"),
    SQUARE_GRID("Grid"),
    DOT_GRID("Dot Grid"),
    CORNELL("Cornell"),
    TWO_COLUMN("2-Column"),
    MUSIC_STAFF("Music"),
    PLANNER("Planner"),
}

@Serializable
data class PaperSpec(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val width: Int,
    val height: Int,
    val preciseWidth: Float? = null,
    val preciseHeight: Float? = null,
    val isUnbounded: Boolean = false,
    val isVerticalScroll: Boolean = false,
) {
    val isInfinite: Boolean
        get() = isUnbounded || isVerticalScroll

    fun baseSize(): Pair<Float, Float> =
        (preciseWidth ?: width.toFloat()) to (preciseHeight ?: height.toFloat())

    fun resolvedSize(
        orientation: PaperOrientation,
        rotation: PageRotation = PageRotation.DEG_0,
    ): Pair<Float, Float> {
        val (rawW, rawH) = baseSize()
        val orientedW = if (orientation == PaperOrientation.LANDSCAPE) maxOf(rawW, rawH) else minOf(rawW, rawH)
        val orientedH = if (orientation == PaperOrientation.LANDSCAPE) minOf(rawW, rawH) else maxOf(rawW, rawH)
        return when (rotation) {
            PageRotation.DEG_0, PageRotation.DEG_180 -> orientedW to orientedH
            PageRotation.DEG_90, PageRotation.DEG_270 -> orientedH to orientedW
        }
    }

    companion object {
        val A4 = PaperSpec("a4", "A4", "210 × 297 mm", 1240, 1754, 1240.1575f, 1753.937f)
        val B5 = PaperSpec("b5", "B5", "176 × 250 mm", 1039, 1476, 1039.3701f, 1476.3779f)
        val LETTER = PaperSpec("letter", "Letter", "8.5 × 11 in", 1275, 1650, 1275f, 1650f)
        val TABLET_16_10 = PaperSpec("tablet_16_10", "Tablet", "16:10", 1200, 1920)
        val SCREEN_16_9 = PaperSpec("screen_16_9", "Screen", "16:9", 1080, 1920)
        val SLIDE_4_3 = PaperSpec("slide_4_3", "Slide", "4:3", 1440, 1920)
        val UNBOUNDED = PaperSpec("unbounded", "Infinite 2D", "∞ × ∞", 1920, 1920, isUnbounded = true)
        val VERTICAL_SCROLL = PaperSpec(
            id = "vertical_scroll",
            displayName = "Vertical Scroll",
            subtitle = "A4 × ∞",
            width = 1240,
            height = 2400,
            preciseWidth = 1240f,
            preciseHeight = 2400f,
            isUnbounded = false,
            isVerticalScroll = true,
        )

        val ALL = listOf(A4, B5, LETTER, TABLET_16_10, SCREEN_16_9, SLIDE_4_3, UNBOUNDED, VERTICAL_SCROLL)
    }
}

@Serializable
data class PaperTheme(
    val id: String = "white",
    val displayName: String = "White",
    val backgroundColorArgb: Int = 0xFFFFFFFF.toInt(),
    val lineColorArgb: Int = 0xFFD9DCE2.toInt(),
    val accentColorArgb: Int = 0xFFE57373.toInt(),
    val spacingPx: Float = 56f,
    val style: PaperStyle = PaperStyle.RULED,
) {
    companion object {
        val WHITE = PaperTheme("white", "White", 0xFFFFFFFF.toInt(), 0xFFD6DAE2.toInt(), 0xFFE57373.toInt())
        val CREAM = PaperTheme("cream", "Cream", 0xFFFBF5E6.toInt(), 0xFFD9CEB2.toInt(), 0xFFC97A63.toInt())
        val WARM_PAPER = PaperTheme("warm", "Warm", 0xFFF2E8D5.toInt(), 0xFFCCBEA3.toInt(), 0xFFB86B52.toInt())
        val DARK_SLATE = PaperTheme("dark_slate", "Slate", 0xFF1F242B.toInt(), 0xFF39424E.toInt(), 0xFF5E8CA8.toInt())
        val MIDNIGHT = PaperTheme("midnight", "Midnight", 0xFF101216.toInt(), 0xFF282D36.toInt(), 0xFF6B7F9E.toInt())

        val PRESETS = listOf(WHITE, CREAM, WARM_PAPER, DARK_SLATE, MIDNIGHT)
    }
}

object PageRenderFlags {
    const val THEME = 1
    const val IMAGE = 2
    const val STROKE = 4
    const val HIGHLIGHTER = 8
    const val TEXT = 16
    const val TABLE = 32
    const val QUOTE = 64
    const val HYPERLINK = 128
    const val ALL = 255
}
