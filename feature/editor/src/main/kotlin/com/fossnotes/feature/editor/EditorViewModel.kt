package com.fossnotes.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.AudioStrokeSync
import com.fossnotes.core.model.DocumentSummary
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.NoteContent
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.OutlineEntry
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PenPreset
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.ExportScopeResolver
import com.fossnotes.engine.pdf.NoteExporter
import com.fossnotes.engine.pdf.FossNotesArchivePayload
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

enum class OverviewTab(val label: String) {
    PAGES("Pages"),
    OUTLINES("Outlines"),
    ANNOTATIONS("Annotations"),
    AUDIO("Audio"),
    BOOKMARKS("Bookmarks"),
}

data class SearchHit(
    val pageIndex: Int,
    val pageId: String,
    val source: String,
    val snippet: String,
)

data class PendingSnip(
    val sourceNoteId: String,
    val sourcePageId: String,
    val sourceRect: Rect2D,
    val snippetFilePath: String,
    val bitmap: Bitmap?,
)

data class EditorUiState(
    val isLoading: Boolean = true,
    val noteMeta: NoteMeta? = null,
    val content: NoteContent? = null,
    val pages: List<PageModel> = emptyList(),
    val layers: List<PageLayer> = emptyList(),
    val activeLayerId: String = "",
    val initialStrokesByPage: Map<String, List<RawStrokeData>> = emptyMap(),
    val richElementsByPage: Map<String, PageRichElements> = emptyMap(),
    val outlines: List<OutlineEntry> = emptyList(),
    val audioAttachments: List<AudioAttachment> = emptyList(),
    val documentSummary: DocumentSummary? = null,
    val openTabs: List<NoteMeta> = emptyList(),
    val currentPageIndex: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val selectedStrokeCount: Int = 0,
    val activeTool: ToolKind = ToolKind.FOUNTAIN,
    val activeShapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val activeAnnotationKind: QuoteMarkupKind = QuoteMarkupKind.HIGHLIGHT,
    val activeAnnotationColorArgb: Int = 0x66FFEB3B,
    val presets: List<PenPreset> = emptyList(),
    val settings: EditorSettings = EditorSettings(),
    val loadVersion: Int = 0,
    // View modes
    val readingMode: Boolean = false,
    val focusMode: Boolean = false,
    val rulerVisible: Boolean = false,
    // Split screen & Snip / Bidi-Link
    val splitScreenEnabled: Boolean = false,
    val splitSecondaryNote: NoteMeta? = null,
    val splitSecondaryPages: List<PageModel> = emptyList(),
    val splitSecondaryPageIndex: Int = 0,
    val splitSecondaryRichElements: Map<String, PageRichElements> = emptyMap(),
    val pendingSnip: PendingSnip? = null,
    // PDF text & Study tools
    val currentPageExtractedText: String = "",
    val searchQuery: String = "",
    val searchHits: List<SearchHit> = emptyList(),
    val dictionaryResult: DictionaryResult? = null,
    val translatedText: String = "",
    val isTranslating: Boolean = false,
    // AI Assistant
    val aiLoading: Boolean = false,
    val aiRegionBitmap: Bitmap? = null,
    val aiExtractedText: String = "",
    val aiAnswer: String = "",
    // Audio state
    val isRecordingAudio: Boolean = false,
    val playingAudioId: String? = null,
    val audioPlaybackSpeed: Float = 1.0f,
    // Recognize Page (OCR) modal
    val ocrModalVisible: Boolean = false,
    val ocrModalLoading: Boolean = false,
    val ocrModalText: String = "",
    // Feedback
    val statusMessage: String? = null,
    val pdfBitmapRefreshTick: Int = 0,
) {
    val activePreset: PenPreset?
        get() = presets.firstOrNull { it.toolKind == activeTool }

    val currentPage: PageModel?
        get() = pages.getOrNull(currentPageIndex)
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
    private val preferences: EditorPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val audioEngine = AudioRecorderPlayer(context)

    private var loadedNoteId: String? = null
    private var viewportSaveJob: Job? = null
    private val pdfBitmapLock = Any()
    // Never manually call Bitmap.recycle() on LRU eviction because HWUI RenderThread display lists
    // may still reference a recently drawn page bitmap; NativeAllocationRegistry frees it safely via GC.
    private val pdfBitmapCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > 24
    }
    private val pdfTextCache = ConcurrentHashMap<String, String>()
    private val inFlightPdfPages = ConcurrentHashMap.newKeySet<String>()

    init {
        viewModelScope.launch {
            repository.ensureDefaultPenPresets()
            repository.observePenPresets().collect { presets ->
                _uiState.update { it.copy(presets = presets) }
            }
        }
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            repository.observeRecentNotes().collect { recent ->
                _uiState.update { it.copy(openTabs = recent.take(8)) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        viewportSaveJob?.cancel()
        audioEngine.release()
        synchronized(pdfBitmapLock) {
            pdfBitmapCache.clear()
        }
        inFlightPdfPages.clear()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun loadNote(noteId: String, forceReload: Boolean = false) {
        if (!forceReload && loadedNoteId == noteId && _uiState.value.noteMeta != null) return
        loadedNoteId = noteId
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val bundle = withContext(Dispatchers.IO) {
                repository.loadNoteBundle(noteId)
            }
            if (bundle == null) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }
            val decoded = withContext(Dispatchers.Default) {
                bundle.strokesByPage.mapValues { (pageId, list) ->
                    list.mapNotNull { entity ->
                        runCatching { InkStrokeProtoCodec.decode(pageId, entity.inkStrokeBlob) }.getOrNull()
                    }
                }
            }
            val startIdx = bundle.content.savedPageIndex.coerceIn(0, (bundle.pages.size - 1).coerceAtLeast(0))
            _uiState.update {
                it.copy(
                    isLoading = false,
                    noteMeta = bundle.meta,
                    content = bundle.content,
                    pages = bundle.pages,
                    layers = bundle.layers,
                    activeLayerId = bundle.content.activeLayerId,
                    initialStrokesByPage = decoded,
                    richElementsByPage = bundle.richElementsByPage,
                    outlines = bundle.outlines,
                    audioAttachments = bundle.audioAttachments,
                    documentSummary = bundle.summary,
                    currentPageIndex = startIdx,
                    loadVersion = it.loadVersion + 1,
                )
            }
            if (bundle.meta.isPdfDocument && bundle.meta.pdfFilePath.isNotBlank()) {
                prefetchPdfPage(bundle.meta.pdfFilePath, startIdx)
            }
        }
    }

    fun getPdfPageBitmap(pdfPageIndex: Int): Bitmap? {
        val meta = _uiState.value.noteMeta ?: return null
        if (!meta.isPdfDocument || meta.pdfFilePath.isBlank() || pdfPageIndex < 0) return null
        val key = "${meta.pdfFilePath}#$pdfPageIndex"
        synchronized(pdfBitmapLock) {
            pdfBitmapCache[key]?.let { if (!it.isRecycled) return it }
        }
        prefetchPdfPage(meta.pdfFilePath, pdfPageIndex)
        return null
    }

    private fun prefetchPdfPage(pdfPath: String, pdfPageIndex: Int) {
        val key = "$pdfPath#$pdfPageIndex"
        synchronized(pdfBitmapLock) {
            if (pdfBitmapCache[key]?.isRecycled == false) return
        }
        if (!inFlightPdfPages.add(key)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bmp = PdfDocumentEngine.renderPdfPageBitmap(File(pdfPath), pdfPageIndex, 1300)
                if (bmp != null) {
                    synchronized(pdfBitmapLock) {
                        pdfBitmapCache[key] = bmp
                    }
                    _uiState.update { it.copy(pdfBitmapRefreshTick = it.pdfBitmapRefreshTick + 1) }
                }
                if (!pdfTextCache.containsKey(key)) {
                    val txt = PdfDocumentEngine.extractPageText(context, File(pdfPath), pdfPageIndex)
                    pdfTextCache[key] = txt
                    val current = _uiState.value.currentPage
                    if (current?.pdfPageIndex == pdfPageIndex) {
                        _uiState.update { it.copy(currentPageExtractedText = txt) }
                    }
                }
            } finally {
                inFlightPdfPages.remove(key)
            }
        }
    }

    // Tool & Mode actions
    fun selectTool(tool: ToolKind) = _uiState.update { it.copy(activeTool = tool) }
    fun selectShapeKind(kind: ShapeKind) = _uiState.update { it.copy(activeShapeKind = kind, activeTool = ToolKind.SHAPE) }
    fun selectAnnotationStyle(kind: QuoteMarkupKind, colorArgb: Int) =
        _uiState.update { it.copy(activeAnnotationKind = kind, activeAnnotationColorArgb = colorArgb, activeTool = ToolKind.ANNOTATION) }

    fun toggleReadingMode() = _uiState.update { it.copy(readingMode = !it.readingMode) }
    fun toggleFocusMode() = _uiState.update { it.copy(focusMode = !it.focusMode) }
    fun toggleRuler() = _uiState.update { it.copy(rulerVisible = !it.rulerVisible) }
    fun toggleTabsBar() {
        val next = !_uiState.value.settings.showTabsBar
        viewModelScope.launch { preferences.setShowTabsBar(next) }
    }

    fun toggleNoteLocked() {
        val meta = _uiState.value.noteMeta ?: return
        val next = !meta.isLocked
        _uiState.update { it.copy(noteMeta = meta.copy(isLocked = next), statusMessage = if (next) "Note locked" else "Note unlocked") }
        viewModelScope.launch(Dispatchers.IO) { repository.setNoteLocked(meta.id, next) }
    }

    fun triggerCloudSync() {
        val cfg = _uiState.value.settings
        val msg = if (cfg.cloudSyncEnabled) {
            "Cloud Sync queued for \"${_uiState.value.noteMeta?.title.orEmpty()}\""
        } else {
            "Enable Cloud Sync (Google Drive) in Settings to sync"
        }
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun updateActivePresetColor(colorArgb: Int) {
        val preset = _uiState.value.activePreset ?: return
        val idx = preset.colors.indexOf(colorArgb)
        val updated = if (idx >= 0) preset.copy(colorIndex = idx, customColorArgb = null) else preset.copy(customColorArgb = colorArgb)
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun updateActivePresetWidth(width: Float) {
        val preset = _uiState.value.activePreset ?: return
        val updatedWidths = preset.widths.toMutableList()
        if (preset.widthIndex in updatedWidths.indices) updatedWidths[preset.widthIndex] = width
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(preset.copy(widths = updatedWidths)) }
    }

    fun selectActivePresetWidthIndex(index: Int) {
        val preset = _uiState.value.activePreset ?: return
        if (preset.widths.isEmpty()) return
        val clamped = index.coerceIn(0, preset.widths.lastIndex)
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(preset.copy(widthIndex = clamped)) }
    }

    fun cycleActivePresetWidthIndex() {
        val preset = _uiState.value.activePreset ?: return
        if (preset.widths.isEmpty()) return
        val next = (preset.widthIndex + 1) % preset.widths.size
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(preset.copy(widthIndex = next)) }
    }

    fun showStatusMessage(msg: String) = _uiState.update { it.copy(statusMessage = msg) }
    fun dismissOcrModal() = _uiState.update { it.copy(ocrModalVisible = false, ocrModalLoading = false) }

    fun toggleDarkInversion() = viewModelScope.launch { preferences.setDarkCanvasInversion(!_uiState.value.settings.darkCanvasInversion) }
    fun toggleStylusOnly() = viewModelScope.launch { preferences.setStylusOnly(!_uiState.value.settings.stylusOnlyMode) }
    fun setEraserMode(mode: EraserMode) = viewModelScope.launch { preferences.setEraserMode(mode) }
    fun toggleEraseHighlighterOnly() = viewModelScope.launch { preferences.setEraseHighlighterOnly(!_uiState.value.settings.eraseHighlighterOnly) }
    fun toggleEraseTapeOnly() = viewModelScope.launch { preferences.setEraseTapeOnly(!_uiState.value.settings.eraseTapeOnly) }
    fun setEraserRadius(radius: Float) = viewModelScope.launch { preferences.setEraserRadius(radius) }
    fun toggleHoldToErase() = viewModelScope.launch { preferences.setHoldToErase(!_uiState.value.settings.holdToErase) }
    fun setHoldToEraseSensitivity(v: Float) = viewModelScope.launch { preferences.setHoldToEraseSensitivity(v) }
    fun toggleScribbleToErase() = viewModelScope.launch { preferences.setScribbleToErase(!_uiState.value.settings.scribbleToErase) }

    fun setStrokeLineStyle(style: StrokeLineStyle) = viewModelScope.launch { preferences.setStrokeLineStyle(style) }
    fun setFountainPressureSensitivity(v: Float) = viewModelScope.launch { preferences.setFountainPressureSensitivity(v) }
    fun setFountainInkFlow(v: Float) = viewModelScope.launch { preferences.setFountainInkFlow(v) }
    fun setStrokeStability(v: Float) = viewModelScope.launch { preferences.setStrokeStability(v) }
    fun setCalligraphyNibAngle(deg: Float) = viewModelScope.launch { preferences.setCalligraphyNibAngle(deg) }
    fun setCalligraphyNibWidth(ratio: Float) = viewModelScope.launch { preferences.setCalligraphyNibWidthRatio(ratio) }
    fun setPencilMode(mode: PencilMode) = viewModelScope.launch { preferences.setPencilMode(mode) }
    fun setHighlighterTipStyle(style: HighlighterTipStyle) = viewModelScope.launch { preferences.setHighlighterTipStyle(style) }
    fun toggleHighlighterStraightLine() = viewModelScope.launch { preferences.setHighlighterStraightLine(!_uiState.value.settings.highlighterStraightLine) }
    fun toggleAutoShapeRecognition() = viewModelScope.launch { preferences.setAutoShapeRecognition(!_uiState.value.settings.autoShapeRecognition) }

    fun setLassoMode(mode: LassoMode) = viewModelScope.launch { preferences.setLassoMode(mode) }
    fun toggleLassoIncludeShapes() = viewModelScope.launch { preferences.setLassoIncludeShapes(!_uiState.value.settings.lassoIncludeShapes) }
    fun toggleLassoIncludeTextBoxes() = viewModelScope.launch { preferences.setLassoIncludeTextBoxes(!_uiState.value.settings.lassoIncludeTextBoxes) }
    fun toggleLassoIncludeImages() = viewModelScope.launch { preferences.setLassoIncludeImages(!_uiState.value.settings.lassoIncludeImages) }

    fun setShapeLineStyle(style: StrokeLineStyle) = viewModelScope.launch { preferences.setShapeLineStyle(style) }
    fun toggleShapeFillEnabled() = viewModelScope.launch { preferences.setShapeFillEnabled(!_uiState.value.settings.shapeFillEnabled) }
    fun setShapeStrokeWidth(w: Float) = viewModelScope.launch { preferences.setShapeStrokeWidth(w) }
    fun toggleFavoriteTool(tool: ToolKind) = viewModelScope.launch { preferences.toggleFavoriteTool(tool.name) }

    fun renameNote(title: String) {
        val meta = _uiState.value.noteMeta ?: return
        _uiState.update { it.copy(noteMeta = meta.copy(title = title)) }
        viewModelScope.launch(Dispatchers.IO) { repository.renameNote(meta.id, title) }
    }

    fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = _uiState.update { it.copy(canUndo = canUndo, canRedo = canRedo) }

    fun onCurrentPageChanged(pageIndex: Int) {
        _uiState.update { it.copy(currentPageIndex = pageIndex) }
        val page = _uiState.value.pages.getOrNull(pageIndex) ?: return
        val meta = _uiState.value.noteMeta ?: return
        if (meta.isPdfDocument && page.pdfPageIndex >= 0) {
            val key = "${meta.pdfFilePath}#${page.pdfPageIndex}"
            val cached = pdfTextCache[key]
            if (cached != null) {
                _uiState.update { it.copy(currentPageExtractedText = cached) }
            } else {
                prefetchPdfPage(meta.pdfFilePath, page.pdfPageIndex)
            }
        }
    }

    fun onSelectionChanged(selectedCount: Int) = _uiState.update { it.copy(selectedStrokeCount = selectedCount) }

    fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
        val noteId = _uiState.value.noteMeta?.id ?: return
        viewportSaveJob?.cancel()
        viewportSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            repository.saveViewport(noteId, pageIndex, zoom, offsetX, offsetY)
        }
    }

    fun persistStrokesDelta(delta: MutationDelta) {
        val recordingAudioId = audioEngine.currentAudioId
        val recordingOffsetMs = audioEngine.currentRecordingOffsetMs()
        viewModelScope.launch(Dispatchers.IO) {
            if (delta.deletedIds.isNotEmpty()) repository.deleteStrokes(delta.deletedIds)
            if (delta.upserted.isNotEmpty()) {
                val entities = delta.upserted.map { raw ->
                    val bounds = raw.computeWorldBounds()
                    if (recordingAudioId != null) {
                        repository.recordAudioStrokeSync(AudioStrokeSync(raw.id, recordingAudioId, recordingOffsetMs))
                    }
                    StrokeEntity(
                        id = raw.id,
                        pageId = raw.pageId,
                        layerId = raw.layerId,
                        creationTimeMs = raw.creationTimeMs,
                        inkStrokeBlob = InkStrokeProtoCodec.encode(raw),
                        left = bounds.left,
                        top = bounds.top,
                        right = bounds.right,
                        bottom = bounds.bottom,
                        localTransform = raw.transform.serialize(),
                    )
                }
                repository.upsertStrokes(entities)
            }
        }
    }

    // Rich Elements CRUD
    fun saveTextBox(item: TextBoxItem) {
        updatePageRich(item.pageId) { rich ->
            rich.copy(textBoxes = rich.textBoxes.filterNot { it.id == item.id } + item)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertTextBox(item) }
    }

    fun deleteTextBox(pageId: String, id: String) {
        updatePageRich(pageId) { rich -> rich.copy(textBoxes = rich.textBoxes.filterNot { it.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteTextBox(id) }
    }

    fun saveShape(shape: ShapeItem) {
        updatePageRich(shape.pageId) { rich ->
            rich.copy(shapes = rich.shapes.filterNot { it.id == shape.id } + shape)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertShape(shape) }
    }

    fun deleteShape(shapeId: String) {
        val pageId = _uiState.value.richElementsByPage.entries
            .firstOrNull { (_, rich) -> rich.shapes.any { it.id == shapeId } }?.key
        if (pageId != null) {
            updatePageRich(pageId) { rich -> rich.copy(shapes = rich.shapes.filterNot { it.id == shapeId }) }
        }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteShape(shapeId) }
    }

    fun deleteQuote(quoteId: String) {
        val pageId = _uiState.value.richElementsByPage.entries
            .firstOrNull { (_, rich) -> rich.quotes.any { it.id == quoteId } }?.key
        if (pageId != null) {
            updatePageRich(pageId) { rich -> rich.copy(quotes = rich.quotes.filterNot { it.id == quoteId }) }
        }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteQuote(quoteId) }
    }

    fun clearPageRichElements(pageId: String) {
        _uiState.update { state ->
            val updated = state.richElementsByPage.toMutableMap()
            updated[pageId] = PageRichElements()
            state.copy(richElementsByPage = updated, statusMessage = "Cleared current page")
        }
        viewModelScope.launch(Dispatchers.IO) { repository.clearPageAnnotations(pageId) }
    }

    fun saveTable(table: TableItem) {
        updatePageRich(table.pageId) { rich ->
            rich.copy(tables = rich.tables.filterNot { it.id == table.id } + table)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertTable(table) }
    }

    fun deleteTable(pageId: String, id: String) {
        updatePageRich(pageId) { rich -> rich.copy(tables = rich.tables.filterNot { it.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteTable(id) }
    }

    fun saveQuote(quote: QuoteMarkupItem) {
        updatePageRich(quote.pageId) { rich ->
            rich.copy(quotes = rich.quotes.filterNot { it.id == quote.id } + quote)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertQuote(quote) }
    }

    fun insertSticker(emoji: String) {
        val page = _uiState.value.currentPage ?: return
        val layerId = _uiState.value.activeLayerId
        val item = ImageItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            layerId = layerId,
            x = 220f,
            y = 260f,
            width = 180f,
            height = 180f,
            isSticker = true,
            stickerEmoji = emoji,
            createdAt = System.currentTimeMillis(),
        )
        updatePageRich(page.id) { rich -> rich.copy(images = rich.images + item) }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertImage(item) }
    }

    fun insertImageFromUri(uri: Uri) {
        val page = _uiState.value.currentPage ?: return
        val layerId = _uiState.value.activeLayerId
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "${UUID.randomUUID()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { out -> input.copyTo(out) }
                    }
                    dest
                }.getOrNull()
            } ?: return@launch
            val item = ImageItem(
                id = UUID.randomUUID().toString(),
                pageId = page.id,
                layerId = layerId,
                filePath = file.absolutePath,
                x = 140f,
                y = 180f,
                width = 480f,
                height = 360f,
                createdAt = System.currentTimeMillis(),
            )
            updatePageRich(page.id) { rich -> rich.copy(images = rich.images + item) }
            withContext(Dispatchers.IO) { repository.upsertImage(item) }
        }
    }

    fun insertBitmapAsImage(bitmap: Bitmap, label: String = "Screenshot") {
        val page = _uiState.value.currentPage
        if (page == null) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        val layerId = _uiState.value.activeLayerId
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "shot_${UUID.randomUUID()}.png")
                    FileOutputStream(dest).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 90, out) }
                    dest
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            val item = ImageItem(
                id = UUID.randomUUID().toString(),
                pageId = page.id,
                layerId = layerId,
                filePath = file.absolutePath,
                x = 120f,
                y = 160f,
                width = 420f,
                height = 320f,
                createdAt = System.currentTimeMillis(),
            )
            updatePageRich(page.id) { rich -> rich.copy(images = rich.images + item) }
            withContext(Dispatchers.IO) { repository.upsertImage(item) }
            _uiState.update { it.copy(statusMessage = "$label inserted onto page") }
        }
    }

    private fun updatePageRich(pageId: String, transform: (PageRichElements) -> PageRichElements) {
        _uiState.update { state ->
            val current = state.richElementsByPage[pageId] ?: PageRichElements()
            state.copy(richElementsByPage = state.richElementsByPage + (pageId to transform(current)))
        }
    }

    // Snip & Bidi-Link + Split-Screen
    fun toggleSplitScreen() {
        val next = !_uiState.value.splitScreenEnabled
        _uiState.update { it.copy(splitScreenEnabled = next) }
        if (next && _uiState.value.splitSecondaryNote == null) {
            val other = _uiState.value.openTabs.firstOrNull { it.id != _uiState.value.noteMeta?.id }
                ?: _uiState.value.noteMeta
            if (other != null) loadSplitSecondaryNote(other.id)
        }
    }

    fun loadSplitSecondaryNote(noteId: String) {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) { repository.loadNoteBundle(noteId) } ?: return@launch
            _uiState.update {
                it.copy(
                    splitSecondaryNote = bundle.meta,
                    splitSecondaryPages = bundle.pages,
                    splitSecondaryPageIndex = 0,
                    splitSecondaryRichElements = bundle.richElementsByPage,
                )
            }
        }
    }

    fun setSplitSecondaryPage(index: Int) {
        _uiState.update {
            it.copy(splitSecondaryPageIndex = index.coerceIn(0, (it.splitSecondaryPages.size - 1).coerceAtLeast(0)))
        }
    }

    fun onRegionSnipped(pageId: String, rect: Rect2D, cropped: Bitmap?, isCircleToAsk: Boolean) {
        val noteId = _uiState.value.noteMeta?.id ?: return
        if (isCircleToAsk) {
            startCircleToAsk(cropped)
            return
        }
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                if (cropped == null) return@withContext ""
                val dir = File(context.filesDir, "snips").apply { mkdirs() }
                val f = File(dir, "snip_${UUID.randomUUID()}.png")
                FileOutputStream(f).use { out -> cropped.compress(Bitmap.CompressFormat.PNG, 90, out) }
                f.absolutePath
            }
            _uiState.update {
                it.copy(
                    pendingSnip = PendingSnip(noteId, pageId, rect, path, cropped),
                    statusMessage = "Snip captured — copy or drop into Split-Screen to create Bidi-Link",
                )
            }
        }
    }

    fun clearPendingSnip() = _uiState.update { it.copy(pendingSnip = null) }

    fun dropPendingSnipAsBidiLink(intoSecondarySplit: Boolean) {
        val snip = _uiState.value.pendingSnip ?: return
        val targetNoteId: String
        val targetPageId: String
        val label: String
        if (intoSecondarySplit && _uiState.value.splitSecondaryNote != null) {
            targetNoteId = _uiState.value.splitSecondaryNote!!.id
            targetPageId = _uiState.value.splitSecondaryPages.getOrNull(_uiState.value.splitSecondaryPageIndex)?.id ?: return
            label = "From ${_uiState.value.noteMeta?.title ?: "Note"}"
        } else {
            targetNoteId = _uiState.value.noteMeta?.id ?: return
            targetPageId = _uiState.value.currentPage?.id ?: return
            label = "Snip Link"
        }
        val link = DualLinkItem(
            id = UUID.randomUUID().toString(),
            sourceNoteId = snip.sourceNoteId,
            sourcePageId = snip.sourcePageId,
            sourceRect = snip.sourceRect,
            targetNoteId = targetNoteId,
            targetPageId = targetPageId,
            targetX = 120f,
            targetY = 140f,
            snippetPath = snip.snippetFilePath,
            label = label,
            createdAt = System.currentTimeMillis(),
        )
        viewModelScope.launch(Dispatchers.IO) { repository.upsertDualLink(link) }
        if (targetNoteId == _uiState.value.noteMeta?.id) {
            updatePageRich(targetPageId) { rich -> rich.copy(dualLinks = rich.dualLinks + link) }
        }
        if (targetNoteId == _uiState.value.splitSecondaryNote?.id) {
            _uiState.update { st ->
                val cur = st.splitSecondaryRichElements[targetPageId] ?: PageRichElements()
                st.copy(splitSecondaryRichElements = st.splitSecondaryRichElements + (targetPageId to cur.copy(dualLinks = cur.dualLinks + link)))
            }
        }
        _uiState.update { it.copy(pendingSnip = null, statusMessage = "Bidirectional link created") }
    }

    // OCR, Dictionary, Translation & AI
    fun recognizePageBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.update { it.copy(ocrModalVisible = true, ocrModalLoading = true, ocrModalText = "") }
            val text = PageOcrService.recognizeBitmap(bitmap)
            bitmap.recycle()
            _uiState.update {
                it.copy(
                    ocrModalLoading = false,
                    ocrModalText = text,
                    currentPageExtractedText = text.ifBlank { it.currentPageExtractedText },
                )
            }
        }
    }

    fun insertRecognizedTextAsTextBox(text: String) {
        val page = _uiState.value.currentPage ?: return
        if (text.isBlank()) return
        val tb = TextBoxItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            layerId = _uiState.value.activeLayerId,
            text = text,
            x = 80f,
            y = 80f,
            width = 620f,
            height = 280f,
            backgroundColorArgb = 0xEEFFFDF7.toInt(),
            createdAt = System.currentTimeMillis(),
            modifiedAt = System.currentTimeMillis(),
        )
        saveTextBox(tb)
        _uiState.update { it.copy(statusMessage = "Inserted recognized text") }
    }

    fun duplicateTextBox(item: TextBoxItem): TextBoxItem {
        val now = System.currentTimeMillis()
        val copy = item.copy(
            id = UUID.randomUUID().toString(),
            x = item.x + 28f,
            y = item.y + 28f,
            isLocked = false,
            createdAt = now,
            modifiedAt = now,
        )
        saveTextBox(copy)
        _uiState.update { it.copy(statusMessage = "Text box duplicated") }
        return copy
    }

    fun duplicateTable(table: TableItem): TableItem {
        val copy = table.copy(
            id = UUID.randomUUID().toString(),
            x = table.x + 28f,
            y = table.y + 28f,
            isLocked = false,
            createdAt = System.currentTimeMillis(),
        )
        saveTable(copy)
        _uiState.update { it.copy(statusMessage = "Table duplicated") }
        return copy
    }

    fun updateTableDimensions(table: TableItem, newRows: Int, newCols: Int): TableItem {
        val rCount = newRows.coerceIn(1, 16)
        val cCount = newCols.coerceIn(1, 12)
        val newCells = List(rCount) { r ->
            List(cCount) { c -> table.cells.getOrNull(r)?.getOrNull(c).orEmpty() }
        }
        val rowH = (table.height / table.rows.coerceAtLeast(1)).coerceIn(32f, 120f)
        val colW = (table.width / table.cols.coerceAtLeast(1)).coerceIn(60f, 220f)
        val updated = table.copy(
            rows = rCount,
            cols = cCount,
            cells = newCells,
            width = (colW * cCount).coerceIn(160f, 1100f),
            height = (rowH * rCount).coerceIn(90f, 1200f),
        )
        saveTable(updated)
        return updated
    }

    fun resizeTableToFitContent(table: TableItem): TableItem {
        val maxCellChars = table.cells.flatten().maxOfOrNull { it.length } ?: 0
        val colW = (maxCellChars * 11f + 36f).coerceIn(72f, 200f)
        val rowH = (table.fontSizeSp * 2.5f + 12f).coerceIn(38f, 76f)
        val updated = table.copy(
            width = (colW * table.cols.coerceAtLeast(1)).coerceIn(180f, 960f),
            height = (rowH * table.rows.coerceAtLeast(1)).coerceIn(96f, 960f),
        )
        saveTable(updated)
        _uiState.update { it.copy(statusMessage = "Resized table to fit content") }
        return updated
    }

    fun insertFileAttachment(uri: Uri) {
        val page = _uiState.value.currentPage ?: return
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.startsWith("image/")) {
            insertImageFromUri(uri)
            return
        }
        val fileName = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "Attached File"

        val tb = TextBoxItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            layerId = _uiState.value.activeLayerId,
            text = "📎 $fileName",
            x = 120f,
            y = 140f,
            width = 360f,
            height = 76f,
            fontSizeSp = 15f,
            textColorArgb = 0xFF1A1C1E.toInt(),
            backgroundColorArgb = 0xFFE8F0FE.toInt(),
            createdAt = System.currentTimeMillis(),
            modifiedAt = System.currentTimeMillis(),
        )
        saveTextBox(tb)
        _uiState.update { it.copy(statusMessage = "Attached $fileName") }
    }

    fun batchToggleBookmark(pageIds: Set<String>) {
        for (pid in pageIds) toggleBookmark(pid)
    }

    fun batchDeletePages(pageIds: Set<String>) {
        for (pid in pageIds) {
            if (_uiState.value.pages.size > 1) deletePage(pid)
        }
    }

    fun startCircleToAsk(cropped: Bitmap?) {
        _uiState.update { it.copy(aiRegionBitmap = cropped, aiExtractedText = "", aiAnswer = "", aiLoading = true) }
        viewModelScope.launch {
            val extracted = if (cropped != null) PageOcrService.recognizeBitmap(cropped) else ""
            _uiState.update { it.copy(aiExtractedText = extracted, aiLoading = false) }
        }
    }

    fun runCircleToAskAction(action: String, customQuestion: String = "") {
        val st = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(aiLoading = true) }
            val answer = AiAssistantService.askAboutRegion(
                baseUrl = st.settings.aiBaseUrl,
                apiKey = st.settings.aiApiKey,
                model = st.settings.aiModel,
                action = action,
                extractedText = st.aiExtractedText,
                customQuestion = customQuestion,
                croppedBitmap = st.aiRegionBitmap,
            )
            _uiState.update { it.copy(aiAnswer = answer, aiLoading = false) }
        }
    }

    fun generateDocumentSummary() {
        val st = _uiState.value
        val meta = st.noteMeta ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(aiLoading = true) }
            val combinedText = withContext(Dispatchers.IO) {
                buildString {
                    if (meta.isPdfDocument && meta.pdfFilePath.isNotBlank()) {
                        val map = PdfDocumentEngine.extractAllText(context, File(meta.pdfFilePath))
                        map.forEach { (idx, txt) -> append("Page ${idx + 1}: ").append(txt).append("\n") }
                    }
                    st.richElementsByPage.values.forEach { rich ->
                        rich.textBoxes.forEach { append(it.text).append("\n") }
                        rich.quotes.forEach { if (it.quotedText.isNotBlank()) append(it.quotedText).append("\n") }
                        rich.tables.forEach { t -> t.cells.forEach { row -> append(row.joinToString(" | ")).append("\n") } }
                    }
                }
            }
            val summary = AiAssistantService.generateDocumentSummary(
                noteId = meta.id,
                noteTitle = meta.title,
                documentText = combinedText,
                baseUrl = st.settings.aiBaseUrl,
                apiKey = st.settings.aiApiKey,
                model = st.settings.aiModel,
            )
            withContext(Dispatchers.IO) { repository.saveDocumentSummary(summary) }
            _uiState.update { it.copy(documentSummary = summary, aiLoading = false) }
        }
    }

    fun lookupDictionary(word: String) {
        viewModelScope.launch {
            val res = DictionaryService.lookup(word)
            _uiState.update { it.copy(dictionaryResult = res) }
        }
    }

    fun translateSelection(text: String, targetLangCode: String) {
        viewModelScope.launch {
            preferences.setTranslationTargetLang(targetLangCode)
            _uiState.update { it.copy(isTranslating = true) }
            val out = TranslationService.translate(text, targetLangCode)
            _uiState.update { it.copy(translatedText = out, isTranslating = false) }
        }
    }

    fun searchInDocument(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            _uiState.update { it.copy(searchHits = emptyList()) }
            return
        }
        val st = _uiState.value
        val meta = st.noteMeta ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val hits = ArrayList<SearchHit>()
            st.pages.forEachIndexed { idx, page ->
                val rich = st.richElementsByPage[page.id]
                rich?.textBoxes?.forEach { tb ->
                    if (tb.text.lowercase().contains(q)) {
                        hits.add(SearchHit(idx, page.id, "Text Box", tb.text.take(90)))
                    }
                }
                rich?.quotes?.forEach { quote ->
                    if (quote.quotedText.lowercase().contains(q) || quote.noteComment.lowercase().contains(q)) {
                        hits.add(SearchHit(idx, page.id, "Annotation", (quote.quotedText + " " + quote.noteComment).trim().take(90)))
                    }
                }
                if (meta.isPdfDocument && page.pdfPageIndex >= 0) {
                    val key = "${meta.pdfFilePath}#${page.pdfPageIndex}"
                    val txt = pdfTextCache[key] ?: PdfDocumentEngine.extractPageText(context, File(meta.pdfFilePath), page.pdfPageIndex)
                        .also { pdfTextCache[key] = it }
                    val pos = txt.lowercase().indexOf(q)
                    if (pos >= 0) {
                        val start = (pos - 24).coerceAtLeast(0)
                        val end = (pos + q.length + 50).coerceAtMost(txt.length)
                        hits.add(SearchHit(idx, page.id, "PDF", txt.substring(start, end).replace('\n', ' ')))
                    }
                }
            }
            st.outlines.forEach { o ->
                if (o.title.lowercase().contains(q)) {
                    val idx = st.pages.indexOfFirst { it.id == o.pageId }.coerceAtLeast(0)
                    hits.add(SearchHit(idx, o.pageId, "Outline", o.title))
                }
            }
            _uiState.update { it.copy(searchHits = hits) }
        }
    }

    // Audio Recording & Playback
    fun toggleAudioRecording() {
        val meta = _uiState.value.noteMeta ?: return
        val page = _uiState.value.currentPage ?: return
        if (audioEngine.isRecording) {
            val res = audioEngine.stopRecording()
            _uiState.update { it.copy(isRecordingAudio = false) }
            if (res != null) {
                val (file, durationMs) = res
                val attachment = AudioAttachment(
                    id = file.nameWithoutExtension,
                    noteId = meta.id,
                    pageId = page.id,
                    title = "Recording ${_uiState.value.audioAttachments.size + 1}",
                    filePath = file.absolutePath,
                    durationMs = durationMs,
                    createdAt = System.currentTimeMillis(),
                )
                _uiState.update { it.copy(audioAttachments = listOf(attachment) + it.audioAttachments, statusMessage = "Audio saved (${durationMs / 1000}s)") }
                viewModelScope.launch(Dispatchers.IO) { repository.addAudioAttachment(attachment) }
            }
        } else {
            val id = UUID.randomUUID().toString()
            val started = audioEngine.startRecording(meta.id, id)
            if (started != null) {
                _uiState.update { it.copy(isRecordingAudio = true, statusMessage = "Recording audio… strokes are synced") }
            } else {
                _uiState.update { it.copy(statusMessage = "Microphone permission required to record audio") }
            }
        }
    }

    fun attachAudioFromUri(uri: Uri) {
        val meta = _uiState.value.noteMeta ?: return
        val page = _uiState.value.currentPage ?: return
        viewModelScope.launch {
            val attachment = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "audio/${meta.id}").apply { mkdirs() }
                    val id = UUID.randomUUID().toString()
                    val dest = File(dir, "$id.m4a")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    }
                    AudioAttachment(id, meta.id, page.id, "Attached Audio", dest.absolutePath, 0L, System.currentTimeMillis())
                }.getOrNull()
            } ?: return@launch
            repository.addAudioAttachment(attachment)
            _uiState.update { it.copy(audioAttachments = listOf(attachment) + it.audioAttachments, statusMessage = "Audio attached") }
        }
    }

    fun playOrStopAudio(audio: AudioAttachment) {
        if (_uiState.value.playingAudioId == audio.id) {
            audioEngine.stopPlayback()
            _uiState.update { it.copy(playingAudioId = null) }
        } else {
            _uiState.update { it.copy(playingAudioId = audio.id) }
            audioEngine.play(audio.filePath, speed = _uiState.value.audioPlaybackSpeed) {
                _uiState.update { it.copy(playingAudioId = null) }
            }
        }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val cur = _uiState.value.audioPlaybackSpeed
        val next = speeds[(speeds.indexOf(cur) + 1) % speeds.size]
        audioEngine.setPlaybackSpeed(next)
        _uiState.update { it.copy(audioPlaybackSpeed = next) }
    }

    fun deleteAudio(audio: AudioAttachment) {
        val wasPlaying = _uiState.value.playingAudioId == audio.id
        if (wasPlaying) audioEngine.stopPlayback()
        _uiState.update {
            it.copy(
                audioAttachments = it.audioAttachments.filterNot { a -> a.id == audio.id },
                playingAudioId = if (wasPlaying) null else it.playingAudioId,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAudioAttachment(audio.id)
            runCatching { File(audio.filePath).delete() }
        }
    }

    // Outlines & Bookmarks & Page Actions
    fun addOutlineForCurrentPage(title: String) {
        val meta = _uiState.value.noteMeta ?: return
        val page = _uiState.value.currentPage ?: return
        viewModelScope.launch {
            val entry = withContext(Dispatchers.IO) { repository.addOutline(meta.id, page.id, title) }
            _uiState.update { it.copy(outlines = it.outlines + entry) }
        }
    }

    fun deleteOutline(id: String) {
        _uiState.update { it.copy(outlines = it.outlines.filterNot { o -> o.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteOutline(id) }
    }

    fun toggleBookmark(pageId: String) {
        val page = _uiState.value.pages.firstOrNull { it.id == pageId } ?: return
        val next = !page.bookmarked
        _uiState.update { st ->
            st.copy(pages = st.pages.map { if (it.id == pageId) it.copy(bookmarked = next) else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.setPageBookmarked(pageId, next) }
    }

    fun changePageTemplate(pageId: String, theme: PaperTheme, onUpdated: () -> Unit) {
        _uiState.update { st ->
            st.copy(pages = st.pages.map { if (it.id == pageId) it.copy(paperTheme = theme) else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.updatePageTemplate(pageId, theme) }
        onUpdated()
    }

    fun adjustPageMargins(pageId: String, left: Float, top: Float, right: Float, bottom: Float, onUpdated: () -> Unit) {
        _uiState.update { st ->
            st.copy(
                pages = st.pages.map {
                    if (it.id == pageId) it.copy(marginLeftPx = left, marginTopPx = top, marginRightPx = right, marginBottomPx = bottom) else it
                },
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.updatePageMargins(pageId, left, top, right, bottom) }
        onUpdated()
    }

    fun addPage(onAdded: (Int) -> Unit = {}) {
        val meta = _uiState.value.noteMeta ?: return
        val afterIdx = _uiState.value.currentPageIndex
        val template = _uiState.value.pages.getOrNull(afterIdx)
        viewModelScope.launch {
            val newPage = withContext(Dispatchers.IO) { repository.addPage(meta.id, afterIdx, template) } ?: return@launch
            val updated = _uiState.value.pages.toMutableList()
            val insertIdx = (afterIdx + 1).coerceIn(0, updated.size)
            updated.add(insertIdx, newPage)
            _uiState.update { it.copy(pages = updated, currentPageIndex = insertIdx) }
            onAdded(insertIdx)
        }
    }

    fun duplicatePage(pageId: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.duplicatePage(meta.id, pageId) } ?: return@launch
            val decodedStrokes = withContext(Dispatchers.Default) {
                result.strokes.mapNotNull { entity ->
                    runCatching { InkStrokeProtoCodec.decode(result.page.id, entity.inkStrokeBlob) }.getOrNull()
                }
            }
            _uiState.update { st ->
                val updated = st.pages.toMutableList()
                val idx = updated.indexOfFirst { it.id == pageId }
                updated.add(if (idx >= 0) idx + 1 else updated.size, result.page)
                st.copy(
                    pages = updated,
                    initialStrokesByPage = st.initialStrokesByPage + (result.page.id to decodedStrokes),
                    richElementsByPage = st.richElementsByPage + (result.page.id to result.richElements),
                )
            }
        }
    }

    fun rotatePage(pageId: String, onRotated: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.rotatePage(pageId) }
            _uiState.update { state ->
                state.copy(
                    pages = state.pages.map { p ->
                        if (p.id == pageId) p.copy(rotation = p.rotation.rotatedClockwise()) else p
                    },
                )
            }
            onRotated()
        }
    }

    fun deletePage(pageId: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repository.deletePage(meta.id, pageId) }
            if (!ok) return@launch
            _uiState.update { state ->
                val remaining = state.pages.filter { it.id != pageId }
                state.copy(
                    pages = remaining,
                    currentPageIndex = state.currentPageIndex.coerceIn(0, (remaining.size - 1).coerceAtLeast(0)),
                )
            }
        }
    }

    // Layers
    fun addLayer(name: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            val newLayer = withContext(Dispatchers.IO) { repository.addLayer(meta.id, name) } ?: return@launch
            _uiState.update { it.copy(layers = it.layers + newLayer, activeLayerId = newLayer.id) }
        }
    }

    fun toggleLayerVisibility(layer: PageLayer) {
        val updated = layer.copy(visible = !layer.visible)
        _uiState.update { state -> state.copy(layers = state.layers.map { if (it.id == layer.id) updated else it }) }
        viewModelScope.launch(Dispatchers.IO) { repository.updateLayer(updated) }
    }

    fun renameLayer(layer: PageLayer, name: String) {
        val updated = layer.copy(name = name.trim().ifEmpty { layer.name })
        _uiState.update { state -> state.copy(layers = state.layers.map { if (it.id == layer.id) updated else it }) }
        viewModelScope.launch(Dispatchers.IO) { repository.updateLayer(updated) }
    }

    fun setActiveLayer(layerId: String) {
        val meta = _uiState.value.noteMeta ?: return
        _uiState.update { it.copy(activeLayerId = layerId) }
        viewModelScope.launch(Dispatchers.IO) { repository.setActiveLayer(meta.id, layerId) }
    }

    fun deleteLayer(layerId: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repository.deleteLayer(meta.id, layerId) }
            if (!ok) return@launch
            _uiState.update { state ->
                val remaining = state.layers.filter { it.id != layerId }
                val newActive = if (state.activeLayerId == layerId) remaining.last().id else state.activeLayerId
                val cleanedRich = state.richElementsByPage.mapValues { (_, rich) ->
                    rich.copy(
                        textBoxes = rich.textBoxes.filter { it.layerId != layerId },
                        images = rich.images.filter { it.layerId != layerId },
                        shapes = rich.shapes.filter { it.layerId != layerId },
                        tables = rich.tables.filter { it.layerId != layerId },
                    )
                }
                state.copy(layers = remaining, activeLayerId = newActive, richElementsByPage = cleanedRich)
            }
        }
    }

    // Export
    fun exportDocument(
        options: ExportOptions,
        strokesSnapshot: Map<String, List<RawStrokeData>>,
        bitmapRenderer: (PageModel, Boolean, Boolean, Boolean) -> Bitmap?,
        onExported: (File) -> Unit,
    ) {
        val st = _uiState.value
        val meta = st.noteMeta ?: return
        val content = st.content ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Exporting ${options.format.displayName}…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
                    val safeName = meta.title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "fossnotes" }
                    val resolvedCount = ExportScopeResolver.resolvePageIndices(st.pages.size, st.currentPageIndex, options).size
                    val multiImage = (options.format == com.fossnotes.core.model.ExportFormat.JPEG ||
                        options.format == com.fossnotes.core.model.ExportFormat.PNG) && resolvedCount > 1
                    val ext = if (multiImage) "zip" else options.format.extension
                    val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.$ext")
                    val payload = FossNotesArchivePayload(
                        meta = meta,
                        content = content,
                        pages = st.pages,
                        layers = st.layers,
                        strokesByPage = strokesSnapshot,
                        richElementsByPage = st.richElementsByPage,
                        outlines = st.outlines,
                    )
                    NoteExporter.export(
                        context = context,
                        payload = payload,
                        currentPageIndex = st.currentPageIndex,
                        options = options,
                        outputFile = outFile,
                        pageBitmapProvider = bitmapRenderer,
                    )
                }.getOrNull()
            }
            if (result != null) {
                _uiState.update { it.copy(statusMessage = "Exported ${result.name}") }
                onExported(result)
            } else {
                _uiState.update { it.copy(statusMessage = "Export failed") }
            }
        }
    }

    fun saveThumbnailBitmap(pageId: String, bitmap: Bitmap, isCoverPage: Boolean) {
        val noteId = _uiState.value.noteMeta?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val file = File(dir, "$pageId.png")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 90, out) }
            bitmap.recycle()
            repository.updatePageThumbnail(pageId, file.absolutePath)
            if (isCoverPage) repository.updateNoteThumbnail(noteId, file.absolutePath)
            _uiState.update { state ->
                state.copy(pages = state.pages.map { p -> if (p.id == pageId) p.copy(thumbnailPath = file.absolutePath) else p })
            }
        }
    }
}
