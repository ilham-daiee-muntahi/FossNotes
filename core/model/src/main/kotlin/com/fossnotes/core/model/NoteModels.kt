package com.fossnotes.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class ToolKind(val displayName: String, val isInkTool: Boolean) {
    FOUNTAIN("Fountain Pen", true),
    CALLIGRAPHY("Calligraphy Pen", true),
    BALLPOINT("Ballpoint Pen", true),
    PENCIL("Pencil", true),
    HIGHLIGHTER("Highlighter", true),
    DASHED("Dashed", true),
    ERASER("Eraser", false),
    LASSO("Lasso", false),
    HAND("Pan", false),
    TEXT_BOX("Text Box", false),
    SHAPE("Lines & Shapes", false),
    STUDY_TAPE("Tape", false),
    SNIP_LINK("Snip & Link", false),
    CIRCLE_ASK("Circle to Ask", false),
    ANNOTATION("Annotate", false),
    LASER("Laser Pointer", false),
}

@Serializable
enum class LaserMode(val displayName: String) {
    TRAIL("Trail"),
    SPOTLIGHT("Spotlight"),
}

@Serializable
enum class EraserMode(val displayName: String) {
    PIXEL("Pixel"),
    STROKE("Stroke"),
    SELECTION("Selection"),
}

@Serializable
enum class StrokeLineStyle(val displayName: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted"),
}

@Serializable
enum class PencilMode(val displayName: String) {
    PENCIL("Pencil"),
    RAINBOW("Rainbow"),
}

@Serializable
enum class HighlighterTipStyle(val displayName: String) {
    FLAT("Flat-tip"),
    ROUND("Round-tip"),
}

@Serializable
enum class LassoMode(val displayName: String) {
    FREE("Free"),
    RECT("Rect"),
    SNIP("Snip"),
}

@Serializable
enum class StrokeToolType {
    UNKNOWN,
    STYLUS,
    TOUCH,
    MOUSE,
}

@Serializable
enum class StylusButtonAction(val displayName: String, val description: String) {
    ERASER("Eraser (Hold)", "Hold side button to erase while drawing"),
    LASSO("Lasso Selection (Hold)", "Hold side button to select with Lasso"),
    HIGHLIGHTER("Highlighter (Hold)", "Hold side button to highlight"),
    LASER("Laser Pointer (Hold)", "Hold side button to use Laser Pointer"),
    PAN("Hand / Pan (Hold)", "Hold side button to pan the canvas"),
    UNDO("Undo", "Press side button to undo last action"),
    REDO("Redo", "Press side button to redo"),
    TOGGLE_ERASER("Toggle Pen / Eraser", "Switch between current pen and Eraser"),
    COLOR_CYCLE("Cycle Quick Colors", "Cycle through the 4 quick colors"),
    NONE("Disabled", "Do nothing when stylus button is pressed"),
}

@Serializable
data class FavoriteBrushPreset(
    val id: String,
    val toolKind: ToolKind,
    val colorArgb: Int,
    val strokeWidth: Float,
    val lineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
    val label: String = "",
    val createdAt: Long = 0L,
)

