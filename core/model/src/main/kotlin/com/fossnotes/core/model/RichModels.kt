package com.fossnotes.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Label(
    val id: String,
    val name: String,
    val colorArgb: Int = 0xFF4A78C2.toInt(),
    val createdAt: Long = 0L,
)

@Serializable
enum class LibraryItemTypeFilter(val displayName: String) {
    ALL("All"),
    PDF("PDF"),
    NOTE("Note"),
    FOLDER("Folder"),
}

@Serializable
enum class ToolbarItemId(val displayName: String) {
    PEN_BOX("Pen Box"),
    TEXT_BOX("Text Box"),
    INSERT_IMAGE("Insert Image"),
    INSERT_FILE("Insert File"),
    INSERT_STICKER("Insert Sticker"),
    INSERT_AUDIO("Insert Audio"),
    AUDIO_PLAYBACK("Audio Player"),
    TABLE("Table"),
    SNIP_BIDI_LINK("Snip & Bidi-Link"),
    SCREENSHOT("Screen Capture"),
    RECOGNIZE_PAGE("Recognize Page"),
    ANNOTATION("Annotation"),
    SHAPE("Shapes"),
    STUDY_TAPE("Study Tape"),
    RULER("Ruler"),
    CIRCLE_TO_ASK("Circle to Ask"),
    ERASER("Eraser"),
    LASSO("Lasso"),
    LASER_POINTER("Laser Pointer"),
    HAND("Pan"),
    ;

    companion object {
        val DEFAULT_ORDER: List<ToolbarItemId> = listOf(
            PEN_BOX,
            TEXT_BOX,
            INSERT_IMAGE,
            INSERT_FILE,
            INSERT_STICKER,
            TABLE,
            RECOGNIZE_PAGE,
            SCREENSHOT,
            LASER_POINTER,
            RULER,
            INSERT_AUDIO,
            AUDIO_PLAYBACK,
            CIRCLE_TO_ASK,
        )
    }
}

@Serializable
enum class TextAlignment(val displayName: String) {
    START("Left"),
    CENTER("Center"),
    END("Right"),
}

@Serializable
data class TextBoxItem(
    val id: String,
    val pageId: String,
    val layerId: String,
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float = 360f,
    val height: Float = 140f,
    val fontFamily: String = "sans-serif",
    val fontSizeSp: Float = 18f,
    val lineSpacingMult: Float = 1.0f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val alignment: TextAlignment = TextAlignment.START,
    val textColorArgb: Int = 0xFF1A1C1E.toInt(),
    val backgroundColorArgb: Int = 0x00000000,
    val isLocked: Boolean = false,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val attachmentFilePath: String = "",
    val attachmentMimeType: String = "",
)

@Serializable
data class ImageItem(
    val id: String,
    val pageId: String,
    val layerId: String,
    val filePath: String = "",
    val x: Float,
    val y: Float,
    val width: Float = 280f,
    val height: Float = 280f,
    val rotationDeg: Float = 0f,
    val isSticker: Boolean = false,
    val stickerEmoji: String = "",
    val isLocked: Boolean = false,
    val createdAt: Long = 0L,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val naturalWidth: Float = 0f,
    val naturalHeight: Float = 0f,
    val opacity: Float = 1f,
    val lockAspectRatio: Boolean = true,
)

@Serializable
data class CustomSticker(
    val id: String,
    val name: String,
    val filePath: String,
    val createdAt: Long = 0L,
)

@Serializable
enum class ShapeKind(val displayName: String) {
    // Lines & Arrows
    LINE("Line"),
    ARROW("Arrow"),
    DOUBLE_ARROW("Double Arrow"),
    CURVED_LINE("Curved Line"),
    // 2D Geometric
    ELLIPSE("Circle"),
    PLUS("Plus"),
    TRIANGLE("Triangle"),
    RECTANGLE("Rectangle"),
    DIAMOND("Diamond"),
    PENTAGON("Pentagon"),
    TRAPEZOID("Trapezoid"),
    CLOUD("Cloud"),
    STAR("Star"),
    HEART("Heart"),
    // 3D Solids with dashed hidden edges
    CUBE_3D("Cube"),
    CYLINDER_3D("Cylinder"),
    CONE_3D("Cone"),
    HEMISPHERE_TOP_3D("Upper Dome"),
    HEMISPHERE_BOTTOM_3D("Lower Bowl"),
    // Study Tape
    STUDY_TAPE("Study Tape"),
}

