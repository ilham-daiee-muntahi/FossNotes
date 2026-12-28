package com.fossnotes.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.database.LoadedNoteBundle
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.database.TrashedPageEntry
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.Folder
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.Label
import com.fossnotes.core.model.LibraryItemTypeFilter
import com.fossnotes.core.model.LibrarySortBy
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PaperOrientation
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TextSelectionMode
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.core.sync.AutoBackupStatusInfo
import com.fossnotes.core.sync.CloudSyncManager
import com.fossnotes.core.sync.CloudSyncUiState
import com.fossnotes.core.sync.GoogleDriveOAuthManager
import com.fossnotes.core.sync.GoogleOAuthFlowState
import com.fossnotes.core.sync.LocalBackupManager
import com.fossnotes.core.sync.SafTreeHelper
import com.fossnotes.core.sync.SyncWorkScheduler
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.FossNotesArchiveCodec
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

enum class LibrarySection(val label: String) {
    ALL("All"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
    TRASH("Trash"),
    FOLDERS("Folders"),
    LABELS("Labels"),
}

data class LibraryUiState(
    val section: LibrarySection = LibrarySection.ALL,
    val typeFilter: LibraryItemTypeFilter = LibraryItemTypeFilter.ALL,
    val folderStack: List<Folder> = emptyList(),
    val selectedLabelId: String? = null,
    val folders: List<Folder> = emptyList(),
    val notes: List<NoteMeta> = emptyList(),
    val filteredFolders: List<Folder> = emptyList(),
    val filteredNotes: List<NoteMeta> = emptyList(),
    val trashedPages: List<TrashedPageEntry> = emptyList(),
    val allFolders: List<Folder> = emptyList(),
    val labels: List<Label> = emptyList(),
    val searchQuery: String = "",
    val isGridMode: Boolean = true,
    val totalActiveNotes: Int = 0,
    val storageUsedBytes: Long = 0L,
    val settings: EditorSettings = EditorSettings(),
    val settingsLoaded: Boolean = false,
    val syncState: CloudSyncUiState = CloudSyncUiState(),
    val oauthState: GoogleOAuthFlowState = GoogleOAuthFlowState(),
    val autoBackupInfo: AutoBackupStatusInfo = AutoBackupStatusInfo(false, "", 0L, 0L),
    val statusMessage: String? = null,
) {
    val currentFolderId: String? get() = folderStack.lastOrNull()?.id
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
    private val preferences: EditorPreferences,
    private val localBackupManager: LocalBackupManager,
    private val cloudSyncManager: CloudSyncManager,
    private val googleDriveOAuthManager: GoogleDriveOAuthManager,
) : ViewModel() {

    private val section = MutableStateFlow(LibrarySection.ALL)
    private val typeFilter = MutableStateFlow(LibraryItemTypeFilter.ALL)
    private val folderStack = MutableStateFlow<List<Folder>>(emptyList())
    private val selectedLabelId = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val optimisticGridMode = MutableStateFlow<Boolean?>(null)
    private val optimisticSortBy = MutableStateFlow<LibrarySortBy?>(null)
    private val storageUsedBytes = MutableStateFlow(0L)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val autoBackupInfo = MutableStateFlow(AutoBackupStatusInfo(false, "", 0L, 0L))

    init {
        viewModelScope.launch {
            preferences.ensureFirstLaunchRecorded()
            refreshStorageStats()
            refreshAutoBackupInfo()
        }
    }

    private val foldersFlow = combine(section, folderStack, searchQuery) { sec, stack, query ->
        Triple(sec, stack.lastOrNull()?.id, query.trim())
    }.flatMapLatest { (sec, folderId, query) ->
        if (query.isNotEmpty()) flowOf(emptyList())
        else when (sec) {
            LibrarySection.ALL, LibrarySection.FOLDERS -> repository.observeFolders(folderId)
            LibrarySection.TRASH -> repository.observeTrashFolders()
            else -> flowOf(emptyList())
        }
    }

    private val notesFlow = combine(section, folderStack, selectedLabelId, searchQuery) { sec, stack, labelId, query ->
        QueryKey(sec, stack.lastOrNull()?.id, labelId, query.trim())
    }.flatMapLatest { key ->
        if (key.query.isNotEmpty()) repository.searchNotesByTitle(key.query)
        else when (key.section) {
            LibrarySection.ALL, LibrarySection.FOLDERS -> repository.observeNotesInFolder(key.folderId)
            LibrarySection.FAVORITES -> repository.observeFavoriteNotes()
            LibrarySection.RECENT -> repository.observeRecentNotes()
            LibrarySection.TRASH -> repository.observeTrashNotes()
            LibrarySection.LABELS -> if (key.labelId != null) {
                repository.observeNotesByLabel(key.labelId)
            } else {
                repository.observeAllLabeledNotes()
            }
        }
    }

    private data class QueryKey(
        val section: LibrarySection,
        val folderId: String?,
        val labelId: String?,
        val query: String,
    )

    private val navFlow = combine(section, typeFilter, folderStack, selectedLabelId, searchQuery) { sec, filter, stack, labelId, query ->
        LibraryUiState(
            section = sec,
            typeFilter = filter,
            folderStack = stack,
            selectedLabelId = labelId,
            searchQuery = query,
        )
    }

    private val effectiveSettingsFlow = combine(
        preferences.settingsFlow,
        optimisticSortBy,
        optimisticGridMode,
    ) { settings, optSort, optGrid ->
        val resolvedSort = optSort ?: settings.librarySortBy
        val resolvedGrid = optGrid ?: settings.libraryGridMode
        if (resolvedSort == settings.librarySortBy && resolvedGrid == settings.libraryGridMode) {
            settings
        } else {
            settings.copy(librarySortBy = resolvedSort, libraryGridMode = resolvedGrid)
        }
    }

    private val metaFlow = combine(
        repository.observeActiveNoteCount(),
        storageUsedBytes,
        effectiveSettingsFlow,
        statusMessage,
    ) { noteCount, bytes, settings, status ->
        MetaPack(settings.libraryGridMode, noteCount, bytes, settings, status)
    }

    private data class MetaPack(
        val isGridMode: Boolean,
        val totalActiveNotes: Int,
        val storageUsedBytes: Long,
        val settings: EditorSettings,
        val statusMessage: String?,
    )

    private val syncExtrasFlow = combine(
        cloudSyncManager.syncState,
        googleDriveOAuthManager.authState,
        autoBackupInfo,
    ) { sync, oauth, backupInfo ->
        Triple(sync, oauth, backupInfo)
    }

    private val extrasFlow = combine(
        repository.observeAllActiveFolders(),
        repository.observeLabels(),
        repository.observeAllTrashedPages(),
        syncExtrasFlow,
    ) { allFolders, labels, trashedPages, syncPack ->
        ExtrasPack(allFolders, labels, trashedPages, syncPack.first, syncPack.second, syncPack.third)
    }

    private data class ExtrasPack(
        val allFolders: List<Folder>,
        val labels: List<Label>,
        val trashedPages: List<TrashedPageEntry>,
        val syncState: CloudSyncUiState,
        val oauthState: GoogleOAuthFlowState,
        val autoBackupInfo: AutoBackupStatusInfo,
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        navFlow,
        foldersFlow,
        notesFlow,
        extrasFlow,
        metaFlow,
    ) { base, folders, notes, extras, meta ->
        val sortBy = meta.settings.librarySortBy
        val baseFolders = when (base.typeFilter) {
            LibraryItemTypeFilter.ALL, LibraryItemTypeFilter.FOLDER -> folders
            LibraryItemTypeFilter.PDF, LibraryItemTypeFilter.NOTE -> emptyList()
        }
        val baseNotes = when (base.typeFilter) {
            LibraryItemTypeFilter.ALL -> notes
            LibraryItemTypeFilter.PDF -> notes.filter { it.isPdfDocument }
            LibraryItemTypeFilter.NOTE -> notes.filter { !it.isPdfDocument }
            LibraryItemTypeFilter.FOLDER -> emptyList()
        }
        // Preserve Recent section's lastOpenedAt DESC ordering under default sort
        val sortedNotes = if (base.section == LibrarySection.RECENT && sortBy == LibrarySortBy.MODIFIED_DESC) {
            baseNotes.sortedWith(compareByDescending<NoteMeta> { it.lastOpenedAt }.thenByDescending { it.modifiedAt })
        } else {
            sortBy.sortNotes(baseNotes)
        }
        base.copy(
            folders = folders,
            notes = notes,
            filteredFolders = sortBy.sortFolders(baseFolders),
            filteredNotes = sortedNotes,
            trashedPages = extras.trashedPages,
            allFolders = sortBy.sortFolders(extras.allFolders),
            labels = extras.labels,
            isGridMode = meta.isGridMode,
            totalActiveNotes = meta.totalActiveNotes,
            storageUsedBytes = meta.storageUsedBytes,
            settings = meta.settings,
            settingsLoaded = true,
            syncState = extras.syncState,
            oauthState = extras.oauthState,
            autoBackupInfo = extras.autoBackupInfo,
            statusMessage = meta.statusMessage,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun refreshAutoBackupInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            autoBackupInfo.value = localBackupManager.getAutoBackupStatusInfo()
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun showMessage(msg: String) {
        statusMessage.value = msg
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val filesSize = folderSizeBytes(context.filesDir)
            val dbSize = folderSizeBytes(context.getDatabasePath("fossnotes_library.db").parentFile)
            storageUsedBytes.value = filesSize + dbSize
        }
    }

    private fun folderSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    fun selectSection(newSection: LibrarySection) {
        section.value = newSection
        if (newSection != LibrarySection.ALL && newSection != LibrarySection.FOLDERS) {
            folderStack.value = emptyList()
        }
        if (newSection != LibrarySection.LABELS) {
            selectedLabelId.value = null
        }
        searchQuery.value = ""
    }

    fun selectTypeFilter(filter: LibraryItemTypeFilter) {
        typeFilter.value = filter
    }

    fun selectLabel(labelId: String?) {
        selectedLabelId.value = labelId
    }

    fun openFolder(folder: Folder) {
        if (section.value != LibrarySection.FOLDERS) {
            section.value = LibrarySection.ALL
        }
        if (typeFilter.value == LibraryItemTypeFilter.FOLDER) {
            typeFilter.value = LibraryItemTypeFilter.ALL
        }
        folderStack.value = folderStack.value + folder
        searchQuery.value = ""
    }

    /** Builds the full ancestor breadcrumb stack when jumping directly to a nested folder from the drawer. */
    fun openFolderFromDrawer(folder: Folder) {
        val byId = uiState.value.allFolders.associateBy { it.id }
        val chain = ArrayList<Folder>()
        val visited = HashSet<String>()
        var cur: Folder? = folder
        while (cur != null && visited.add(cur.id)) {
            chain.add(cur)
            cur = cur.parentId?.let { byId[it] }
        }
        chain.reverse()
        section.value = LibrarySection.FOLDERS
        if (typeFilter.value == LibraryItemTypeFilter.FOLDER) {
            typeFilter.value = LibraryItemTypeFilter.ALL
        }
        folderStack.value = chain
        searchQuery.value = ""
    }

    fun popToFolder(index: Int) {
        folderStack.value = if (index < 0) emptyList() else folderStack.value.take(index + 1)
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun toggleGridMode() {
        val next = !uiState.value.isGridMode
        optimisticGridMode.value = next
        viewModelScope.launch(Dispatchers.IO) {
            preferences.setLibraryGridMode(next)
        }
    }

    fun setSortBy(sortBy: LibrarySortBy) {
        if (uiState.value.settings.librarySortBy == sortBy) return
        optimisticSortBy.value = sortBy
        viewModelScope.launch(Dispatchers.IO) {
            preferences.setLibrarySortBy(sortBy)
        }
    }

    fun createFolder(title: String, coverColorArgb: Int = 0xFF4A78C2.toInt()) {
        viewModelScope.launch {
            repository.createFolder(title, parentId = folderStack.value.lastOrNull()?.id, coverColorArgb = coverColorArgb)
        }
    }

    fun createLabel(name: String, colorArgb: Int) {
        viewModelScope.launch {
            repository.createLabel(name, colorArgb)
        }
    }

    fun deleteLabel(labelId: String) {
        viewModelScope.launch {
            if (selectedLabelId.value == labelId) selectedLabelId.value = null
            repository.deleteLabel(labelId)
        }
    }

    fun toggleNoteLabel(noteId: String, labelId: String, attached: Boolean) {
        viewModelScope.launch {
            repository.toggleNoteLabel(noteId, labelId, attached)
        }
    }

    fun createQuickNote(onCreated: (String) -> Unit) {
        createNote(
            title = "Quick Note",
            paperSpec = PaperSpec.A4,
            orientation = PaperOrientation.PORTRAIT,
            paperTheme = PaperTheme.WHITE,
            onCreated = onCreated,
        )
    }

    fun createInfiniteCanvas(onCreated: (String) -> Unit) {
        createNote(
            title = "Infinite Canvas",
            paperSpec = PaperSpec.UNBOUNDED,
            orientation = PaperOrientation.PORTRAIT,
            paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.DOT_GRID),
            onCreated = onCreated,
        )
    }

    fun createVerticalScrollNote(onCreated: (String) -> Unit) {
        createNote(
            title = "Vertical Scroll",
            paperSpec = PaperSpec.VERTICAL_SCROLL,
            orientation = PaperOrientation.PORTRAIT,
            paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.RULED),
            onCreated = onCreated,
        )
    }

    fun createNote(
        title: String,
        paperSpec: PaperSpec,
        orientation: PaperOrientation,
        paperTheme: PaperTheme,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val note = repository.createNote(
                title = title,
                parentFolderId = folderStack.value.lastOrNull()?.id,
                paperSpec = paperSpec,
                orientation = orientation,
                paperTheme = paperTheme,
            )
            refreshStorageStats()
            onCreated(note.id)
        }
    }