@Serializable
data class Folder(
    val id: String,
    val title: String,
    val parentId: String? = null,
    val isFavorite: Boolean = false,
    val isInTrashBin: Boolean = false,
    val coverColorArgb: Int = 0xFF4A78C2.toInt(),
    val sortKey: Long = 0L,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

@Serializable
data class NoteMeta(
    val id: String,
    val title: String,
    val parentFolderId: String? = null,
    val isFavorite: Boolean = false,
    val isInTrashBin: Boolean = false,
    val thumbnailPath: String = "",
    val totalPagesCount: Int = 1,
    val unboundedNote: Boolean = false,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
    val isPdfDocument: Boolean = false,
    val pdfFilePath: String = "",
    val isLocked: Boolean = false,
    val labelIds: List<String> = emptyList(),
)

@Serializable
data class NoteContent(
    val noteId: String,
    val orderedPageIds: List<String>,
    val orderedLayerIds: List<String>,
    val activeLayerId: String,
    val savedPageIndex: Int = 0,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val unboundedNote: Boolean = false,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

@Serializable
data class PageModel(
    val id: String,
    val noteId: String,
    val paperSpec: PaperSpec = PaperSpec.A4,
    val orientation: PaperOrientation = PaperOrientation.PORTRAIT,
    val paperTheme: PaperTheme = PaperTheme.WHITE,
    val rotation: PageRotation = PageRotation.DEG_0,
    val unbounded: Boolean = false,
    val bookmarked: Boolean = false,
    val thumbnailPath: String = "",
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val pdfPageIndex: Int = -1,
    val marginLeftPx: Float = 0f,
    val marginTopPx: Float = 0f,
    val marginRightPx: Float = 0f,
    val marginBottomPx: Float = 0f,
    val sourcePdfPath: String = "",
    val isInTrashBin: Boolean = false,
    val trashedAt: Long = 0L,
    val deletedFromIndex: Int = -1,
) {
    fun resolvedSize(): Pair<Float, Float> = paperSpec.resolvedSize(orientation, rotation)

    fun resolvedSizeWithMargins(): Pair<Float, Float> {
        val (w, h) = resolvedSize()
        return (w + marginLeftPx + marginRightPx) to (h + marginTopPx + marginBottomPx)
    }

    fun hasExtendedMargins(): Boolean =
        marginLeftPx > 0f || marginTopPx > 0f || marginRightPx > 0f || marginBottomPx > 0f

    fun resolvedPdfPath(fallbackNotePdfPath: String): String =
        sourcePdfPath.ifBlank { fallbackNotePdfPath }
}

@Serializable
data class PageLayer(
    val id: String,
    val noteId: String,
    val name: String,
    val visible: Boolean = true,
    val sortOrder: Int = 0,
)

@Serializable
data class PenPreset(
    val id: String,
    val toolKind: ToolKind,
    val colorIndex: Int = 0,
    val widthIndex: Int = 1,
    val colors: List<Int>,
    val widths: List<Float>,
    val isSelected: Boolean = false,
    val sortOrder: Int = 0,
    val customColorArgb: Int? = null,
) {
    val activeColorArgb: Int
        get() = customColorArgb ?: colors.getOrElse(colorIndex) { 0xFF1A1C1E.toInt() }

    val activeWidth: Float
        get() = widths.getOrElse(widthIndex) { 4f }
}

/**
 * Normalized arc-length masked interval [startNorm, endNorm] within [0f, 1f].
 * Non-destructive pixel erasing appends masks without deleting raw stroke samples.
 */
@Serializable
data class StrokeMask(
    val startNorm: Float,
    val endNorm: Float,
) {
    init {
        require(startNorm <= endNorm) { "Invalid mask interval: $startNorm > $endNorm" }
    }

    companion object {
        private const val SCALE = 10_000f

        fun clamped(start: Float, end: Float): StrokeMask {
            val s = ((start.coerceIn(0f, 1f) * SCALE).roundToInt() / SCALE)
            val e = ((end.coerceIn(0f, 1f) * SCALE).roundToInt() / SCALE)
            return if (s <= e) StrokeMask(s, e) else StrokeMask(e, s)
        }
    }
}

@Serializable
data class StrokeSamplePoint(
    val x: Float,
    val y: Float,
    val elapsedTimeMs: Long,
    val pressure: Float = 0.5f,
    val tiltRadians: Float = 0f,
    val orientationRadians: Float = 0f,
)

data class RawStrokeData(
    val id: String,
    val pageId: String,
    val layerId: String,
    val creationTimeMs: Long,
    val brushFamilyId: String,
    val brushSize: Float,
    val brushColorArgb: Int,
    val brushEpsilon: Float = 0.1f,
    val toolType: StrokeToolType = StrokeToolType.STYLUS,
    val strokeUnitLengthCm: Float = 0f,
    val points: List<StrokeSamplePoint>,
    val transform: DisplayTransform = DisplayTransform.IDENTITY,
    val masks: List<StrokeMask> = emptyList(),
    val behaviorParams: Map<String, Float> = emptyMap(),
    val zOrder: Long = 0L,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else creationTimeMs

    fun isHighlighter(): Boolean =
        brushFamilyId == BRUSH_HIGHLIGHTER || brushFamilyId == BRUSH_HIGHLIGHTER_ROUND

    fun isDrawnOnDark(): Boolean =
        (behaviorParams[PARAM_DRAWN_ON_DARK] ?: 0f) >= 0.5f

    fun computeLocalBounds(): Rect2D {
        if (points.isEmpty()) return Rect2D.EMPTY
        var minX = points[0].x
        var maxX = points[0].x
        var minY = points[0].y
        var maxY = points[0].y
        for (i in 1 until points.size) {
            val p = points[i]
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        return Rect2D(minX, minY, maxX, maxY).expanded(brushSize * 0.5f + 1f)
    }

    fun computeWorldBounds(): Rect2D {
        if (points.isEmpty()) return Rect2D.EMPTY
        val local = computeLocalBounds()
        return transform.mapBoundingBox(local)
    }

    companion object {
        const val BRUSH_FOUNTAIN = "fossnotes-fountain-v1"
        const val BRUSH_CALLIGRAPHY = "fossnotes-calligraphy-v1"
        const val BRUSH_BALLPOINT = "fossnotes-ballpoint-v1"
        const val BRUSH_PENCIL = "fossnotes-pencil-v1"
        const val BRUSH_RAINBOW_PENCIL = "fossnotes-rainbow-pencil-v1"
        const val BRUSH_HIGHLIGHTER = "fossnotes-highlighter-v1"
        const val BRUSH_HIGHLIGHTER_ROUND = "fossnotes-highlighter-round-v1"
        const val BRUSH_DASHED = "fossnotes-dashed-v1"

        /** Persisted in behaviorParams (value = 1f) for strokes authored on a dark-inverted background. */
        const val PARAM_DRAWN_ON_DARK = "drawn_on_dark"
    }
}