@Serializable
data class ShapeItem(
    val id: String,
    val pageId: String,
    val layerId: String,
    val kind: ShapeKind,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val strokeColorArgb: Int = 0xFF1A1C1E.toInt(),
    val fillColorArgb: Int = 0x00000000,
    val strokeWidth: Float = 4f,
    val isDashed: Boolean = false,
    val lineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
    val tapeRevealed: Boolean = false,
    val createdAt: Long = 0L,
)

@Serializable
data class TableItem(
    val id: String,
    val pageId: String,
    val layerId: String,
    val x: Float,
    val y: Float,
    val width: Float = 520f,
    val height: Float = 260f,
    val rows: Int = 3,
    val cols: Int = 3,
    val cells: List<List<String>> = List(3) { List(3) { "" } },
    val headerColorArgb: Int = 0xFFE3ECFA.toInt(),
    val borderColorArgb: Int = 0xFF7B8794.toInt(),
    val textColorArgb: Int = 0xFF1A1C1E.toInt(),
    val fontSizeSp: Float = 16f,
    val fontFamily: String = "sans-serif",
    val isLocked: Boolean = false,
    val createdAt: Long = 0L,
)

@Serializable
enum class QuoteMarkupKind(val displayName: String) {
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strikethrough"),
}

@Serializable
data class QuoteMarkupItem(
    val id: String,
    val pageId: String,
    val kind: QuoteMarkupKind = QuoteMarkupKind.HIGHLIGHT,
    val colorArgb: Int = 0x66FFEB3B,
    val rects: List<Rect2D> = emptyList(),
    val quotedText: String = "",
    val noteComment: String = "",
    val createdAt: Long = 0L,
)

@Serializable
data class DualLinkItem(
    val id: String,
    val sourceNoteId: String,
    val sourcePageId: String,
    val sourceRect: Rect2D,
    val targetNoteId: String,
    val targetPageId: String,
    val targetX: Float,
    val targetY: Float,
    val targetWidth: Float = 260f,
    val targetHeight: Float = 150f,
    val snippetPath: String = "",
    val label: String = "Linked Snip",
    val createdAt: Long = 0L,
)

@Serializable
data class OutlineEntry(
    val id: String,
    val noteId: String,
    val pageId: String,
    val title: String,
    val level: Int = 0,
    val sortOrder: Int = 0,
    val isAiGenerated: Boolean = false,
)

@Serializable
data class AudioAttachment(
    val id: String,
    val noteId: String,
    val pageId: String,
    val title: String,
    val filePath: String,
    val durationMs: Long = 0L,
    val createdAt: Long = 0L,
)

@Serializable
data class AudioStrokeSync(
    val strokeId: String,
    val audioId: String,
    val offsetMs: Long,
)

@Serializable
data class DocumentSummary(
    val noteId: String,
    val overview: String,
    val keyPoints: List<String> = emptyList(),
    val highlights: List<String> = emptyList(),
    val keyTerms: List<String> = emptyList(),
    val generatedAt: Long = 0L,
)

@Serializable
data class AiChatMessage(
    val id: String,
    val noteId: String,
    val role: String, // "user" or "assistant"
    val content: String,
    val contextLabel: String = "",
    val createdAt: Long = 0L,
)

@Serializable
enum class ExportScope(val displayName: String) {
    SINGLE_PAGE("Single Page"),
    SELECTED_PAGES("Selected Pages"),
    ALL_PAGES("All Pages"),
}

@Serializable
enum class ExportFormat(val displayName: String, val extension: String) {
    STANDARD_PDF("Standard PDF", "pdf"),
    FLATTENED_PDF("Flattened PDF", "pdf"),
    PNG("PNG Image", "png"),
    JPEG("JPEG", "jpg"),
    NATIVE_FOSSNOTES("Native (.fossnote)", "fossnote"),
}

