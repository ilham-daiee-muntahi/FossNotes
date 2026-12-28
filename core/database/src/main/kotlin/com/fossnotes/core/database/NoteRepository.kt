package com.fossnotes.core.database

import android.content.Context
import androidx.room.withTransaction
import com.fossnotes.core.model.AiChatMessage
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.AudioStrokeSync
import com.fossnotes.core.model.CustomSticker
import com.fossnotes.core.model.DocumentSummary
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.FavoriteBrushPreset
import com.fossnotes.core.model.Folder
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.Label
import com.fossnotes.core.model.NoteContent
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.OutlineEntry
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PageRotation
import com.fossnotes.core.model.PaperOrientation
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.PenPreset
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class DuplicatedPageResult(
    val page: PageModel,
    val strokes: List<StrokeEntity>,
    val richElements: PageRichElements,
)

data class LoadedNoteBundle(
    val meta: NoteMeta,
    val content: NoteContent,
    val pages: List<PageModel>,
    val layers: List<PageLayer>,
    val strokesByPage: Map<String, List<StrokeEntity>>,
    val richElementsByPage: Map<String, PageRichElements> = emptyMap(),
    val outlines: List<OutlineEntry> = emptyList(),
    val audioAttachments: List<AudioAttachment> = emptyList(),
    val summary: DocumentSummary? = null,
)

data class TrashedPageEntry(
    val page: PageModel,
    val noteTitle: String,
    val noteIsLocked: Boolean = false,
)

