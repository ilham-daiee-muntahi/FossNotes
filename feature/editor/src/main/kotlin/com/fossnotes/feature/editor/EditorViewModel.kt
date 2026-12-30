package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.sync.CloudSyncManager
import com.fossnotes.core.model.ActivePdfTextSelection
import com.fossnotes.core.model.AiChatMessage
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.AudioStrokeSync
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.CustomSticker
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.DocumentSummary
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.PdfPageGeometry
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.FavoriteBrushPreset
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.LaserMode
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.NoteContent
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.OutlineEntry
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.core.model.PenPreset
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.canvas.PdfZoomTile
import com.fossnotes.engine.canvas.RichElementPainter
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.ExportScopeResolver
import com.fossnotes.engine.pdf.NoteExporter
import com.fossnotes.engine.pdf.FossNotesArchivePayload
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

enum class SplitOrientation {
    HORIZONTAL,
    VERTICAL,
}

data class PendingImportedFile(
    val localFile: File,
    val displayName: String,
    val mimeType: String,
    val isPdf: Boolean,
    val pdfPageCount: Int,
)

data class EditorUiState(
    val isLoading: Boolean = true,
    val noteMeta: NoteMeta? = null,
    val content: NoteContent? = null,
    val pages: List<PageModel> = emptyList(),
    val trashedPages: List<PageModel> = emptyList(),
    val layers: List<PageLayer> = emptyList(),
    val activeLayerId: String = "",
    val initialStrokesByPage: Map<String, List<RawStrokeData>> = emptyMap(),
    val richElementsByPage: Map<String, PageRichElements> = emptyMap(),
    val outlines: List<OutlineEntry> = emptyList(),
    val outlineGenerating: Boolean = false,
    val audioAttachments: List<AudioAttachment> = emptyList(),
    val documentSummary: DocumentSummary? = null,
    val openTabs: List<NoteMeta> = emptyList(),
    val allActiveNotes: List<NoteMeta> = emptyList(),
    val currentPageIndex: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val selectedStrokeCount: Int = 0,
    val activeTool: ToolKind = ToolKind.FOUNTAIN,
    val activeShapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val activeAnnotationKind: QuoteMarkupKind = QuoteMarkupKind.HIGHLIGHT,
    val activeAnnotationColorArgb: Int = 0x66FFEB3B,
    val presets: List<PenPreset> = emptyList(),
    val favoritePresets: List<FavoriteBrushPreset> = emptyList(),
    val customStickers: List<CustomSticker> = emptyList(),
    val settings: EditorSettings = EditorSettings(),
    val loadVersion: Int = 0,
    // View modes
    val readingMode: Boolean = false,
    val focusMode: Boolean = false,
    val rulerVisible: Boolean = false,
    // Split screen & Snip / Bidi-Link
    val splitScreenEnabled: Boolean = false,
    val splitOrientation: SplitOrientation = SplitOrientation.HORIZONTAL,
    val splitDividerFraction: Float = 0.5f,
    val splitSecondaryLoading: Boolean = false,
    val splitSecondaryNote: NoteMeta? = null,
    val splitSecondaryContent: NoteContent? = null,
    val splitSecondaryPages: List<PageModel> = emptyList(),
    val splitSecondaryLayers: List<PageLayer> = emptyList(),
    val splitSecondaryStrokesByPage: Map<String, List<RawStrokeData>> = emptyMap(),
    val splitSecondaryPageIndex: Int = 0,
    val splitSecondaryRichElements: Map<String, PageRichElements> = emptyMap(),
    val pendingSnip: PendingSnip? = null,
    val pendingImportedFile: PendingImportedFile? = null,
    val pendingPdfPagePicker: PendingImportedFile? = null,
    // PDF text & Study tools
    val currentPageExtractedText: String = "",
    val activePdfTextSelection: ActivePdfTextSelection? = null,
    val linkBackJumpPageIndex: Int? = null,
    val searchQuery: String = "",
    val searchHits: List<SearchHit> = emptyList(),
    val dictionaryResult: DictionaryResult? = null,
    val translatedText: String = "",
    val isTranslating: Boolean = false,
    // AI Assistant & Persisted Multi-Turn Chat
    val aiLoading: Boolean = false,
    val aiRegionBitmap: Bitmap? = null,
    val aiExtractedText: String = "",
    val aiAnswer: String = "",
    val aiChatMessages: List<AiChatMessage> = emptyList(),
    val aiPendingContextLabel: String = "",
    val aiPendingContextText: String = "",
    val aiChatSending: Boolean = false,
    // Audio state & Ink-Sync Replay
    val isRecordingAudio: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val playingAudioId: String? = null,
    val audioPaused: Boolean = false,
    val audioPositionMs: Long = 0L,
    val audioDurationMs: Long = 0L,
    val audioPlaybackSpeed: Float = 1.0f,
    val activeAudioSyncMap: Map<String, Long> = emptyMap(),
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

    val playingAudio: AudioAttachment?
        get() = playingAudioId?.let { id -> audioAttachments.firstOrNull { it.id == id } }
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
    private val preferences: EditorPreferences,
    private val cloudSyncManager: CloudSyncManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val audioEngine = AudioRecorderPlayer(context)

    // Non-cancelling background scope for exit thumbnail persistence so back navigation never drops saves
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var loadedNoteId: String? = null
    private var viewportSaveJob: Job? = null
    private var trashedPagesJob: Job? = null
    private var aiChatJob: Job? = null
    private var audioTickerJob: Job? = null
    private var zoomTileJob: Job? = null
    private var secondaryZoomTileJob: Job? = null
    private var searchJob: Job? = null
    private val closedTabIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var latestRecentNotes: List<NoteMeta> = emptyList()
    private val pdfBitmapLock = Any()
    private val maxPdfBitmapCacheBytes = 48L * 1024L * 1024L
    private var currentPdfBitmapCacheBytes = 0L
    // Never manually call Bitmap.recycle() on LRU eviction because HWUI RenderThread display lists
    // may still reference a recently drawn page bitmap; NativeAllocationRegistry frees it safely via GC.
    private val pdfBitmapCache = LinkedHashMap<String, Bitmap>(24, 0.75f, true)
    private val pdfZoomTileCache = LinkedHashMap<String, PdfZoomTile>(8, 0.75f, true)
    private val pdfGeometryCache = LinkedHashMap<String, PdfPageGeometry>(16, 0.75f, true)
    private val inFlightGeometryPages = ConcurrentHashMap.newKeySet<String>()
    private val pdfTextCache = ConcurrentHashMap<String, String>()
    private val inFlightPdfPages = ConcurrentHashMap.newKeySet<String>()

    private fun computeOpenTabs(recent: List<NoteMeta>): List<NoteMeta> {
        val visible = recent.filterNot { it.id in closedTabIds }.take(10).toMutableList()
        val activeMeta = _uiState.value.noteMeta
        if (activeMeta != null && activeMeta.id !in closedTabIds && visible.none { it.id == activeMeta.id }) {
            visible.add(0, activeMeta)
        }
        return visible
    }

    private fun putPdfBitmapLocked(key: String, bmp: Bitmap) {
        pdfBitmapCache.remove(key)?.let { old ->
            currentPdfBitmapCacheBytes = (currentPdfBitmapCacheBytes - old.allocationByteCount.toLong()).coerceAtLeast(0L)
        }
        pdfBitmapCache[key] = bmp
        currentPdfBitmapCacheBytes += bmp.allocationByteCount.toLong()
        val it = pdfBitmapCache.entries.iterator()
        while (currentPdfBitmapCacheBytes > maxPdfBitmapCacheBytes && pdfBitmapCache.size > 2 && it.hasNext()) {
            val eldest = it.next()
            if (eldest.key == key) continue
            currentPdfBitmapCacheBytes = (currentPdfBitmapCacheBytes - eldest.value.allocationByteCount.toLong()).coerceAtLeast(0L)
            it.remove()
        }
    }

    private fun clearPdfCaches() {
        zoomTileJob?.cancel()
        zoomTileJob = null
        secondaryZoomTileJob?.cancel()
        secondaryZoomTileJob = null
        synchronized(pdfBitmapLock) {
            pdfBitmapCache.clear()
            currentPdfBitmapCacheBytes = 0L
            pdfZoomTileCache.clear()
            pdfGeometryCache.clear()
        }
        inFlightGeometryPages.clear()
        pdfTextCache.clear()
        inFlightPdfPages.clear()
    }

    init {
        viewModelScope.launch {
            repository.ensureDefaultPenPresets()
            repository.observePenPresets().collect { presets ->
                _uiState.update { it.copy(presets = presets) }
            }
        }
        viewModelScope.launch {
            repository.observeFavoriteBrushes().collect { favs ->
                _uiState.update { it.copy(favoritePresets = favs) }
            }
        }
        viewModelScope.launch {
            repository.observeCustomStickers().collect { stickers ->
                _uiState.update { it.copy(customStickers = stickers) }
            }
        }
        viewModelScope.launch {
            preferences.settingsFlow.collect { settings ->
                _uiState.update {
                    it.copy(
                        settings = settings,
                        audioPlaybackSpeed = settings.audioPlaybackSpeed,
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.observeRecentNotes().collect { recent ->
                latestRecentNotes = recent
                _uiState.update { it.copy(openTabs = computeOpenTabs(recent)) }
            }
        }
        viewModelScope.launch {
            repository.observeAllActiveNotes().collect { notes ->
                _uiState.update { it.copy(allActiveNotes = notes) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        viewportSaveJob?.cancel()
        secondaryViewportSaveJob?.cancel()
        trashedPagesJob?.cancel()
        aiChatJob?.cancel()
        audioTickerJob?.cancel()
        zoomTileJob?.cancel()
        searchJob?.cancel()
        audioEngine.release()
        clearPdfCaches()
        PdfDocumentEngine.closeAllRenderers()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun isNoteLocked(noteId: String): Boolean =
        _uiState.value.allActiveNotes.firstOrNull { it.id == noteId }?.isLocked == true ||
            _uiState.value.openTabs.firstOrNull { it.id == noteId }?.isLocked == true

    fun closeTab(
        tabNoteId: String,
        onSwitchToNote: (NoteMeta) -> Unit,
        onNoTabsRemaining: () -> Unit,
    ) {
        val st = _uiState.value
        val currentTabs = st.openTabs
        val closedIndex = currentTabs.indexOfFirst { it.id == tabNoteId }
        closedTabIds.add(tabNoteId)
        val remaining = currentTabs.filterNot { it.id == tabNoteId }

        val closedWasPrimary = st.noteMeta?.id == tabNoteId
        val closedWasSecondary = st.splitScreenEnabled && st.splitSecondaryNote?.id == tabNoteId
        val nextPrimary = if (closedWasPrimary && remaining.isNotEmpty()) {
            val targetIdx = closedIndex.coerceAtLeast(0).coerceAtMost(remaining.lastIndex)
            remaining[targetIdx]
        } else {
            null
        }

        _uiState.update { cur ->
            var nextState = cur.copy(openTabs = remaining)
            if (closedWasSecondary) {
                nextState = nextState.copy(
                    splitScreenEnabled = false,
                    splitSecondaryNote = null,
                    splitSecondaryContent = null,
                    splitSecondaryPages = emptyList(),
                    splitSecondaryLayers = emptyList(),
                    splitSecondaryStrokesByPage = emptyMap(),
                    splitSecondaryRichElements = emptyMap(),
                    splitSecondaryPageIndex = 0,
                )
            }
            nextState
        }

        if (closedWasPrimary) {
            if (nextPrimary != null) {
                onSwitchToNote(nextPrimary)
            } else {
                onNoTabsRemaining()
            }
        }
    }

    fun loadNote(noteId: String, forceReload: Boolean = false) {
        closedTabIds.remove(noteId)
        if (!forceReload && loadedNoteId == noteId && _uiState.value.noteMeta != null) {
            _uiState.update { it.copy(openTabs = computeOpenTabs(latestRecentNotes)) }
            return
        }
        // Clean up active audio & previous note's PDF bitmap cache when switching notes
        if (loadedNoteId != null && loadedNoteId != noteId) {
            audioTickerJob?.cancel()
            audioEngine.stopPlayback()
            if (audioEngine.isRecording) audioEngine.stopRecording()
            if (!_uiState.value.splitScreenEnabled) {
                clearPdfCaches()
            } else {
                zoomTileJob?.cancel()
                zoomTileJob = null
            }
            _uiState.update {
                it.copy(
                    playingAudioId = null,
                    audioPaused = false,
                    audioPositionMs = 0L,
                    audioDurationMs = 0L,
                    activeAudioSyncMap = emptyMap(),
                    isRecordingAudio = false,
                    recordingElapsedMs = 0L,
                    currentPageExtractedText = "",
                    aiRegionBitmap = null,
                    aiExtractedText = "",
                    aiPendingContextLabel = "",
                    aiPendingContextText = "",
                    aiAnswer = "",
                )
            }
        }
        loadedNoteId = noteId
        trashedPagesJob?.cancel()
        trashedPagesJob = viewModelScope.launch {
            repository.observeTrashedPagesForNote(noteId).collect { trashed ->
                _uiState.update { it.copy(trashedPages = trashed) }
            }
        }
        aiChatJob?.cancel()
        aiChatJob = viewModelScope.launch {
            repository.observeAiChatMessages(noteId).collect { msgs ->
                _uiState.update { it.copy(aiChatMessages = msgs) }
            }
        }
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
                val updatedTabs = if (it.openTabs.any { t -> t.id == bundle.meta.id }) {
                    it.openTabs
                } else {
                    (listOf(bundle.meta) + it.openTabs).take(10)
                }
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
                    openTabs = updatedTabs,
                    currentPageIndex = startIdx,
                    activePdfTextSelection = null,
                    linkBackJumpPageIndex = null,
                    loadVersion = it.loadVersion + 1,
                )
            }
            val startPage = bundle.pages.getOrNull(startIdx)
            val startPdfPath = startPage?.resolvedPdfPath(bundle.meta.pdfFilePath).orEmpty()
            if (startPage != null && startPdfPath.isNotBlank() && startPage.pdfPageIndex >= 0) {
                prefetchPdfPage(startPdfPath, startPage.pdfPageIndex)
                // Warm next page in background for smooth initial scroll
                val nextPage = bundle.pages.getOrNull(startIdx + 1)
                val nextPath = nextPage?.resolvedPdfPath(bundle.meta.pdfFilePath).orEmpty()
                if (nextPage != null && nextPath.isNotBlank() && nextPage.pdfPageIndex >= 0) {
                    prefetchPdfPage(nextPath, nextPage.pdfPageIndex)
                }
            }
        }
    }

    fun getPdfPageBitmap(pdfPageIndex: Int, fallbackPdfPath: String? = null): Bitmap? {
        val pdfPath = fallbackPdfPath ?: _uiState.value.noteMeta?.takeIf { it.isPdfDocument }?.pdfFilePath.orEmpty()
        if (pdfPath.isBlank() || pdfPageIndex < 0) return null
        val key = "$pdfPath#$pdfPageIndex"
        synchronized(pdfBitmapLock) {
            pdfBitmapCache[key]?.let { if (!it.isRecycled) return it }
        }
        prefetchPdfPage(pdfPath, pdfPageIndex)
        return null
    }

    fun getPdfPageBitmapForPage(page: PageModel, fallbackPdfPath: String? = null): Bitmap? {
        val basePath = fallbackPdfPath ?: _uiState.value.noteMeta?.pdfFilePath.orEmpty()
        val path = page.resolvedPdfPath(basePath)
        if (path.isBlank() || page.pdfPageIndex < 0) return null
        val key = "$path#${page.pdfPageIndex}"
        synchronized(pdfBitmapLock) {
            pdfBitmapCache[key]?.let { if (!it.isRecycled) return it }
        }
        prefetchPdfPage(path, page.pdfPageIndex)
        return null
    }

    fun getPdfZoomTileForPage(page: PageModel): PdfZoomTile? {
        if (page.pdfPageIndex < 0) return null
        synchronized(pdfBitmapLock) {
            return pdfZoomTileCache[page.id]?.takeIf { !it.bitmap.isRecycled && it.pdfPageIndex == page.pdfPageIndex }
        }
    }

    fun requestPdfZoomTile(
        page: PageModel,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        tileWidthPx: Int,
        tileHeightPx: Int,
        zoom: Float,
        fallbackPdfPath: String? = null,
        isSecondary: Boolean = false,
    ) {
        val basePath = fallbackPdfPath ?: _uiState.value.noteMeta?.pdfFilePath.orEmpty()
        val path = page.resolvedPdfPath(basePath)
        if (path.isBlank() || page.pdfPageIndex < 0) return
        val job = viewModelScope.launch(Dispatchers.IO) {
            val bmp = PdfDocumentEngine.renderPdfViewportTile(
                pdfFile = File(path),
                pageIndex = page.pdfPageIndex,
                normLeft = normLeft,
                normTop = normTop,
                normRight = normRight,
                normBottom = normBottom,
                tileWidthPx = tileWidthPx,
                tileHeightPx = tileHeightPx,
            ) ?: return@launch
            val tile = PdfZoomTile(
                pageId = page.id,
                pdfPageIndex = page.pdfPageIndex,
                normLeft = normLeft,
                normTop = normTop,
                normRight = normRight,
                normBottom = normBottom,
                zoomLevel = zoom,
                bitmap = bmp,
            )
            synchronized(pdfBitmapLock) {
                pdfZoomTileCache[page.id] = tile
                while (pdfZoomTileCache.size > 4) {
                    val eldestKey = pdfZoomTileCache.entries.firstOrNull()?.key ?: break
                    if (eldestKey == page.id) break
                    pdfZoomTileCache.remove(eldestKey)
                }
            }
            _uiState.update { it.copy(pdfBitmapRefreshTick = it.pdfBitmapRefreshTick + 1) }
        }
        if (isSecondary) {
            secondaryZoomTileJob?.cancel()
            secondaryZoomTileJob = job
        } else {
            zoomTileJob?.cancel()
            zoomTileJob = job
        }
    }

    /** Synchronous PDF page bitmap fetch for background export workers (never returns null for uncached PDF pages). */
    fun getPdfPageBitmapSync(page: PageModel): Bitmap? {
        val meta = _uiState.value.noteMeta ?: return null
        val path = page.resolvedPdfPath(meta.pdfFilePath)
        if (path.isBlank() || page.pdfPageIndex < 0) return null
        val key = "$path#${page.pdfPageIndex}"
        synchronized(pdfBitmapLock) {
            pdfBitmapCache[key]?.let { if (!it.isRecycled) return it }
        }
        val rendered = PdfDocumentEngine.renderPdfPageBitmap(File(path), page.pdfPageIndex, 1500)
        if (rendered != null) {
            synchronized(pdfBitmapLock) {
                putPdfBitmapLocked(key, rendered)
            }
        }
        return rendered
    }

    /**
     * Renders only the lightweight RGB_565 base PDF bitmap via pooled native PdfRenderer.
     * Does NOT invoke PDFBox text extraction on scroll (text is extracted strictly on demand
     * for Word Study / Search / AI Context, preventing OOM crashes on large PDFs).
     */
    private fun prefetchPdfPage(pdfPath: String, pdfPageIndex: Int) {
        val key = "$pdfPath#$pdfPageIndex"
        synchronized(pdfBitmapLock) {
            if (pdfBitmapCache[key]?.isRecycled == false) return
        }
        if (!inFlightPdfPages.add(key)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val bmp = PdfDocumentEngine.renderPdfPageBitmap(File(pdfPath), pdfPageIndex, 1280)
                if (bmp != null) {
                    synchronized(pdfBitmapLock) {
                        putPdfBitmapLocked(key, bmp)
                    }
                    _uiState.update { it.copy(pdfBitmapRefreshTick = it.pdfBitmapRefreshTick + 1) }
                }
            } finally {
                inFlightPdfPages.remove(key)
            }
        }
    }

    /**
     * Lazily extracts embedded PDF text for the current page only when explicitly needed
     * (Word Study dialog or AI Page Context), using temp-file-backed PDFBox.
     */
    fun ensureCurrentPageTextExtracted(onReady: ((String) -> Unit)? = null) {
        val st = _uiState.value
        val page = st.currentPage ?: return
        val meta = st.noteMeta ?: return
        val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
        if (pdfPath.isBlank() || page.pdfPageIndex < 0) {
            val richText = st.richElementsByPage[page.id]?.textBoxes
                ?.filter { it.attachmentFilePath.isBlank() }
                ?.joinToString("\n") { it.text }
                .orEmpty()
            onReady?.invoke(richText)
            return
        }
        val key = "$pdfPath#${page.pdfPageIndex}"
        val cached = pdfTextCache[key]
        if (cached != null) {
            _uiState.update { it.copy(currentPageExtractedText = cached) }
            onReady?.invoke(cached)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val txt = PdfDocumentEngine.extractPageText(context, File(pdfPath), page.pdfPageIndex)
            pdfTextCache[key] = txt
            if (_uiState.value.currentPage?.id == page.id) {
                _uiState.update { it.copy(currentPageExtractedText = txt) }
            }
            withContext(Dispatchers.Main) {
                onReady?.invoke(txt)
            }
        }
    }

    // Tool & Mode actions
    private var lastToolBeforeEraser: ToolKind = ToolKind.FOUNTAIN
    private var lastInkTool: ToolKind = ToolKind.FOUNTAIN

    fun selectTool(tool: ToolKind) {
        val prev = _uiState.value.activeTool
        if (tool == ToolKind.ERASER && prev != ToolKind.ERASER) {
            lastToolBeforeEraser = if (
                prev.isInkTool || prev == ToolKind.SHAPE || prev == ToolKind.ANNOTATION || prev == ToolKind.STUDY_TAPE
            ) {
                prev
            } else {
                lastInkTool
            }
        }
        if (tool.isInkTool || tool == ToolKind.SHAPE) {
            lastInkTool = tool
        }
        DebugTraceLogger.log("Editor", "selectTool", "$prev -> $tool")
        _uiState.update { it.copy(activeTool = tool) }
    }

    fun onEraserGestureFinished() {
        val st = _uiState.value
        if (st.activeTool != ToolKind.ERASER || !st.settings.eraserAutoReturn) return
        val returnTool = if (lastToolBeforeEraser == ToolKind.ERASER) ToolKind.FOUNTAIN else lastToolBeforeEraser
        DebugTraceLogger.log("Editor", "eraserAutoReturn", "ERASER -> $returnTool")
        _uiState.update { it.copy(activeTool = returnTool) }
    }

    fun selectShapeKind(kind: ShapeKind) {
        lastInkTool = ToolKind.SHAPE
        DebugTraceLogger.log("Editor", "selectShapeKind", kind.name)
        _uiState.update { it.copy(activeShapeKind = kind, activeTool = ToolKind.SHAPE) }
    }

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
        if (!cfg.isCloudSyncReady) {
            _uiState.update { it.copy(statusMessage = "Connect Google Drive or a Sync Folder in Settings first") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Syncing with Google Drive...") }
            val result = cloudSyncManager.syncNow()
            _uiState.update { it.copy(statusMessage = result.summary) }
            if (result.success && result.downloadedCount > 0) {
                loadedNoteId?.let { loadNote(it, forceReload = true) }
            }
        }
    }

    fun updateActivePresetColor(colorArgb: Int) {
        val st = _uiState.value
        if (st.activeTool == ToolKind.STUDY_TAPE) {
            setStudyTapeColor(colorArgb)
            return
        }
        val preset = st.activePreset ?: return
        val idx = preset.colors.indexOf(colorArgb)
        val updated = if (idx >= 0) {
            preset.copy(colorIndex = idx, customColorArgb = null)
        } else {
            preset.copy(customColorArgb = colorArgb)
        }
        DebugTraceLogger.log("Editor", "updateActivePresetColor", "tool=${preset.toolKind} color=#%08X".format(colorArgb))
        _uiState.update { cur ->
            cur.copy(presets = cur.presets.map { if (it.id == updated.id) updated else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun setStudyTapeColor(colorArgb: Int) {
        DebugTraceLogger.log("Editor", "setStudyTapeColor", "color=#%08X".format(colorArgb))
        _uiState.update { cur ->
            cur.copy(settings = cur.settings.copy(studyTapeColorArgb = colorArgb))
        }
        viewModelScope.launch { preferences.setStudyTapeColor(colorArgb) }
    }

    fun updateQuickColorSlot(
        isHighlighter: Boolean,
        slotIndex: Int,
        colorArgb: Int,
        currentSlots: List<Int>,
    ) {
        val slots = currentSlots.take(4).toMutableList()
        while (slots.size < 4) {
            slots.add(if (isHighlighter) 0x66FFEB3B else 0xFF000000.toInt())
        }
        val safeIdx = slotIndex.coerceIn(0, 3)
        slots[safeIdx] = colorArgb
        DebugTraceLogger.log("Editor", "updateQuickColorSlot", "hl=$isHighlighter idx=$safeIdx color=#%08X".format(colorArgb))
        _uiState.update { cur ->
            val nextSettings = if (isHighlighter) {
                cur.settings.copy(quickHighlighterColors = slots)
            } else {
                cur.settings.copy(quickPenColors = slots)
            }
            cur.copy(settings = nextSettings)
        }
        viewModelScope.launch {
            if (isHighlighter) {
                preferences.setQuickHighlighterColors(slots)
            } else {
                preferences.setQuickPenColors(slots)
            }
        }
        selectQuickColor(colorArgb)
    }

    fun resetQuickColors(isHighlighter: Boolean) {
        _uiState.update { cur ->
            val nextSettings = if (isHighlighter) {
                cur.settings.copy(quickHighlighterColors = emptyList())
            } else {
                cur.settings.copy(quickPenColors = emptyList())
            }
            cur.copy(settings = nextSettings, statusMessage = "Quick colors reset to defaults")
        }
        viewModelScope.launch {
            if (isHighlighter) {
                preferences.setQuickHighlighterColors(emptyList())
            } else {
                preferences.setQuickPenColors(emptyList())
            }
        }
    }

    fun setAiConfig(baseUrl: String, apiKey: String, model: String) {
        val cleanUrl = baseUrl.trim().ifBlank { "https://api.openai.com/v1" }
        val cleanKey = apiKey.trim()
        val cleanModel = model.trim().ifBlank { "gpt-4o-mini" }
        _uiState.update { cur ->
            cur.copy(
                settings = cur.settings.copy(
                    aiBaseUrl = cleanUrl,
                    aiApiKey = cleanKey,
                    aiModel = cleanModel,
                ),
                statusMessage = "AI provider settings saved",
            )
        }
        viewModelScope.launch {
            preferences.setAiConfig(cleanUrl, cleanKey, cleanModel)
        }
    }

    fun onStylusButtonTrigger(action: StylusButtonAction) {
        val st = _uiState.value
        DebugTraceLogger.log("Editor", "onStylusButtonTrigger", action.name)
        when (action) {
            StylusButtonAction.TOGGLE_ERASER -> {
                if (st.activeTool == ToolKind.ERASER) {
                    val back = if (lastToolBeforeEraser == ToolKind.ERASER) ToolKind.FOUNTAIN else lastToolBeforeEraser
                    selectTool(back)
                } else {
                    selectTool(ToolKind.ERASER)
                }
            }
            StylusButtonAction.COLOR_CYCLE -> {
                val isHl = st.activeTool == ToolKind.HIGHLIGHTER
                val slots = if (isHl) {
                    st.settings.quickHighlighterColors.takeIf { it.size == 4 }
                        ?: listOf(0x66FFEB3B, 0x664CAF50, 0x66FF80AB, 0x6640C4FF)
                } else {
                    st.settings.quickPenColors.takeIf { it.size == 4 }
                        ?: listOf(0xFF000000.toInt(), 0xFF3E7BFA.toInt(), 0xFFE53935.toInt(), 0xFF43A047.toInt())
                }
                val curColor = st.activePreset?.activeColorArgb ?: slots.first()
                val curIdx = slots.indexOfFirst {
                    if (isHl) it == curColor else (it and 0x00FFFFFF) == (curColor and 0x00FFFFFF)
                }
                val nextColor = slots[(curIdx + 1) % slots.size]
                selectQuickColor(nextColor)
            }
            else -> Unit
        }
    }

    /**
     * Handles tapping one of the 4 quick color dots in the Pen Box toolbar.
     * Applies the color optimistically and persists it, automatically switching back
     * to the last ink tool if an eraser/lasso/non-color tool was active.
     */
    fun selectQuickColor(colorArgb: Int) {
        val st = _uiState.value
        DebugTraceLogger.log("Editor", "selectQuickColor", "tool=${st.activeTool} color=#%08X".format(colorArgb))
        when (st.activeTool) {
            ToolKind.LASER -> {
                _uiState.update { cur -> cur.copy(settings = cur.settings.copy(laserColorArgb = colorArgb)) }
                setLaserColor(colorArgb)
                return
            }
            ToolKind.STUDY_TAPE -> {
                val curAlpha = android.graphics.Color.alpha(st.settings.studyTapeColorArgb)
                val targetColor = if (android.graphics.Color.alpha(colorArgb) < 255) {
                    colorArgb
                } else {
                    (colorArgb and 0x00FFFFFF) or (curAlpha shl 24)
                }
                setStudyTapeColor(targetColor)
                return
            }
            ToolKind.ANNOTATION -> {
                selectAnnotationStyle(st.activeAnnotationKind, colorArgb)
                return
            }
            else -> Unit
        }
        val targetTool = if (st.activePreset != null) {
            st.activeTool
        } else {
            lastInkTool.takeIf { tk -> st.presets.any { it.toolKind == tk } }
                ?: ToolKind.FOUNTAIN
        }
        val targetPreset = st.presets.firstOrNull { it.toolKind == targetTool }
            ?: PenPreset(
                id = "preset_${targetTool.name.lowercase()}",
                toolKind = targetTool,
                colorIndex = 0,
                widthIndex = 1,
                colors = listOf(colorArgb, 0xFF3E7BFA.toInt(), 0xFFE53935.toInt(), 0xFF43A047.toInt()),
                widths = listOf(2.5f, 4f, 6f, 9f, 14f),
                customColorArgb = colorArgb,
            )
        val idx = targetPreset.colors.indexOf(colorArgb)
        val updated = if (idx >= 0) {
            targetPreset.copy(colorIndex = idx, customColorArgb = null)
        } else {
            targetPreset.copy(customColorArgb = colorArgb)
        }
        if (targetTool.isInkTool || targetTool == ToolKind.SHAPE) {
            lastInkTool = targetTool
        }
        _uiState.update { cur ->
            val exists = cur.presets.any { it.id == updated.id }
            val nextPresets = if (exists) {
                cur.presets.map { if (it.id == updated.id) updated else it }
            } else {
                cur.presets + updated
            }
            cur.copy(activeTool = targetTool, presets = nextPresets)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun updateActivePresetWidth(width: Float) {
        val preset = _uiState.value.activePreset ?: return
        val updatedWidths = preset.widths.toMutableList()
        if (preset.widthIndex in updatedWidths.indices) updatedWidths[preset.widthIndex] = width
        val updated = preset.copy(widths = updatedWidths)
        _uiState.update { cur ->
            cur.copy(presets = cur.presets.map { if (it.id == updated.id) updated else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun selectActivePresetWidthIndex(index: Int) {
        val preset = _uiState.value.activePreset ?: return
        if (preset.widths.isEmpty()) return
        val clamped = index.coerceIn(0, preset.widths.lastIndex)
        val updated = preset.copy(widthIndex = clamped)
        _uiState.update { cur ->
            cur.copy(presets = cur.presets.map { if (it.id == updated.id) updated else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun cycleActivePresetWidthIndex() {
        val preset = _uiState.value.activePreset ?: return
        if (preset.widths.isEmpty()) return
        val next = (preset.widthIndex + 1) % preset.widths.size
        val updated = preset.copy(widthIndex = next)
        _uiState.update { cur ->
            cur.copy(presets = cur.presets.map { if (it.id == updated.id) updated else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.savePenPreset(updated) }
    }

    fun addCustomPaletteColor(colorArgb: Int) {
        viewModelScope.launch {
            preferences.addCustomPaletteColor(colorArgb)
            _uiState.update { it.copy(statusMessage = "Saved color to custom palette") }
        }
    }

    fun removeCustomPaletteColor(colorArgb: Int) {
        viewModelScope.launch {
            preferences.removeCustomPaletteColor(colorArgb)
            _uiState.update { it.copy(statusMessage = "Removed custom color") }
        }
    }

    fun pinCurrentBrushAsFavorite() {
        val st = _uiState.value
        val tool = st.activeTool
        if (!tool.isInkTool) return
        val preset = st.activePreset ?: return
        val color = preset.activeColorArgb
        val width = preset.activeWidth
        val existing = st.favoritePresets.firstOrNull {
            it.toolKind == tool && it.colorArgb == color && kotlin.math.abs(it.strokeWidth - width) < 0.25f
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (existing != null) {
                repository.deleteFavoriteBrush(existing.id)
                _uiState.update { it.copy(statusMessage = "Removed from Quick Pen Favorites") }
            } else {
                val fav = FavoriteBrushPreset(
                    id = UUID.randomUUID().toString(),
                    toolKind = tool,
                    colorArgb = color,
                    strokeWidth = width,
                    lineStyle = st.settings.strokeLineStyle,
                    label = tool.displayName,
                    createdAt = System.currentTimeMillis(),
                )
                repository.addFavoriteBrush(fav)
                _uiState.update { it.copy(statusMessage = "Pinned ${tool.displayName} to Quick Favorites") }
            }
        }
    }

    fun applyFavoriteBrushPreset(fav: FavoriteBrushPreset) {
        val preset = _uiState.value.presets.firstOrNull { it.toolKind == fav.toolKind }
        if (fav.toolKind.isInkTool || fav.toolKind == ToolKind.SHAPE) {
            lastInkTool = fav.toolKind
        }
        _uiState.update { it.copy(activeTool = fav.toolKind) }
        viewModelScope.launch(Dispatchers.IO) {
            preferences.setStrokeLineStyle(fav.lineStyle)
            if (preset != null) {
                val updatedWidths = preset.widths.toMutableList()
                if (preset.widthIndex in updatedWidths.indices) updatedWidths[preset.widthIndex] = fav.strokeWidth
                val idx = preset.colors.indexOf(fav.colorArgb)
                val nextPreset = if (idx >= 0) {
                    preset.copy(colorIndex = idx, customColorArgb = null, widths = updatedWidths)
                } else {
                    preset.copy(customColorArgb = fav.colorArgb, widths = updatedWidths)
                }
                repository.savePenPreset(nextPreset)
            }
        }
    }

    fun deleteFavoriteBrushPreset(fav: FavoriteBrushPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteFavoriteBrush(fav.id)
            _uiState.update { it.copy(statusMessage = "Unpinned favorite brush") }
        }
    }

    fun setLaserMode(mode: LaserMode) = viewModelScope.launch { preferences.setLaserMode(mode) }
    fun setLaserColor(argb: Int) = viewModelScope.launch { preferences.setLaserColor(argb) }
    fun setLaserFadeSeconds(sec: Float) = viewModelScope.launch { preferences.setLaserFadeSeconds(sec) }
    fun setPenDockPosition(edge: String, offsetFraction: Float) = viewModelScope.launch {
        preferences.setPenDockPosition(edge, offsetFraction)
    }

    fun setPenDockFreePosition(xFraction: Float, yFraction: Float, horizontal: Boolean) = viewModelScope.launch {
        preferences.setPenDockFreePosition(xFraction, yFraction, horizontal)
    }
    fun setLibrarySortBy(sortBy: com.fossnotes.core.model.LibrarySortBy) = viewModelScope.launch {
        preferences.setLibrarySortBy(sortBy)
    }
    fun setPenDockExpanded(expanded: Boolean) = viewModelScope.launch {
        preferences.setPenDockExpanded(expanded)
    }

    fun showStatusMessage(msg: String) = _uiState.update { it.copy(statusMessage = msg) }
    fun dismissOcrModal() = _uiState.update { it.copy(ocrModalVisible = false, ocrModalLoading = false) }

    fun toggleDarkInversion() {
        val current = _uiState.value.settings.effectiveCanvasInversionMode()
        val next = if (current == CanvasInversionMode.OFF) CanvasInversionMode.FULL_SMART else CanvasInversionMode.OFF
        setCanvasInversionMode(next)
    }

    fun setCanvasInversionMode(mode: CanvasInversionMode) {
        DebugTraceLogger.log("Editor", "setCanvasInversionMode", mode.name)
        val st = _uiState.value
        val curPage = st.currentPage
        if (curPage != null) {
            val beforeDark = com.fossnotes.engine.canvas.PaperStylePainter.resolvePageInversion(
                curPage,
                st.settings.effectiveCanvasInversionMode(),
                st.settings.pdfInversionMode,
            ).isDarkBackground
            val afterDark = com.fossnotes.engine.canvas.PaperStylePainter.resolvePageInversion(
                curPage,
                mode,
                st.settings.pdfInversionMode,
            ).isDarkBackground
            autoSwapContrastingPenColorIfNeeded(beforeDark, afterDark)
        }
        viewModelScope.launch { preferences.setCanvasInversionMode(mode) }
    }

    fun setPdfInversionMode(mode: PdfInversionMode) {
        DebugTraceLogger.log("Editor", "setPdfInversionMode", mode.name)
        val st = _uiState.value
        val curPage = st.currentPage
        if (curPage != null && curPage.pdfPageIndex >= 0) {
            val beforeDark = com.fossnotes.engine.canvas.PaperStylePainter.resolvePageInversion(
                curPage,
                st.settings.effectiveCanvasInversionMode(),
                st.settings.pdfInversionMode,
            ).isDarkBackground
            val afterDark = com.fossnotes.engine.canvas.PaperStylePainter.resolvePageInversion(
                curPage,
                st.settings.effectiveCanvasInversionMode(),
                mode,
            ).isDarkBackground
            autoSwapContrastingPenColorIfNeeded(beforeDark, afterDark)
        }
        viewModelScope.launch { preferences.setPdfInversionMode(mode) }
    }

    private fun autoSwapContrastingPenColorIfNeeded(beforeDark: Boolean, afterDark: Boolean) {
        if (beforeDark == afterDark) return
        val preset = _uiState.value.activePreset ?: return
        if (preset.toolKind == ToolKind.HIGHLIGHTER || preset.toolKind == ToolKind.STUDY_TAPE) return
        val curColor = preset.activeColorArgb
        if (afterDark && com.fossnotes.engine.canvas.PaperStylePainter.isNearBlack(curColor)) {
            updateActivePresetColor(0xFFF2F4F8.toInt())
        } else if (!afterDark && com.fossnotes.engine.canvas.PaperStylePainter.isNearWhite(curColor)) {
            updateActivePresetColor(0xFF000000.toInt())
        }
    }

    fun setMiniMapPosition(position: MiniMapPosition) {
        DebugTraceLogger.log("Editor", "setMiniMapPosition", position.name)
        viewModelScope.launch { preferences.setMiniMapPosition(position) }
    }

    fun toggleEraserAutoReturn() {
        val next = !_uiState.value.settings.eraserAutoReturn
        DebugTraceLogger.log("Editor", "toggleEraserAutoReturn", "enabled=$next")
        viewModelScope.launch { preferences.setEraserAutoReturn(next) }
    }

    fun toggleDebugOverlay() {
        val next = !_uiState.value.settings.debugOverlayEnabled
        viewModelScope.launch { preferences.setDebugOverlayEnabled(next) }
    }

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
        val st = _uiState.value
        val page = st.pages.getOrNull(pageIndex) ?: return
        val meta = st.noteMeta ?: return
        val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
        if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
            val key = "$pdfPath#${page.pdfPageIndex}"
            val cached = pdfTextCache[key]
            _uiState.update { it.copy(currentPageExtractedText = cached.orEmpty()) }
            prefetchPdfPage(pdfPath, page.pdfPageIndex)
            // Warm ±1 adjacent PDF page bitmaps via pooled native PdfRenderer
            for (delta in intArrayOf(1, -1)) {
                val adj = st.pages.getOrNull(pageIndex + delta) ?: continue
                val adjPath = adj.resolvedPdfPath(meta.pdfFilePath)
                if (adjPath.isNotBlank() && adj.pdfPageIndex >= 0) {
                    prefetchPdfPage(adjPath, adj.pdfPageIndex)
                }
            }
        }
    }

    private fun putPdfGeometryLocked(key: String, geo: PdfPageGeometry) {
        pdfGeometryCache[key] = geo
        while (pdfGeometryCache.size > 16) {
            val eldest = pdfGeometryCache.entries.firstOrNull()?.key ?: break
            if (eldest == key) break
            pdfGeometryCache.remove(eldest)
        }
    }

    /**
     * Attempts to hit-test a PDF word at the long-pressed page coordinates.
     * Selects the tapped word when found; otherwise invokes [onNoWordHit] on the main thread
     * so empty-space long-presses continue to show the Paste / Insert popup.
     */
    fun trySelectPdfWordAt(
        pageId: String,
        pageX: Float,
        pageY: Float,
        isSecondaryPane: Boolean = false,
        onNoWordHit: () -> Unit,
    ) {
        val st = _uiState.value
        val pagesList = if (isSecondaryPane) st.splitSecondaryPages else st.pages
        val meta = if (isSecondaryPane) st.splitSecondaryNote else st.noteMeta
        val page = pagesList.firstOrNull { it.id == pageId }
        val pdfPath = page?.resolvedPdfPath(meta?.pdfFilePath.orEmpty()).orEmpty()
        if (page == null || pdfPath.isBlank() || page.pdfPageIndex < 0) {
            onNoWordHit()
            return
        }
        val (baseW, baseH) = page.resolvedSize()
        val nx = (pageX - page.marginLeftPx) / baseW.coerceAtLeast(1f)
        val ny = (pageY - page.marginTopPx) / baseH.coerceAtLeast(1f)
        if (nx !in -0.02f..1.02f || ny !in -0.02f..1.02f) {
            onNoWordHit()
            return
        }

        val key = "$pdfPath#${page.pdfPageIndex}"
        val cachedGeo = synchronized(pdfBitmapLock) { pdfGeometryCache[key] }
        if (cachedGeo != null) {
            val hitIdx = ActivePdfTextSelection.findHitWordIndex(cachedGeo.words, nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
            if (hitIdx >= 0) {
                _uiState.update {
                    it.copy(
                        activePdfTextSelection = ActivePdfTextSelection(
                            pageId = page.id,
                            words = cachedGeo.words,
                            startIndex = hitIdx,
                            endIndex = hitIdx,
                            isSecondaryPane = isSecondaryPane,
                        ),
                    )
                }
            } else {
                onNoWordHit()
            }
            return
        }

        viewModelScope.launch {
            val geo = withContext(Dispatchers.IO) {
                PdfDocumentEngine.extractPageGeometry(context, File(pdfPath), page.pdfPageIndex)
            }
            synchronized(pdfBitmapLock) {
                putPdfGeometryLocked(key, geo)
            }
            val hitIdx = ActivePdfTextSelection.findHitWordIndex(geo.words, nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
            if (hitIdx >= 0) {
                _uiState.update {
                    it.copy(
                        activePdfTextSelection = ActivePdfTextSelection(
                            pageId = page.id,
                            words = geo.words,
                            startIndex = hitIdx,
                            endIndex = hitIdx,
                            isSecondaryPane = isSecondaryPane,
                        ),
                    )
                }
            } else {
                onNoWordHit()
            }
        }
    }

    fun updatePdfTextSelectionRange(startIndex: Int, endIndex: Int) {
        _uiState.update { st ->
            val cur = st.activePdfTextSelection ?: return@update st
            val maxIdx = (cur.words.size - 1).coerceAtLeast(0)
            st.copy(
                activePdfTextSelection = cur.copy(
                    startIndex = startIndex.coerceIn(0, maxIdx),
                    endIndex = endIndex.coerceIn(0, maxIdx),
                ),
            )
        }
    }

    fun expandPdfTextSelectionToLine() {
        _uiState.update { st ->
            val cur = st.activePdfTextSelection ?: return@update st
            st.copy(activePdfTextSelection = cur.expandedToLine())
        }
    }

    fun expandPdfTextSelectionToSentence() {
        _uiState.update { st ->
            val cur = st.activePdfTextSelection ?: return@update st
            st.copy(activePdfTextSelection = cur.expandedToSentence())
        }
    }

    fun clearPdfTextSelection() {
        _uiState.update { it.copy(activePdfTextSelection = null) }
    }

    fun attachSelectedTextToAiChat(selectedText: String, pageNumberOneBased: Int? = null) {
        val trimmed = selectedText.trim()
        if (trimmed.isEmpty()) return
        val label = if (pageNumberOneBased != null) "Selected Text (p. $pageNumberOneBased)" else "Selected Text"
        _uiState.update {
            it.copy(
                activePdfTextSelection = null,
                aiRegionBitmap = null,
                aiExtractedText = trimmed,
                aiPendingContextLabel = label,
                aiPendingContextText = trimmed,
            )
        }
    }

    fun markupActivePdfSelection(kind: QuoteMarkupKind, colorArgb: Int) {
        val st = _uiState.value
        val sel = st.activePdfTextSelection ?: return
        val pagesList = if (sel.isSecondaryPane) st.splitSecondaryPages else st.pages
        val page = pagesList.firstOrNull { it.id == sel.pageId } ?: return
        val (baseW, baseH) = page.resolvedSize()
        val pageRects = sel.mergedLineRectsNormalized().map { r ->
            Rect2D(
                left = page.marginLeftPx + r.left * baseW,
                top = page.marginTopPx + r.top * baseH,
                right = page.marginLeftPx + r.right * baseW,
                bottom = page.marginTopPx + r.bottom * baseH,
            )
        }
        if (pageRects.isEmpty()) return
        val quote = QuoteMarkupItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            kind = kind,
            colorArgb = colorArgb,
            rects = pageRects,
            quotedText = sel.selectedText(),
            createdAt = System.currentTimeMillis(),
        )
        if (sel.isSecondaryPane) {
            _uiState.update { cur ->
                val existing = cur.splitSecondaryRichElements[page.id] ?: PageRichElements()
                cur.copy(
                    activePdfTextSelection = null,
                    splitSecondaryRichElements = cur.splitSecondaryRichElements + (
                        page.id to existing.copy(quotes = existing.quotes + quote)
                    ),
                    statusMessage = "${kind.displayName} saved",
                )
            }
            viewModelScope.launch(Dispatchers.IO) { repository.upsertQuote(quote) }
        } else {
            saveQuote(quote)
            _uiState.update { it.copy(activePdfTextSelection = null, statusMessage = "${kind.displayName} saved") }
        }
    }

    /**
     * Checks cached clickable internal PDF link annotations at the tapped page coordinates.
     * Returns the destination page index in [EditorUiState.pages] (and records back-jump return page)
     * when a link is hit, or null otherwise.
     */
    fun tryFollowInternalPdfLink(pageId: String, pageX: Float, pageY: Float): Int? {
        val st = _uiState.value
        val page = st.pages.firstOrNull { it.id == pageId } ?: return null
        val meta = st.noteMeta ?: return null
        val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
        if (pdfPath.isBlank() || page.pdfPageIndex < 0) return null
        val key = "$pdfPath#${page.pdfPageIndex}"
        val geo = synchronized(pdfBitmapLock) { pdfGeometryCache[key] } ?: return null
        if (geo.internalLinks.isEmpty()) return null

        val (baseW, baseH) = page.resolvedSize()
        val nx = (pageX - page.marginLeftPx) / baseW.coerceAtLeast(1f)
        val ny = (pageY - page.marginTopPx) / baseH.coerceAtLeast(1f)
        val link = geo.internalLinks.firstOrNull { it.containsExpanded(nx, ny) } ?: return null

        val targetPageIndex = st.pages.indexOfFirst {
            it.pdfPageIndex == link.targetPageIndex && it.resolvedPdfPath(meta.pdfFilePath) == pdfPath
        }.takeIf { it >= 0 } ?: link.targetPageIndex.takeIf { it in st.pages.indices } ?: return null

        val currentIdx = st.pages.indexOfFirst { it.id == pageId }.takeIf { it >= 0 } ?: st.currentPageIndex
        if (targetPageIndex == currentIdx) return null
        _uiState.update { it.copy(linkBackJumpPageIndex = currentIdx, activePdfTextSelection = null) }
        return targetPageIndex
    }

    fun clearLinkBackJump() {
        _uiState.update { it.copy(linkBackJumpPageIndex = null) }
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

    private val strokePersistMutex = Mutex()

    fun persistStrokesDelta(delta: MutationDelta) {
        val noteId = _uiState.value.noteMeta?.id
        val recordingAudioId = audioEngine.currentAudioId
        val recordingOffsetMs = audioEngine.currentRecordingOffsetMs()
        viewModelScope.launch(Dispatchers.IO) {
            strokePersistMutex.withLock {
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
                if (noteId != null && (delta.deletedIds.isNotEmpty() || delta.upserted.isNotEmpty())) {
                    repository.touchNoteModified(noteId)
                }
            }
        }
    }

    private fun nextRichZOrder(pageId: String): Long {
        val st = _uiState.value
        var maxZ = System.currentTimeMillis()
        st.initialStrokesByPage[pageId].orEmpty().forEach { s ->
            val z = s.effectiveZOrder()
            if (z >= maxZ) maxZ = z + 1L
        }
        st.richElementsByPage[pageId]?.let { rich ->
            rich.images.forEach { if (it.effectiveZOrder() >= maxZ) maxZ = it.effectiveZOrder() + 1L }
            rich.shapes.forEach { if (it.effectiveZOrder() >= maxZ) maxZ = it.effectiveZOrder() + 1L }
            rich.textBoxes.forEach { if (it.effectiveZOrder() >= maxZ) maxZ = it.effectiveZOrder() + 1L }
            rich.tables.forEach { if (it.effectiveZOrder() >= maxZ) maxZ = it.effectiveZOrder() + 1L }
            rich.dualLinks.forEach { if (it.effectiveZOrder() >= maxZ) maxZ = it.effectiveZOrder() + 1L }
        }
        return if (maxZ == 0L) 1L else maxZ
    }

    /** Optional hook attached by the active canvas view to record ViewModel-driven rich mutations in undo history. */
    var onRichElementsMutatedListener: ((pageId: String, before: PageRichElements, after: PageRichElements, coalesceKey: String?) -> Unit)? = null

    /**
     * Replaces a page's rich elements from an undo/redo delta (without pushing a new undo entry)
     * and reconciles all 6 rich collections with Room on [Dispatchers.IO].
     */
    fun replacePageRichElementsAndSyncDb(pageId: String, newRich: PageRichElements) {
        var oldRich = PageRichElements()
        _uiState.update { state ->
            oldRich = state.richElementsByPage[pageId] ?: PageRichElements()
            if (oldRich == newRich) state
            else state.copy(richElementsByPage = state.richElementsByPage + (pageId to newRich))
        }
        val prev = oldRich
        if (prev == newRich) return
        viewModelScope.launch(Dispatchers.IO) {
            syncRichCollection(
                oldItems = prev.shapes,
                newItems = newRich.shapes,
                idOf = { it.id },
                onDelete = { repository.deleteShape(it) },
                onUpsert = { repository.upsertShape(it) },
            )
            syncRichCollection(
                oldItems = prev.textBoxes,
                newItems = newRich.textBoxes,
                idOf = { it.id },
                onDelete = { repository.deleteTextBox(it) },
                onUpsert = { repository.upsertTextBox(it) },
            )
            syncRichCollection(
                oldItems = prev.images,
                newItems = newRich.images,
                idOf = { it.id },
                onDelete = { repository.deleteImage(it) },
                onUpsert = { repository.upsertImage(it) },
            )
            syncRichCollection(
                oldItems = prev.tables,
                newItems = newRich.tables,
                idOf = { it.id },
                onDelete = { repository.deleteTable(it) },
                onUpsert = { repository.upsertTable(it) },
            )
            syncRichCollection(
                oldItems = prev.quotes,
                newItems = newRich.quotes,
                idOf = { it.id },
                onDelete = { repository.deleteQuote(it) },
                onUpsert = { repository.upsertQuote(it) },
            )
            syncRichCollection(
                oldItems = prev.dualLinks,
                newItems = newRich.dualLinks,
                idOf = { it.id },
                onDelete = { repository.deleteDualLink(it) },
                onUpsert = { repository.upsertDualLink(it) },
            )
        }
    }

    private suspend fun <T> syncRichCollection(
        oldItems: List<T>,
        newItems: List<T>,
        idOf: (T) -> String,
        onDelete: suspend (String) -> Unit,
        onUpsert: suspend (T) -> Unit,
    ) {
        if (oldItems == newItems) return
        val oldById = oldItems.associateBy(idOf)
        val newById = newItems.associateBy(idOf)
        for (id in oldById.keys) {
            if (id !in newById) onDelete(id)
        }
        for ((id, item) in newById) {
            if (oldById[id] != item) onUpsert(item)
        }
    }

    // Rich Elements CRUD
    fun saveTextBox(
        item: TextBoxItem,
        recordUndo: Boolean = true,
        coalesceKey: String? = null,
    ) {
        val isNew = _uiState.value.richElementsByPage[item.pageId]?.textBoxes?.none { it.id == item.id } ?: true
        val finalItem = if (isNew && item.zOrder == 0L) item.copy(zOrder = nextRichZOrder(item.pageId)) else item
        val effectiveCoalesce = coalesceKey ?: if (!isNew) "tb_${finalItem.id}" else null
        updatePageRich(finalItem.pageId, recordUndo = recordUndo, coalesceKey = effectiveCoalesce) { rich ->
            rich.copy(textBoxes = rich.textBoxes.filterNot { it.id == finalItem.id } + finalItem)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertTextBox(finalItem) }
    }

    fun deleteTextBox(pageId: String, id: String, recordUndo: Boolean = true) {
        updatePageRich(pageId, recordUndo = recordUndo) { rich -> rich.copy(textBoxes = rich.textBoxes.filterNot { it.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteTextBox(id) }
    }

    fun saveShape(shape: ShapeItem, recordUndo: Boolean = true) {
        val isNew = _uiState.value.richElementsByPage[shape.pageId]?.shapes?.none { it.id == shape.id } ?: true
        val finalShape = if (isNew && shape.zOrder == 0L) shape.copy(zOrder = nextRichZOrder(shape.pageId)) else shape
        updatePageRich(finalShape.pageId, recordUndo = recordUndo) { rich ->
            rich.copy(shapes = rich.shapes.filterNot { it.id == finalShape.id } + finalShape)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertShape(finalShape) }
    }

    fun deleteShape(shapeId: String, recordUndo: Boolean = true) {
        val pageId = _uiState.value.richElementsByPage.entries
            .firstOrNull { (_, rich) -> rich.shapes.any { it.id == shapeId } }?.key
        if (pageId != null) {
            updatePageRich(pageId, recordUndo = recordUndo) { rich -> rich.copy(shapes = rich.shapes.filterNot { it.id == shapeId }) }
        }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteShape(shapeId) }
    }

    fun deleteQuote(quoteId: String, recordUndo: Boolean = true) {
        val pageId = _uiState.value.richElementsByPage.entries
            .firstOrNull { (_, rich) -> rich.quotes.any { it.id == quoteId } }?.key
        if (pageId != null) {
            updatePageRich(pageId, recordUndo = recordUndo) { rich -> rich.copy(quotes = rich.quotes.filterNot { it.id == quoteId }) }
        }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteQuote(quoteId) }
    }

    fun clearPageRichElements(pageId: String, recordUndo: Boolean = true) {
        var beforeSnap = PageRichElements()
        _uiState.update { state ->
            beforeSnap = state.richElementsByPage[pageId] ?: PageRichElements()
            val updated = state.richElementsByPage.toMutableMap()
            updated[pageId] = PageRichElements()
            state.copy(richElementsByPage = updated, statusMessage = "Cleared current page")
        }
        if (recordUndo && beforeSnap != PageRichElements()) {
            onRichElementsMutatedListener?.invoke(pageId, beforeSnap, PageRichElements(), null)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.clearPageRichElementsOnly(pageId) }
    }

    fun saveRichElementsBatch(
        pageId: String,
        shapes: List<ShapeItem>,
        textBoxes: List<TextBoxItem>,
        images: List<ImageItem>,
        recordUndo: Boolean = false,
    ) {
        if (shapes.isEmpty() && textBoxes.isEmpty() && images.isEmpty()) return
        val shapeMap = shapes.associateBy { it.id }
        val tbMap = textBoxes.associateBy { it.id }
        val imgMap = images.associateBy { it.id }
        updatePageRich(pageId, recordUndo = recordUndo) { rich ->
            rich.copy(
                shapes = rich.shapes.filterNot { it.id in shapeMap } + shapes,
                textBoxes = rich.textBoxes.filterNot { it.id in tbMap } + textBoxes,
                images = rich.images.filterNot { it.id in imgMap } + images,
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            shapes.forEach { repository.upsertShape(it) }
            textBoxes.forEach { repository.upsertTextBox(it) }
            images.forEach { repository.upsertImage(it) }
        }
    }

    fun deleteRichElementsBatch(
        pageId: String,
        shapeIds: Set<String>,
        textBoxIds: Set<String>,
        imageIds: Set<String>,
        recordUndo: Boolean = false,
    ) {
        if (shapeIds.isEmpty() && textBoxIds.isEmpty() && imageIds.isEmpty()) return
        updatePageRich(pageId, recordUndo = recordUndo) { rich ->
            rich.copy(
                shapes = rich.shapes.filterNot { it.id in shapeIds },
                textBoxes = rich.textBoxes.filterNot { it.id in textBoxIds },
                images = rich.images.filterNot { it.id in imageIds },
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            shapeIds.forEach { repository.deleteShape(it) }
            textBoxIds.forEach { repository.deleteTextBox(it) }
            imageIds.forEach { repository.deleteImage(it) }
        }
    }

    fun saveImage(item: ImageItem, recordUndo: Boolean = true) {
        val isNew = _uiState.value.richElementsByPage[item.pageId]?.images?.none { it.id == item.id } ?: true
        val finalItem = if (isNew && item.zOrder == 0L) item.copy(zOrder = nextRichZOrder(item.pageId)) else item
        updatePageRich(finalItem.pageId, recordUndo = recordUndo) { rich ->
            rich.copy(images = rich.images.filterNot { it.id == finalItem.id } + finalItem)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertImage(finalItem) }
    }

    fun deleteImage(pageId: String, id: String, recordUndo: Boolean = true) {
        updatePageRich(pageId, recordUndo = recordUndo) { rich -> rich.copy(images = rich.images.filterNot { it.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteImage(id) }
    }

    fun duplicateImage(item: ImageItem): ImageItem {
        val copy = item.copy(
            id = UUID.randomUUID().toString(),
            x = item.x + 28f,
            y = item.y + 28f,
            isLocked = false,
            createdAt = System.currentTimeMillis(),
        )
        saveImage(copy)
        _uiState.update { it.copy(statusMessage = "Image duplicated") }
        return copy
    }

    fun flipImageHorizontal(item: ImageItem) {
        saveImage(item.copy(flipHorizontal = !item.flipHorizontal))
    }

    fun flipImageVertical(item: ImageItem) {
        saveImage(item.copy(flipVertical = !item.flipVertical))
    }

    fun resetImageAspectRatio(item: ImageItem) {
        var natW = item.naturalWidth
        var natH = item.naturalHeight
        if ((natW <= 0f || natH <= 0f) && item.filePath.isNotBlank()) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(item.filePath, opts)
            natW = opts.outWidth.toFloat()
            natH = opts.outHeight.toFloat()
        }
        val aspect = if (natW > 0f && natH > 0f) natW / natH else 1f
        val nextH = (item.width / aspect).coerceIn(48f, 1200f)
        saveImage(
            item.copy(
                height = nextH,
                rotationDeg = 0f,
                flipHorizontal = false,
                flipVertical = false,
                naturalWidth = natW,
                naturalHeight = natH,
                lockAspectRatio = true,
            ),
        )
        _uiState.update { it.copy(statusMessage = "Aspect ratio reset") }
    }

    fun cropImageWithBitmap(item: ImageItem, cropped: Bitmap, onDone: (ImageItem) -> Unit = {}) {
        viewModelScope.launch {
            val savedFile = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "crop_${UUID.randomUUID()}.png")
                    FileOutputStream(dest).use { out -> cropped.compress(Bitmap.CompressFormat.PNG, 95, out) }
                    dest
                } finally {
                    if (!cropped.isRecycled) cropped.recycle()
                }
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(savedFile.absolutePath, opts)
            val nw = opts.outWidth.coerceAtLeast(1).toFloat()
            val nh = opts.outHeight.coerceAtLeast(1).toFloat()
            val aspect = nw / nh
            val newW = item.width.coerceIn(80f, 720f)
            val newH = (newW / aspect).coerceIn(60f, 840f)
            RichElementPainter.evictBitmap(item.filePath)
            val updated = item.copy(
                filePath = savedFile.absolutePath,
                width = newW,
                height = newH,
                naturalWidth = nw,
                naturalHeight = nh,
                rotationDeg = 0f,
                flipHorizontal = false,
                flipVertical = false,
            )
            saveImage(updated)
            _uiState.update { it.copy(statusMessage = "Image cropped") }
            onDone(updated)
        }
    }

    fun saveImageAsSticker(item: ImageItem) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "stickers").apply { mkdirs() }
                    val dest = File(dir, "sticker_${UUID.randomUUID()}.png")
                    val src = File(item.filePath)
                    if (!src.exists()) return@runCatching null
                    src.copyTo(dest, overwrite = true)
                    repository.saveCustomSticker(
                        name = "Sticker ${_uiState.value.customStickers.size + 1}",
                        filePath = dest.absolutePath,
                    )
                }.getOrNull()
            }
            _uiState.update {
                it.copy(statusMessage = if (saved != null) "Saved to My Stickers" else "Could not save sticker")
            }
        }
    }

    fun saveBitmapAsCustomSticker(bitmap: Bitmap, label: String = "Sticker") {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.filesDir, "stickers").apply { mkdirs() }
                    val dest = File(dir, "sticker_${UUID.randomUUID()}.png")
                    FileOutputStream(dest).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
                    repository.saveCustomSticker(
                        name = "$label ${_uiState.value.customStickers.size + 1}",
                        filePath = dest.absolutePath,
                    )
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            if (saved.id.isNotBlank()) {
                _uiState.update { it.copy(statusMessage = "Saved to My Stickers") }
            }
        }
    }

    private fun resolveInsertionOrigin(
        pageId: String,
        centerX: Float?,
        centerY: Float?,
        itemWidth: Float,
        itemHeight: Float,
        defaultX: Float,
        defaultY: Float,
    ): Pair<Float, Float> {
        val page = _uiState.value.pages.firstOrNull { it.id == pageId }
        val isVerticalScroll = page?.paperSpec?.isVerticalScroll == true
        val isUnbounded = !isVerticalScroll &&
            (page?.paperSpec?.isUnbounded == true || _uiState.value.content?.unboundedNote == true)
        val rawX = centerX?.minus(itemWidth * 0.5f) ?: defaultX
        val rawY = centerY?.minus(itemHeight * 0.5f) ?: defaultY
        return when {
            isUnbounded -> rawX to rawY
            isVerticalScroll -> {
                val (pw, _) = page!!.resolvedSizeWithMargins()
                val maxX = (pw - itemWidth - 16f).coerceAtLeast(16f)
                rawX.coerceIn(16f, maxX) to rawY.coerceAtLeast(16f)
            }
            page != null -> {
                val (pw, ph) = page.resolvedSizeWithMargins()
                val maxX = (pw - itemWidth - 16f).coerceAtLeast(16f)
                val maxY = (ph - itemHeight - 16f).coerceAtLeast(16f)
                rawX.coerceIn(16f, maxX) to rawY.coerceIn(16f, maxY)
            }
            else -> rawX.coerceAtLeast(16f) to rawY.coerceAtLeast(16f)
        }
    }

    fun insertCustomSticker(
        sticker: CustomSticker,
        pageX: Float? = null,
        pageY: Float? = null,
        pageIdOverride: String? = null,
    ): ImageItem? {
        val pageId = pageIdOverride ?: _uiState.value.currentPage?.id ?: return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sticker.filePath, opts)
        val natW = opts.outWidth.coerceAtLeast(1).toFloat()
        val natH = opts.outHeight.coerceAtLeast(1).toFloat()
        val aspect = natW / natH
        val targetW = 240f
        val targetH = (targetW / aspect).coerceIn(80f, 380f)
        val (ix, iy) = resolveInsertionOrigin(
            pageId = pageId,
            centerX = pageX,
            centerY = pageY,
            itemWidth = targetW,
            itemHeight = targetH,
            defaultX = 200f,
            defaultY = 220f,
        )
        val item = ImageItem(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = _uiState.value.activeLayerId,
            filePath = sticker.filePath,
            x = ix,
            y = iy,
            width = targetW,
            height = targetH,
            naturalWidth = natW,
            naturalHeight = natH,
            isSticker = true,
            createdAt = System.currentTimeMillis(),
        )
        saveImage(item)
        return item
    }

    fun renameCustomSticker(sticker: CustomSticker, newName: String) {
        val trimmed = newName.trim().ifEmpty { sticker.name }
        viewModelScope.launch(Dispatchers.IO) { repository.renameCustomSticker(sticker.id, trimmed) }
    }

    fun deleteCustomSticker(sticker: CustomSticker) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteCustomSticker(sticker.id)
            runCatching { File(sticker.filePath).delete() }
        }
    }

    fun saveImageToAlbum(item: ImageItem) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                val bmp = BitmapFactory.decodeFile(item.filePath) ?: return@withContext false
                try {
                    writeBitmapToGallery(bmp, "FossNotes_${System.currentTimeMillis()}.png")
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            _uiState.update { it.copy(statusMessage = if (ok) "Saved to Photos album" else "Could not save to album") }
        }
    }

    fun saveBitmapToAlbum(bitmap: Bitmap, prefix: String = "FossNotes_Snip") {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    writeBitmapToGallery(bitmap, "${prefix}_${System.currentTimeMillis()}.png")
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            _uiState.update { it.copy(statusMessage = if (ok) "Saved to Photos album" else "Could not save to album") }
        }
    }

    private fun writeBitmapToGallery(bitmap: Bitmap, displayName: String): Boolean {
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FossNotes")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            } ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    fun copyBitmapToSystemClipboard(bitmap: Bitmap) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "clipboard").apply { mkdirs() }
                    val file = File(dir, "clip_${System.currentTimeMillis()}.png")
                    try {
                        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "FossNotes Image", uri))
                    // Also stage in in-app clipboard for instant long-press paste
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    val nw = opts.outWidth.coerceAtLeast(1).toFloat()
                    val nh = opts.outHeight.coerceAtLeast(1).toFloat()
                    val w = 420f
                    val h = (w * nh / nw).coerceIn(80f, 640f)
                    com.fossnotes.core.model.CanvasClipboardStore.set(
                        com.fossnotes.core.model.CanvasClipboardPayload.ImagePayload(
                            ImageItem(
                                id = UUID.randomUUID().toString(),
                                pageId = "",
                                layerId = "",
                                filePath = file.absolutePath,
                                x = 120f,
                                y = 160f,
                                width = w,
                                height = h,
                                naturalWidth = nw,
                                naturalHeight = nh,
                                createdAt = System.currentTimeMillis(),
                            ),
                        ),
                    )
                    true
                }.getOrDefault(false)
            }
            _uiState.update { it.copy(statusMessage = if (ok) "Copied · Long-press page to paste" else "Copy failed") }
        }
    }

    fun saveTable(
        table: TableItem,
        recordUndo: Boolean = true,
        coalesceKey: String? = null,
    ) {
        val isNew = _uiState.value.richElementsByPage[table.pageId]?.tables?.none { it.id == table.id } ?: true
        val finalTable = if (isNew && table.zOrder == 0L) table.copy(zOrder = nextRichZOrder(table.pageId)) else table
        val effectiveCoalesce = coalesceKey ?: if (!isNew) "tbl_${finalTable.id}" else null
        updatePageRich(finalTable.pageId, recordUndo = recordUndo, coalesceKey = effectiveCoalesce) { rich ->
            rich.copy(tables = rich.tables.filterNot { it.id == finalTable.id } + finalTable)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertTable(finalTable) }
    }

    fun deleteTable(pageId: String, id: String, recordUndo: Boolean = true) {
        updatePageRich(pageId, recordUndo = recordUndo) { rich -> rich.copy(tables = rich.tables.filterNot { it.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteTable(id) }
    }

    fun saveQuote(quote: QuoteMarkupItem, recordUndo: Boolean = true) {
        updatePageRich(quote.pageId, recordUndo = recordUndo) { rich ->
            rich.copy(quotes = rich.quotes.filterNot { it.id == quote.id } + quote)
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertQuote(quote) }
    }

    fun insertSticker(emoji: String, pageX: Float = 220f, pageY: Float = 260f): ImageItem? {
        val page = _uiState.value.currentPage ?: return null
        val layerId = _uiState.value.activeLayerId
        val item = ImageItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            layerId = layerId,
            x = pageX,
            y = pageY,
            width = 180f,
            height = 180f,
            naturalWidth = 180f,
            naturalHeight = 180f,
            isSticker = true,
            stickerEmoji = emoji,
            createdAt = System.currentTimeMillis(),
            zOrder = nextRichZOrder(page.id),
        )
        updatePageRich(page.id, recordUndo = true) { rich -> rich.copy(images = rich.images + item) }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertImage(item) }
        return item
    }

    fun insertImageFromUri(
        uri: Uri,
        pageIdOverride: String? = null,
        pageX: Float? = null,
        pageY: Float? = null,
        onInserted: (ImageItem) -> Unit = {},
    ) {
        val pageId = pageIdOverride ?: _uiState.value.currentPage?.id ?: return
        val layerId = _uiState.value.activeLayerId
        viewModelScope.launch {
            val fileAndSize = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    val ext = if (mime.contains("png", ignoreCase = true)) "png" else "jpg"
                    val dest = File(dir, "${UUID.randomUUID()}.$ext")
                    input.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out) } }
                    if (dest.length() == 0L) {
                        dest.delete()
                        return@runCatching null
                    }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(dest.absolutePath, opts)
                    Triple(dest, opts.outWidth.coerceAtLeast(1).toFloat(), opts.outHeight.coerceAtLeast(1).toFloat())
                }.getOrNull()
            }
            if (fileAndSize == null) {
                _uiState.update { it.copy(statusMessage = "Could not load selected image") }
                return@launch
            }
            val (file, nw, nh) = fileAndSize
            val aspect = nw / nh
            val targetW = if (aspect >= 1f) 480f else (480f * aspect).coerceAtLeast(180f)
            val targetH = (targetW / aspect).coerceIn(100f, 680f)
            val (ix, iy) = resolveInsertionOrigin(
                pageId = pageId,
                centerX = pageX,
                centerY = pageY,
                itemWidth = targetW,
                itemHeight = targetH,
                defaultX = 140f,
                defaultY = 180f,
            )
            val item = ImageItem(
                id = UUID.randomUUID().toString(),
                pageId = pageId,
                layerId = layerId,
                filePath = file.absolutePath,
                x = ix,
                y = iy,
                width = targetW,
                height = targetH,
                naturalWidth = nw,
                naturalHeight = nh,
                createdAt = System.currentTimeMillis(),
                zOrder = nextRichZOrder(pageId),
            )
            updatePageRich(pageId, recordUndo = true) { rich -> rich.copy(images = rich.images + item) }
            withContext(Dispatchers.IO) { repository.upsertImage(item) }
            onInserted(item)
        }
    }

    fun insertBitmapAsImage(
        bitmap: Bitmap,
        label: String = "Screenshot",
        pageIdOverride: String? = null,
        pageX: Float? = null,
        pageY: Float? = null,
        onInserted: (ImageItem) -> Unit = {},
    ) {
        val pageId = pageIdOverride ?: _uiState.value.currentPage?.id
        if (pageId == null) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        val layerId = _uiState.value.activeLayerId
        val nw = bitmap.width.coerceAtLeast(1).toFloat()
        val nh = bitmap.height.coerceAtLeast(1).toFloat()
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "shot_${UUID.randomUUID()}.png")
                    FileOutputStream(dest).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
                    dest
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            val aspect = nw / nh
            val targetW = if (aspect >= 1f) 460f else (460f * aspect).coerceAtLeast(160f)
            val targetH = (targetW / aspect).coerceIn(90f, 660f)
            val (ix, iy) = resolveInsertionOrigin(
                pageId = pageId,
                centerX = pageX,
                centerY = pageY,
                itemWidth = targetW,
                itemHeight = targetH,
                defaultX = 120f,
                defaultY = 160f,
            )
            val item = ImageItem(
                id = UUID.randomUUID().toString(),
                pageId = pageId,
                layerId = layerId,
                filePath = file.absolutePath,
                x = ix,
                y = iy,
                width = targetW,
                height = targetH,
                naturalWidth = nw,
                naturalHeight = nh,
                createdAt = System.currentTimeMillis(),
                zOrder = nextRichZOrder(pageId),
            )
            updatePageRich(pageId, recordUndo = true) { rich -> rich.copy(images = rich.images + item) }
            withContext(Dispatchers.IO) { repository.upsertImage(item) }
            _uiState.update { it.copy(statusMessage = "$label inserted onto page") }
            onInserted(item)
        }
    }

    private fun updatePageRich(
        pageId: String,
        recordUndo: Boolean = false,
        coalesceKey: String? = null,
        transform: (PageRichElements) -> PageRichElements,
    ) {
        var beforeSnap: PageRichElements? = null
        var afterSnap: PageRichElements? = null
        _uiState.update { state ->
            val current = state.richElementsByPage[pageId] ?: PageRichElements()
            val next = transform(current)
            beforeSnap = current
            afterSnap = next
            if (next == current) state
            else state.copy(richElementsByPage = state.richElementsByPage + (pageId to next))
        }
        val before = beforeSnap
        val after = afterSnap
        if (recordUndo && before != null && after != null && before != after) {
            onRichElementsMutatedListener?.invoke(pageId, before, after, coalesceKey)
        }
    }

    private var secondaryViewportSaveJob: Job? = null

    // Snip & Bidi-Link + Dual-PDF Split-Screen
    fun toggleSplitScreen(initialOrientation: SplitOrientation? = null) {
        val st = _uiState.value
        val next = !st.splitScreenEnabled
        _uiState.update {
            it.copy(
                splitScreenEnabled = next,
                splitOrientation = if (next && initialOrientation != null) initialOrientation else it.splitOrientation,
            )
        }
        if (next && st.splitSecondaryNote == null) {
            val primaryId = st.noteMeta?.id
            // Prefer another PDF first when splitting a PDF, otherwise another open tab/active note, or fallback to current doc
            val candidates = (st.openTabs + st.allActiveNotes).distinctBy { it.id }
            val other = candidates.firstOrNull { it.id != primaryId && it.isPdfDocument }
                ?: candidates.firstOrNull { it.id != primaryId }
                ?: st.noteMeta
            if (other != null) loadSplitSecondaryNote(other.id)
        }
    }

    fun toggleSplitOrientation() {
        _uiState.update {
            val next = if (it.splitOrientation == SplitOrientation.HORIZONTAL) {
                SplitOrientation.VERTICAL
            } else {
                SplitOrientation.HORIZONTAL
            }
            it.copy(splitOrientation = next)
        }
    }

    fun setSplitOrientation(orientation: SplitOrientation) {
        _uiState.update { it.copy(splitOrientation = orientation) }
    }

    fun setSplitDividerFraction(fraction: Float) {
        _uiState.update { it.copy(splitDividerFraction = fraction.coerceIn(0.20f, 0.80f)) }
    }

    fun swapSplitPanes() {
        val st = _uiState.value
        val primary = st.noteMeta ?: return
        val secondary = st.splitSecondaryNote ?: return
        if (primary.id == secondary.id) return
        loadNote(secondary.id, forceReload = true)
        loadSplitSecondaryNote(primary.id)
    }

    fun loadSplitSecondaryNote(noteId: String) {
        closedTabIds.remove(noteId)
        viewModelScope.launch {
            _uiState.update { it.copy(splitSecondaryLoading = true) }
            val bundle = withContext(Dispatchers.IO) { repository.loadNoteBundle(noteId) }
            if (bundle == null) {
                _uiState.update { it.copy(splitSecondaryLoading = false) }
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
            _uiState.update { st ->
                val updatedTabs = if (st.openTabs.any { t -> t.id == bundle.meta.id }) {
                    st.openTabs
                } else {
                    (st.openTabs + bundle.meta).take(10)
                }
                st.copy(
                    splitSecondaryLoading = false,
                    splitSecondaryNote = bundle.meta,
                    splitSecondaryContent = bundle.content,
                    splitSecondaryPages = bundle.pages,
                    splitSecondaryLayers = bundle.layers,
                    splitSecondaryStrokesByPage = decoded,
                    splitSecondaryPageIndex = startIdx,
                    splitSecondaryRichElements = bundle.richElementsByPage,
                    openTabs = updatedTabs,
                )
            }
            val startPage = bundle.pages.getOrNull(startIdx)
            val startPdfPath = startPage?.resolvedPdfPath(bundle.meta.pdfFilePath).orEmpty()
            if (startPage != null && startPdfPath.isNotBlank() && startPage.pdfPageIndex >= 0) {
                prefetchPdfPage(startPdfPath, startPage.pdfPageIndex)
                val nextPage = bundle.pages.getOrNull(startIdx + 1)
                val nextPath = nextPage?.resolvedPdfPath(bundle.meta.pdfFilePath).orEmpty()
                if (nextPage != null && nextPath.isNotBlank() && nextPage.pdfPageIndex >= 0) {
                    prefetchPdfPage(nextPath, nextPage.pdfPageIndex)
                }
            }
        }
    }

    fun setSplitSecondaryPage(index: Int) {
        val st = _uiState.value
        val clamped = index.coerceIn(0, (st.splitSecondaryPages.size - 1).coerceAtLeast(0))
        _uiState.update { it.copy(splitSecondaryPageIndex = clamped) }
        val meta = st.splitSecondaryNote ?: return
        val page = st.splitSecondaryPages.getOrNull(clamped) ?: return
        val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
        if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
            prefetchPdfPage(pdfPath, page.pdfPageIndex)
            for (delta in intArrayOf(1, -1)) {
                val adj = st.splitSecondaryPages.getOrNull(clamped + delta) ?: continue
                val adjPath = adj.resolvedPdfPath(meta.pdfFilePath)
                if (adjPath.isNotBlank() && adj.pdfPageIndex >= 0) {
                    prefetchPdfPage(adjPath, adj.pdfPageIndex)
                }
            }
        }
    }

    fun tryFollowSecondaryInternalPdfLink(pageId: String, pageX: Float, pageY: Float): Int? {
        val st = _uiState.value
        val page = st.splitSecondaryPages.firstOrNull { it.id == pageId } ?: return null
        val meta = st.splitSecondaryNote ?: return null
        val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
        if (pdfPath.isBlank() || page.pdfPageIndex < 0) return null
        val key = "$pdfPath#${page.pdfPageIndex}"
        val geo = synchronized(pdfBitmapLock) { pdfGeometryCache[key] } ?: return null
        if (geo.internalLinks.isEmpty()) return null
        val (baseW, baseH) = page.resolvedSize()
        val nx = (pageX - page.marginLeftPx) / baseW.coerceAtLeast(1f)
        val ny = (pageY - page.marginTopPx) / baseH.coerceAtLeast(1f)
        val link = geo.internalLinks.firstOrNull { it.containsExpanded(nx, ny) } ?: return null
        return st.splitSecondaryPages.indexOfFirst {
            it.pdfPageIndex == link.targetPageIndex && it.resolvedPdfPath(meta.pdfFilePath) == pdfPath
        }.takeIf { it >= 0 } ?: link.targetPageIndex.takeIf { it in st.splitSecondaryPages.indices }
    }

    fun onSecondaryViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
        val secNoteId = _uiState.value.splitSecondaryNote?.id ?: return
        if (secNoteId == _uiState.value.noteMeta?.id) return // Avoid overwriting primary viewport when splitting same doc
        secondaryViewportSaveJob?.cancel()
        secondaryViewportSaveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(400L)
            repository.saveViewport(secNoteId, pageIndex, zoom, offsetX, offsetY)
        }
    }

    fun persistSecondaryStrokesDelta(delta: MutationDelta) {
        val secNoteId = _uiState.value.splitSecondaryNote?.id
        viewModelScope.launch(Dispatchers.IO) {
            if (delta.deletedIds.isNotEmpty()) repository.deleteStrokes(delta.deletedIds)
            if (delta.upserted.isNotEmpty()) {
                val entities = delta.upserted.map { raw ->
                    val bounds = raw.computeWorldBounds()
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
            if (secNoteId != null && (delta.deletedIds.isNotEmpty() || delta.upserted.isNotEmpty())) {
                repository.touchNoteModified(secNoteId)
            }
        }
    }

    fun saveSecondaryShape(shape: ShapeItem) {
        _uiState.update { st ->
            val cur = st.splitSecondaryRichElements[shape.pageId] ?: PageRichElements()
            st.copy(
                splitSecondaryRichElements = st.splitSecondaryRichElements + (
                    shape.pageId to cur.copy(shapes = cur.shapes.filterNot { it.id == shape.id } + shape)
                ),
            )
        }
        viewModelScope.launch(Dispatchers.IO) { repository.upsertShape(shape) }
    }

    fun deleteSecondaryShape(shapeId: String) {
        val pageId = _uiState.value.splitSecondaryRichElements.entries
            .firstOrNull { (_, rich) -> rich.shapes.any { it.id == shapeId } }?.key
        if (pageId != null) {
            _uiState.update { st ->
                val cur = st.splitSecondaryRichElements[pageId] ?: PageRichElements()
                st.copy(
                    splitSecondaryRichElements = st.splitSecondaryRichElements + (
                        pageId to cur.copy(shapes = cur.shapes.filterNot { it.id == shapeId })
                    ),
                )
            }
        }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteShape(shapeId) }
    }

    fun replaceSecondaryPageRichElementsAndSyncDb(pageId: String, newRich: PageRichElements) {
        var oldRich = PageRichElements()
        _uiState.update { st ->
            oldRich = st.splitSecondaryRichElements[pageId] ?: PageRichElements()
            if (oldRich == newRich) st
            else st.copy(splitSecondaryRichElements = st.splitSecondaryRichElements + (pageId to newRich))
        }
        val prev = oldRich
        if (prev == newRich) return
        viewModelScope.launch(Dispatchers.IO) {
            syncRichCollection(prev.shapes, newRich.shapes, { it.id }, { repository.deleteShape(it) }, { repository.upsertShape(it) })
            syncRichCollection(prev.textBoxes, newRich.textBoxes, { it.id }, { repository.deleteTextBox(it) }, { repository.upsertTextBox(it) })
            syncRichCollection(prev.images, newRich.images, { it.id }, { repository.deleteImage(it) }, { repository.upsertImage(it) })
            syncRichCollection(prev.tables, newRich.tables, { it.id }, { repository.deleteTable(it) }, { repository.upsertTable(it) })
            syncRichCollection(prev.quotes, newRich.quotes, { it.id }, { repository.deleteQuote(it) }, { repository.upsertQuote(it) })
            syncRichCollection(prev.dualLinks, newRich.dualLinks, { it.id }, { repository.deleteDualLink(it) }, { repository.upsertDualLink(it) })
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
            updatePageRich(targetPageId, recordUndo = true) { rich -> rich.copy(dualLinks = rich.dualLinks + link) }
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

    fun setLastUsedFontFamily(fontFamily: String) {
        viewModelScope.launch {
            preferences.setLastUsedFontFamily(fontFamily)
        }
    }

    fun insertRecognizedTextAsTextBox(
        text: String,
        pageIdOverride: String? = null,
        pageX: Float? = null,
        pageY: Float? = null,
        onInserted: ((TextBoxItem) -> Unit)? = null,
    ) {
        val pageId = pageIdOverride ?: _uiState.value.currentPage?.id ?: return
        if (text.isBlank()) return
        val w = 620f
        val h = 280f
        val (ix, iy) = resolveInsertionOrigin(pageId, pageX, pageY, w, h, defaultX = 80f, defaultY = 80f)
        val tb = TextBoxItem(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = _uiState.value.activeLayerId,
            text = text,
            x = ix,
            y = iy,
            width = w,
            height = h,
            fontFamily = _uiState.value.settings.lastUsedFontFamily,
            backgroundColorArgb = 0xEEFFFDF7.toInt(),
            createdAt = System.currentTimeMillis(),
            modifiedAt = System.currentTimeMillis(),
        )
        saveTextBox(tb)
        _uiState.update { it.copy(statusMessage = "Inserted recognized text") }
        onInserted?.invoke(tb)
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

    fun insertFileAttachment(
        uri: Uri,
        pageIdOverride: String? = null,
        pageX: Float? = null,
        pageY: Float? = null,
        onImageInserted: ((ImageItem) -> Unit)? = null,
    ) {
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.startsWith("image/")) {
            insertImageFromUri(
                uri = uri,
                pageIdOverride = pageIdOverride,
                pageX = pageX,
                pageY = pageY,
                onInserted = { img -> onImageInserted?.invoke(img) },
            )
            return
        }
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = context.contentResolver.query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "Attached_File"
                    val isPdf = mime.equals("application/pdf", ignoreCase = true) ||
                        fileName.endsWith(".pdf", ignoreCase = true)
                    val dir = File(context.filesDir, if (isPdf) "pdfs" else "attachments").apply { mkdirs() }
                    val safeExt = fileName.substringAfterLast('.', "").take(8).let { if (it.isNotBlank()) ".$it" else if (isPdf) ".pdf" else "" }
                    val dest = File(dir, "${UUID.randomUUID()}$safeExt")
                    val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                    input.use { inp -> FileOutputStream(dest).use { out -> inp.copyTo(out) } }
                    if (dest.length() == 0L) {
                        dest.delete()
                        return@runCatching null
                    }
                    val pdfCount = if (isPdf) {
                        runCatching { PdfDocumentEngine.inspectPdf(context, dest).pageCount }.getOrDefault(0)
                    } else 0
                    PendingImportedFile(
                        localFile = dest,
                        displayName = fileName,
                        mimeType = mime.ifBlank { if (isPdf) "application/pdf" else "*/*" },
                        isPdf = isPdf,
                        pdfPageCount = pdfCount,
                    )
                }.getOrNull()
            }
            if (prepared == null) {
                _uiState.update { it.copy(statusMessage = "Could not import selected file") }
            } else {
                _uiState.update { it.copy(pendingImportedFile = prepared) }
            }
        }
    }

    fun dismissPendingFileImport() {
        _uiState.update { it.copy(pendingImportedFile = null) }
    }

    fun insertPreparedFileCard(
        pageIdOverride: String? = null,
        pageX: Float? = null,
        pageY: Float? = null,
        onInserted: ((TextBoxItem) -> Unit)? = null,
    ) {
        val pending = _uiState.value.pendingImportedFile ?: return
        val pageId = pageIdOverride ?: _uiState.value.currentPage?.id ?: return
        val now = System.currentTimeMillis()
        val w = 380f
        val h = 78f
        val (ix, iy) = resolveInsertionOrigin(pageId, pageX, pageY, w, h, defaultX = 120f, defaultY = 140f)
        val tb = TextBoxItem(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = _uiState.value.activeLayerId,
            text = "📎 ${pending.displayName}",
            x = ix,
            y = iy,
            width = w,
            height = h,
            fontSizeSp = 15f,
            textColorArgb = 0xFF1A1C1E.toInt(),
            backgroundColorArgb = 0xFFE8F0FE.toInt(),
            attachmentFilePath = pending.localFile.absolutePath,
            attachmentMimeType = pending.mimeType,
            createdAt = now,
            modifiedAt = now,
        )
        saveTextBox(tb)
        _uiState.update { it.copy(pendingImportedFile = null, statusMessage = "Attached ${pending.displayName} (tap to open)") }
        onInserted?.invoke(tb)
    }

    fun importPreparedPdfIntoCurrentNote(
        selectedZeroBasedIndices: List<Int>? = null,
        onImported: (firstNewPageIndex: Int) -> Unit = {},
    ) {
        val pending = _uiState.value.pendingImportedFile ?: return
        val afterIdx = _uiState.value.currentPageIndex
        _uiState.update { it.copy(pendingImportedFile = null) }
        importPdfFilePagesIntoCurrentNote(
            pdfFile = pending.localFile,
            selectedZeroBasedIndices = selectedZeroBasedIndices,
            afterPageIndex = afterIdx,
            onImported = onImported,
        )
    }

    fun importPdfFilePagesIntoCurrentNote(
        pdfFile: File,
        selectedZeroBasedIndices: List<Int>? = null,
        afterPageIndex: Int = _uiState.value.currentPageIndex,
        onImported: (firstNewPageIndex: Int) -> Unit = {},
    ) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Importing PDF pages…") }
            val added = withContext(Dispatchers.IO) {
                val info = runCatching { PdfDocumentEngine.inspectPdf(context, pdfFile) }.getOrNull()
                    ?: return@withContext emptyList()
                val indices = (selectedZeroBasedIndices ?: (0 until info.pageCount).toList())
                    .filter { it in 0 until info.pageCount }
                if (indices.isEmpty()) return@withContext emptyList()
                repository.insertPdfPagesIntoNote(
                    noteId = meta.id,
                    afterPageIndex = afterPageIndex,
                    pdfFilePath = pdfFile.absolutePath,
                    pageSizesPt = info.pageSizesPt,
                    selectedPdfIndices = indices,
                )
            }
            if (added.isNotEmpty()) {
                val insertPos = (afterPageIndex + 1).coerceIn(0, _uiState.value.pages.size)
                val updated = _uiState.value.pages.toMutableList()
                updated.addAll(insertPos, added)
                _uiState.update {
                    it.copy(
                        pages = updated,
                        currentPageIndex = insertPos,
                        statusMessage = "Added ${added.size} PDF page(s)",
                    )
                }
                added.firstOrNull()?.let { p ->
                    prefetchPdfPage(p.resolvedPdfPath(meta.pdfFilePath), p.pdfPageIndex)
                }
                onImported(insertPos)
            } else {
                _uiState.update { it.copy(statusMessage = "No PDF pages imported") }
            }
        }
    }

    fun openPreparedPdfAsNewNote() {
        val pending = _uiState.value.pendingImportedFile ?: return
        _uiState.update { it.copy(pendingImportedFile = null) }
        viewModelScope.launch {
            val newMeta = withContext(Dispatchers.IO) {
                val info = runCatching { PdfDocumentEngine.inspectPdf(context, pending.localFile) }.getOrNull()
                    ?: return@withContext null
                if (info.pageCount <= 0) return@withContext null
                val title = pending.displayName.removeSuffix(".pdf").ifBlank { "Imported PDF" }
                repository.createPdfNote(
                    title = title,
                    pdfFilePath = pending.localFile.absolutePath,
                    pageSizesPt = info.pageSizesPt,
                    outlines = info.outlines,
                    parentFolderId = _uiState.value.noteMeta?.parentFolderId,
                )
            }
            if (newMeta != null) {
                loadNote(newMeta.id, forceReload = true)
            } else {
                _uiState.update { it.copy(statusMessage = "Could not open PDF as new note") }
            }
        }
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
        _uiState.update {
            it.copy(
                aiRegionBitmap = cropped,
                aiExtractedText = "",
                aiPendingContextLabel = if (cropped != null) "Selected Region" else "",
                aiPendingContextText = "",
                aiAnswer = "",
                aiLoading = cropped != null,
            )
        }
        if (cropped == null) return
        viewModelScope.launch {
            val extracted = PageOcrService.recognizeBitmap(cropped)
            _uiState.update {
                it.copy(
                    aiExtractedText = extracted,
                    aiPendingContextText = extracted,
                    aiLoading = false,
                )
            }
        }
    }

    fun attachCurrentPageContextToAiChat() {
        val st = _uiState.value
        val page = st.currentPage ?: return
        val pageNumber = st.currentPageIndex + 1
        viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                buildString {
                    val pdfPath = page.sourcePdfPath.ifBlank { st.noteMeta?.pdfFilePath.orEmpty() }
                    if (page.pdfPageIndex >= 0 && pdfPath.isNotBlank()) {
                        val cacheKey = "${pdfPath}#${page.pdfPageIndex}"
                        val pdfText = pdfTextCache[cacheKey]
                            ?: PdfDocumentEngine.extractPageText(context, File(pdfPath), page.pdfPageIndex)
                                .also { pdfTextCache[cacheKey] = it }
                        if (pdfText.isNotBlank()) append(pdfText.trim()).append("\n\n")
                    }
                    st.richElementsByPage[page.id]?.let { rich ->
                        rich.textBoxes.forEach { if (it.text.isNotBlank()) append(it.text.trim()).append("\n") }
                        rich.quotes.forEach { if (it.quotedText.isNotBlank()) append(it.quotedText.trim()).append("\n") }
                        rich.tables.forEach { t ->
                            t.cells.forEach { row ->
                                val joined = row.joinToString(" | ").trim()
                                if (joined.isNotBlank()) append(joined).append("\n")
                            }
                        }
                    }
                }.trim()
            }
            _uiState.update {
                it.copy(
                    aiPendingContextLabel = "Page $pageNumber",
                    aiPendingContextText = extracted.ifBlank { "(Page $pageNumber — no selectable text detected)" },
                    statusMessage = "Attached Page $pageNumber context to AI Chat",
                )
            }
        }
    }

    fun clearAiPendingAttachment() {
        _uiState.update {
            it.copy(
                aiRegionBitmap = null,
                aiExtractedText = "",
                aiPendingContextLabel = "",
                aiPendingContextText = "",
            )
        }
    }

    fun clearAiChatHistory() {
        val noteId = _uiState.value.noteMeta?.id ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.clearAiChatMessages(noteId) }
            _uiState.update { it.copy(aiAnswer = "", statusMessage = "AI chat history cleared") }
        }
    }

    fun sendAiChatMessage(rawPrompt: String) {
        val st = _uiState.value
        val noteId = st.noteMeta?.id ?: return
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || st.aiChatSending) return

        val pendingLabel = st.aiPendingContextLabel
        val pendingText = st.aiPendingContextText.ifBlank { st.aiExtractedText }
        val pendingBitmap = st.aiRegionBitmap
        val historySnapshot = st.aiChatMessages
        val now = System.currentTimeMillis()
        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            noteId = noteId,
            role = "user",
            content = prompt,
            contextLabel = pendingLabel,
            createdAt = now,
        )

        _uiState.update {
            it.copy(
                aiChatSending = true,
                aiRegionBitmap = null,
                aiExtractedText = "",
                aiPendingContextLabel = "",
                aiPendingContextText = "",
            )
        }

        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.addAiChatMessage(userMsg) }
            val reply = AiAssistantService.sendChatConversation(
                baseUrl = st.settings.aiBaseUrl,
                apiKey = st.settings.aiApiKey,
                model = st.settings.aiModel,
                history = historySnapshot,
                userPrompt = prompt,
                contextLabel = pendingLabel,
                contextText = pendingText,
                attachedImageBitmap = pendingBitmap,
            )
            val assistantMsg = AiChatMessage(
                id = UUID.randomUUID().toString(),
                noteId = noteId,
                role = "assistant",
                content = reply,
                contextLabel = "",
                createdAt = System.currentTimeMillis(),
            )
            withContext(Dispatchers.IO) { repository.addAiChatMessage(assistantMsg) }
            _uiState.update { it.copy(aiAnswer = reply, aiChatSending = false) }
        }
    }

    fun runCircleToAskAction(action: String, customQuestion: String = "") {
        val prompt = when {
            customQuestion.isNotBlank() -> customQuestion.trim()
            action.equals("Extract Text", ignoreCase = true) -> "Extract Text"
            action.equals("Explain", ignoreCase = true) -> "Explain this clearly step by step."
            action.equals("Solve", ignoreCase = true) -> "Solve this step by step and show the final answer."
            else -> action
        }
        sendAiChatMessage(prompt)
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
        searchJob?.cancel()
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            _uiState.update { it.copy(searchHits = emptyList()) }
            return
        }
        val st = _uiState.value
        val meta = st.noteMeta ?: return
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(180L)
            // Batch-extract uncached PDF pages ONCE per unique PDF file (avoids OOM & N-times PDDocument.load)
            val missingByPdf = LinkedHashMap<String, MutableList<Int>>()
            for (page in st.pages) {
                val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
                if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
                    val key = "$pdfPath#${page.pdfPageIndex}"
                    if (!pdfTextCache.containsKey(key)) {
                        missingByPdf.getOrPut(pdfPath) { ArrayList() }.add(page.pdfPageIndex)
                    }
                }
            }
            for ((pdfPath, indices) in missingByPdf) {
                val extracted = PdfDocumentEngine.extractPagesTextBatch(context, File(pdfPath), indices)
                for ((pIdx, txt) in extracted) {
                    pdfTextCache["$pdfPath#$pIdx"] = txt
                }
            }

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
                val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
                if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
                    val txt = pdfTextCache["$pdfPath#${page.pdfPageIndex}"].orEmpty()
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

    // Audio Recording, Playback Bar & Audio-Synced Ink Replay
    private fun startAudioTicker() {
        audioTickerJob?.cancel()
        audioTickerJob = viewModelScope.launch {
            while (true) {
                delay(120L)
                if (audioEngine.isRecording) {
                    _uiState.update { it.copy(recordingElapsedMs = audioEngine.currentRecordingOffsetMs()) }
                } else if (_uiState.value.playingAudioId != null) {
                    val pos = audioEngine.currentPositionMs()
                    val dur = audioEngine.durationMs()
                    _uiState.update {
                        it.copy(
                            audioPositionMs = pos,
                            audioDurationMs = if (dur > 0L) dur else it.audioDurationMs,
                            audioPaused = audioEngine.isPaused,
                        )
                    }
                } else {
                    break
                }
            }
        }
    }

    fun startAudioRecording() {
        if (!audioEngine.isRecording) {
            toggleAudioRecording()
        }
    }

    fun toggleAudioRecording() {
        val meta = _uiState.value.noteMeta ?: return
        val page = _uiState.value.currentPage ?: return
        if (audioEngine.isRecording) {
            audioTickerJob?.cancel()
            val res = audioEngine.stopRecording()
            _uiState.update { it.copy(isRecordingAudio = false, recordingElapsedMs = 0L) }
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
                _uiState.update {
                    it.copy(
                        audioAttachments = listOf(attachment) + it.audioAttachments,
                        statusMessage = "Audio saved (${formatAudioTime(durationMs)})",
                    )
                }
                viewModelScope.launch(Dispatchers.IO) { repository.addAudioAttachment(attachment) }
            } else {
                _uiState.update { it.copy(statusMessage = "Recording too short — discarded") }
            }
        } else {
            stopAudioPlayback()
            val id = UUID.randomUUID().toString()
            val started = audioEngine.startRecording(meta.id, id)
            if (started != null) {
                _uiState.update {
                    it.copy(
                        isRecordingAudio = true,
                        recordingElapsedMs = 0L,
                        statusMessage = "Recording audio… strokes are synced",
                    )
                }
                startAudioTicker()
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
                    val displayName = context.contentResolver.query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Attached Audio ${_uiState.value.audioAttachments.size + 1}"
                    val dest = File(dir, "$id.m4a")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    }
                    if (!dest.exists() || dest.length() == 0L) {
                        dest.delete()
                        return@runCatching null
                    }
                    val durationMs = AudioRecorderPlayer.extractDurationMs(dest.absolutePath)
                    AudioAttachment(id, meta.id, page.id, displayName, dest.absolutePath, durationMs, System.currentTimeMillis())
                }.getOrNull()
            } ?: run {
                _uiState.update { it.copy(statusMessage = "Could not import audio file") }
                return@launch
            }
            withContext(Dispatchers.IO) { repository.addAudioAttachment(attachment) }
            _uiState.update {
                it.copy(
                    audioAttachments = listOf(attachment) + it.audioAttachments,
                    statusMessage = "Added audio \"${attachment.title}\"",
                )
            }
        }
    }

    fun playOrStopAudio(audio: AudioAttachment) {
        if (_uiState.value.playingAudioId == audio.id) {
            stopAudioPlayback()
            return
        }
        viewModelScope.launch {
            val syncs = withContext(Dispatchers.IO) { repository.getAudioSyncsForAudio(audio.id) }
            val syncMap = syncs.associate { it.strokeId to it.offsetMs }
            val speed = _uiState.value.audioPlaybackSpeed
            val started = audioEngine.play(audio.filePath, seekMs = 0, speed = speed) {
                audioTickerJob?.cancel()
                _uiState.update {
                    it.copy(
                        playingAudioId = null,
                        audioPaused = false,
                        audioPositionMs = 0L,
                        activeAudioSyncMap = emptyMap(),
                    )
                }
            }
            if (started) {
                val dur = audioEngine.durationMs().takeIf { it > 0L } ?: audio.durationMs
                if (dur > 0L && audio.durationMs == 0L) {
                    launch(Dispatchers.IO) { repository.updateAudioDuration(audio.id, dur) }
                }
                _uiState.update { st ->
                    st.copy(
                        playingAudioId = audio.id,
                        audioPaused = false,
                        audioPositionMs = 0L,
                        audioDurationMs = dur,
                        activeAudioSyncMap = syncMap,
                        audioAttachments = st.audioAttachments.map { if (it.id == audio.id && it.durationMs == 0L) it.copy(durationMs = dur) else it },
                    )
                }
                startAudioTicker()
            } else {
                _uiState.update { it.copy(statusMessage = "Unable to play audio clip") }
            }
        }
    }

    fun togglePauseResumeAudio() {
        val activeId = _uiState.value.playingAudioId ?: return
        if (audioEngine.isPaused) {
            if (audioEngine.resume()) {
                _uiState.update { it.copy(audioPaused = false) }
                startAudioTicker()
            }
        } else {
            if (audioEngine.pause()) {
                _uiState.update { it.copy(audioPaused = true, audioPositionMs = audioEngine.currentPositionMs()) }
            } else {
                val clip = _uiState.value.audioAttachments.firstOrNull { it.id == activeId }
                if (clip != null) playOrStopAudio(clip)
            }
        }
    }

    fun seekAudio(positionMs: Long) {
        if (_uiState.value.playingAudioId == null) return
        val maxDur = _uiState.value.audioDurationMs.coerceAtLeast(audioEngine.durationMs()).coerceAtLeast(1000L)
        val clamped = positionMs.coerceIn(0L, maxDur)
        audioEngine.seekTo(clamped.toInt())
        _uiState.update { it.copy(audioPositionMs = clamped) }
    }

    fun skipAudioBy(deltaMs: Long) {
        if (_uiState.value.playingAudioId == null) return
        val cur = audioEngine.currentPositionMs().takeIf { it > 0L } ?: _uiState.value.audioPositionMs
        seekAudio(cur + deltaMs)
    }

    fun setAudioSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        audioEngine.setPlaybackSpeed(clamped)
        _uiState.update { it.copy(audioPlaybackSpeed = clamped) }
        viewModelScope.launch { preferences.setAudioPlaybackSpeed(clamped) }
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val cur = _uiState.value.audioPlaybackSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - cur) < 0.05f }.coerceAtLeast(0)
        setAudioSpeed(speeds[(idx + 1) % speeds.size])
    }

    fun toggleAudioInkSync() {
        val next = !_uiState.value.settings.audioInkSyncEnabled
        viewModelScope.launch { preferences.setAudioInkSyncEnabled(next) }
    }

    fun renameAudio(audio: AudioAttachment, newTitle: String) {
        val trimmed = newTitle.trim().ifEmpty { audio.title }
        _uiState.update { st ->
            st.copy(audioAttachments = st.audioAttachments.map { if (it.id == audio.id) it.copy(title = trimmed) else it })
        }
        viewModelScope.launch(Dispatchers.IO) { repository.renameAudioAttachment(audio.id, trimmed) }
    }

    fun stopAudioPlayback() {
        audioTickerJob?.cancel()
        audioEngine.stopPlayback()
        _uiState.update {
            it.copy(
                playingAudioId = null,
                audioPaused = false,
                audioPositionMs = 0L,
                audioDurationMs = 0L,
                activeAudioSyncMap = emptyMap(),
            )
        }
    }

    fun deleteAudio(audio: AudioAttachment) {
        val wasPlaying = _uiState.value.playingAudioId == audio.id
        if (wasPlaying) stopAudioPlayback()
        _uiState.update {
            it.copy(
                audioAttachments = it.audioAttachments.filterNot { a -> a.id == audio.id },
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAudioAttachment(audio.id)
            runCatching { File(audio.filePath).delete() }
        }
    }

    // Outlines, AI Outline, Quick Annotations, Bookmarks & Full Page Management
    fun addOutlineForCurrentPage(title: String) {
        val page = _uiState.value.currentPage ?: return
        addOutlineForPage(page.id, title)
    }

    fun addOutlineForPage(pageId: String, title: String) {
        val meta = _uiState.value.noteMeta ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val entry = withContext(Dispatchers.IO) { repository.addOutline(meta.id, pageId, trimmed) }
            _uiState.update { it.copy(outlines = it.outlines + entry, statusMessage = "Added to outline") }
        }
    }

    fun generateAiOutline() {
        val st = _uiState.value
        val meta = st.noteMeta ?: return
        if (st.outlineGenerating || st.pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(outlineGenerating = true) }
            val entries = withContext(Dispatchers.IO) {
                val pagesToScan = st.pages.take(60)
                val missingByPdf = LinkedHashMap<String, MutableList<Int>>()
                for (page in pagesToScan) {
                    val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
                    if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
                        val key = "$pdfPath#${page.pdfPageIndex}"
                        if (!pdfTextCache.containsKey(key)) {
                            missingByPdf.getOrPut(pdfPath) { ArrayList() }.add(page.pdfPageIndex)
                        }
                    }
                }
                for ((pdfPath, indices) in missingByPdf) {
                    val extracted = PdfDocumentEngine.extractPagesTextBatch(context, File(pdfPath), indices)
                    for ((pIdx, txt) in extracted) {
                        pdfTextCache["$pdfPath#$pIdx"] = txt
                    }
                }

                val pageTexts = pagesToScan.mapIndexed { idx, page ->
                    val sb = StringBuilder()
                    val pdfPath = page.resolvedPdfPath(meta.pdfFilePath)
                    if (pdfPath.isNotBlank() && page.pdfPageIndex >= 0) {
                        val pdfTxt = pdfTextCache["$pdfPath#${page.pdfPageIndex}"].orEmpty()
                        if (pdfTxt.isNotBlank()) sb.append(pdfTxt).append('\n')
                    }
                    st.richElementsByPage[page.id]?.textBoxes?.forEach { tb ->
                        if (tb.text.isNotBlank() && tb.attachmentFilePath.isBlank()) sb.append(tb.text).append('\n')
                    }
                    st.richElementsByPage[page.id]?.quotes?.forEach { q ->
                        if (q.quotedText.isNotBlank()) sb.append(q.quotedText).append('\n')
                    }
                    idx to sb.toString()
                }
                val embedded = if (meta.isPdfDocument && meta.pdfFilePath.isNotBlank()) {
                    runCatching { PdfDocumentEngine.inspectPdf(context, File(meta.pdfFilePath)).outlines }.getOrDefault(emptyList())
                } else emptyList()

                val generated = AiAssistantService.generateOutline(
                    noteTitle = meta.title,
                    pageTexts = pageTexts,
                    embeddedPdfOutlines = embedded,
                    baseUrl = st.settings.aiBaseUrl,
                    apiKey = st.settings.aiApiKey,
                    model = st.settings.aiModel,
                )
                val outlineModels = generated.mapIndexed { order, (title, pIdx, level) ->
                    val targetPageId = st.pages.getOrNull(pIdx.coerceIn(0, st.pages.lastIndex))?.id ?: st.pages.first().id
                    OutlineEntry(
                        id = UUID.randomUUID().toString(),
                        noteId = meta.id,
                        pageId = targetPageId,
                        title = title,
                        level = level,
                        sortOrder = order,
                        isAiGenerated = true,
                    )
                }
                if (outlineModels.isNotEmpty()) {
                    repository.replaceOutlines(meta.id, outlineModels)
                }
                outlineModels
            }
            _uiState.update {
                it.copy(
                    outlines = if (entries.isNotEmpty()) entries else it.outlines,
                    outlineGenerating = false,
                    statusMessage = if (entries.isNotEmpty()) "Generated ${entries.size} outline item(s)" else "No headings found to outline",
                )
            }
        }
    }

    fun deleteOutline(id: String) {
        _uiState.update { it.copy(outlines = it.outlines.filterNot { o -> o.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { repository.deleteOutline(id) }
    }

    fun addQuickAnnotationForPage(pageId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val quote = QuoteMarkupItem(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            kind = QuoteMarkupKind.HIGHLIGHT,
            colorArgb = 0x66FFEB3B,
            rects = emptyList(),
            quotedText = trimmed,
            noteComment = "",
            createdAt = System.currentTimeMillis(),
        )
        saveQuote(quote)
        _uiState.update { it.copy(statusMessage = "Annotation added") }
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

    fun adjustPageMargins(
        pageId: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        applyToAllPages: Boolean = false,
        shiftLiveStrokes: (pageId: String, dx: Float, dy: Float) -> List<RawStrokeData> = { _, _, _ -> emptyList() },
        onUpdated: () -> Unit = {},
    ) {
        val safeLeft = left.coerceIn(0f, 600f)
        val safeTop = top.coerceIn(0f, 600f)
        val safeRight = right.coerceIn(0f, 600f)
        val safeBottom = bottom.coerceIn(0f, 600f)

        val st = _uiState.value
        val targetIds = if (applyToAllPages) st.pages.mapTo(LinkedHashSet()) { it.id } else setOf(pageId)
        val updatedPagesList = ArrayList<PageModel>()
        val updatedRichMap = LinkedHashMap<String, PageRichElements>()
        val shiftedRawStrokes = ArrayList<RawStrokeData>()
        val newInitialStrokes = st.initialStrokesByPage.toMutableMap()
        val newRichByPage = st.richElementsByPage.toMutableMap()

        val nextPages = st.pages.map { p ->
            if (p.id !in targetIds) {
                p
            } else {
                val dx = safeLeft - p.marginLeftPx
                val dy = safeTop - p.marginTopPx
                val nextPage = p.copy(
                    marginLeftPx = safeLeft,
                    marginTopPx = safeTop,
                    marginRightPx = safeRight,
                    marginBottomPx = safeBottom,
                )
                updatedPagesList.add(nextPage)

                if (kotlin.math.abs(dx) >= 0.01f || kotlin.math.abs(dy) >= 0.01f) {
                    val curRich = st.richElementsByPage[p.id]
                    if (curRich != null) {
                        val shiftedRich = shiftPageRichElements(curRich, dx, dy)
                        newRichByPage[p.id] = shiftedRich
                        updatedRichMap[p.id] = shiftedRich
                    }
                    val liveShifted = shiftLiveStrokes(p.id, dx, dy)
                    if (liveShifted.isNotEmpty()) {
                        shiftedRawStrokes.addAll(liveShifted)
                        newInitialStrokes[p.id] = liveShifted
                    } else {
                        val existingInitial = st.initialStrokesByPage[p.id].orEmpty()
                        if (existingInitial.isNotEmpty()) {
                            val shiftedInit = existingInitial.map { s ->
                                s.copy(transform = s.transform.translated(dx, dy))
                            }
                            shiftedRawStrokes.addAll(shiftedInit)
                            newInitialStrokes[p.id] = shiftedInit
                        }
                    }
                }
                nextPage
            }
        }

        if (updatedPagesList.isEmpty()) return

        _uiState.update { cur ->
            cur.copy(
                pages = nextPages,
                richElementsByPage = newRichByPage,
                initialStrokesByPage = newInitialStrokes,
                statusMessage = if (applyToAllPages) "Margins updated for all pages" else "Page margins updated",
            )
        }

        val noteId = st.noteMeta?.id
        persistScope.launch {
            val strokeEntities = shiftedRawStrokes.map { raw ->
                val bounds = raw.computeWorldBounds()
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
            repository.updatePagesMarginsAndContent(updatedPagesList, updatedRichMap, strokeEntities)
            if (noteId != null) repository.touchNoteModified(noteId)
        }
        onUpdated()
    }

    private fun shiftPageRichElements(rich: PageRichElements, dx: Float, dy: Float): PageRichElements =
        rich.copy(
            textBoxes = rich.textBoxes.map { it.copy(x = it.x + dx, y = it.y + dy) },
            images = rich.images.map { it.copy(x = it.x + dx, y = it.y + dy) },
            shapes = rich.shapes.map {
                it.copy(
                    startX = it.startX + dx,
                    startY = it.startY + dy,
                    endX = it.endX + dx,
                    endY = it.endY + dy,
                )
            },
            tables = rich.tables.map { it.copy(x = it.x + dx, y = it.y + dy) },
            quotes = rich.quotes.map { q ->
                q.copy(
                    rects = q.rects.map { r ->
                        Rect2D(r.left + dx, r.top + dy, r.right + dx, r.bottom + dy)
                    },
                )
            },
            dualLinks = rich.dualLinks.map { it.copy(targetX = it.targetX + dx, targetY = it.targetY + dy) },
        )

    fun addPage(onAdded: (Int) -> Unit = {}) {
        if (_uiState.value.content?.unboundedNote == true) return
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

    fun addPageWithTheme(theme: PaperTheme, onAdded: (Int) -> Unit = {}) {
        if (_uiState.value.content?.unboundedNote == true) return
        val meta = _uiState.value.noteMeta ?: return
        val afterIdx = _uiState.value.currentPageIndex
        val template = _uiState.value.pages.getOrNull(afterIdx)
        viewModelScope.launch {
            val newPage = withContext(Dispatchers.IO) {
                repository.addPage(meta.id, afterIdx, template, customTheme = theme)
            } ?: return@launch
            val updated = _uiState.value.pages.toMutableList()
            val insertIdx = (afterIdx + 1).coerceIn(0, updated.size)
            updated.add(insertIdx, newPage)
            _uiState.update {
                it.copy(
                    pages = updated,
                    currentPageIndex = insertIdx,
                    statusMessage = "Added ${theme.style.displayName} page",
                )
            }
            onAdded(insertIdx)
        }
    }

    fun addImageUriAsPage(uri: Uri, onAdded: (Int) -> Unit = {}) {
        val meta = _uiState.value.noteMeta ?: return
        val afterIdx = _uiState.value.currentPageIndex
        val layerId = _uiState.value.activeLayerId
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "imgpage_${UUID.randomUUID()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    } ?: return@runCatching null
                    if (dest.length() == 0L) {
                        dest.delete()
                        return@runCatching null
                    }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(dest.absolutePath, opts)
                    val nw = opts.outWidth.coerceAtLeast(1).toFloat()
                    val nh = opts.outHeight.coerceAtLeast(1).toFloat()
                    repository.insertImageAsPage(meta.id, afterIdx, dest.absolutePath, nw, nh, layerId)
                }.getOrNull()
            }
            if (res == null) {
                _uiState.update { it.copy(statusMessage = "Could not add photo as page") }
                return@launch
            }
            val (newPage, imgItem) = res
            val updated = _uiState.value.pages.toMutableList()
            val insertIdx = (afterIdx + 1).coerceIn(0, updated.size)
            updated.add(insertIdx, newPage)
            _uiState.update {
                it.copy(
                    pages = updated,
                    currentPageIndex = insertIdx,
                    richElementsByPage = it.richElementsByPage + (newPage.id to PageRichElements(images = listOf(imgItem))),
                    statusMessage = "Photo added as Page ${insertIdx + 1}",
                )
            }
            onAdded(insertIdx)
        }
    }

    fun addBitmapAsPage(bitmap: Bitmap, onAdded: (Int) -> Unit = {}) {
        val meta = _uiState.value.noteMeta ?: run {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        val afterIdx = _uiState.value.currentPageIndex
        val layerId = _uiState.value.activeLayerId
        val nw = bitmap.width.coerceAtLeast(1).toFloat()
        val nh = bitmap.height.coerceAtLeast(1).toFloat()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(dir, "cam_${UUID.randomUUID()}.jpg")
                    FileOutputStream(dest).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out) }
                    repository.insertImageAsPage(meta.id, afterIdx, dest.absolutePath, nw, nh, layerId)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
            if (res == null) return@launch
            val (newPage, imgItem) = res
            val updated = _uiState.value.pages.toMutableList()
            val insertIdx = (afterIdx + 1).coerceIn(0, updated.size)
            updated.add(insertIdx, newPage)
            _uiState.update {
                it.copy(
                    pages = updated,
                    currentPageIndex = insertIdx,
                    richElementsByPage = it.richElementsByPage + (newPage.id to PageRichElements(images = listOf(imgItem))),
                    statusMessage = "Camera photo added as Page ${insertIdx + 1}",
                )
            }
            onAdded(insertIdx)
        }
    }

    fun preparePdfForPageRangePicker(uri: Uri) {
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver.query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                        ?: "Document.pdf"
                    val dir = File(context.filesDir, "pdfs").apply { mkdirs() }
                    val dest = File(dir, "${UUID.randomUUID()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    } ?: return@runCatching null
                    val info = PdfDocumentEngine.inspectPdf(context, dest)
                    if (info.pageCount <= 0) {
                        dest.delete()
                        return@runCatching null
                    }
                    PendingImportedFile(dest, name, "application/pdf", true, info.pageCount)
                }.getOrNull()
            }
            if (prepared != null) {
                _uiState.update { it.copy(pendingPdfPagePicker = prepared) }
            } else {
                _uiState.update { it.copy(statusMessage = "Could not open selected PDF") }
            }
        }
    }

    fun dismissPdfPageRangePicker() {
        _uiState.update { it.copy(pendingPdfPagePicker = null) }
    }

    fun importEntirePdfUri(uri: Uri, onImported: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, "pdfs").apply { mkdirs() }
                    val dest = File(dir, "${UUID.randomUUID()}.pdf")
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(dest).use { out -> inp.copyTo(out) }
                    } ?: return@runCatching null
                    dest
                }.getOrNull()
            }
            if (file != null) {
                importPdfFilePagesIntoCurrentNote(file, selectedZeroBasedIndices = null, onImported = onImported)
            } else {
                _uiState.update { it.copy(statusMessage = "Could not import PDF") }
            }
        }
    }

    fun reorderPages(orderedPageIds: List<String>) {
        val meta = _uiState.value.noteMeta ?: return
        val currentMap = _uiState.value.pages.associateBy { it.id }
        val activePageId = _uiState.value.currentPage?.id
        val reordered = orderedPageIds.mapNotNull { currentMap[it] }
        if (reordered.size != _uiState.value.pages.size) return
        val newActiveIdx = reordered.indexOfFirst { it.id == activePageId }.coerceAtLeast(0)
        _uiState.update {
            it.copy(
                pages = reordered,
                currentPageIndex = newActiveIdx,
                statusMessage = "Pages reordered",
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderPages(meta.id, orderedPageIds)
        }
    }

    fun duplicatePage(pageId: String) {
        if (_uiState.value.content?.unboundedNote == true) return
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
                    loadVersion = st.loadVersion + 1,
                )
            }
        }
    }

    fun batchDuplicatePages(pageIds: List<String>) {
        val meta = _uiState.value.noteMeta ?: return
        if (pageIds.isEmpty()) return
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                repository.pastePagesFromNote(
                    targetNoteId = meta.id,
                    afterPageIndex = _uiState.value.currentPageIndex,
                    sourceNoteId = meta.id,
                    sourcePageIds = pageIds,
                )
            }
            if (added.isNotEmpty()) {
                _uiState.update { it.copy(statusMessage = "Duplicated ${added.size} page(s)") }
                loadNote(meta.id, forceReload = true)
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
        movePagesToTrash(setOf(pageId))
    }

    fun movePagesToTrash(pageIds: Set<String>) {
        val meta = _uiState.value.noteMeta ?: return
        if (pageIds.isEmpty()) return
        viewModelScope.launch {
            val moved = withContext(Dispatchers.IO) { repository.movePagesToTrash(meta.id, pageIds) }
            if (moved.isEmpty()) {
                _uiState.update { it.copy(statusMessage = "A note must keep at least 1 page") }
                return@launch
            }
            val movedSet = moved.toSet()
            _uiState.update { state ->
                val remaining = state.pages.filter { it.id !in movedSet }
                state.copy(
                    pages = remaining,
                    currentPageIndex = state.currentPageIndex.coerceIn(0, (remaining.size - 1).coerceAtLeast(0)),
                    statusMessage = "Moved ${moved.size} page(s) to Trash",
                )
            }
        }
    }

    fun restorePageFromTrash(pageId: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) { repository.restorePageFromTrash(pageId) }
            if (restored != null) {
                _uiState.update { it.copy(statusMessage = "Page restored") }
                loadNote(meta.id, forceReload = true)
            }
        }
    }

    fun deleteTrashedPagePermanently(pageId: String) {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePagePermanently(meta.id, pageId)
            _uiState.update { it.copy(statusMessage = "Page deleted permanently") }
        }
    }

    fun emptyTrashedPages() {
        val meta = _uiState.value.noteMeta ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.emptyTrashedPagesForNote(meta.id)
            _uiState.update { it.copy(statusMessage = "Page trash emptied") }
        }
    }

    fun copyPagesToClipboard(pageIds: List<String>) {
        val meta = _uiState.value.noteMeta ?: return
        if (pageIds.isEmpty()) return
        com.fossnotes.core.model.PageClipboardStore.setPages(meta.id, pageIds)
        _uiState.update { it.copy(statusMessage = "Copied ${pageIds.size} page(s) — paste in this or any other note") }
    }

    fun pasteCopiedPages(onPasted: (Int) -> Unit = {}) {
        val meta = _uiState.value.noteMeta ?: return
        val srcNoteId = com.fossnotes.core.model.PageClipboardStore.sourceNoteId ?: return
        val srcPageIds = com.fossnotes.core.model.PageClipboardStore.copiedPageIds
        if (srcPageIds.isEmpty()) return
        val afterIdx = _uiState.value.currentPageIndex
        viewModelScope.launch {
            val pasted = withContext(Dispatchers.IO) {
                repository.pastePagesFromNote(
                    targetNoteId = meta.id,
                    afterPageIndex = afterIdx,
                    sourceNoteId = srcNoteId,
                    sourcePageIds = srcPageIds,
                )
            }
            if (pasted.isNotEmpty()) {
                _uiState.update { it.copy(statusMessage = "Pasted ${pasted.size} page(s)") }
                loadNote(meta.id, forceReload = true)
                onPasted((afterIdx + 1).coerceAtLeast(0))
            } else {
                _uiState.update { it.copy(statusMessage = "Could not paste copied pages") }
            }
        }
    }

    fun splitPagesToNewNote(
        pageIds: List<String>,
        newTitle: String,
        removeOriginals: Boolean,
        onCreated: (NoteMeta) -> Unit = {},
    ) {
        val meta = _uiState.value.noteMeta ?: return
        if (pageIds.isEmpty()) return
        viewModelScope.launch {
            val newMeta = withContext(Dispatchers.IO) {
                repository.splitPagesToNewNote(meta.id, pageIds, newTitle, removeOriginals)
            }
            if (newMeta != null) {
                if (removeOriginals) {
                    val movedSet = pageIds.toSet()
                    _uiState.update { st ->
                        val rem = st.pages.filter { it.id !in movedSet }
                        st.copy(
                            pages = if (rem.isNotEmpty()) rem else st.pages,
                            currentPageIndex = st.currentPageIndex.coerceIn(0, (rem.size - 1).coerceAtLeast(0)),
                            statusMessage = "Split into \"${newMeta.title}\"",
                        )
                    }
                } else {
                    _uiState.update { it.copy(statusMessage = "Created \"${newMeta.title}\" (${newMeta.totalPagesCount}P)") }
                }
                onCreated(newMeta)
            } else {
                _uiState.update { it.copy(statusMessage = "Split failed") }
            }
        }
    }

    fun mergeNotesIntoCurrent(sourceNoteIds: List<String>, onMerged: () -> Unit = {}) {
        val meta = _uiState.value.noteMeta ?: return
        if (sourceNoteIds.isEmpty()) return
        viewModelScope.launch {
            val totalAdded = withContext(Dispatchers.IO) {
                var count = 0
                for (srcId in sourceNoteIds) {
                    count += repository.mergeNoteIntoNote(meta.id, srcId, null).size
                }
                count
            }
            if (totalAdded > 0) {
                _uiState.update { it.copy(statusMessage = "Merged $totalAdded page(s) into note") }
                loadNote(meta.id, forceReload = true)
                onMerged()
            } else {
                _uiState.update { it.copy(statusMessage = "No pages merged") }
            }
        }
    }

    fun mergeNotesIntoNewNote(otherNoteIds: List<String>, newTitle: String) {
        val meta = _uiState.value.noteMeta ?: return
        val allIds = listOf(meta.id) + otherNoteIds.filter { it != meta.id }
        viewModelScope.launch {
            val merged = withContext(Dispatchers.IO) {
                repository.mergeNotesIntoNewNote(allIds, newTitle)
            }
            if (merged != null) {
                _uiState.update { it.copy(statusMessage = "Created merged note \"${merged.title}\"") }
                loadNote(merged.id, forceReload = true)
            } else {
                _uiState.update { it.copy(statusMessage = "Merge failed") }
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
        val noteId = _uiState.value.noteMeta?.id ?: run {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        persistScope.launch {
            val savedPath = runCatching {
                val dir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                val file = File(dir, "$pageId.png")
                FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 90, out) }
                file.absolutePath
            }.getOrNull()
            if (!bitmap.isRecycled) bitmap.recycle()
            if (savedPath != null) {
                repository.updatePageThumbnail(pageId, savedPath)
                if (isCoverPage) repository.updateNoteThumbnail(noteId, savedPath)
                val now = System.currentTimeMillis()
                _uiState.update { state ->
                    state.copy(
                        pages = state.pages.map { p ->
                            if (p.id == pageId) p.copy(thumbnailPath = savedPath, modifiedAt = now) else p
                        },
                    )
                }
            }
        }
    }
}