@Serializable
data class WatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "FossNotes",
    val opacity: Float = 0.22f,
    val rotationDeg: Float = -35f,
    val tiled: Boolean = true,
)

@Serializable
data class ExportOptions(
    val scope: ExportScope = ExportScope.ALL_PAGES,
    val selectedPageIndices: Set<Int> = emptySet(),
    val format: ExportFormat = ExportFormat.STANDARD_PDF,
    val withBackground: Boolean = true,
    val withOutline: Boolean = true,
    val withElements: Boolean = true,
    val includeExtendedMargins: Boolean = true,
    val watermark: WatermarkConfig = WatermarkConfig(),
)

@Serializable
enum class AddPageMode(val displayName: String) {
    SWIPE_UP("Swipe Up to Add Page"),
    BUTTON_ONLY("Button Only"),
}

@Serializable
enum class PageNumberPosition(val displayName: String) {
    NORMAL("Normal (Bottom Right)"),
    REVERSED("Reversed (Bottom Left)"),
    HIDDEN("Hidden"),
}

@Serializable
enum class TextSelectionMode(val displayName: String) {
    FINGER_ONLY("Finger-Only Text Selection"),
    AUTO("Auto"),
}

@Serializable
enum class AppDisplayTheme(val displayName: String) {
    SYSTEM("Follow System"),
    LIGHT("Light"),
    DARK("Dark"),
}

@Serializable
enum class CloudSyncStatus(val displayName: String) {
    IDLE("Ready"),
    SYNCING("Syncing…"),
    SYNCED("Synced"),
    NOT_CONFIGURED("Not Configured"),
    ERROR("Error"),
}

@Serializable
data class PageRichElements(
    val textBoxes: List<TextBoxItem> = emptyList(),
    val images: List<ImageItem> = emptyList(),
    val shapes: List<ShapeItem> = emptyList(),
    val tables: List<TableItem> = emptyList(),
    val quotes: List<QuoteMarkupItem> = emptyList(),
    val dualLinks: List<DualLinkItem> = emptyList(),
)

/**
 * In-app clipboard payload for Copy/Cut/Paste of canvas elements across pages and notes.
 */
sealed class CanvasClipboardPayload {
    data class TextBoxPayload(val item: TextBoxItem) : CanvasClipboardPayload()
    data class TablePayload(val item: TableItem) : CanvasClipboardPayload()
    data class ImagePayload(val item: ImageItem) : CanvasClipboardPayload()
    data class LassoGroupPayload(
        val originBounds: Rect2D,
        val strokes: List<RawStrokeData>,
        val shapes: List<ShapeItem> = emptyList(),
        val textBoxes: List<TextBoxItem> = emptyList(),
        val images: List<ImageItem> = emptyList(),
    ) : CanvasClipboardPayload()
}

object CanvasClipboardStore {
    @Volatile
    var current: CanvasClipboardPayload? = null

    fun set(payload: CanvasClipboardPayload?) {
        current = payload
    }

    fun hasContent(): Boolean = current != null
}

/**
 * Deep snapshot of copied pages stored in memory so multi-page Copy/Paste works across notes.
 */
data class CopiedPageRecord(
    val page: PageModel,
    val strokesEncoded: List<Pair<String, ByteArray>>,
    val strokeBounds: List<FloatArray>,
    val strokeMeta: List<Triple<String, Long, String?>>,
    val richElements: PageRichElements,
)

object PageClipboardStore {
    @Volatile
    var sourceNoteId: String? = null

    @Volatile
    var copiedPageIds: List<String> = emptyList()

    fun setPages(noteId: String, pageIds: List<String>) {
        sourceNoteId = noteId
        copiedPageIds = pageIds
    }

    fun clear() {
        sourceNoteId = null
        copiedPageIds = emptyList()
    }

    fun hasPages(): Boolean = sourceNoteId != null && copiedPageIds.isNotEmpty()
}