    fun importDocumentUri(uri: Uri, onImported: (String) -> Unit) {
        viewModelScope.launch {
            val name = queryDisplayName(uri) ?: "Imported Document"
            val lower = name.lowercase()
            val resultId = withContext(Dispatchers.IO) {
                if (lower.endsWith(".fossnote")) {
                    importFossNotesStream(uri)
                } else {
                    importPdfStream(uri, name.removeSuffix(".pdf").removeSuffix(".PDF"))
                }
            }
            if (resultId != null) {
                refreshStorageStats()
                statusMessage.value = "Imported \"$name\""
                onImported(resultId)
            } else {
                statusMessage.value = "Could not import document"
            }
        }
    }

    private suspend fun importPdfStream(uri: Uri, title: String): String? {
        val pdfDir = File(context.filesDir, "pdfs").apply { mkdirs() }
        val dest = File(pdfDir, "${UUID.randomUUID()}.pdf")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            val info = PdfDocumentEngine.inspectPdf(context, dest)
            val meta = repository.createPdfNote(
                title = title,
                pdfFilePath = dest.absolutePath,
                pageSizesPt = info.pageSizesPt,
                outlines = info.outlines,
                parentFolderId = folderStack.value.lastOrNull()?.id,
            )
            runCatching {
                val coverBmp = PdfDocumentEngine.renderPdfPageBitmap(dest, 0, 520)
                if (coverBmp != null) {
                    val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                    val thumbFile = File(thumbDir, "${meta.id}_cover.png")
                    FileOutputStream(thumbFile).use { out ->
                        coverBmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, out)
                    }
                    coverBmp.recycle()
                    repository.updateNoteThumbnail(meta.id, thumbFile.absolutePath)
                }
            }
            meta.id
        }.onFailure {
            runCatching { dest.delete() }
        }.getOrNull()
    }

    private suspend fun importFossNotesStream(uri: Uri): String? {
        return runCatching {
            val payload = context.contentResolver.openInputStream(uri)?.use { input ->
                FossNotesArchiveCodec.readArchive(input)
            } ?: return null
            val strokesEntityMap = payload.strokesByPage.mapValues { (_, list) ->
                list.map { raw ->
                    val b = raw.computeWorldBounds()
                    StrokeEntity(
                        id = raw.id,
                        pageId = raw.pageId,
                        layerId = raw.layerId,
                        creationTimeMs = raw.creationTimeMs,
                        inkStrokeBlob = InkStrokeProtoCodec.encode(raw),
                        left = b.left,
                        top = b.top,
                        right = b.right,
                        bottom = b.bottom,
                        localTransform = raw.transform.serialize(),
                    )
                }
            }
            val bundle = LoadedNoteBundle(
                meta = payload.meta,
                content = payload.content,
                pages = payload.pages,
                layers = payload.layers,
                strokesByPage = strokesEntityMap,
                richElementsByPage = payload.richElementsByPage,
                outlines = payload.outlines,
            )
            repository.importLoadedBundle(bundle, parentFolderId = folderStack.value.lastOrNull()?.id).id
        }.getOrNull()
    }

    fun importImageUriAsNote(uri: Uri, prefix: String = "Image Note", onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val noteId = withContext(Dispatchers.IO) {
                runCatching {
                    val imgDir = File(context.filesDir, "images").apply { mkdirs() }
                    val dest = File(imgDir, "${UUID.randomUUID()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    val title = queryDisplayName(uri)?.substringBeforeLast('.') ?: prefix
                    val meta = repository.createNote(
                        title = title,
                        parentFolderId = folderStack.value.lastOrNull()?.id,
                        paperSpec = PaperSpec.A4,
                        paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
                    )
                    val bundle = repository.loadNoteBundle(meta.id) ?: return@runCatching meta.id
                    val page = bundle.pages.firstOrNull() ?: return@runCatching meta.id
                    val layer = bundle.layers.firstOrNull()?.id.orEmpty()
                    repository.upsertImage(
                        ImageItem(
                            id = UUID.randomUUID().toString(),
                            pageId = page.id,
                            layerId = layer,
                            filePath = dest.absolutePath,
                            x = 80f,
                            y = 100f,
                            width = 1080f,
                            height = 1400f,
                            createdAt = System.currentTimeMillis(),
                        ),
                    )
                    meta.id
                }.getOrNull()
            }
            if (noteId != null) {
                refreshStorageStats()
                onCreated(noteId)
            } else {
                statusMessage.value = "Image import failed"
            }
        }
    }

    fun createScannedDocumentNote(filePath: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val noteId = withContext(Dispatchers.IO) {
                val meta = repository.createNote(
                    title = "Scanned Document",
                    parentFolderId = folderStack.value.lastOrNull()?.id,
                    paperSpec = PaperSpec.A4,
                    paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
                )
                val bundle = repository.loadNoteBundle(meta.id) ?: return@withContext meta.id
                val page = bundle.pages.firstOrNull() ?: return@withContext meta.id
                val layer = bundle.layers.firstOrNull()?.id.orEmpty()
                repository.upsertImage(
                    ImageItem(
                        id = UUID.randomUUID().toString(),
                        pageId = page.id,
                        layerId = layer,
                        filePath = filePath,
                        x = 60f,
                        y = 60f,
                        width = 1120f,
                        height = 1580f,
                        createdAt = System.currentTimeMillis(),
                    ),
                )
                meta.id
            }
            refreshStorageStats()
            onCreated(noteId)
        }
    }

    fun exportLocalBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val result = localBackupManager.exportBackupToUri(uri)
            statusMessage.value = if (result.success) {
                "Backed up ${result.noteCount} note(s) (${formatByteSize(result.sizeBytes)})"
            } else {
                result.errorMessage ?: "Local backup failed"
            }
        }
    }

    fun restoreLocalBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val restored = runCatching { localBackupManager.restoreBackupFromUri(uri, preserveIds = true) }.getOrDefault(-1)
            refreshStorageStats()
            statusMessage.value = if (restored >= 0) "Restored $restored note(s) from backup" else "Restore failed"
        }
    }

    fun runAutoLocalBackupNow() {
        viewModelScope.launch {
            statusMessage.value = "Creating local backup (overwriting previous)..."
            val result = localBackupManager.performAutoLocalBackup()
            refreshAutoBackupInfo()
            refreshStorageStats()
            statusMessage.value = if (result.success) {
                val mirrorSuffix = if (result.mirroredToCustomFolder) " + synced to backup folder" else ""
                "Auto-backup saved: ${result.noteCount} note(s) (${formatByteSize(result.sizeBytes)})$mirrorSuffix"
            } else {
                result.errorMessage ?: "Automatic backup failed"
            }
        }
    }

    fun restoreLatestAutoBackup() {
        viewModelScope.launch {
            val restored = runCatching { localBackupManager.restoreLatestAutoBackup() }.getOrDefault(-1)
            refreshStorageStats()
            statusMessage.value = when {
                restored > 0 -> "Restored $restored note(s) from automatic local backup"
                restored == 0 -> "Automatic backup archive contained 0 notes"
                else -> "No automatic local backup found yet"
            }
        }
    }

    fun setAutoLocalBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoLocalBackupEnabled(enabled)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncAutoBackupSchedule(context, updated)
            statusMessage.value = if (enabled) {
                "Automatic local backup ON (every ${updated.autoLocalBackupIntervalDays} days)"
            } else {
                "Automatic local backup turned OFF"
            }
        }
    }

    fun setAutoLocalBackupIntervalDays(days: Int) {
        viewModelScope.launch {
            preferences.setAutoLocalBackupIntervalDays(days)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncAutoBackupSchedule(context, updated)
            statusMessage.value = "Automatic backup interval set to every $days day(s)"
        }
    }

    fun setAutoLocalBackupFolder(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            val label = withContext(Dispatchers.IO) { SafTreeHelper.resolveTreeLabel(context.contentResolver, treeUri) }
            preferences.setAutoLocalBackupFolder(treeUri.toString(), label)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncAutoBackupSchedule(context, updated)
            statusMessage.value = "Auto-backup folder set to \"$label\" (daily, overwrites previous backup)"
            viewModelScope.launch(Dispatchers.IO) {
                localBackupManager.performAutoLocalBackup()
                refreshAutoBackupInfo()
            }
        }
    }

    fun completeFirstLaunchBackupFolder(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            val label = withContext(Dispatchers.IO) { SafTreeHelper.resolveTreeLabel(context.contentResolver, treeUri) }
            preferences.setAutoLocalBackupEnabled(true)
            preferences.setAutoLocalBackupFolder(treeUri.toString(), label)
            preferences.setBackupSetupCompleted(true)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncAutoBackupSchedule(context, updated)
            statusMessage.value = "Daily local backup set to \"$label\""
            viewModelScope.launch(Dispatchers.IO) {
                localBackupManager.performAutoLocalBackup()
                refreshAutoBackupInfo()
            }
        }
    }

    fun skipFirstLaunchBackupSetup() {
        viewModelScope.launch(Dispatchers.IO) {
            preferences.setBackupSetupCompleted(true)
        }
    }

    fun clearAutoLocalBackupFolder() {
        viewModelScope.launch {
            preferences.setAutoLocalBackupFolder("", "")
            statusMessage.value = "Using default app backup folder"
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun formatByteSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    // Note & folder mutations
    fun renameNote(id: String, title: String) = viewModelScope.launch { repository.renameNote(id, title) }
    fun toggleNoteFavorite(note: NoteMeta) = viewModelScope.launch { repository.setNoteFavorite(note.id, !note.isFavorite) }
    fun toggleNoteLocked(note: NoteMeta) = viewModelScope.launch { repository.setNoteLocked(note.id, !note.isLocked) }
    fun moveNoteToTrash(id: String) = viewModelScope.launch { repository.setNoteTrash(id, true) }
    fun restoreNote(id: String) = viewModelScope.launch { repository.setNoteTrash(id, false) }
    fun deleteNoteForever(id: String) = viewModelScope.launch {
        repository.deleteNotePermanently(id)
        refreshStorageStats()
    }
    fun moveNoteToFolder(id: String, folderId: String?) = viewModelScope.launch { repository.moveNoteToFolder(id, folderId) }

    fun renameFolder(id: String, title: String) = viewModelScope.launch { repository.renameFolder(id, title) }
    fun moveFolderToTrash(id: String) = viewModelScope.launch { repository.setFolderTrash(id, true) }
    fun restoreFolder(id: String) = viewModelScope.launch { repository.setFolderTrash(id, false) }
    fun deleteFolderForever(id: String) = viewModelScope.launch { repository.deleteFolderPermanently(id) }
    fun restoreTrashedPage(pageId: String) = viewModelScope.launch {
        val restored = withContext(Dispatchers.IO) { repository.restorePageFromTrash(pageId) }
        if (restored != null) {
            refreshStorageStats()
            statusMessage.value = "Page restored to note"
        }
    }

    fun deleteTrashedPageForever(noteId: String, pageId: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { repository.deletePagePermanently(noteId, pageId) }
        refreshStorageStats()
        statusMessage.value = "Deleted page permanently"
    }

    fun emptyTrash() = viewModelScope.launch {
        val trashedPagesSnap = uiState.value.trashedPages
        withContext(Dispatchers.IO) {
            repository.emptyTrash()
            trashedPagesSnap.forEach { entry ->
                repository.deletePagePermanently(entry.page.noteId, entry.page.id)
            }
        }
        refreshStorageStats()
        statusMessage.value = "Trash emptied"
    }

    fun triggerCloudSync() {
        viewModelScope.launch {
            val result = cloudSyncManager.syncNow()
            refreshStorageStats()
            statusMessage.value = result.summary
        }
    }

    fun setCloudSyncProvider(provider: String) {
        viewModelScope.launch {
            preferences.setCloudSyncProvider(provider)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncCloudSchedule(context, updated)
        }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setCloudSyncEnabled(enabled)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncCloudSchedule(context, updated)
            statusMessage.value = if (enabled) "Background cloud sync enabled" else "Background cloud sync paused"
        }
    }

    fun setCloudBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setCloudBackupEnabled(enabled)
            statusMessage.value = if (enabled) "Cloud backup snapshot enabled" else "Cloud backup snapshot disabled"
        }
    }

    fun saveGoogleOAuthClientConfig(clientId: String, clientSecret: String, redirectMode: String) {
        viewModelScope.launch {
            preferences.setGoogleOAuthClientConfig(clientId, clientSecret, redirectMode)
            statusMessage.value = "Google OAuth client settings saved"
        }
    }

    fun startGoogleDriveSignIn(
        clientId: String,
        clientSecret: String,
        redirectMode: String,
        onLaunchBrowser: (Uri) -> Unit,
    ) {
        viewModelScope.launch {
            val result = googleDriveOAuthManager.beginSignIn(
                clientId = clientId,
                clientSecret = clientSecret,
                redirectMode = redirectMode,
                onSignInSuccess = {
                    viewModelScope.launch {
                        val updated = preferences.settingsFlow.first()
                        SyncWorkScheduler.syncCloudSchedule(context, updated)
                        val syncRes = cloudSyncManager.syncNow()
                        refreshStorageStats()
                        statusMessage.value = syncRes.summary
                    }
                },
            )
            result.onSuccess { authUri ->
                onLaunchBrowser(authUri)
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Could not start Google sign-in"
            }
        }
    }

    fun cancelGoogleDriveSignIn() {
        googleDriveOAuthManager.cancelActiveSignIn()
        statusMessage.value = "Google sign-in cancelled"
    }

    fun connectGoogleDriveWithToken(accessToken: String, refreshToken: String = "") {
        viewModelScope.launch {
            statusMessage.value = "Verifying Google Drive token..."
            val res = googleDriveOAuthManager.connectWithDirectToken(accessToken, refreshToken)
            res.onSuccess { email ->
                val updated = preferences.settingsFlow.first()
                SyncWorkScheduler.syncCloudSchedule(context, updated)
                val syncRes = cloudSyncManager.syncNow()
                refreshStorageStats()
                statusMessage.value = "Connected ($email) · ${syncRes.summary}"
            }.onFailure { err ->
                statusMessage.value = err.message ?: "Google Drive token verification failed"
            }
        }
    }

    fun connectCloudSyncFolder(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(treeUri, flags) }
            val label = withContext(Dispatchers.IO) { SafTreeHelper.resolveTreeLabel(context.contentResolver, treeUri) }
            preferences.setCloudSyncFolder(treeUri.toString(), label)
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncCloudSchedule(context, updated)
            val syncRes = cloudSyncManager.syncNow()
            refreshStorageStats()
            statusMessage.value = "Folder \"$label\" · ${syncRes.summary}"
        }
    }

    fun disconnectCloudSyncFolder() {
        viewModelScope.launch {
            preferences.clearCloudSyncFolder()
            val updated = preferences.settingsFlow.first()
            SyncWorkScheduler.syncCloudSchedule(context, updated)
            statusMessage.value = "Sync folder disconnected"
        }
    }

    fun batchMoveNotesToTrash(ids: Set<String>) = viewModelScope.launch {
        ids.forEach { repository.setNoteTrash(it, true) }
        if (ids.isNotEmpty()) statusMessage.value = "Moved ${ids.size} item(s) to Trash"
    }

    fun batchToggleFavorite(ids: Set<String>, makeFavorite: Boolean) = viewModelScope.launch {
        ids.forEach { repository.setNoteFavorite(it, makeFavorite) }
    }

    fun batchRestoreNotes(ids: Set<String>) = viewModelScope.launch {
        ids.forEach { repository.setNoteTrash(it, false) }
        if (ids.isNotEmpty()) statusMessage.value = "Restored ${ids.size} item(s)"
    }

    fun batchDeleteNotesForever(ids: Set<String>) = viewModelScope.launch {
        ids.forEach { repository.deleteNotePermanently(it) }
        refreshStorageStats()
        if (ids.isNotEmpty()) statusMessage.value = "Deleted ${ids.size} item(s)"
    }

    fun batchMoveNotesToFolder(ids: Set<String>, folderId: String?) = viewModelScope.launch {
        ids.forEach { repository.moveNoteToFolder(it, folderId) }
        if (ids.isNotEmpty()) statusMessage.value = "Moved ${ids.size} item(s)"
    }

    // Settings updates
    fun setAddPageMode(mode: AddPageMode) = viewModelScope.launch { preferences.setAddPageMode(mode) }
    fun setPageNumberPosition(pos: PageNumberPosition) = viewModelScope.launch { preferences.setPageNumberPosition(pos) }
    fun setTextSelectionMode(mode: TextSelectionMode) = viewModelScope.launch { preferences.setTextSelectionMode(mode) }
    fun setFreeMovingPage(enabled: Boolean) = viewModelScope.launch { preferences.setFreeMovingPage(enabled) }
    fun setDragResistance(value: Float) = viewModelScope.launch { preferences.setDragResistance(value) }
    fun setAdaptiveStrokeWidth(enabled: Boolean) = viewModelScope.launch { preferences.setAdaptiveStrokeWidth(enabled) }
    fun setShowMiniMap(enabled: Boolean) = viewModelScope.launch { preferences.setShowMiniMap(enabled) }
    fun setShowTabsBar(enabled: Boolean) = viewModelScope.launch { preferences.setShowTabsBar(enabled) }
    fun setInstantDictionaryEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setInstantDictionaryEnabled(enabled) }
    fun setAutoShapeSnap(enabled: Boolean) = viewModelScope.launch { preferences.setAutoShapeSnap(enabled) }
    fun setShowAlignmentGuides(enabled: Boolean) = viewModelScope.launch { preferences.setShowAlignmentGuides(enabled) }
    fun setDisplayTheme(theme: AppDisplayTheme) = viewModelScope.launch { preferences.setDisplayTheme(theme) }
    fun setDarkCanvasInversion(enabled: Boolean) = viewModelScope.launch { preferences.setDarkCanvasInversion(enabled) }
    fun setCanvasInversionMode(mode: CanvasInversionMode) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setCanvasInversionMode", mode.name)
        preferences.setCanvasInversionMode(mode)
    }
    fun setPdfInversionMode(mode: PdfInversionMode) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setPdfInversionMode", mode.name)
        preferences.setPdfInversionMode(mode)
    }
    fun setMiniMapPosition(position: MiniMapPosition) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setMiniMapPosition", position.name)
        preferences.setMiniMapPosition(position)
    }
    fun setEraserAutoReturn(enabled: Boolean) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setEraserAutoReturn", "enabled=$enabled")
        preferences.setEraserAutoReturn(enabled)
    }
    fun setDebugOverlayEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setDebugOverlayEnabled(enabled)
    }
    fun setAppLanguageTag(tag: String) = viewModelScope.launch { preferences.setAppLanguageTag(tag) }
    fun setStylusOnly(enabled: Boolean) = viewModelScope.launch { preferences.setStylusOnly(enabled) }
    fun setStylusButtonAction(action: StylusButtonAction) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setStylusButtonAction", action.name)
        preferences.setStylusButtonAction(action)
    }
    fun setStylusSecondaryButtonAction(action: StylusButtonAction) = viewModelScope.launch {
        DebugTraceLogger.log("Settings", "setStylusSecondaryButtonAction", action.name)
        preferences.setStylusSecondaryButtonAction(action)
    }
    fun setUndoGestureEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setUndoGestureEnabled(enabled) }
    fun setToolbarItems(items: List<ToolbarItemId>) = viewModelScope.launch { preferences.setToolbarItems(items) }
    fun setAiConfig(baseUrl: String, apiKey: String, model: String) = viewModelScope.launch {
        preferences.setAiConfig(baseUrl, apiKey, model)
        statusMessage.value = "AI provider settings saved"
    }
    fun setCloudSyncConfig(syncEnabled: Boolean, backupEnabled: Boolean, account: String) = viewModelScope.launch {
        preferences.setCloudSyncConfig(syncEnabled, backupEnabled, account)
        val updated = preferences.settingsFlow.first()
        SyncWorkScheduler.syncCloudSchedule(context, updated)
        statusMessage.value = "Sync & backup settings updated"
    }

    /** Clears the configured cloud account and disables sync/backup (Log out). */
    fun signOutCloudAccount() = viewModelScope.launch {
        googleDriveOAuthManager.signOut()
        preferences.clearCloudSyncFolder()
        val updated = preferences.settingsFlow.first()
        SyncWorkScheduler.syncCloudSchedule(context, updated)
        statusMessage.value = "Signed out of Google Drive & cloud sync"
    }
}
