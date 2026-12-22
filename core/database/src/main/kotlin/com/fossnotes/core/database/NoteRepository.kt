package com.fossnotes.core.database

import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.AudioStrokeSync
import com.fossnotes.core.model.DocumentSummary
import com.fossnotes.core.model.DualLinkItem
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

@Singleton
class NoteRepository @Inject constructor(
    private val libraryDb: LibraryDatabase,
    private val contentDb: ContentDatabase,
) {
    private val json = Json { ignoreUnknownKeys = true }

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

    fun observeNotesByLabel(labelId: String): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().observeByLabel(labelId))

    fun searchNotesByTitle(query: String): Flow<List<NoteMeta>> =
        attachLabels(libraryDb.noteMetaDao().searchByTitle(query))

    private fun attachLabels(notesFlow: Flow<List<NoteMetaEntity>>): Flow<List<NoteMeta>> =
        combine(notesFlow, libraryDb.labelDao().observeAllCrossRefs()) { notes, refs ->
            val byNote = refs.groupBy({ it.noteId }, { it.labelId })
            notes.map { it.toModel(byNote[it.id].orEmpty()) }
        }

    suspend fun getAllActiveNoteIds(): List<String> =
        libraryDb.noteMetaDao().getAllActive().map { it.id }

    fun observePenPresets(): Flow<List<PenPreset>> =
        libraryDb.penPresetDao().observeAll().map { list -> list.map { it.toModel() } }

    suspend fun ensureDefaultPenPresets() {
        val dao = libraryDb.penPresetDao()
        val existing = dao.getAll()
        val palette = listOf(
            0xFF1A1C1E.toInt(),
            0xFF4C6EF5.toInt(),
            0xFF5D4037.toInt(),
            0xFF8E54E9.toInt(),
            0xFFD93829.toInt(),
            0xFF2E7D32.toInt(),
        )
        val hlPalette = listOf(
            0xFFF5BE18.toInt(),
            0xFFFFEB3B.toInt(),
            0xFFA5D6A7.toInt(),
            0xFF90CAF9.toInt(),
            0xFFF48FB1.toInt(),
            0xFFCE93D8.toInt(),
        )
        if (existing.isEmpty()) {
            val defaults = listOf(
                PenPreset("preset_fountain", ToolKind.FOUNTAIN, 0, 0, palette, listOf(2.5f, 4f, 6f, 9f, 14f), isSelected = true, sortOrder = 0),
                PenPreset("preset_calligraphy", ToolKind.CALLIGRAPHY, 0, 1, palette, listOf(4f, 7.5f, 11f, 15f, 20f), sortOrder = 1),
                PenPreset("preset_ballpoint", ToolKind.BALLPOINT, 1, 0, palette, listOf(1.5f, 3f, 5f, 8f, 12f), sortOrder = 2),
                PenPreset("preset_pencil", ToolKind.PENCIL, 2, 0, palette, listOf(1.5f, 3.5f, 6f, 10f, 15f), sortOrder = 3),
                PenPreset("preset_highlighter", ToolKind.HIGHLIGHTER, 0, 1, hlPalette, listOf(10f, 16f, 22f, 30f, 40f), sortOrder = 4),
                PenPreset("preset_dashed", ToolKind.DASHED, 3, 0, palette, listOf(2f, 4f, 6f, 9f, 12f), sortOrder = 5),
            )
            dao.upsertAll(defaults.map { it.toEntity() })
        } else if (existing.none { it.toolKind == ToolKind.CALLIGRAPHY.name }) {
            dao.upsert(
                PenPreset("preset_calligraphy", ToolKind.CALLIGRAPHY, 0, 1, palette, listOf(4f, 7.5f, 11f, 15f, 20f), sortOrder = 1).toEntity(),
            )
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
        libraryDb.folderDao().setTrash(id, inTrash, System.currentTimeMillis())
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
        val isUnbounded = paperSpec.isUnbounded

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

    suspend fun loadNoteBundle(noteId: String): LoadedNoteBundle? {
        val metaEntity = libraryDb.noteMetaDao().getById(noteId) ?: return null
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return null
        libraryDb.noteMetaDao().markOpened(noteId, System.currentTimeMillis())

        val labelIds = libraryDb.labelDao().getLabelIdsForNote(noteId)
        val content = contentEntity.toModel()
        val pagesById = contentDb.pageDao().getByNoteId(noteId).associateBy { it.id }
        val orderedPages = content.orderedPageIds.mapNotNull { pagesById[it]?.toModel() }
        val layersById = contentDb.pageLayerDao().getByNoteId(noteId).associateBy { it.id }
        val orderedLayers = content.orderedLayerIds.mapNotNull { layersById[it]?.toModel() }
            .ifEmpty { layersById.values.sortedBy { it.sortOrder }.map { it.toModel() } }

        val strokesByPage = LinkedHashMap<String, List<StrokeEntity>>()
        val richByPage = LinkedHashMap<String, PageRichElements>()
        val richDao = contentDb.richElementDao()
        for (page in orderedPages) {
            strokesByPage[page.id] = contentDb.strokeDao().getByPageId(page.id)
            richByPage[page.id] = PageRichElements(
                textBoxes = richDao.getTextBoxes(page.id).map { it.toModel() },
                images = richDao.getImages(page.id).map { it.toModel() },
                shapes = richDao.getShapes(page.id).map { it.toModel() },
                tables = richDao.getTables(page.id).map { it.toModel() },
                quotes = richDao.getQuotes(page.id).map { it.toModel() },
                dualLinks = richDao.getDualLinksByTargetPage(page.id).map { it.toModel() },
            )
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
        val pages = contentDb.pageDao().getByNoteId(id)
        val richDao = contentDb.richElementDao()
        for (p in pages) {
            contentDb.strokeDao().deleteByPageId(p.id)
            richDao.deleteTextBoxesByPage(p.id)
            richDao.deleteImagesByPage(p.id)
            richDao.deleteShapesByPage(p.id)
            richDao.deleteTablesByPage(p.id)
            richDao.deleteQuotesByPage(p.id)
            richDao.deleteDualLinksByTargetPage(p.id)
        }
        richDao.deleteDualLinksByNote(id)
        contentDb.outlineDao().deleteByNoteId(id)
        contentDb.audioDao().deleteSyncsByNote(id)
        contentDb.audioDao().deleteByNoteId(id)
        contentDb.documentSummaryDao().deleteByNoteId(id)
        contentDb.pageDao().deleteByNoteId(id)
        contentDb.pageLayerDao().deleteByNoteId(id)
        contentDb.noteContentDao().deleteByNoteId(id)
        libraryDb.labelDao().clearLabelsForNote(id)
        libraryDb.noteMetaDao().deleteById(id)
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
    }

    suspend fun updateNoteThumbnail(noteId: String, path: String) {
        libraryDb.noteMetaDao().updateThumbnail(noteId, path, System.currentTimeMillis())
    }

    // Pages
    suspend fun addPage(noteId: String, afterPageIndex: Int? = null, templatePage: PageModel? = null): PageModel? {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return null
        val content = contentEntity.toModel()
        val now = System.currentTimeMillis()
        val newPage = PageModel(
            id = UUID.randomUUID().toString(),
            noteId = noteId,
            paperSpec = templatePage?.paperSpec ?: PaperSpec.A4,
            orientation = templatePage?.orientation ?: PaperOrientation.PORTRAIT,
            paperTheme = templatePage?.paperTheme ?: PaperTheme.WHITE,
            rotation = templatePage?.rotation ?: PageRotation.DEG_0,
            unbounded = content.unboundedNote,
            createdAt = now,
            modifiedAt = now,
            pdfPageIndex = -1,
        )
        val updatedIds = content.orderedPageIds.toMutableList()
        val insertIndex = if (afterPageIndex != null && afterPageIndex in updatedIds.indices) {
            afterPageIndex + 1
        } else {
            updatedIds.size
        }
        updatedIds.add(insertIndex, newPage.id)
        contentDb.pageDao().upsert(newPage.toEntity())
        contentDb.noteContentDao().upsert(
            contentEntity.copy(
                orderedPageIdsJson = json.encodeToString(updatedIds),
                modifiedAt = now,
            ),
        )
        libraryDb.noteMetaDao().updatePageCount(noteId, updatedIds.size, now)
        return newPage
    }

    suspend fun duplicatePage(noteId: String, sourcePageId: String): DuplicatedPageResult? {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return null
        val content = contentEntity.toModel()
        val sourceEntity = contentDb.pageDao().getById(sourcePageId) ?: return null
        val now = System.currentTimeMillis()
        val newPageId = UUID.randomUUID().toString()
        val duplicated = sourceEntity.copy(id = newPageId, thumbnailPath = "", createdAt = now, modifiedAt = now)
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
        contentDb.noteContentDao().upsert(
            contentEntity.copy(orderedPageIdsJson = json.encodeToString(updatedIds), modifiedAt = now),
        )
        libraryDb.noteMetaDao().updatePageCount(noteId, updatedIds.size, now)
        val copiedRich = PageRichElements(
            textBoxes = copiedTextBoxes,
            images = copiedImages,
            shapes = copiedShapes,
            tables = copiedTables,
            quotes = copiedQuotes,
        )
        return DuplicatedPageResult(duplicated.toModel(), copiedStrokes, copiedRich)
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

    suspend fun setPageBookmarked(pageId: String, bookmarked: Boolean) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(entity.copy(bookmarked = bookmarked, modifiedAt = System.currentTimeMillis()))
    }

    suspend fun deletePage(noteId: String, pageId: String): Boolean {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return false
        val content = contentEntity.toModel()
        if (content.orderedPageIds.size <= 1) return false
        val updatedIds = content.orderedPageIds.filter { it != pageId }
        val now = System.currentTimeMillis()
        val richDao = contentDb.richElementDao()
        contentDb.strokeDao().deleteByPageId(pageId)
        richDao.deleteTextBoxesByPage(pageId)
        richDao.deleteImagesByPage(pageId)
        richDao.deleteShapesByPage(pageId)
        richDao.deleteTablesByPage(pageId)
        richDao.deleteQuotesByPage(pageId)
        richDao.deleteDualLinksByTargetPage(pageId)
        contentDb.outlineDao().deleteByPageId(pageId)
        contentDb.pageDao().deleteById(pageId)
        contentDb.noteContentDao().upsert(
            contentEntity.copy(
                orderedPageIdsJson = json.encodeToString(updatedIds),
                savedPageIndex = content.savedPageIndex.coerceIn(0, updatedIds.lastIndex),
                modifiedAt = now,
            ),
        )
        libraryDb.noteMetaDao().updatePageCount(noteId, updatedIds.size, now)
        return true
    }

    suspend fun updatePageThumbnail(pageId: String, path: String) {
        val entity = contentDb.pageDao().getById(pageId) ?: return
        contentDb.pageDao().upsert(entity.copy(thumbnailPath = path, modifiedAt = System.currentTimeMillis()))
    }

    // Layers
    suspend fun addLayer(noteId: String, name: String): PageLayer? {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return null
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
        contentDb.noteContentDao().upsert(
            contentEntity.copy(
                orderedLayerIdsJson = json.encodeToString(updatedIds),
                activeLayerId = newLayer.id,
                modifiedAt = System.currentTimeMillis(),
            ),
        )
        return newLayer
    }

    suspend fun updateLayer(layer: PageLayer) {
        contentDb.pageLayerDao().upsert(layer.toEntity())
    }

    suspend fun setActiveLayer(noteId: String, layerId: String) {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return
        contentDb.noteContentDao().upsert(
            contentEntity.copy(activeLayerId = layerId, modifiedAt = System.currentTimeMillis()),
        )
    }

    suspend fun deleteLayer(noteId: String, layerId: String): Boolean {
        val contentEntity = contentDb.noteContentDao().getByNoteId(noteId) ?: return false
        val content = contentEntity.toModel()
        if (content.orderedLayerIds.size <= 1) return false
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
        contentDb.noteContentDao().upsert(
            contentEntity.copy(
                orderedLayerIdsJson = json.encodeToString(updatedIds),
                activeLayerId = newActive,
                modifiedAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    suspend fun saveViewport(noteId: String, pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
        val entity = contentDb.noteContentDao().getByNoteId(noteId) ?: return
        contentDb.noteContentDao().upsert(
            entity.copy(savedPageIndex = pageIndex, zoom = zoom, offsetX = offsetX, offsetY = offsetY),
        )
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
        val richDao = contentDb.richElementDao()
        contentDb.strokeDao().deleteByPageId(pageId)
        richDao.deleteTextBoxesByPage(pageId)
        richDao.deleteImagesByPage(pageId)
        richDao.deleteShapesByPage(pageId)
        richDao.deleteTablesByPage(pageId)
        richDao.deleteQuotesByPage(pageId)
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
    suspend fun addOutline(noteId: String, pageId: String, title: String, level: Int = 0): OutlineEntry {
        val existing = contentDb.outlineDao().getByNoteId(noteId)
        val entry = OutlineEntry(
            id = UUID.randomUUID().toString(),
            noteId = noteId,
            pageId = pageId,
            title = title.trim().ifEmpty { "Section ${existing.size + 1}" },
            level = level,
            sortOrder = existing.size,
        )
        contentDb.outlineDao().upsert(entry.toEntity())
        return entry
    }

    suspend fun deleteOutline(id: String) = contentDb.outlineDao().deleteById(id)

    // Audio
    suspend fun addAudioAttachment(attachment: AudioAttachment) =
        contentDb.audioDao().upsert(attachment.toEntity())

    suspend fun deleteAudioAttachment(id: String) {
        contentDb.audioDao().deleteSyncsForAudio(id)
        contentDb.audioDao().deleteById(id)
    }

    suspend fun recordAudioStrokeSync(sync: AudioStrokeSync) =
        contentDb.audioDao().upsertSync(AudioStrokeSyncEntity(sync.strokeId, sync.audioId, sync.offsetMs))

    suspend fun getAudioSyncForStroke(strokeId: String): AudioStrokeSync? =
        contentDb.audioDao().getSyncForStroke(strokeId)?.let { AudioStrokeSync(it.strokeId, it.audioId, it.offsetMs) }

    // AI Summary
    suspend fun saveDocumentSummary(summary: DocumentSummary) {
        contentDb.documentSummaryDao().upsert(summary.toEntity())
    }

    suspend fun getDocumentSummary(noteId: String): DocumentSummary? =
        contentDb.documentSummaryDao().getByNoteId(noteId)?.toModel()

    // Mapping helpers
    private fun FolderEntity.toModel() = Folder(id, title, parentId, isFavorite, isInTrashBin, coverColorArgb, sortKey, createdAt, modifiedAt)
    private fun Folder.toEntity() = FolderEntity(id, title, parentId, isFavorite, isInTrashBin, coverColorArgb, sortKey, createdAt, modifiedAt)

    private fun LabelEntity.toModel() = Label(id, name, colorArgb, createdAt)
    private fun Label.toEntity() = LabelEntity(id, name, colorArgb, createdAt)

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
    )

    private fun ImageEntity.toModel() = ImageItem(
        id, pageId, layerId, filePath, x, y, width, height, rotationDeg, isSticker, stickerEmoji, isLocked, createdAt,
    )

    private fun ImageItem.toEntity() = ImageEntity(
        id, pageId, layerId, filePath, x, y, width, height, rotationDeg, isSticker, stickerEmoji, isLocked, createdAt,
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
        isLocked = isLocked,
        createdAt = createdAt,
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
        isLocked = isLocked,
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
        targetNoteId, targetPageId, targetX, targetY, targetWidth, targetHeight, snippetPath, label, createdAt,
    )

    private fun DualLinkItem.toEntity() = DualLinkEntity(
        id, sourceNoteId, sourcePageId, json.encodeToString(sourceRect),
        targetNoteId, targetPageId, targetX, targetY, targetWidth, targetHeight, snippetPath, label, createdAt,
    )

    private fun OutlineEntity.toModel() = OutlineEntry(id, noteId, pageId, title, level, sortOrder)
    private fun OutlineEntry.toEntity() = OutlineEntity(id, noteId, pageId, title, level, sortOrder)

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
}
