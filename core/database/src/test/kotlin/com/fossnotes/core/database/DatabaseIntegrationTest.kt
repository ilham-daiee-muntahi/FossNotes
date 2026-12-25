package com.fossnotes.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.AudioStrokeSync
import com.fossnotes.core.model.DocumentSummary
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseIntegrationTest {

    private lateinit var libraryDb: LibraryDatabase
    private lateinit var contentDb: ContentDatabase
    private lateinit var repository: NoteRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        libraryDb = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        contentDb = Room.inMemoryDatabaseBuilder(context, ContentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NoteRepository(libraryDb, contentDb)
    }

    @After
    fun tearDown() {
        libraryDb.close()
        contentDb.close()
    }

    @Test
    fun folderAndNoteLifecycle_trashRestoreAndLoadBundle() = runTest {
        val folder = repository.createFolder("Math")
        val note = repository.createNote("Calculus 101", parentFolderId = folder.id, paperSpec = PaperSpec.LETTER)

        val folderNotes = repository.observeNotesInFolder(folder.id).first()
        assertThat(folderNotes).hasSize(1)
        assertThat(folderNotes[0].title).isEqualTo("Calculus 101")

        val bundle = repository.loadNoteBundle(note.id)
        assertThat(bundle).isNotNull()
        assertThat(bundle!!.pages).hasSize(1)
        assertThat(bundle.layers).hasSize(1)
        assertThat(bundle.pages[0].paperSpec).isEqualTo(PaperSpec.LETTER)

        repository.setNoteTrash(note.id, true)
        assertThat(repository.observeNotesInFolder(folder.id).first()).isEmpty()
        assertThat(repository.observeTrashNotes().first()).hasSize(1)

        repository.setNoteTrash(note.id, false)
        assertThat(repository.observeNotesInFolder(folder.id).first()).hasSize(1)
    }

    @Test
    fun labelsPdfOutlinesRichElementsAudioAndSummaryPersistCleanly() = runTest {
        val label = repository.createLabel("Anatomy", 0xFF1E88E5.toInt())
        val pdfNote = repository.createPdfNote(
            title = "Gray's Anatomy",
            pdfFilePath = "/tmp/anatomy.pdf",
            pageSizesPt = listOf(595f to 842f, 595f to 842f),
            outlines = listOf("Introduction" to 0, "Thorax" to 1),
        )
        repository.toggleNoteLabel(pdfNote.id, label.id, true)
        repository.setNoteLocked(pdfNote.id, true)

        val labeled = repository.observeNotesByLabel(label.id).first()
        assertThat(labeled).hasSize(1)
        assertThat(labeled[0].isPdfDocument).isTrue()
        assertThat(labeled[0].isLocked).isTrue()
        assertThat(labeled[0].labelIds).contains(label.id)

        val initial = repository.loadNoteBundle(pdfNote.id)!!
        val pageId = initial.pages[0].id
        val layerId = initial.layers[0].id

        repository.updatePageMargins(pageId, 80f, 40f, 80f, 40f)
        repository.setPageBookmarked(pageId, true)
        repository.upsertTextBox(TextBoxItem("tb1", pageId, layerId, "Heart valves", 20f, 30f))
        repository.upsertTable(TableItem("tbl1", pageId, layerId, 40f, 100f, rows = 2, cols = 2, cells = listOf(listOf("Valve", "Side"), listOf("Mitral", "Left"))))
        repository.upsertShape(ShapeItem("sh1", pageId, layerId, ShapeKind.STUDY_TAPE, 10f, 10f, 100f, 40f))
        repository.upsertQuote(QuoteMarkupItem("q1", pageId, QuoteMarkupKind.HIGHLIGHT, 0x66FFEB3B, listOf(Rect2D(0f, 0f, 100f, 20f)), "Aorta", "Main artery"))
        repository.upsertDualLink(DualLinkItem("dl1", pdfNote.id, pageId, Rect2D(0f, 0f, 50f, 50f), pdfNote.id, pageId, 200f, 200f))
        repository.addAudioAttachment(AudioAttachment("aud1", pdfNote.id, pageId, "Lecture 1", "/tmp/l1.m4a", 12000L))
        repository.recordAudioStrokeSync(AudioStrokeSync("stroke_1", "aud1", 4500L))
        repository.saveDocumentSummary(DocumentSummary(pdfNote.id, "Overview text", listOf("Point 1"), listOf("Highlight 1"), listOf("Aorta")))

        val reloaded = repository.loadNoteBundle(pdfNote.id)!!
        assertThat(reloaded.pages).hasSize(2)
        assertThat(reloaded.pages[0].marginLeftPx).isEqualTo(80f)
        assertThat(reloaded.pages[0].bookmarked).isTrue()
        assertThat(reloaded.outlines).hasSize(2)
        assertThat(reloaded.audioAttachments).hasSize(1)
        assertThat(repository.getAudioSyncForStroke("stroke_1")?.offsetMs).isEqualTo(4500L)
        assertThat(reloaded.summary?.keyTerms).containsExactly("Aorta")
        val rich = reloaded.richElementsByPage[pageId]!!
        assertThat(rich.textBoxes).hasSize(1)
        assertThat(rich.tables).hasSize(1)
        assertThat(rich.shapes).hasSize(1)
        assertThat(rich.quotes).hasSize(1)
        assertThat(rich.dualLinks).hasSize(1)
    }

    @Test
    fun strokeSpatialQuery_returnsOnlyIntersectingBounds() = runTest {
        val inside = StrokeEntity(
            id = "s_in",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 1L,
            inkStrokeBlob = byteArrayOf(1, 2, 3),
            left = 50f,
            top = 50f,
            right = 150f,
            bottom = 120f,
        )
        val outside = StrokeEntity(
            id = "s_out",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 2L,
            inkStrokeBlob = byteArrayOf(4, 5, 6),
            left = 800f,
            top = 800f,
            right = 900f,
            bottom = 900f,
        )
        contentDb.strokeDao().upsertAll(listOf(inside, outside))

        val hits = contentDb.strokeDao().getStrokesInBounds("p1", 0f, 0f, 300f, 300f)
        assertThat(hits.map { it.id }).containsExactly("s_in")
    }

    @Test
    fun emptyTrash_cleansContentDbAndTrashedFolders() = runTest {
        val folder = repository.createFolder("Old Course")
        val note = repository.createNote("Lecture", parentFolderId = folder.id)
        repository.setNoteTrash(note.id, true)
        repository.setFolderTrash(folder.id, true)

        repository.emptyTrash()

        assertThat(repository.observeTrashNotes().first()).isEmpty()
        assertThat(repository.observeTrashFolders().first()).isEmpty()
        assertThat(repository.loadNoteBundle(note.id)).isNull()
        assertThat(contentDb.pageDao().getByNoteId(note.id)).isEmpty()
        assertThat(contentDb.noteContentDao().getByNoteId(note.id)).isNull()
    }

    @Test
    fun deleteFolderPermanently_reparentsChildNotesInsteadOfOrphaning() = runTest {
        val folder = repository.createFolder("Temp")
        val note = repository.createNote("Keep Me", parentFolderId = folder.id)

        repository.deleteFolderPermanently(folder.id)

        val rootNotes = repository.observeNotesInFolder(null).first()
        assertThat(rootNotes.map { it.id }).contains(note.id)
    }

    @Test
    fun duplicatePage_copiesStrokesAndRichElements() = runTest {
        val note = repository.createNote("Study Guide")
        val bundle = repository.loadNoteBundle(note.id)!!
        val pageId = bundle.pages[0].id
        val layerId = bundle.layers[0].id
        repository.upsertTextBox(TextBoxItem("tb1", pageId, layerId, "Key Formula", 10f, 20f))
        repository.upsertStroke(
            StrokeEntity("s1", pageId, layerId, 1L, byteArrayOf(1, 2), 0f, 0f, 10f, 10f),
        )

        val dup = repository.duplicatePage(note.id, pageId)
        assertThat(dup).isNotNull()
        assertThat(dup!!.strokes).hasSize(1)
        assertThat(dup.richElements.textBoxes).hasSize(1)
        assertThat(dup.richElements.textBoxes.first().text).isEqualTo("Key Formula")
    }

    @Test
    fun deleteLayer_removesStrokesAndRichElementsOnThatLayer() = runTest {
        val note = repository.createNote("Layered Note")
        val layer2 = repository.addLayer(note.id, "Annotations")!!
        val bundle = repository.loadNoteBundle(note.id)!!
        val pageId = bundle.pages[0].id
        repository.upsertTextBox(TextBoxItem("tb_l2", pageId, layer2.id, "Overlay", 10f, 10f))
        repository.upsertStroke(
            StrokeEntity("s_l2", pageId, layer2.id, 1L, byteArrayOf(7), 0f, 0f, 5f, 5f),
        )

        val deleted = repository.deleteLayer(note.id, layer2.id)
        assertThat(deleted).isTrue()
        val after = repository.loadNoteBundle(note.id)!!
        assertThat(after.strokesByPage[pageId]).isEmpty()
        assertThat(after.richElementsByPage[pageId]!!.textBoxes).isEmpty()
    }

    @Test
    fun aiChatHistoryTableFontAndAtomicMarginShift_persistAndCascadeCleanly() = runTest {
        val note = repository.createNote("Physics Notes")
        val bundle = repository.loadNoteBundle(note.id)!!
        val page = bundle.pages[0]
        val layerId = bundle.layers[0].id

        val tbl = TableItem(
            id = "tbl_font",
            pageId = page.id,
            layerId = layerId,
            x = 100f,
            y = 150f,
            rows = 2,
            cols = 2,
            cells = listOf(listOf("F", "ma"), listOf("E", "mc2")),
            fontFamily = "caveat",
        )
        val tb = TextBoxItem("tb_shift", page.id, layerId, "Formula", 50f, 80f)
        repository.upsertTable(tbl)
        repository.upsertTextBox(tb)

        val shiftedPage = page.copy(marginLeftPx = 160f, marginTopPx = 120f, marginRightPx = 240f, marginBottomPx = 200f)
        val shiftedRich = mapOf(
            page.id to com.fossnotes.core.model.PageRichElements(
                textBoxes = listOf(tb.copy(x = tb.x + 160f, y = tb.y + 120f)),
                tables = listOf(tbl.copy(x = tbl.x + 160f, y = tbl.y + 120f)),
            ),
        )
        repository.updatePagesMarginsAndContent(
            updatedPages = listOf(shiftedPage),
            updatedRichByPage = shiftedRich,
            updatedStrokes = emptyList(),
        )

        val m1 = com.fossnotes.core.model.AiChatMessage("m1", note.id, "user", "Explain F=ma", "Page 1", 1000L)
        val m2 = com.fossnotes.core.model.AiChatMessage("m2", note.id, "assistant", "**Newton's Second Law**", "", 2000L)
        repository.addAiChatMessage(m1)
        repository.addAiChatMessage(m2)

        val chat = repository.observeAiChatMessages(note.id).first()
        assertThat(chat.map { it.id }).containsExactly("m1", "m2").inOrder()

        val reloaded = repository.loadNoteBundle(note.id)!!
        assertThat(reloaded.pages[0].marginLeftPx).isEqualTo(160f)
        assertThat(reloaded.pages[0].marginBottomPx).isEqualTo(200f)
        val reloadedTbl = reloaded.richElementsByPage[page.id]!!.tables.single()
        assertThat(reloadedTbl.fontFamily).isEqualTo("caveat")
        assertThat(reloadedTbl.x).isEqualTo(260f)
        val reloadedTb = reloaded.richElementsByPage[page.id]!!.textBoxes.single()
        assertThat(reloadedTb.x).isEqualTo(210f)
        assertThat(reloadedTb.y).isEqualTo(200f)

        repository.deleteNotePermanently(note.id)
        assertThat(repository.getAiChatMessages(note.id)).isEmpty()
    }

    @Test
    fun bulkLoadNoteBundle_handlesOver500PagesWithoutSqliteBindLimitCrash() = runTest {
        val pageSizes = List(520) { 595f to 842f }
        val note = repository.createPdfNote(
            title = "Large Physiology Manual",
            pdfFilePath = "/tmp/manual.pdf",
            pageSizesPt = pageSizes,
        )
        val loaded = repository.loadNoteBundle(note.id)
        assertThat(loaded).isNotNull()
        assertThat(loaded!!.pages).hasSize(520)
        val lastPage = loaded.pages.last()
        repository.upsertTextBox(TextBoxItem("tb_last", lastPage.id, loaded.layers[0].id, "End", 20f, 20f))

        val reloaded = repository.loadNoteBundle(note.id)!!
        assertThat(reloaded.richElementsByPage[lastPage.id]?.textBoxes?.map { it.id }).containsExactly("tb_last")
    }
}
