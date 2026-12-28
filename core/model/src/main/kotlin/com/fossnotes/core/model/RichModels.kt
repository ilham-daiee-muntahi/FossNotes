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
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else createdAt
}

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
    val zOrder: Long = 0L,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else createdAt
}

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
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else createdAt
}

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
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else createdAt
}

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
    val zOrder: Long = 0L,
) {
    fun effectiveZOrder(): Long = if (zOrder != 0L) zOrder else createdAt
}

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
enum class AppDisplayTheme(
    val displayName: String,
    val isDarkVariant: Boolean? = null,
) {
    SYSTEM("System", null),
    DARK("Default Dark", true),
    LIGHT("Default Light", false),

    // Popular Dark VS Code Themes
    ONE_DARK_PRO("One Dark Pro", true),
    DRACULA("Dracula", true),
    TOKYO_NIGHT("Tokyo Night", true),
    CATPPUCCIN_MOCHA("Catppuccin Mocha", true),
    GITHUB_DARK("GitHub Dark", true),
    NORD("Nord", true),
    GRUVBOX_DARK("Gruvbox Dark", true),
    MONOKAI_PRO("Monokai Pro", true),
    SOLARIZED_DARK("Solarized Dark", true),
    ROSE_PINE("Rosé Pine", true),

    // Popular Light VS Code Themes
    CATPPUCCIN_LATTE("Catppuccin Latte", false),
    GITHUB_LIGHT("GitHub Light", false),
    SOLARIZED_LIGHT("Solarized Light", false),
    ONE_LIGHT("One Light", false);

    val isDarkOnly: Boolean get() = isDarkVariant == true
    val isLightOnly: Boolean get() = isDarkVariant == false
}

@Serializable
enum class CanvasInversionMode(val displayName: String) {
    OFF("Off"),
    BACKGROUND_ONLY("Background Only"),
    FULL_SMART("Background + Existing Ink"),
}

@Serializable
enum class PdfInversionMode(val displayName: String) {
    FOLLOW_CANVAS("Follow Canvas"),
    OFF("Off"),
    BACKGROUND_ONLY("PDF Background Only"),
    BACKGROUND_AND_ANNOTATIONS("PDF + Existing Ink"),
}

@Serializable
enum class MiniMapPosition(val displayName: String) {
    TOP_LEFT("Top Left"),
    TOP("Top"),
    TOP_RIGHT("Top Right"),
    LEFT("Left"),
    RIGHT("Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM("Bottom"),
    BOTTOM_RIGHT("Bottom Right"),
}

@Serializable
enum class LibrarySortBy(val displayName: String, val shortLabel: String) {
    MODIFIED_DESC("Date Modified (Newest)", "Modified ↓"),
    MODIFIED_ASC("Date Modified (Oldest)", "Modified ↑"),
    CREATED_DESC("Date Created (Newest)", "Created ↓"),
    CREATED_ASC("Date Created (Oldest)", "Created ↑"),
    NAME_ASC("Name (A–Z)", "Name A–Z"),
    NAME_DESC("Name (Z–A)", "Name Z–A"),
    PAGES_DESC("Pages (Most)", "Pages ↓"),
    PAGES_ASC("Pages (Fewest)", "Pages ↑"),
    TYPE_PDF_FIRST("Type (PDFs First)", "PDFs First"),
    TYPE_NOTE_FIRST("Type (Notes First)", "Notes First");