@Singleton
class NoteRepository private constructor(
    private val libraryDb: LibraryDatabase,
    private val contentDb: ContentDatabase,
    private val appFilesDir: File?,
) {
    @Inject
    constructor(
        libraryDb: LibraryDatabase,
        contentDb: ContentDatabase,
        @ApplicationContext context: Context,
    ) : this(libraryDb, contentDb, context.filesDir)

    /** Secondary constructor for unit tests without an Android Context. */
    constructor(
        libraryDb: LibraryDatabase,
        contentDb: ContentDatabase,
    ) : this(libraryDb, contentDb, null)

    private val json = Json { ignoreUnknownKeys = true }

    private val allowedManagedDirs = setOf(
        "thumbnails",
        "images",
        "synced_media",
        "snips",
        "pdfs",
        "audio",
        "attachments",
        "stickers",
        "scans",
    )

    private fun safeDeleteManagedFile(path: String) {
        if (path.isBlank()) return
        runCatching {
            val target = File(path).canonicalFile
            val filesRoot = appFilesDir?.canonicalFile
            if (filesRoot != null) {
                val allowed = allowedManagedDirs.any { sub ->
                    val dir = File(filesRoot, sub).canonicalFile
                    target.path.startsWith(dir.path + File.separator)
                }
                if (allowed && target.isFile) {
                    target.delete()
                }
            } else {
                // Unit-test fallback when constructed without Context: still restrict to managed subdirs
                val parentName = target.parentFile?.name.orEmpty()
                val grandParentName = target.parentFile?.parentFile?.name.orEmpty()
                if ((parentName in allowedManagedDirs || grandParentName in allowedManagedDirs) && target.isFile) {
                    target.delete()
                }
            }
        }
    }

    private fun escapeLikeQuery(query: String): String =
        query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    fun observeFolders(parentId: String?): Flow<List<Folder>> =
        libraryDb.folderDao().observeChildren(parentId).map { list -> list.map { it.toModel() } }

    fun observeAllActiveFolders(): Flow<List<Folder>> =
        libraryDb.folderDao().observeAllActive().map { list -> list.map { it.toModel() } }

    fun observeTrashFolders(): Flow<List<Folder>> =
        libraryDb.folderDao().observeTrash().map { list -> list.map { it.toModel() } }

    fun observeLabels(): Flow<List<Label>> =
        libraryDb.labelDao().observeAll().map { list -> list.map { it.toModel() } }

    fun observeActiveNoteCount(): Flow<Int> = libraryDb.noteMetaDao().observeActiveCount()

    fun observeNotesInFolder(parentFolderId: String?): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeInFolder(parentFolderId))

    fun observeAllActiveNotes(): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeAllActive())

    fun observeFavoriteNotes(): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeFavorites())

    fun observeRecentNotes(): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeRecent())

    fun observeTrashNotes(): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeTrash())

    fun observeAllLabeledNotes(): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeAllLabeled())

    fun observeNotesByLabel(labelId: String): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeByLabel(labelId))

    fun searchNotesByTitle(query: String): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().searchByTitle(escapeLikeQuery(query)))

    private fun attachLabels(notesFlow: Flow<List<NoteMetaEntity>>): Flow<List<NoteMeta>> =
        combine(notesFlow, libraryDb.labelDao().observeAllCrossRefs()) { notes, refs ->
            val byNote = refs.groupBy({ it.noteId }, { it.labelId })
            notes.map { it.toModel(byNote[it.id].orEmpty()) }
        }

    suspend fun getAllActiveNoteIds(): List<String> =
        libraryDb.noteMetaDao().getAllActive().map { it.id }

    suspend fun getAllActiveNotesOnce(): List<NoteMeta> =
        libraryDb.noteMetaDao().getAllActive().map { it.toModel() }

    suspend fun getNoteMeta(noteId: String): NoteMeta? =
        libraryDb.noteMetaDao().getById(noteId)?.toModel()

    fun observePenPresets(): Flow<List<PenPreset>> =
        libraryDb.penPresetDao().observeAll().map { list -> list.map { it.toModel() } }

    fun observeCustomStickers(): Flow<List<CustomSticker>> =
        libraryDb.customStickerDao().observeAll().map { list -> list.map { it.toModel() } }

    suspend fun saveCustomSticker(name: String, filePath: String): CustomSticker {
        val sticker = CustomSticker(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Sticker" },
            filePath = filePath,
            createdAt = System.currentTimeMillis(),
        )
        libraryDb.customStickerDao().upsert(sticker.toEntity())
        return sticker
    }

    suspend fun renameCustomSticker(id: String, name: String) {
        libraryDb.customStickerDao().rename(id, name.trim().ifEmpty { "Sticker" })
    }

    suspend fun deleteCustomSticker(id: String) {
        val existing = libraryDb.customStickerDao().getById(id)
        libraryDb.customStickerDao().deleteById(id)
        if (existing != null && existing.filePath.isNotBlank()) {
            safeDeleteManagedFile(existing.filePath)
        }
    }

    fun observeFavoriteBrushes(): Flow<List<FavoriteBrushPreset>> =
        libraryDb.favoriteBrushDao().observeAll().map { list -> list.map { it.toModel() } }

    suspend fun addFavoriteBrush(preset: FavoriteBrushPreset) {
        libraryDb.favoriteBrushDao().upsert(preset.toEntity())
    }

    suspend fun deleteFavoriteBrush(id: String) {
        libraryDb.favoriteBrushDao().deleteById(id)
    }

    suspend fun ensureDefaultPenPresets() {
        val dao = libraryDb.penPresetDao()
        val existing = dao.getAll()
        val palette = listOf(
            0xFF000000.toInt(),
            0xFF4C6EF5.toInt(),
            0xFF5D4037.toInt(),
            0xFF8E54E9.toInt(),
            0xFFD93829.toInt(),
            0xFF2E7D32.toInt(),
        )
        val hlPalette = listOf(
            0x66F5BE18.toInt(),
            0x66FFEB3B.toInt(),
            0x66A5D6A7.toInt(),
            0x6690CAF9.toInt(),
            0x66F48FB1.toInt(),
            0x66CE93D8.toInt(),
        )
        if (existing.isEmpty()) {
            val defaults = listOf(
                PenPreset("preset_fountain", ToolKind.FOUNTAIN, 0, 0, palette, listOf(2.5f, 4f, 6f, 9f, 14f), isSelected = true, sortOrder = 0),
                PenPreset("preset_calligraphy", ToolKind.CALLIGRAPHY, 0, 1, palette, listOf(4f, 7.5f, 11f, 15f, 20f), sortOrder = 1),
                PenPreset("preset_ballpoint", ToolKind.BALLPOINT, 1, 0, palette, listOf(1.5f, 3f, 5f, 8f, 12f), sortOrder = 2),
                PenPreset("preset_pencil", ToolKind.PENCIL, 2, 0, palette, listOf(1.5f, 3.5f, 6f, 10f, 15f), sortOrder = 3),
                PenPreset("preset_highlighter", ToolKind.HIGHLIGHTER, 0, 1, hlPalette, listOf(10f, 16f, 22f, 30f, 40f), sortOrder = 4),
                PenPreset("preset_dashed", ToolKind.DASHED, 3, 0, palette, listOf(2f, 4f, 6f, 9f, 12f), sortOrder = 5),
                PenPreset("preset_shape", ToolKind.SHAPE, 0, 0, palette, listOf(2.5f, 4f, 6f, 9f, 12f), sortOrder = 6),
            )
            dao.upsertAll(defaults.map { it.toEntity() })
        } else {
            if (existing.none { it.toolKind == ToolKind.CALLIGRAPHY.name }) {
                dao.upsert(
                    PenPreset("preset_calligraphy", ToolKind.CALLIGRAPHY, 0, 1, palette, listOf(4f, 7.5f, 11f, 15f, 20f), sortOrder = 1).toEntity(),
                )
            }
            if (existing.none { it.toolKind == ToolKind.SHAPE.name }) {
                dao.upsert(
                    PenPreset("preset_shape", ToolKind.SHAPE, 0, 0, palette, listOf(2.5f, 4f, 6f, 9f, 12f), sortOrder = 6).toEntity(),
                )
            }
        }
    }

    suspend fun savePenPreset(preset: PenPreset) {
        libraryDb.penPresetDao().upsert(preset.toEntity())
    }

    // Labels
    suspend fun createLabel(name: String, colorArgb: Int = 0xFF4A78C2.toInt()): Label {
        val label = Label(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Label" },
            colorArgb = colorArgb,
            createdAt = System.currentTimeMillis(),
        )
        libraryDb.labelDao().upsert(label.toEntity())
        return label
    }

    suspend fun deleteLabel(labelId: String) {
        libraryDb.labelDao().clearRefsForLabel(labelId)
        libraryDb.labelDao().deleteById(labelId)
    }

    suspend fun toggleNoteLabel(noteId: String, labelId: String, attached: Boolean) {
        if (attached) {
            libraryDb.labelDao().attachLabel(NoteLabelCrossRef(noteId, labelId))
        } else {
            libraryDb.labelDao().detachLabel(noteId, labelId)
        }
    }

    // Folders
    suspend fun createFolder(title: String, parentId: String? = null, coverColorArgb: Int = 0xFF4A78C2.toInt()): Folder {
        val now = System.currentTimeMillis()
        val folder = Folder(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifEmpty { "New Folder" },
            parentId = parentId,
            coverColorArgb = coverColorArgb,
            createdAt = now,
            modifiedAt = now,
        )
        libraryDb.folderDao().upsert(folder.toEntity())
        return folder
    }

    suspend fun renameFolder(id: String, title: String) {
        libraryDb.folderDao().rename(id, title.trim().ifEmpty { "Folder" }, System.currentTimeMillis())
    }

    suspend fun setFolderFavorite(id: String, favorite: Boolean) {
        libraryDb.folderDao().setFavorite(id, favorite, System.currentTimeMillis())
    }

    suspend fun setFolderTrash(id: String, inTrash: Boolean) {
        val now = System.currentTimeMillis()
        libraryDb.withTransaction {
            cascadeFolderTrash(id, inTrash, now)
        }
    }

    private suspend fun cascadeFolderTrash(folderId: String, inTrash: Boolean, now: Long) {
        libraryDb.folderDao().setTrash(folderId, inTrash, now)
        val notes = libraryDb.noteMetaDao().getInFolderOnce(folderId)
        for (n in notes) {
            libraryDb.noteMetaDao().setTrash(n.id, inTrash, now)
        }
        val childFolders = libraryDb.folderDao().getChildrenOnce(folderId)
        for (child in childFolders) {
            cascadeFolderTrash(child.id, inTrash, now)
        }
    }

    suspend fun deleteFolderPermanently(id: String) {
        val now = System.currentTimeMillis()
        val folder = libraryDb.folderDao().getById(id)
        val fallbackParent = folder?.parentId
        libraryDb.folderDao().reparentChildren(id, fallbackParent, now)
        libraryDb.noteMetaDao().reparentNotesFromFolder(id, fallbackParent, now)
        libraryDb.folderDao().deleteById(id)
    }

    // Notes
    suspend fun createNote(
        title: String,
        parentFolderId: String? = null,
        paperSpec: PaperSpec = PaperSpec.A4,
        orientation: PaperOrientation = PaperOrientation.PORTRAIT,
        paperTheme: PaperTheme = PaperTheme.WHITE,
    ): NoteMeta {
        val now = System.currentTimeMillis()
        val noteId = UUID.randomUUID().toString()
        val pageId = UUID.randomUUID().toString()
        val layerId = UUID.randomUUID().toString()
        val isUnbounded = paperSpec.isInfinite

        val meta = NoteMetaEntity(
            id = noteId,
            title = title.trim().ifEmpty { "Untitled Note" },
            parentFolderId = parentFolderId,
            totalPagesCount = 1,
            unboundedNote = isUnbounded,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now,
        )
        val layer = PageLayerEntity(
            id = layerId,
            noteId = noteId,
            name = "Layer 1",
            visible = true,
            sortOrder = 0,
        )
        val page = PageEntity(
            id = pageId,
            noteId = noteId,
            paperSpecJson = json.encodeToString(paperSpec),
            orientation = orientation.name,
            paperThemeJson = json.encodeToString(paperTheme),
            rotationDeg = 0,
            unbounded = isUnbounded,
            createdAt = now,
            modifiedAt = now,
        )
        val content = NoteContentEntity(
            noteId = noteId,
            orderedPageIdsJson = json.encodeToString(listOf(pageId)),
            orderedLayerIdsJson = json.encodeToString(listOf(layerId)),
            activeLayerId = layerId,
            savedPageIndex = 0,
            unboundedNote = isUnbounded,
            createdAt = now,
            modifiedAt = now,
        )

        contentDb.pageLayerDao().upsert(layer)
        contentDb.pageDao().upsert(page)
        contentDb.noteContentDao().upsert(content)
        libraryDb.noteMetaDao().upsert(meta)
        return meta.toModel()
    }

    suspend fun createPdfNote(
        title: String,
        pdfFilePath: String,
        pageSizesPt: List<Pair<Float, Float>>,
        outlines: List<Pair<String, Int>> = emptyList(),
        parentFolderId: String? = null,
    ): NoteMeta {
        val now = System.currentTimeMillis()
        val noteId = UUID.randomUUID().toString()
        val layerId = UUID.randomUUID().toString()
        val safeSizes = pageSizesPt.ifEmpty { listOf(1240f to 1754f) }

        val pages = safeSizes.mapIndexed { idx, (w, h) ->
            val scale = 2.0f
            val pw = (w * scale).coerceIn(600f, 3200f)
            val ph = (h * scale).coerceIn(600f, 4000f)
            val spec = PaperSpec(
                id = "pdf_page_$idx",
                displayName = "PDF",
                subtitle = "${w.toInt()}×${h.toInt()} pt",
                width = pw.toInt(),
                height = ph.toInt(),
                preciseWidth = pw,
                preciseHeight = ph,
            )
            PageEntity(
                id = UUID.randomUUID().toString(),
                noteId = noteId,
                paperSpecJson = json.encodeToString(spec),
                orientation = if (pw > ph) PaperOrientation.LANDSCAPE.name else PaperOrientation.PORTRAIT.name,
                paperThemeJson = json.encodeToString(PaperTheme.WHITE.copy(style = com.fossnotes.core.model.PaperStyle.BLANK)),
                rotationDeg = 0,
                unbounded = false,
                createdAt = now,
                modifiedAt = now,
                pdfPageIndex = idx,
                sourcePdfPath = pdfFilePath,
            )
        }
        val pageIds = pages.map { it.id }
        val meta = NoteMetaEntity(
            id = noteId,
            title = title.trim().ifEmpty { "Imported PDF" },
            parentFolderId = parentFolderId,
            totalPagesCount = pages.size,
            unboundedNote = false,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now,
            isPdfDocument = true,
            pdfFilePath = pdfFilePath,
        )
        val layer = PageLayerEntity(
            id = layerId,
            noteId = noteId,
            name = "Annotations",
            visible = true,
            sortOrder = 0,
        )
        val content = NoteContentEntity(
            noteId = noteId,
            orderedPageIdsJson = json.encodeToString(pageIds),
            orderedLayerIdsJson = json.encodeToString(listOf(layerId)),
            activeLayerId = layerId,
            savedPageIndex = 0,
            unboundedNote = false,
            createdAt = now,
            modifiedAt = now,
        )
        contentDb.pageLayerDao().upsert(layer)
        contentDb.pageDao().upsertAll(pages)
        contentDb.noteContentDao().upsert(content)
        if (outlines.isNotEmpty()) {
            val entities = outlines.mapIndexedNotNull { idx, (label, pageIdx) ->
                val targetPageId = pageIds.getOrNull(pageIdx) ?: return@mapIndexedNotNull null
                OutlineEntity(
                    id = UUID.randomUUID().toString(),
                    noteId = noteId,
                    pageId = targetPageId,
                    title = label,
                    level = 0,
                    sortOrder = idx,
                )
            }
            if (entities.isNotEmpty()) contentDb.outlineDao().upsertAll(entities)
        }
        libraryDb.noteMetaDao().upsert(meta)
        return meta.toModel()
    }

    suspend fun importLoadedBundle(bundle: LoadedNoteBundle, parentFolderId: String? = null): NoteMeta {
        val now = System.currentTimeMillis()
        val newNoteId = UUID.randomUUID().toString()
        val pageIdMap = bundle.pages.associate { it.id to UUID.randomUUID().toString() }
        val layerIdMap = bundle.layers.associate { it.id to UUID.randomUUID().toString() }
        val fallbackLayerId = layerIdMap.values.firstOrNull() ?: UUID.randomUUID().toString()

        val newLayers = bundle.layers.map { l ->
            PageLayerEntity(
                id = layerIdMap[l.id] ?: fallbackLayerId,
                noteId = newNoteId,
                name = l.name,
                visible = l.visible,
                sortOrder = l.sortOrder,
            )
        }.ifEmpty {
            listOf(PageLayerEntity(fallbackLayerId, newNoteId, "Layer 1", true, 0))
        }
        val newPages = bundle.pages.map { p ->
            p.copy(id = pageIdMap[p.id]!!, noteId = newNoteId, createdAt = now, modifiedAt = now).toEntity()
        }
        val orderedPageIds = bundle.content.orderedPageIds.mapNotNull { pageIdMap[it] }.ifEmpty { newPages.map { it.id } }
        val orderedLayerIds = bundle.content.orderedLayerIds.mapNotNull { layerIdMap[it] }.ifEmpty { newLayers.map { it.id } }
        val newMeta = NoteMetaEntity(
            id = newNoteId,
            title = bundle.meta.title,
            parentFolderId = parentFolderId ?: bundle.meta.parentFolderId,
            isFavorite = bundle.meta.isFavorite,
            isInTrashBin = false,
            thumbnailPath = "",
            totalPagesCount = orderedPageIds.size,
            unboundedNote = bundle.meta.unboundedNote,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now,
            isPdfDocument = bundle.meta.isPdfDocument,
            pdfFilePath = bundle.meta.pdfFilePath,
            isLocked = bundle.meta.isLocked,
        )
        val newContent = NoteContentEntity(
            noteId = newNoteId,
            orderedPageIdsJson = json.encodeToString(orderedPageIds),
            orderedLayerIdsJson = json.encodeToString(orderedLayerIds),
            activeLayerId = layerIdMap[bundle.content.activeLayerId] ?: orderedLayerIds.first(),
            savedPageIndex = bundle.content.savedPageIndex.coerceIn(0, (orderedPageIds.size - 1).coerceAtLeast(0)),
            zoom = bundle.content.zoom,
            offsetX = bundle.content.offsetX,
            offsetY = bundle.content.offsetY,
            unboundedNote = bundle.content.unboundedNote,
            createdAt = now,
            modifiedAt = now,
        )

        contentDb.pageLayerDao().upsertAll(newLayers)
        contentDb.pageDao().upsertAll(newPages)
        contentDb.noteContentDao().upsert(newContent)

        for ((oldPageId, strokes) in bundle.strokesByPage) {
            val newPageId = pageIdMap[oldPageId] ?: continue
            val mapped = strokes.map { s ->
                s.copy(
                    id = UUID.randomUUID().toString(),
                    pageId = newPageId,
                    layerId = layerIdMap[s.layerId] ?: fallbackLayerId,
                )
            }
            if (mapped.isNotEmpty()) contentDb.strokeDao().upsertAll(mapped)
        }
        for ((oldPageId, rich) in bundle.richElementsByPage) {
            val newPageId = pageIdMap[oldPageId] ?: continue
            rich.textBoxes.forEach {
                upsertTextBox(it.copy(id = UUID.randomUUID().toString(), pageId = newPageId, layerId = layerIdMap[it.layerId] ?: fallbackLayerId))
            }
            rich.images.forEach {
                upsertImage(it.copy(id = UUID.randomUUID().toString(), pageId = newPageId, layerId = layerIdMap[it.layerId] ?: fallbackLayerId))
            }
            rich.shapes.forEach {
                upsertShape(it.copy(id = UUID.randomUUID().toString(), pageId = newPageId, layerId = layerIdMap[it.layerId] ?: fallbackLayerId))
            }
            rich.tables.forEach {
                upsertTable(it.copy(id = UUID.randomUUID().toString(), pageId = newPageId, layerId = layerIdMap[it.layerId] ?: fallbackLayerId))
            }
            rich.quotes.forEach {
                upsertQuote(it.copy(id = UUID.randomUUID().toString(), pageId = newPageId))
            }
        }
        bundle.outlines.forEach { o ->
            val newPageId = pageIdMap[o.pageId] ?: return@forEach
            contentDb.outlineDao().upsert(
                OutlineEntity(UUID.randomUUID().toString(), newNoteId, newPageId, o.title, o.level, o.sortOrder),
            )
        }
        libraryDb.noteMetaDao().upsert(newMeta)
        return newMeta.toModel()
    }

    /**
     * Upserts a synced or restored note bundle preserving its original noteId, pageIds, layerIds,
     * and modifiedAt timestamp so repeated syncs and restores never duplicate notes.
     */
    suspend fun upsertSyncedBundle(bundle: LoadedNoteBundle): NoteMeta {
        val noteId = bundle.meta.id
        val fallbackLayerId = bundle.layers.firstOrNull()?.id ?: UUID.randomUUID().toString()
        val layersToSave = bundle.layers.map { it.copy(noteId = noteId).toEntity() }.ifEmpty {
            listOf(PageLayerEntity(fallbackLayerId, noteId, "Layer 1", true, 0))
        }
        val pagesToSave = bundle.pages.map { it.copy(noteId = noteId).toEntity() }
        val orderedPageIds = bundle.content.orderedPageIds.ifEmpty { pagesToSave.map { it.id } }
        val orderedLayerIds = bundle.content.orderedLayerIds.ifEmpty { layersToSave.map { it.id } }
        val safeFolderId = bundle.meta.parentFolderId?.takeIf { fid ->
            libraryDb.folderDao().getById(fid) != null
        }

        val existingPages = contentDb.pageDao().getByNoteId(noteId)
        contentDb.withTransaction {
            val richDao = contentDb.richElementDao()
            for (oldPage in existingPages) {
                contentDb.strokeDao().deleteByPageId(oldPage.id)
                richDao.deleteTextBoxesByPage(oldPage.id)
                richDao.deleteImagesByPage(oldPage.id)
                richDao.deleteShapesByPage(oldPage.id)
                richDao.deleteTablesByPage(oldPage.id)
                richDao.deleteQuotesByPage(oldPage.id)
                richDao.deleteDualLinksByTargetPage(oldPage.id)
            }
            contentDb.outlineDao().deleteByNoteId(noteId)
            contentDb.pageDao().deleteByNoteId(noteId)
            contentDb.pageLayerDao().deleteByNoteId(noteId)

            contentDb.pageLayerDao().upsertAll(layersToSave)
            contentDb.pageDao().upsertAll(pagesToSave)
            contentDb.noteContentDao().upsert(
                NoteContentEntity(
                    noteId = noteId,
                    orderedPageIdsJson = json.encodeToString(orderedPageIds),
                    orderedLayerIdsJson = json.encodeToString(orderedLayerIds),
                    activeLayerId = bundle.content.activeLayerId.ifBlank { orderedLayerIds.first() },
                    savedPageIndex = bundle.content.savedPageIndex.coerceIn(0, (orderedPageIds.size - 1).coerceAtLeast(0)),
                    zoom = bundle.content.zoom,
                    offsetX = bundle.content.offsetX,
                    offsetY = bundle.content.offsetY,
                    unboundedNote = bundle.content.unboundedNote,
                    createdAt = bundle.content.createdAt,
                    modifiedAt = bundle.content.modifiedAt,
                ),
            )
            for ((pageId, strokes) in bundle.strokesByPage) {
                if (strokes.isNotEmpty()) {
                    contentDb.strokeDao().upsertAll(
                        strokes.map { it.copy(pageId = pageId, layerId = it.layerId.ifBlank { fallbackLayerId }) },
                    )
                }
            }
            for ((pageId, rich) in bundle.richElementsByPage) {
                rich.textBoxes.forEach { upsertTextBox(it.copy(pageId = pageId, layerId = it.layerId.ifBlank { fallbackLayerId })) }
                rich.images.forEach { upsertImage(it.copy(pageId = pageId, layerId = it.layerId.ifBlank { fallbackLayerId })) }
                rich.shapes.forEach { upsertShape(it.copy(pageId = pageId, layerId = it.layerId.ifBlank { fallbackLayerId })) }
                rich.tables.forEach { upsertTable(it.copy(pageId = pageId, layerId = it.layerId.ifBlank { fallbackLayerId })) }
                rich.quotes.forEach { upsertQuote(it.copy(pageId = pageId)) }
            }
            if (bundle.outlines.isNotEmpty()) {
                contentDb.outlineDao().upsertAll(
                    bundle.outlines.map { it.copy(noteId = noteId).toEntity() },
                )
            }
        }
        val existingMeta = libraryDb.noteMetaDao().getById(noteId)
        val metaEntity = NoteMetaEntity(
            id = noteId,
            title = bundle.meta.title,
            parentFolderId = safeFolderId,
            isFavorite = bundle.meta.isFavorite,
            isInTrashBin = false,
            thumbnailPath = existingMeta?.thumbnailPath.orEmpty(),
            totalPagesCount = orderedPageIds.size,
            unboundedNote = bundle.meta.unboundedNote,
            createdAt = bundle.meta.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            modifiedAt = bundle.meta.modifiedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            lastOpenedAt = maxOf(existingMeta?.lastOpenedAt ?: 0L, bundle.meta.lastOpenedAt),
            isPdfDocument = bundle.meta.isPdfDocument,
            pdfFilePath = bundle.meta.pdfFilePath,
            isLocked = bundle.meta.isLocked,
        )
        libraryDb.noteMetaDao().upsert(metaEntity)
        return metaEntity.toModel()
    }

    suspend fun getAllActiveNoteMetas(): List<NoteMeta> =
        libraryDb.noteMetaDao().getAllActive().map { it.toModel() }

    suspend fun touchNoteModified(noteId: String, modifiedAt: Long = System.currentTimeMillis()) {
        libraryDb.noteMetaDao().touchModified(noteId, modifiedAt)
    }

    suspend fun loadNoteBundle(noteId: String, markAsOpened: Boolean = true): LoadedNoteBundle? {
        val metaEntity = libraryDb.noteMetaDao().getById(noteId) ?: return null
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return null
        if (markAsOpened) {
            libraryDb.noteMetaDao().markOpened(noteId, System.currentTimeMillis())
        }

        val labelIds = libraryDb.labelDao().getLabelIdsForNote(noteId)
        val content = contentEntity.toModel()
        val pagesById = contentDb.pageDao().getByNoteId(noteId).associateBy { it.id }
        val orderedPages = content.orderedPageIds.mapNotNull { pagesById[it]?.toModel() }
        val layersById = contentDb.pageLayerDao().getByNoteId(noteId).associateBy { it.id }
        val orderedLayers = content.orderedLayerIds.mapNotNull { layersById[it]?.toModel() }
            .ifEmpty { layersById.values.sortedBy { it.sortOrder }.map { it.toModel() } }

        val strokesByPage = LinkedHashMap<String, List<StrokeEntity>>(orderedPages.size)
        val richByPage = LinkedHashMap<String, PageRichElements>(orderedPages.size)
        val pageIds = orderedPages.map { it.id }
        val richDao = contentDb.richElementDao()
        val strokeDao = contentDb.strokeDao()

        if (pageIds.isNotEmpty()) {
            val strokesGrouped = HashMap<String, MutableList<StrokeEntity>>()
            val textBoxesGrouped = HashMap<String, MutableList<TextBoxItem>>()
            val imagesGrouped = HashMap<String, MutableList<ImageItem>>()
            val shapesGrouped = HashMap<String, MutableList<ShapeItem>>()
            val tablesGrouped = HashMap<String, MutableList<TableItem>>()
            val quotesGrouped = HashMap<String, MutableList<QuoteMarkupItem>>()
            val dualLinksGrouped = HashMap<String, MutableList<DualLinkItem>>()

            // SQLite limits bind parameters to 999 per query; chunk at 450 for safe single-digit query count
            for (chunk in pageIds.chunked(450)) {
                for (s in strokeDao.getByPageIds(chunk)) {
                    strokesGrouped.getOrPut(s.pageId) { ArrayList() }.add(s)
                }
                for (tb in richDao.getTextBoxesByPages(chunk)) {
                    textBoxesGrouped.getOrPut(tb.pageId) { ArrayList() }.add(tb.toModel())
                }
                for (img in richDao.getImagesByPages(chunk)) {
                    imagesGrouped.getOrPut(img.pageId) { ArrayList() }.add(img.toModel())
                }
                for (sh in richDao.getShapesByPages(chunk)) {
                    shapesGrouped.getOrPut(sh.pageId) { ArrayList() }.add(sh.toModel())
                }
                for (tbl in richDao.getTablesByPages(chunk)) {
                    tablesGrouped.getOrPut(tbl.pageId) { ArrayList() }.add(tbl.toModel())
                }
                for (q in richDao.getQuotesByPages(chunk)) {
                    quotesGrouped.getOrPut(q.pageId) { ArrayList() }.add(q.toModel())
                }
                for (dl in richDao.getDualLinksByTargetPages(chunk)) {
                    dualLinksGrouped.getOrPut(dl.targetPageId) { ArrayList() }.add(dl.toModel())
                }
            }

            for (page in orderedPages) {
                strokesByPage[page.id] = strokesGrouped[page.id].orEmpty()
                richByPage[page.id] = PageRichElements(
                    textBoxes = textBoxesGrouped[page.id].orEmpty(),
                    images = imagesGrouped[page.id].orEmpty(),
                    shapes = shapesGrouped[page.id].orEmpty(),
                    tables = tablesGrouped[page.id].orEmpty(),
                    quotes = quotesGrouped[page.id].orEmpty(),
                    dualLinks = dualLinksGrouped[page.id].orEmpty(),
                )
            }
        }
        val outlines = contentDb.outlineDao().getByNoteId(noteId).map { it.toModel() }
        val audio = contentDb.audioDao().getByNoteId(noteId).map { it.toModel() }
        val summary = contentDb.documentSummaryDao().getByNoteId(noteId)?.toModel()

        return LoadedNoteBundle(
            meta = metaEntity.toModel(labelIds),
            content = content,
            pages = orderedPages,
            layers = orderedLayers,
            strokesByPage = strokesByPage,
            richElementsByPage = richByPage,
            outlines = outlines,
            audioAttachments = audio,
            summary = summary,
        )
    }

    suspend fun renameNote(id: String, title: String) {
        libraryDb.noteMetaDao().rename(id, title.trim().ifEmpty { "Untitled Note" }, System.currentTimeMillis())
    }

    suspend fun moveNoteToFolder(id: String, folderId: String?) {
        libraryDb.noteMetaDao().moveToFolder(id, folderId, System.currentTimeMillis())
    }

    suspend fun setNoteFavorite(id: String, favorite: Boolean) {
        libraryDb.noteMetaDao().setFavorite(id, favorite, System.currentTimeMillis())
    }

    suspend fun setNoteLocked(id: String, locked: Boolean) {
        libraryDb.noteMetaDao().setLocked(id, locked, System.currentTimeMillis())
    }

    suspend fun setNoteTrash(id: String, inTrash: Boolean) {
        libraryDb.noteMetaDao().setTrash(id, inTrash, System.currentTimeMillis())
    }

    suspend fun deleteNotePermanently(id: String) {
        val meta = libraryDb.noteMetaDao().getById(id)
        val pages = contentDb.pageDao().getByNoteId(id)
        val audios = contentDb.audioDao().getByNoteId(id)
        val richDao = contentDb.richElementDao()
        val filesToDelete = HashSet<String>()
        if (meta != null && meta.thumbnailPath.isNotBlank()) filesToDelete.add(meta.thumbnailPath)
        for (a in audios) {
            if (a.filePath.isNotBlank()) filesToDelete.add(a.filePath)
        }
        contentDb.withTransaction {
            for (p in pages) {
                if (p.thumbnailPath.isNotBlank()) filesToDelete.add(p.thumbnailPath)
                richDao.getImages(p.id).forEach { img ->
                    if (!img.isSticker && img.filePath.isNotBlank()) filesToDelete.add(img.filePath)
                }
                contentDb.strokeDao().deleteByPageId(p.id)
                richDao.deleteTextBoxesByPage(p.id)
                richDao.deleteImagesByPage(p.id)
                richDao.deleteShapesByPage(p.id)
                richDao.deleteTablesByPage(p.id)
                richDao.deleteQuotesByPage(p.id)
                richDao.deleteDualLinksByPage(p.id)
            }
            richDao.deleteDualLinksByNote(id)
            contentDb.outlineDao().deleteByNoteId(id)
            contentDb.audioDao().deleteSyncsByNote(id)
            contentDb.audioDao().deleteByNoteId(id)
            contentDb.documentSummaryDao().deleteByNoteId(id)
            contentDb.aiChatDao().deleteByNoteId(id)
            contentDb.pageDao().deleteByNoteId(id)
            contentDb.pageLayerDao().deleteByNoteId(id)
            contentDb.noteContentDao().deleteByNoteId(id)
        }
        libraryDb.labelDao().clearLabelsForNote(id)
        libraryDb.noteMetaDao().deleteById(id)
        filesToDelete.forEach { path -> safeDeleteManagedFile(path) }
    }

    suspend fun emptyTrash() {
        val trashedNoteIds = libraryDb.noteMetaDao().getTrashIds()
        for (noteId in trashedNoteIds) {
            deleteNotePermanently(noteId)
        }
        val trashedFolderIds = libraryDb.folderDao().getTrashIds()
        for (folderId in trashedFolderIds) {
            deleteFolderPermanently(folderId)
        }
        val trashedPages = contentDb.pageDao().getAllTrashed()
        for (tp in trashedPages) {
            deletePagePermanently(tp.noteId, tp.id)
        }
    }

    suspend fun updateNoteThumbnail(noteId: String, path: String) {
        libraryDb.noteMetaDao().updateThumbnail(noteId, path, System.currentTimeMillis())
    }

    // Pages
    suspend fun addPage(
        noteId: String,
        afterPageIndex: Int? = null,
        templatePage: PageModel? = null,
        customTheme: PaperTheme? = null,
        customSpec: PaperSpec? = null,
        customOrientation: PaperOrientation? = null,
        sourcePdfPath: String = "",
        pdfPageIndex: Int = -1,
    ): PageModel? {
        val now = System.currentTimeMillis()
        var created: PageModel? = null
        var newCount = 0
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val newPage = PageModel(
                id = UUID.randomUUID().toString(),
                noteId = noteId,
                paperSpec = customSpec ?: templatePage?.paperSpec ?: PaperSpec.A4,
                orientation = customOrientation ?: templatePage?.orientation ?: PaperOrientation.PORTRAIT,
                paperTheme = customTheme ?: templatePage?.paperTheme ?: PaperTheme.WHITE,
                rotation = templatePage?.rotation ?: PageRotation.DEG_0,
                unbounded = content.unboundedNote,
                createdAt = now,
                modifiedAt = now,
                pdfPageIndex = pdfPageIndex,
                sourcePdfPath = sourcePdfPath,
            )
            val updatedIds = content.orderedPageIds.toMutableList()
            val insertIndex = if (afterPageIndex != null && afterPageIndex in updatedIds.indices) {
                afterPageIndex + 1
            } else {
                updatedIds.size
            }
            updatedIds.add(insertIndex, newPage.id)
            contentDb.pageDao().upsert(newPage.toEntity())
            contentDb.noteContentDao().updateOrderedPageIds(
                noteId = noteId,
                orderedPageIdsJson = json.encodeToString(updatedIds),
                savedPageIndex = insertIndex,
                modifiedAt = now,
            )
            created = newPage
            newCount = updatedIds.size
        }
        if (created != null) {
            libraryDb.noteMetaDao().updatePageCount(noteId, newCount, now)
        }
        return created
    }

    suspend fun insertPdfPagesIntoNote(
        noteId: String,
        afterPageIndex: Int?,
        pdfFilePath: String,
        pageSizesPt: List<Pair<Float, Float>>,
        selectedPdfIndices: List<Int>,
    ): List<PageModel> {
        if (selectedPdfIndices.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val inserted = ArrayList<PageModel>()
        var newCount = 0
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val updatedIds = content.orderedPageIds.toMutableList()
            var insertPos = if (afterPageIndex != null && afterPageIndex in updatedIds.indices) {
                afterPageIndex + 1
            } else {
                updatedIds.size
            }
            val newEntities = ArrayList<PageEntity>(selectedPdfIndices.size)
            for (pdfIdx in selectedPdfIndices) {
                val (w, h) = pageSizesPt.getOrNull(pdfIdx) ?: (620f to 877f)
                val pw = (w * 2.0f).coerceIn(600f, 3200f)
                val ph = (h * 2.0f).coerceIn(600f, 4000f)
                val spec = PaperSpec(
                    id = "pdf_page_$pdfIdx",
                    displayName = "PDF",
                    subtitle = "${w.toInt()}×${h.toInt()} pt",
                    width = pw.toInt(),
                    height = ph.toInt(),
                    preciseWidth = pw,
                    preciseHeight = ph,
                )
                val model = PageModel(
                    id = UUID.randomUUID().toString(),
                    noteId = noteId,
                    paperSpec = spec,
                    orientation = if (pw > ph) PaperOrientation.LANDSCAPE else PaperOrientation.PORTRAIT,
                    paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
                    rotation = PageRotation.DEG_0,
                    unbounded = false,
                    createdAt = now,
                    modifiedAt = now,
                    pdfPageIndex = pdfIdx,
                    sourcePdfPath = pdfFilePath,
                )
                newEntities.add(model.toEntity())
                inserted.add(model)
                updatedIds.add(insertPos++, model.id)
            }
            contentDb.pageDao().upsertAll(newEntities)
            contentDb.noteContentDao().updateOrderedPageIds(
                noteId = noteId,
                orderedPageIdsJson = json.encodeToString(updatedIds),
                savedPageIndex = (insertPos - 1).coerceIn(0, updatedIds.lastIndex),
                modifiedAt = now,
            )
            newCount = updatedIds.size
        }
        if (inserted.isNotEmpty()) {
            libraryDb.noteMetaDao().updatePageCount(noteId, newCount, now)
        }
        return inserted
    }

    suspend fun insertImageAsPage(
        noteId: String,
        afterPageIndex: Int?,
        imageFilePath: String,
        naturalWidth: Float,
        naturalHeight: Float,
        layerId: String,
    ): Pair<PageModel, ImageItem>? {
        val page = addPage(
            noteId = noteId,
            afterPageIndex = afterPageIndex,
            customTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
            customSpec = PaperSpec.A4,
            customOrientation = if (naturalWidth > naturalHeight * 1.15f) PaperOrientation.LANDSCAPE else PaperOrientation.PORTRAIT,
        ) ?: return null
        val (pw, ph) = page.resolvedSize()
        val aspect = (naturalWidth / naturalHeight.coerceAtLeast(1f)).coerceIn(0.2f, 5f)
        val availW = pw - 80f
        val availH = ph - 80f
        val drawW: Float
        val drawH: Float
        if (availW / availH > aspect) {
            drawH = availH
            drawW = drawH * aspect
        } else {
            drawW = availW
            drawH = drawW / aspect
        }
        val img = ImageItem(
            id = UUID.randomUUID().toString(),
            pageId = page.id,
            layerId = layerId,
            filePath = imageFilePath,
            x = (pw - drawW) * 0.5f,
            y = (ph - drawH) * 0.5f,
            width = drawW,
            height = drawH,
            naturalWidth = naturalWidth,
            naturalHeight = naturalHeight,
            createdAt = System.currentTimeMillis(),
        )
        upsertImage(img)
        return page to img
    }

    suspend fun reorderPages(noteId: String, orderedPageIds: List<String>) {
        if (orderedPageIds.isEmpty()) return
        val now = System.currentTimeMillis()
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val existingSet = contentEntity.toModel().orderedPageIds.toSet()
            val cleaned = orderedPageIds.filter { it in existingSet }.distinct()
            val missing = existingSet.filter { it !in cleaned }
            val finalOrder = cleaned + missing
            contentDb.noteContentDao().updateOrderedPageIds(
                noteId = noteId,
                orderedPageIdsJson = json.encodeToString(finalOrder),
                savedPageIndex = contentEntity.savedPageIndex.coerceIn(0, finalOrder.lastIndex),
                modifiedAt = now,
            )
        }
    }

    suspend fun duplicatePage(noteId: String, sourcePageId: String): DuplicatedPageResult? {
        val now = System.currentTimeMillis()
        var result: DuplicatedPageResult? = null
        var newCount = 0
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val sourceEntity = contentDb.pageDao().getById(sourcePageId) ?: return@withTransaction
            val sourceMetaPdf = libraryDb.noteMetaDao().getById(noteId)?.pdfFilePath.orEmpty()
            val resolvedSourcePdf = sourceEntity.sourcePdfPath.ifBlank {
                if (sourceEntity.pdfPageIndex >= 0) sourceMetaPdf else ""
            }
            val newPageId = UUID.randomUUID().toString()
            val duplicated = sourceEntity.copy(
                id = newPageId,
                thumbnailPath = "",
                sourcePdfPath = resolvedSourcePdf,
                isInTrashBin = false,
                trashedAt = 0L,
                deletedFromIndex = -1,
                createdAt = now,
                modifiedAt = now,
            )
            val sourceStrokes = contentDb.strokeDao().getByPageId(sourcePageId)
            val copiedStrokes = sourceStrokes.map {
                it.copy(id = UUID.randomUUID().toString(), pageId = newPageId)
            }
            val richDao = contentDb.richElementDao()
            val copiedTextBoxes = richDao.getTextBoxes(sourcePageId).map {
                it.toModel().copy(id = UUID.randomUUID().toString(), pageId = newPageId, createdAt = now, modifiedAt = now)
            }
            val copiedImages = richDao.getImages(sourcePageId).map {
                it.toModel().copy(id = UUID.randomUUID().toString(), pageId = newPageId, createdAt = now)
            }
            val copiedShapes = richDao.getShapes(sourcePageId).map {
                it.toModel().copy(id = UUID.randomUUID().toString(), pageId = newPageId, createdAt = now)
            }
            val copiedTables = richDao.getTables(sourcePageId).map {
                it.toModel().copy(id = UUID.randomUUID().toString(), pageId = newPageId, createdAt = now)
            }
            val copiedQuotes = richDao.getQuotes(sourcePageId).map {
                it.toModel().copy(id = UUID.randomUUID().toString(), pageId = newPageId, createdAt = now)
            }
            val updatedIds = content.orderedPageIds.toMutableList()
            val idx = updatedIds.indexOf(sourcePageId)
            updatedIds.add(if (idx >= 0) idx + 1 else updatedIds.size, newPageId)

            contentDb.pageDao().upsert(duplicated)
            if (copiedStrokes.isNotEmpty()) contentDb.strokeDao().upsertAll(copiedStrokes)
            copiedTextBoxes.forEach { richDao.upsertTextBox(it.toEntity()) }
            copiedImages.forEach { richDao.upsertImage(it.toEntity()) }
            copiedShapes.forEach { richDao.upsertShape(it.toEntity()) }
            copiedTables.forEach { richDao.upsertTable(it.toEntity()) }
            copiedQuotes.forEach { richDao.upsertQuote(it.toEntity()) }
            contentDb.noteContentDao().updateOrderedPageIds(
                noteId = noteId,
                orderedPageIdsJson = json.encodeToString(updatedIds),
                savedPageIndex = content.savedPageIndex.coerceIn(0, updatedIds.lastIndex),
                modifiedAt = now,
            )
            val copiedRich = PageRichElements(
                textBoxes = copiedTextBoxes,
                images = copiedImages,
                shapes = copiedShapes,
                tables = copiedTables,
                quotes = copiedQuotes,
            )
            result = DuplicatedPageResult(duplicated.toModel(), copiedStrokes, copiedRich)
            newCount = updatedIds.size
        }
        if (result != null) {
            libraryDb.noteMetaDao().updatePageCount(noteId, newCount, now)
        }
        return result
    }

    suspend fun rotatePage(pageId: String) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        val next = PageRotation.fromDegrees(entity.rotationDeg).rotatedClockwise()
        contentDb.pageDao().upsert(entity.copy(rotationDeg = next.degrees, modifiedAt = System.currentTimeMillis()))
    }

    suspend fun updatePageTemplate(pageId: String, paperTheme: PaperTheme) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(
            entity.copy(paperThemeJson = json.encodeToString(paperTheme), modifiedAt = System.currentTimeMillis()),
        )
    }

    suspend fun updatePageMargins(pageId: String, left: Float, top: Float, right: Float, bottom: Float) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(
            entity.copy(
                marginLeftPx = left.coerceAtLeast(0f),
                marginTopPx = top.coerceAtLeast(0f),
                marginRightPx = right.coerceAtLeast(0f),
                marginBottomPx = bottom.coerceAtLeast(0f),
                modifiedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updatePagesMarginsAndContent(
        updatedPages: List<PageModel>,
        updatedRichByPage: Map<String, PageRichElements>,
        updatedStrokes: List<StrokeEntity>,
    ) {
        if (updatedPages.isEmpty()) return
        val now = System.currentTimeMillis()
        contentDb.withTransaction {
            val pageDao = contentDb.pageDao()
            val entities = updatedPages.map { p ->
                p.copy(
                    marginLeftPx = p.marginLeftPx.coerceAtLeast(0f),
                    marginTopPx = p.marginTopPx.coerceAtLeast(0f),
                    marginRightPx = p.marginRightPx.coerceAtLeast(0f),
                    marginBottomPx = p.marginBottomPx.coerceAtLeast(0f),
                    modifiedAt = now,
                ).toEntity()
            }
            pageDao.upsertAll(entities)

            val richDao = contentDb.richElementDao()
            for ((_, rich) in updatedRichByPage) {
                if (rich.textBoxes.isNotEmpty()) richDao.upsertTextBoxes(rich.textBoxes.map { it.toEntity() })
                if (rich.images.isNotEmpty()) richDao.upsertImages(rich.images.map { it.toEntity() })
                if (rich.shapes.isNotEmpty()) richDao.upsertShapes(rich.shapes.map { it.toEntity() })
                if (rich.tables.isNotEmpty()) richDao.upsertTables(rich.tables.map { it.toEntity() })
                if (rich.quotes.isNotEmpty()) richDao.upsertQuotes(rich.quotes.map { it.toEntity() })
                if (rich.dualLinks.isNotEmpty()) richDao.upsertDualLinks(rich.dualLinks.map { it.toEntity() })
            }

            if (updatedStrokes.isNotEmpty()) {
                for (chunk in updatedStrokes.chunked(300)) {
                    contentDb.strokeDao().upsertAll(chunk)
                }
            }
        }
    }

    suspend fun setPageBookmarked(pageId: String, bookmarked: Boolean) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(entity.copy(bookmarked = bookmarked, modifiedAt = System.currentTimeMillis()))
    }

    // Soft-delete (Move to Trash) & Restore for Pages
    fun observeTrashedPagesForNote(noteId: String): Flow<List<PageModel>> =
        contentDb.pageDao().observeTrashedByNoteId(noteId).map { list -> list.map { it.toModel() } }

    fun observeAllTrashedPages(): Flow<List<TrashedPageEntry>> =
        combine(
            contentDb.pageDao().observeAllTrashed(),
            libraryDb.noteMetaDao().observeAllActive(),
        ) { trashed, notes ->
            val metaById = notes.associateBy { it.id }
            trashed.map { entity ->
                val parentMeta = metaById[entity.noteId]
                TrashedPageEntry(
                    page = entity.toModel(),
                    noteTitle = parentMeta?.title ?: "Note",
                    noteIsLocked = parentMeta?.isLocked == true,
                )
            }
        }

    suspend fun movePagesToTrash(noteId: String, pageIds: Collection<String>): List<String> {
        if (pageIds.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val movedIds = ArrayList<String>()
        var remainingCount = 0
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val updatedIds = content.orderedPageIds.toMutableList()
            for (pid in pageIds) {
                if (updatedIds.size <= 1) break
                val idx = updatedIds.indexOf(pid)
                if (idx >= 0) {
                    updatedIds.removeAt(idx)
                    contentDb.pageDao().setTrash(
                        pageId = pid,
                        inTrash = true,
                        trashedAt = now,
                        deletedFromIndex = idx,
                        modifiedAt = now,
                    )
                    movedIds.add(pid)
                }
            }
            if (movedIds.isNotEmpty()) {
                contentDb.noteContentDao().updateOrderedPageIds(
                    noteId = noteId,
                    orderedPageIdsJson = json.encodeToString(updatedIds),
                    savedPageIndex = content.savedPageIndex.coerceIn(0, updatedIds.lastIndex),
                    modifiedAt = now,
                )
                remainingCount = updatedIds.size
            }
        }
        if (movedIds.isNotEmpty()) {
            libraryDb.noteMetaDao().updatePageCount(noteId, remainingCount, now)
        }
        return movedIds
    }

    suspend fun restorePageFromTrash(pageId: String): PageModel? {
        val now = System.currentTimeMillis()
        var restored: PageModel? = null
        var noteIdOut: String? = null
        var newCount = 0
        contentDb.withTransaction {
            val entity = contentDb.pageDao().getById(pageId) ?: return@withTransaction
            val contentEntity = contentDb.noteContentDao().getByNoteId(entity.noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val updatedIds = content.orderedPageIds.toMutableList()
            if (pageId !in updatedIds) {
                val targetIdx = if (entity.deletedFromIndex in 0..updatedIds.size) entity.deletedFromIndex else updatedIds.size
                updatedIds.add(targetIdx, pageId)
            }
            contentDb.pageDao().setTrash(
                pageId = pageId,
                inTrash = false,
                trashedAt = 0L,
                deletedFromIndex = -1,
                modifiedAt = now,
            )
            contentDb.noteContentDao().updateOrderedPageIds(
                noteId = entity.noteId,
                orderedPageIdsJson = json.encodeToString(updatedIds),
                savedPageIndex = content.savedPageIndex.coerceIn(0, updatedIds.lastIndex),
                modifiedAt = now,
            )
            restored = entity.copy(isInTrashBin = false, trashedAt = 0L, deletedFromIndex = -1, modifiedAt = now).toModel()
            noteIdOut = entity.noteId
            newCount = updatedIds.size
        }
        if (noteIdOut != null) {
            libraryDb.noteMetaDao().updatePageCount(noteIdOut!!, newCount, now)
        }
        return restored
    }

    suspend fun deletePagePermanently(noteId: String, pageId: String): Boolean {
        val now = System.currentTimeMillis()
        val filesToDelete = HashSet<String>()
        var deleted = false
        var remainingCount = -1
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId)
            val pageEntity = contentDb.pageDao().getById(pageId)
            val isTrashed = pageEntity?.isInTrashBin == true
            val content = contentEntity?.toModel()
            if (!isTrashed && content != null && content.orderedPageIds.size <= 1) {
                return@withTransaction
            }
            if (pageEntity != null && pageEntity.thumbnailPath.isNotBlank()) {
                filesToDelete.add(pageEntity.thumbnailPath)
            }
            val richDao = contentDb.richElementDao()
            richDao.getImages(pageId).forEach { img ->
                if (!img.isSticker && img.filePath.isNotBlank()) filesToDelete.add(img.filePath)
            }
            contentDb.audioDao().getByPageId(pageId).forEach { a ->
                if (a.filePath.isNotBlank()) filesToDelete.add(a.filePath)
            }
            contentDb.strokeDao().deleteByPageId(pageId)
            richDao.deleteTextBoxesByPage(pageId)
            richDao.deleteImagesByPage(pageId)
            richDao.deleteShapesByPage(pageId)
            richDao.deleteTablesByPage(pageId)
            richDao.deleteQuotesByPage(pageId)
            richDao.deleteDualLinksByPage(pageId)
            contentDb.outlineDao().deleteByPageId(pageId)
            contentDb.audioDao().deleteSyncsByPage(pageId)
            contentDb.audioDao().deleteByPageId(pageId)
            contentDb.pageDao().deleteById(pageId)
            if (content != null && pageId in content.orderedPageIds) {
                val updatedIds = content.orderedPageIds.filter { it != pageId }
                if (updatedIds.isNotEmpty()) {
                    contentDb.noteContentDao().updateOrderedPageIds(
                        noteId = noteId,
                        orderedPageIdsJson = json.encodeToString(updatedIds),
                        savedPageIndex = content.savedPageIndex.coerceIn(0, updatedIds.lastIndex),
                        modifiedAt = now,
                    )
                    remainingCount = updatedIds.size
                }
            }
            deleted = true
        }
        if (deleted && remainingCount >= 0) {
            libraryDb.noteMetaDao().updatePageCount(noteId, remainingCount, now)
        }
        filesToDelete.forEach { path -> safeDeleteManagedFile(path) }
        return deleted
    }

    suspend fun deletePage(noteId: String, pageId: String): Boolean =
        movePagesToTrash(noteId, listOf(pageId)).isNotEmpty()

    suspend fun emptyTrashedPagesForNote(noteId: String) {
        val trashed = contentDb.pageDao().getTrashedByNoteId(noteId)
        for (p in trashed) {
            deletePagePermanently(noteId, p.id)
        }
    }

    /**
     * Deep-clones pages from [sourceNoteId] into [targetNoteId] after [afterPageIndex].
     * Works both within the same note and across different notes.
     */
    suspend fun pastePagesFromNote(
        targetNoteId: String,
        afterPageIndex: Int?,
        sourceNoteId: String,
        sourcePageIds: List<String>,
    ): List<DuplicatedPageResult> {
        if (sourcePageIds.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val sourceNotePdf = libraryDb.noteMetaDao().getById(sourceNoteId)?.pdfFilePath.orEmpty()
        val results = ArrayList<DuplicatedPageResult>()
        var newCount = 0
        contentDb.withTransaction {
            val targetContentEntity = contentDb.noteContentDao().getByNoteId(targetNoteId) ?: return@withTransaction
            val targetContent = targetContentEntity.toModel()
            val targetLayerId = targetContent.activeLayerId
            val updatedIds = targetContent.orderedPageIds.toMutableList()
            var insertPos = if (afterPageIndex != null && afterPageIndex in updatedIds.indices) {
                afterPageIndex + 1
            } else {
                updatedIds.size
            }
            val richDao = contentDb.richElementDao()
            for (srcPageId in sourcePageIds) {
                val srcPage = contentDb.pageDao().getById(srcPageId) ?: continue
                val newPageId = UUID.randomUUID().toString()
                val resolvedPdf = srcPage.sourcePdfPath.ifBlank {
                    if (srcPage.pdfPageIndex >= 0) sourceNotePdf else ""
                }
                val clonedPage = srcPage.copy(
                    id = newPageId,
                    noteId = targetNoteId,
                    thumbnailPath = "",
                    sourcePdfPath = resolvedPdf,
                    isInTrashBin = false,
                    trashedAt = 0L,
                    deletedFromIndex = -1,
                    createdAt = now,
                    modifiedAt = now,
                )
                val clonedStrokes = contentDb.strokeDao().getByPageId(srcPageId).map { s ->
                    s.copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        layerId = if (sourceNoteId == targetNoteId) s.layerId else targetLayerId,
                    )
                }
                val clonedTextBoxes = richDao.getTextBoxes(srcPageId).map { tb ->
                    tb.toModel().copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        layerId = if (sourceNoteId == targetNoteId) tb.layerId else targetLayerId,
                        createdAt = now,
                        modifiedAt = now,
                    )
                }
                val clonedImages = richDao.getImages(srcPageId).map { img ->
                    img.toModel().copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        layerId = if (sourceNoteId == targetNoteId) img.layerId else targetLayerId,
                        createdAt = now,
                    )
                }
                val clonedShapes = richDao.getShapes(srcPageId).map { sh ->
                    sh.toModel().copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        layerId = if (sourceNoteId == targetNoteId) sh.layerId else targetLayerId,
                        createdAt = now,
                    )
                }
                val clonedTables = richDao.getTables(srcPageId).map { tbl ->
                    tbl.toModel().copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        layerId = if (sourceNoteId == targetNoteId) tbl.layerId else targetLayerId,
                        createdAt = now,
                    )
                }
                val clonedQuotes = richDao.getQuotes(srcPageId).map { q ->
                    q.toModel().copy(
                        id = UUID.randomUUID().toString(),
                        pageId = newPageId,
                        createdAt = now,
                    )
                }
                contentDb.pageDao().upsert(clonedPage)
                if (clonedStrokes.isNotEmpty()) contentDb.strokeDao().upsertAll(clonedStrokes)
                clonedTextBoxes.forEach { richDao.upsertTextBox(it.toEntity()) }
                clonedImages.forEach { richDao.upsertImage(it.toEntity()) }
                clonedShapes.forEach { richDao.upsertShape(it.toEntity()) }
                clonedTables.forEach { richDao.upsertTable(it.toEntity()) }
                clonedQuotes.forEach { richDao.upsertQuote(it.toEntity()) }
                updatedIds.add(insertPos++, newPageId)
                results.add(
                    DuplicatedPageResult(
                        page = clonedPage.toModel(),
                        strokes = clonedStrokes,
                        richElements = PageRichElements(
                            textBoxes = clonedTextBoxes,
                            images = clonedImages,
                            shapes = clonedShapes,
                            tables = clonedTables,
                            quotes = clonedQuotes,
                        ),
                    ),
                )
            }
            if (results.isNotEmpty()) {
                contentDb.noteContentDao().updateOrderedPageIds(
                    noteId = targetNoteId,
                    orderedPageIdsJson = json.encodeToString(updatedIds),
                    savedPageIndex = (insertPos - 1).coerceIn(0, updatedIds.lastIndex),
                    modifiedAt = now,
                )
                newCount = updatedIds.size
            }
        }
        if (results.isNotEmpty()) {
            libraryDb.noteMetaDao().updatePageCount(targetNoteId, newCount, now)
        }
        return results
    }

    /**
     * Splits selected pages out of [sourceNoteId] into a brand-new note.
     * Optionally removes the originals (moving them to page trash if >=1 page remains).
     */
    suspend fun splitPagesToNewNote(
        sourceNoteId: String,
        selectedPageIds: List<String>,
        newTitle: String,
        removeOriginals: Boolean,
    ): NoteMeta? {
        if (selectedPageIds.isEmpty()) return null
        val sourceMeta = libraryDb.noteMetaDao().getById(sourceNoteId) ?: return null
        val now = System.currentTimeMillis()
        val newNoteId = UUID.randomUUID().toString()
        val newLayerId = UUID.randomUUID().toString()

        val newMeta = NoteMetaEntity(
            id = newNoteId,
            title = newTitle.trim().ifEmpty { "${sourceMeta.title} (Split)" },
            parentFolderId = sourceMeta.parentFolderId,
            totalPagesCount = 0,
            unboundedNote = false,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now,
            isPdfDocument = sourceMeta.isPdfDocument,
            pdfFilePath = sourceMeta.pdfFilePath,
        )
        contentDb.pageLayerDao().upsert(PageLayerEntity(newLayerId, newNoteId, "Layer 1", true, 0))
        contentDb.noteContentDao().upsert(
            NoteContentEntity(
                noteId = newNoteId,
                orderedPageIdsJson = json.encodeToString(emptyList<String>()),
                orderedLayerIdsJson = json.encodeToString(listOf(newLayerId)),
                activeLayerId = newLayerId,
                savedPageIndex = 0,
                unboundedNote = false,
                createdAt = now,
                modifiedAt = now,
            ),
        )
        libraryDb.noteMetaDao().upsert(newMeta)

        val pasted = pastePagesFromNote(
            targetNoteId = newNoteId,
            afterPageIndex = null,
            sourceNoteId = sourceNoteId,
            sourcePageIds = selectedPageIds,
        )
        if (pasted.isEmpty()) {
            deleteNotePermanently(newNoteId)
            return null
        }
        if (removeOriginals) {
            movePagesToTrash(sourceNoteId, selectedPageIds)
        }
        return libraryDb.noteMetaDao().getById(newNoteId)?.toModel()
    }

    /**
     * Merges all active pages from [sourceNoteId] into [targetNoteId] after [afterPageIndex].
     */
    suspend fun mergeNoteIntoNote(
        targetNoteId: String,
        sourceNoteId: String,
        afterPageIndex: Int? = null,
    ): List<DuplicatedPageResult> {
        val srcContent = contentDb.noteContentDao().getByNoteId(sourceNoteId)?.toModel() ?: return emptyList()
        if (srcContent.orderedPageIds.isEmpty()) return emptyList()
        return pastePagesFromNote(
            targetNoteId = targetNoteId,
            afterPageIndex = afterPageIndex,
            sourceNoteId = sourceNoteId,
            sourcePageIds = srcContent.orderedPageIds,
        )
    }

    /**
     * Creates a brand-new merged note combining all pages from [sourceNoteIds] in order.
     */
    suspend fun mergeNotesIntoNewNote(sourceNoteIds: List<String>, newTitle: String): NoteMeta? {
        if (sourceNoteIds.isEmpty()) return null
        val firstMeta = libraryDb.noteMetaDao().getById(sourceNoteIds.first()) ?: return null
        val now = System.currentTimeMillis()
        val newNoteId = UUID.randomUUID().toString()
        val newLayerId = UUID.randomUUID().toString()
        val newMeta = NoteMetaEntity(
            id = newNoteId,
            title = newTitle.trim().ifEmpty { "Merged Note" },
            parentFolderId = firstMeta.parentFolderId,
            totalPagesCount = 0,
            unboundedNote = false,
            createdAt = now,
            modifiedAt = now,
            lastOpenedAt = now,
        )
        contentDb.pageLayerDao().upsert(PageLayerEntity(newLayerId, newNoteId, "Layer 1", true, 0))
        contentDb.noteContentDao().upsert(
            NoteContentEntity(
                noteId = newNoteId,
                orderedPageIdsJson = json.encodeToString(emptyList<String>()),
                orderedLayerIdsJson = json.encodeToString(listOf(newLayerId)),
                activeLayerId = newLayerId,
                savedPageIndex = 0,
                unboundedNote = false,
                createdAt = now,
                modifiedAt = now,
            ),
        )
        libraryDb.noteMetaDao().upsert(newMeta)

        var totalInserted = 0
        for (srcId in sourceNoteIds) {
            totalInserted += mergeNoteIntoNote(newNoteId, srcId, null).size
        }
        if (totalInserted == 0) {
            deleteNotePermanently(newNoteId)
            return null
        }
        return libraryDb.noteMetaDao().getById(newNoteId)?.toModel()
    }

    suspend fun updatePageThumbnail(pageId: String, path: String) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(entity.copy(thumbnailPath = path, modifiedAt = System.currentTimeMillis()))
    }

    // Layers
    suspend fun addLayer(noteId: String, name: String): PageLayer? {
        var created: PageLayer? = null
        val now = System.currentTimeMillis()
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            val existing = contentDb.pageLayerDao().getByNoteId(noteId)
            val newLayer = PageLayer(
                id = UUID.randomUUID().toString(),
                noteId = noteId,
                name = name.trim().ifEmpty { "Layer ${existing.size + 1}" },
                visible = true,
                sortOrder = existing.size,
            )
            val updatedIds = content.orderedLayerIds + newLayer.id
            contentDb.pageLayerDao().upsert(newLayer.toEntity())
            contentDb.noteContentDao().updateOrderedLayerIds(
                noteId = noteId,
                orderedLayerIdsJson = json.encodeToString(updatedIds),
                activeLayerId = newLayer.id,
                modifiedAt = now,
            )
            created = newLayer
        }
        return created
    }

    suspend fun updateLayer(layer: PageLayer) {
        contentDb.pageLayerDao().upsert(layer.toEntity())
    }

    suspend fun setActiveLayer(noteId: String, layerId: String) {
        contentDb.noteContentDao().updateActiveLayer(noteId, layerId, System.currentTimeMillis())
    }

    suspend fun deleteLayer(noteId: String, layerId: String): Boolean {
        var deleted = false
        val now = System.currentTimeMillis()
        contentDb.withTransaction {
            val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return@withTransaction
            val content = contentEntity.toModel()
            if (content.orderedLayerIds.size <= 1) return@withTransaction
            val updatedIds = content.orderedLayerIds.filter { it != layerId }
            val pages = contentDb.pageDao().getByNoteId(noteId)
            val richDao = contentDb.richElementDao()
            for (p in pages) {
                contentDb.strokeDao().deleteByLayer(p.id, layerId)
                richDao.deleteTextBoxesByLayer(p.id, layerId)
                richDao.deleteImagesByLayer(p.id, layerId)
                richDao.deleteShapesByLayer(p.id, layerId)
                richDao.deleteTablesByLayer(p.id, layerId)
            }
            contentDb.pageLayerDao().deleteById(layerId)
            val newActive = if (content.activeLayerId == layerId) updatedIds.last() else content.activeLayerId
            contentDb.noteContentDao().updateOrderedLayerIds(
                noteId = noteId,
                orderedLayerIdsJson = json.encodeToString(updatedIds),
                activeLayerId = newActive,
                modifiedAt = now,
            )
            deleted = true
        }
        return deleted
    }

    suspend fun saveViewport(noteId: String, pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
        contentDb.noteContentDao().updateViewport(noteId, pageIndex, zoom, offsetX, offsetY)
    }

    // Strokes
    suspend fun upsertStroke(stroke: StrokeEntity) = contentDb.strokeDao().upsert(stroke)

    suspend fun upsertStrokes(strokes: List<StrokeEntity>) {
        if (strokes.isNotEmpty()) contentDb.strokeDao().upsertAll(strokes)
    }

    suspend fun deleteStrokes(ids: List<String>) {
        if (ids.isNotEmpty()) contentDb.strokeDao().deleteByIds(ids)
    }

    suspend fun clearPageAnnotations(pageId: String) {
        contentDb.withTransaction {
            val richDao = contentDb.richElementDao()
            contentDb.strokeDao().deleteByPageId(pageId)
            richDao.deleteTextBoxesByPage(pageId)
            richDao.deleteImagesByPage(pageId)
            richDao.deleteShapesByPage(pageId)
            richDao.deleteTablesByPage(pageId)
            richDao.deleteQuotesByPage(pageId)
            richDao.deleteDualLinksByTargetPage(pageId)
        }
    }

    suspend fun clearPageRichElementsOnly(pageId: String) {
        contentDb.withTransaction {
            val richDao = contentDb.richElementDao()
            richDao.deleteTextBoxesByPage(pageId)
            richDao.deleteImagesByPage(pageId)
            richDao.deleteShapesByPage(pageId)
            richDao.deleteTablesByPage(pageId)
            richDao.deleteQuotesByPage(pageId)
            richDao.deleteDualLinksByTargetPage(pageId)
        }
    }

    // Rich Elements
    suspend fun upsertTextBox(item: TextBoxItem) = contentDb.richElementDao().upsertTextBox(item.toEntity())
    suspend fun deleteTextBox(id: String) = contentDb.richElementDao().deleteTextBox(id)

    suspend fun upsertImage(item: ImageItem) = contentDb.richElementDao().upsertImage(item.toEntity())
    suspend fun deleteImage(id: String) = contentDb.richElementDao().deleteImage(id)

    suspend fun upsertShape(item: ShapeItem) = contentDb.richElementDao().upsertShape(item.toEntity())
    suspend fun deleteShape(id: String) = contentDb.richElementDao().deleteShape(id)

    suspend fun upsertTable(item: TableItem) = contentDb.richElementDao().upsertTable(item.toEntity())
    suspend fun deleteTable(id: String) = contentDb.richElementDao().deleteTable(id)

    suspend fun upsertQuote(item: QuoteMarkupItem) = contentDb.richElementDao().upsertQuote(item.toEntity())
    suspend fun deleteQuote(id: String) = contentDb.richElementDao().deleteQuote(id)

    suspend fun upsertDualLink(item: DualLinkItem) = contentDb.richElementDao().upsertDualLink(item.toEntity())
    suspend fun deleteDualLink(id: String) = contentDb.richElementDao().deleteDualLink(id)
    suspend fun getDualLinksForNote(noteId: String): List<DualLinkItem> =
        contentDb.richElementDao().getDualLinksForNote(noteId).map { it.toModel() }

    // Outlines
    suspend fun addOutline(noteId: String, pageId: String, title: String, level: Int = 0, isAiGenerated: Boolean = false): OutlineEntry {
        val existing = contentDb.outlineDao().getByNoteId(noteId)
        val entry = OutlineEntry(
            id = UUID.randomUUID().toString(),
            noteId = noteId,
            pageId = pageId,
            title = title.trim().ifEmpty { "Section ${existing.size + 1}" },
            level = level,
            sortOrder = existing.size,
            isAiGenerated = isAiGenerated,
        )
        contentDb.outlineDao().upsert(entry.toEntity())
        return entry
    }

    suspend fun replaceOutlines(noteId: String, entries: List<OutlineEntry>) {
        contentDb.withTransaction {
            contentDb.outlineDao().deleteByNoteId(noteId)
            if (entries.isNotEmpty()) {
                contentDb.outlineDao().upsertAll(entries.map { it.toEntity() })
            }
        }
    }

    suspend fun deleteOutline(id: String) = contentDb.outlineDao().deleteById(id)

    // Audio
    suspend fun addAudioAttachment(attachment: AudioAttachment) =
        contentDb.audioDao().upsert(attachment.toEntity())

    suspend fun renameAudioAttachment(id: String, title: String) =
        contentDb.audioDao().updateTitle(id, title.trim().ifEmpty { "Audio Recording" })

    suspend fun updateAudioDuration(id: String, durationMs: Long) =
        contentDb.audioDao().updateDuration(id, durationMs.coerceAtLeast(0L))

    suspend fun deleteAudioAttachment(id: String) {
        contentDb.audioDao().deleteSyncsForAudio(id)
        contentDb.audioDao().deleteById(id)
    }

    suspend fun recordAudioStrokeSync(sync: AudioStrokeSync) =
        contentDb.audioDao().upsertSync(AudioStrokeSyncEntity(sync.strokeId, sync.audioId, sync.offsetMs))

    suspend fun getAudioSyncForStroke(strokeId: String): AudioStrokeSync? =
        contentDb.audioDao().getSyncForStroke(strokeId)?.let { AudioStrokeSync(it.strokeId, it.audioId, it.offsetMs) }

    suspend fun getAudioSyncsForAudio(audioId: String): List<AudioStrokeSync> =
        contentDb.audioDao().getSyncsForAudio(audioId).map { AudioStrokeSync(it.strokeId, it.audioId, it.offsetMs) }

    // AI Summary
    suspend fun saveDocumentSummary(summary: DocumentSummary) {
        contentDb.documentSummaryDao().upsert(summary.toEntity())
    }

    suspend fun getDocumentSummary(noteId: String): DocumentSummary? =
        contentDb.documentSummaryDao().getByNoteId(noteId)?.toModel()

    // AI Chat Messages (persisted per note)
    fun observeAiChatMessages(noteId: String): Flow<List<AiChatMessage>> =
        contentDb.aiChatDao().observeByNoteId(noteId).map { list -> list.map { it.toModel() } }

    suspend fun getAiChatMessages(noteId: String): List<AiChatMessage> =
        contentDb.aiChatDao().getByNoteId(noteId).map { it.toModel() }

    suspend fun addAiChatMessage(message: AiChatMessage) {
        contentDb.aiChatDao().upsert(message.toEntity())
    }

    suspend fun deleteAiChatMessage(id: String) {
        contentDb.aiChatDao().deleteById(id)
    }

    suspend fun clearAiChatMessages(noteId: String) {
        contentDb.aiChatDao().deleteByNoteId(noteId)
    }

    // Mapping helpers
    private fun FolderEntity.toModel() = Folder(id, title, parentId, isFavorite, isInTrashBin, coverColorArgb, sortKey, createdAt, modifiedAt)
    private fun Folder.toEntity() = FolderEntity(id, title, parentId, isFavorite, isInTrashBin, coverColorArgb, sortKey, createdAt, modifiedAt)

    private fun LabelEntity.toModel() = Label(id, name, colorArgb, createdAt)
    private fun Label.toEntity() = LabelEntity(id, name, colorArgb, createdAt)

    private fun CustomStickerEntity.toModel() = CustomSticker(id, name, filePath, createdAt)
    private fun CustomSticker.toEntity() = CustomStickerEntity(id, name, filePath, createdAt)

    private fun FavoriteBrushEntity.toModel() = FavoriteBrushPreset(
        id = id,
        toolKind = runCatching { ToolKind.valueOf(toolKind) }.getOrDefault(ToolKind.FOUNTAIN),
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        lineStyle = runCatching { StrokeLineStyle.valueOf(lineStyle) }.getOrDefault(StrokeLineStyle.SOLID),
        label = label,
        createdAt = createdAt,
    )

    private fun FavoriteBrushPreset.toEntity() = FavoriteBrushEntity(
        id = id,
        toolKind = toolKind.name,
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        lineStyle = lineStyle.name,
        label = label,
        createdAt = createdAt,
    )

    private fun NoteMetaEntity.toModel(labelIds: List<String> = emptyList()) = NoteMeta(
        id = id,
        title = title,
        parentFolderId = parentFolderId,
        isFavorite = isFavorite,
        isInTrashBin = isInTrashBin,
        thumbnailPath = thumbnailPath,
        totalPagesCount = totalPagesCount,
        unboundedNote = unboundedNote,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        lastOpenedAt = lastOpenedAt,
        isPdfDocument = isPdfDocument,
        pdfFilePath = pdfFilePath,
        isLocked = isLocked,
        labelIds = labelIds,
    )

    private fun PenPresetEntity.toModel() = PenPreset(
        id = id,
        toolKind = runCatching { ToolKind.valueOf(toolKind) }.getOrDefault(ToolKind.FOUNTAIN),
        colorIndex = colorIndex,
        widthIndex = widthIndex,
        colors = json.decodeFromString(colorsJson),
        widths = json.decodeFromString(widthsJson),
        isSelected = isSelected,
        sortOrder = sortOrder,
        customColorArgb = customColorArgb,
    )

    private fun PenPreset.toEntity() = PenPresetEntity(
        id = id,
        toolKind = toolKind.name,
        colorIndex = colorIndex,
        widthIndex = widthIndex,
        colorsJson = json.encodeToString(colors),
        widthsJson = json.encodeToString(widths),
        customColorArgb = customColorArgb,
        isSelected = isSelected,
        sortOrder = sortOrder,
    )

    private fun NoteContentEntity.toModel() = NoteContent(
        noteId = noteId,
        orderedPageIds = json.decodeFromString(orderedPageIdsJson),
        orderedLayerIds = json.decodeFromString(orderedLayerIdsJson),
        activeLayerId = activeLayerId,
        savedPageIndex = savedPageIndex,
        zoom = zoom,
        offsetX = offsetX,
        offsetY = offsetY,
        unboundedNote = unboundedNote,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
    )

    private fun PageEntity.toModel() = PageModel(
        id = id,
        noteId = noteId,
        paperSpec = json.decodeFromString(paperSpecJson),
        orientation = runCatching { PaperOrientation.valueOf(orientation) }.getOrDefault(PaperOrientation.PORTRAIT),
        paperTheme = json.decodeFromString(paperThemeJson),
        rotation = PageRotation.fromDegrees(rotationDeg),
        unbounded = unbounded,
        bookmarked = bookmarked,
        thumbnailPath = thumbnailPath,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        pdfPageIndex = pdfPageIndex,
        marginLeftPx = marginLeftPx,
        marginTopPx = marginTopPx,
        marginRightPx = marginRightPx,
        marginBottomPx = marginBottomPx,
        sourcePdfPath = sourcePdfPath,
        isInTrashBin = isInTrashBin,
        trashedAt = trashedAt,
        deletedFromIndex = deletedFromIndex,
    )

    private fun PageModel.toEntity() = PageEntity(
        id = id,
        noteId = noteId,
        paperSpecJson = json.encodeToString(paperSpec),
        orientation = orientation.name,
        paperThemeJson = json.encodeToString(paperTheme),
        rotationDeg = rotation.degrees,
        unbounded = unbounded,
        bookmarked = bookmarked,
        thumbnailPath = thumbnailPath,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        pdfPageIndex = pdfPageIndex,
        marginLeftPx = marginLeftPx,
        marginTopPx = marginTopPx,
        marginRightPx = marginRightPx,
        marginBottomPx = marginBottomPx,
        sourcePdfPath = sourcePdfPath,
        isInTrashBin = isInTrashBin,
        trashedAt = trashedAt,
        deletedFromIndex = deletedFromIndex,
    )

    private fun PageLayerEntity.toModel() = PageLayer(id, noteId, name, visible, sortOrder)
    private fun PageLayer.toEntity() = PageLayerEntity(id, noteId, name, visible, sortOrder)

    private fun TextBoxEntity.toModel() = TextBoxItem(
        id = id,
        pageId = pageId,
        layerId = layerId,
        text = text,
        x = x,
        y = y,
        width = width,
        height = height,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        lineSpacingMult = lineSpacingMult,
        isBold = isBold,
        isItalic = isItalic,
        isUnderline = isUnderline,
        alignment = runCatching { TextAlignment.valueOf(alignment) }.getOrDefault(TextAlignment.START),
        textColorArgb = textColorArgb,
        backgroundColorArgb = backgroundColorArgb,
        isLocked = isLocked,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        attachmentFilePath = attachmentFilePath,
        attachmentMimeType = attachmentMimeType,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun TextBoxItem.toEntity() = TextBoxEntity(
        id = id,
        pageId = pageId,
        layerId = layerId,
        text = text,
        x = x,
        y = y,
        width = width,
        height = height,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        lineSpacingMult = lineSpacingMult,
        isBold = isBold,
        isItalic = isItalic,
        isUnderline = isUnderline,
        alignment = alignment.name,
        textColorArgb = textColorArgb,
        backgroundColorArgb = backgroundColorArgb,
        createdAt = createdAt,
        modifiedAt = modifiedAt,
        isLocked = isLocked,
        attachmentFilePath = attachmentFilePath,
        attachmentMimeType = attachmentMimeType,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun ImageEntity.toModel() = ImageItem(
        id = id,
        pageId = pageId,
        layerId = layerId,
        filePath = filePath,
        x = x,
        y = y,
        width = width,
        height = height,
        rotationDeg = rotationDeg,
        isSticker = isSticker,
        stickerEmoji = stickerEmoji,
        isLocked = isLocked,
        createdAt = createdAt,
        flipHorizontal = flipHorizontal,
        flipVertical = flipVertical,
        naturalWidth = naturalWidth,
        naturalHeight = naturalHeight,
        opacity = opacity,
        lockAspectRatio = lockAspectRatio,
        zOrder = zOrder,
    )

    private fun ImageItem.toEntity() = ImageEntity(
        id = id,
        pageId = pageId,
        layerId = layerId,
        filePath = filePath,
        x = x,
        y = y,
        width = width,
        height = height,
        rotationDeg = rotationDeg,
        isSticker = isSticker,
        stickerEmoji = stickerEmoji,
        isLocked = isLocked,
        createdAt = createdAt,
        flipHorizontal = flipHorizontal,
        flipVertical = flipVertical,
        naturalWidth = naturalWidth,
        naturalHeight = naturalHeight,
        opacity = opacity,
        lockAspectRatio = lockAspectRatio,
        zOrder = zOrder,
    )

    private fun ShapeEntity.toModel() = ShapeItem(
        id = id,
        pageId = pageId,
        layerId = layerId,
        kind = runCatching { ShapeKind.valueOf(kind) }.getOrDefault(ShapeKind.RECTANGLE),
        startX = startX,
        startY = startY,
        endX = endX,
        endY = endY,
        strokeColorArgb = strokeColorArgb,
        fillColorArgb = fillColorArgb,
        strokeWidth = strokeWidth,
        isDashed = isDashed,
        lineStyle = runCatching { StrokeLineStyle.valueOf(lineStyle) }.getOrDefault(
            if (isDashed) StrokeLineStyle.DASHED else StrokeLineStyle.SOLID,
        ),
        tapeRevealed = tapeRevealed,
        createdAt = createdAt,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun ShapeItem.toEntity() = ShapeEntity(
        id = id,
        pageId = pageId,
        layerId = layerId,
        kind = kind.name,
        startX = startX,
        startY = startY,
        endX = endX,
        endY = endY,
        strokeColorArgb = strokeColorArgb,
        fillColorArgb = fillColorArgb,
        strokeWidth = strokeWidth,
        isDashed = isDashed || lineStyle != StrokeLineStyle.SOLID,
        tapeRevealed = tapeRevealed,
        createdAt = createdAt,
        lineStyle = lineStyle.name,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun TableEntity.toModel() = TableItem(
        id = id,
        pageId = pageId,
        layerId = layerId,
        x = x,
        y = y,
        width = width,
        height = height,
        rows = rows,
        cols = cols,
        cells = runCatching { json.decodeFromString<List<List<String>>>(cellsJson) }.getOrDefault(List(rows) { List(cols) { "" } }),
        headerColorArgb = headerColorArgb,
        borderColorArgb = borderColorArgb,
        textColorArgb = textColorArgb,
        fontSizeSp = fontSizeSp,
        fontFamily = fontFamily.ifBlank { "sans-serif" },
        isLocked = isLocked,
        createdAt = createdAt,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun TableItem.toEntity() = TableEntity(
        id = id,
        pageId = pageId,
        layerId = layerId,
        x = x,
        y = y,
        width = width,
        height = height,
        rows = rows,
        cols = cols,
        cellsJson = json.encodeToString(cells),
        headerColorArgb = headerColorArgb,
        borderColorArgb = borderColorArgb,
        createdAt = createdAt,
        textColorArgb = textColorArgb,
        fontSizeSp = fontSizeSp,
        fontFamily = fontFamily.ifBlank { "sans-serif" },
        isLocked = isLocked,
        zOrder = zOrder,
        drawnOnDark = drawnOnDark,
    )

    private fun QuoteMarkupEntity.toModel() = QuoteMarkupItem(
        id, pageId,
        runCatching { QuoteMarkupKind.valueOf(kind) }.getOrDefault(QuoteMarkupKind.HIGHLIGHT),
        colorArgb,
        runCatching { json.decodeFromString<List<Rect2D>>(rectsJson) }.getOrDefault(emptyList()),
        quotedText, noteComment, createdAt,
    )

    private fun QuoteMarkupItem.toEntity() = QuoteMarkupEntity(
        id, pageId, kind.name, colorArgb, json.encodeToString(rects), quotedText, noteComment, createdAt,
    )

    private fun DualLinkEntity.toModel() = DualLinkItem(
        id, sourceNoteId, sourcePageId,
        runCatching { json.decodeFromString<Rect2D>(sourceRectJson) }.getOrDefault(Rect2D.EMPTY),
        targetNoteId, targetPageId, targetX, targetY, targetWidth, targetHeight, snippetPath, label, createdAt, zOrder,
    )

    private fun DualLinkItem.toEntity() = DualLinkEntity(
        id, sourceNoteId, sourcePageId, json.encodeToString(sourceRect),
        targetNoteId, targetPageId, targetX, targetY, targetWidth, targetHeight, snippetPath, label, createdAt, zOrder,
    )

    private fun OutlineEntity.toModel() = OutlineEntry(id, noteId, pageId, title, level, sortOrder, isAiGenerated)
    private fun OutlineEntry.toEntity() = OutlineEntity(id, noteId, pageId, title, level, sortOrder, isAiGenerated)

    private fun AudioAttachmentEntity.toModel() = AudioAttachment(id, noteId, pageId, title, filePath, durationMs, createdAt)
    private fun AudioAttachment.toEntity() = AudioAttachmentEntity(id, noteId, pageId, title, filePath, durationMs, createdAt)

    private fun DocumentSummaryEntity.toModel() = DocumentSummary(
        noteId = noteId,
        overview = overview,
        keyPoints = runCatching { json.decodeFromString<List<String>>(keyPointsJson) }.getOrDefault(emptyList()),
        highlights = runCatching { json.decodeFromString<List<String>>(highlightsJson) }.getOrDefault(emptyList()),
        keyTerms = runCatching { json.decodeFromString<List<String>>(keyTermsJson) }.getOrDefault(emptyList()),
        generatedAt = generatedAt,
    )

    private fun DocumentSummary.toEntity() = DocumentSummaryEntity(
        noteId = noteId,
        overview = overview,
        keyPointsJson = json.encodeToString(keyPoints),
        highlightsJson = json.encodeToString(highlights),
        keyTermsJson = json.encodeToString(keyTerms),
        generatedAt = generatedAt,
    )

    private fun AiChatMessageEntity.toModel() = AiChatMessage(
        id = id,
        noteId = noteId,
        role = role,
        content = content,
        contextLabel = contextLabel,
        createdAt = createdAt,
    )

    private fun AiChatMessage.toEntity() = AiChatMessageEntity(
        id = id,
        noteId = noteId,
        role = role,
        content = content,
        contextLabel = contextLabel,
        createdAt = createdAt,
    )
}