    fun sortNotes(notes: List<NoteMeta>): List<NoteMeta> = when (this) {
        MODIFIED_DESC -> notes.sortedWith(compareByDescending<NoteMeta> { it.modifiedAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        MODIFIED_ASC -> notes.sortedWith(compareBy<NoteMeta> { it.modifiedAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        CREATED_DESC -> notes.sortedWith(compareByDescending<NoteMeta> { it.createdAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        CREATED_ASC -> notes.sortedWith(compareBy<NoteMeta> { it.createdAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        NAME_ASC -> notes.sortedWith(compareBy<NoteMeta, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenByDescending { it.modifiedAt })
        NAME_DESC -> notes.sortedWith(compareByDescending<NoteMeta, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenByDescending { it.modifiedAt })
        PAGES_DESC -> notes.sortedWith(compareByDescending<NoteMeta> { it.totalPagesCount }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        PAGES_ASC -> notes.sortedWith(compareBy<NoteMeta> { it.totalPagesCount }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        TYPE_PDF_FIRST -> notes.sortedWith(compareByDescending<NoteMeta> { it.isPdfDocument }.thenByDescending { it.modifiedAt })
        TYPE_NOTE_FIRST -> notes.sortedWith(compareBy<NoteMeta> { it.isPdfDocument }.thenByDescending { it.modifiedAt })
    }

    fun sortFolders(folders: List<Folder>): List<Folder> = when (this) {
        MODIFIED_DESC -> folders.sortedWith(compareByDescending<Folder> { it.modifiedAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        MODIFIED_ASC -> folders.sortedWith(compareBy<Folder> { it.modifiedAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        CREATED_DESC -> folders.sortedWith(compareByDescending<Folder> { it.createdAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        CREATED_ASC -> folders.sortedWith(compareBy<Folder> { it.createdAt }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        NAME_ASC, TYPE_PDF_FIRST, TYPE_NOTE_FIRST, PAGES_DESC, PAGES_ASC ->
            folders.sortedWith(compareBy<Folder, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenByDescending { it.modifiedAt })
        NAME_DESC -> folders.sortedWith(compareByDescending<Folder, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.thenByDescending { it.modifiedAt })
    }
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

/**
 * Normalized [0..1] word bounding box inside an upright PDF page rect (independent of zoom & margins).
 */
@Serializable
data class PdfWordBox(
    val index: Int,
    val lineIndex: Int,
    val text: String,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
) {
    val normCenterX: Float get() = (normLeft + normRight) * 0.5f
    val normCenterY: Float get() = (normTop + normBottom) * 0.5f

    fun containsExpanded(nx: Float, ny: Float, padX: Float = 0.015f, padY: Float = 0.012f): Boolean =
        nx >= normLeft - padX && nx <= normRight + padX && ny >= normTop - padY && ny <= normBottom + padY
}

/**
 * Normalized [0..1] clickable internal PDF link region pointing to a 0-based PDF page index.
 */
@Serializable
data class PdfInternalLink(
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
    val targetPageIndex: Int,
) {
    fun containsExpanded(nx: Float, ny: Float, pad: Float = 0.012f): Boolean =
        nx >= normLeft - pad && nx <= normRight + pad && ny >= normTop - pad && ny <= normBottom + pad
}

data class PdfPageGeometry(
    val words: List<PdfWordBox> = emptyList(),
    val internalLinks: List<PdfInternalLink> = emptyList(),
)

/**
 * Active user text selection over a PDF page with helpers for merged line rects,
 * full line/sentence expansion, and nearest-word handle dragging.
 */
data class ActivePdfTextSelection(
    val pageId: String,
    val words: List<PdfWordBox>,
    val startIndex: Int,
    val endIndex: Int,
    val isSecondaryPane: Boolean = false,
) {
    val minIndex: Int get() = minOf(startIndex, endIndex).coerceIn(0, (words.size - 1).coerceAtLeast(0))
    val maxIndex: Int get() = maxOf(startIndex, endIndex).coerceIn(0, (words.size - 1).coerceAtLeast(0))

    val selectedWords: List<PdfWordBox>
        get() = if (words.isEmpty()) emptyList() else words.subList(minIndex, maxIndex + 1)

    fun selectedText(): String {
        val list = selectedWords
        if (list.isEmpty()) return ""
        val sb = StringBuilder()
        var prevLine = list.first().lineIndex
        list.forEachIndexed { idx, w ->
            if (idx > 0) {
                sb.append(if (w.lineIndex != prevLine) "\n" else " ")
            }
            sb.append(w.text)
            prevLine = w.lineIndex
        }
        return sb.toString().trim()
    }

    /** Merges adjacent selected words on the same line into clean continuous normalized highlight rectangles. */
    fun mergedLineRectsNormalized(): List<Rect2D> {
        val list = selectedWords
        if (list.isEmpty()) return emptyList()
        val result = ArrayList<Rect2D>()
        var curLine = list.first().lineIndex
        var left = list.first().normLeft
        var top = list.first().normTop
        var right = list.first().normRight
        var bottom = list.first().normBottom
        for (i in 1 until list.size) {
            val w = list[i]
            if (w.lineIndex == curLine) {
                if (w.normLeft < left) left = w.normLeft
                if (w.normTop < top) top = w.normTop
                if (w.normRight > right) right = w.normRight
                if (w.normBottom > bottom) bottom = w.normBottom
            } else {
                result.add(Rect2D(left, top, right, bottom))
                curLine = w.lineIndex
                left = w.normLeft
                top = w.normTop
                right = w.normRight
                bottom = w.normBottom
            }
        }
        result.add(Rect2D(left, top, right, bottom))
        return result
    }

    /** Expands selection to cover the entire visual line(s) spanned by the current selection. */
    fun expandedToLine(): ActivePdfTextSelection {
        if (words.isEmpty()) return this
        val startLine = words[minIndex].lineIndex
        val endLine = words[maxIndex].lineIndex
        var s = minIndex
        while (s > 0 && words[s - 1].lineIndex == startLine) s--
        var e = maxIndex
        while (e < words.lastIndex && words[e + 1].lineIndex == endLine) e++
        return copy(startIndex = s, endIndex = e)
    }

    /** Expands selection to the enclosing sentence (delimited by '.', '!', '?', or '।'). */
    fun expandedToSentence(): ActivePdfTextSelection {
        if (words.isEmpty()) return this
        fun endsSentence(txt: String): Boolean {
            val trimmed = txt.trimEnd('"', '\'', ')', ']', '”', '’')
            return trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?") || trimmed.endsWith("।")
        }
        var s = minIndex
        while (s > 0 && !endsSentence(words[s - 1].text)) s--
        var e = maxIndex
        while (e < words.lastIndex && !endsSentence(words[e].text)) e++
        return copy(startIndex = s, endIndex = e)
    }

    companion object {
        fun findHitWordIndex(words: List<PdfWordBox>, normX: Float, normY: Float): Int {
            if (words.isEmpty()) return -1
            // Exact or slightly padded hit first
            val exact = words.indexOfFirst { it.containsExpanded(normX, normY, padX = 0.012f, padY = 0.010f) }
            if (exact >= 0) return exact
            // Slightly looser hit (helpful for finger taps)
            val loose = words.indexOfFirst { it.containsExpanded(normX, normY, padX = 0.025f, padY = 0.018f) }
            return loose
        }

        fun findNearestWordIndex(words: List<PdfWordBox>, normX: Float, normY: Float): Int {
            if (words.isEmpty()) return -1
            var bestIdx = 0
            var bestScore = Float.MAX_VALUE
            for (i in words.indices) {
                val w = words[i]
                val dx = when {
                    normX < w.normLeft -> w.normLeft - normX
                    normX > w.normRight -> normX - w.normRight
                    else -> 0f
                }
                val dy = when {
                    normY < w.normTop -> w.normTop - normY
                    normY > w.normBottom -> normY - w.normBottom
                    else -> 0f
                }
                // Weight vertical line distance heavier than horizontal so dragging along a line stays locked to that line
                val score = dx * dx + (dy * 3.5f) * (dy * 3.5f)
                if (score < bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }
            return bestIdx
        }
    }
}

