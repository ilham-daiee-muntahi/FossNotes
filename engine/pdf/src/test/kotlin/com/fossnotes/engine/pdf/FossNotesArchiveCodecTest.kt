package com.fossnotes.engine.pdf

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.ExportFormat
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.NoteContent
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.OutlineEntry
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FossNotesArchiveCodecTest {

    @Test
    fun archiveRoundTripPreservesMetadataStrokesRichElementsAndOutlines() {
        val page = PageModel(id = "page-1", noteId = "note-1", marginLeftPx = 40f, marginRightPx = 40f)
        val layer = PageLayer(id = "layer-1", noteId = "note-1", name = "Main")
        val stroke = RawStrokeData(
            id = "stroke-1",
            pageId = page.id,
            layerId = layer.id,
            creationTimeMs = 1234L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 4f,
            brushColorArgb = 0xFF1565C0.toInt(),
            points = listOf(
                StrokeSamplePoint(10f, 20f, 0L, 0.5f),
                StrokeSamplePoint(50f, 60f, 16L, 0.7f),
            ),
        )
        val elements = PageRichElements(
            textBoxes = listOf(TextBoxItem("tb-1", page.id, layer.id, "Anatomy Notes", 100f, 120f)),
            shapes = listOf(ShapeItem("sh-1", page.id, layer.id, ShapeKind.STUDY_TAPE, 20f, 20f, 200f, 60f)),
            tables = listOf(TableItem("tbl-1", page.id, layer.id, 50f, 300f, rows = 2, cols = 2, cells = listOf(listOf("A", "B"), listOf("1", "2")))),
        )
        val payload = FossNotesArchivePayload(
            meta = NoteMeta(id = "note-1", title = "Physiology Lab", totalPagesCount = 1),
            content = NoteContent(noteId = "note-1", orderedPageIds = listOf(page.id), orderedLayerIds = listOf(layer.id), activeLayerId = layer.id),
            pages = listOf(page),
            layers = listOf(layer),
            strokesByPage = mapOf(page.id to listOf(stroke)),
            richElementsByPage = mapOf(page.id to elements),
            outlines = listOf(OutlineEntry("o-1", "note-1", page.id, "Chapter 1", 0, 0)),
        )

        val baos = ByteArrayOutputStream()
        FossNotesArchiveCodec.writeArchive(payload, baos)
        val restored = FossNotesArchiveCodec.readArchive(ByteArrayInputStream(baos.toByteArray()))

        assertThat(restored.meta.title).isEqualTo("Physiology Lab")
        assertThat(restored.pages).hasSize(1)
        assertThat(restored.pages.first().marginLeftPx).isEqualTo(40f)
        assertThat(restored.strokesByPage[page.id]).hasSize(1)
        assertThat(restored.strokesByPage[page.id]!!.first().points).hasSize(2)
        assertThat(restored.richElementsByPage[page.id]!!.textBoxes.first().text).isEqualTo("Anatomy Notes")
        assertThat(restored.richElementsByPage[page.id]!!.tables.first().cells[1][1]).isEqualTo("2")
        assertThat(restored.outlines.first().title).isEqualTo("Chapter 1")
    }

    @Test
    fun exportScopeResolverHandlesSingleSelectedAndAllPages() {
        val single = ExportScopeResolver.resolvePageIndices(
            totalPages = 5,
            currentPageIndex = 2,
            options = ExportOptions(scope = ExportScope.SINGLE_PAGE, format = ExportFormat.STANDARD_PDF),
        )
        assertThat(single).containsExactly(2)

        val selected = ExportScopeResolver.resolvePageIndices(
            totalPages = 5,
            currentPageIndex = 0,
            options = ExportOptions(scope = ExportScope.SELECTED_PAGES, selectedPageIndices = setOf(4, 1, 99)),
        )
        assertThat(selected).containsExactly(1, 4).inOrder()

        val all = ExportScopeResolver.resolvePageIndices(
            totalPages = 3,
            currentPageIndex = 1,
            options = ExportOptions(scope = ExportScope.ALL_PAGES),
        )
        assertThat(all).containsExactly(0, 1, 2).inOrder()
    }

    @Test(expected = IllegalArgumentException::class)
    fun readArchive_rejectsPathTraversalEntry() {
        val baos = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("../evil.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        FossNotesArchiveCodec.readArchive(ByteArrayInputStream(baos.toByteArray()))
    }

    @Test
    fun securityValidators_rejectPathTraversalAndSpecialChars() {
        assertThat(FossNotesArchiveCodec.isSafeId("note_123-abc")).isTrue()
        assertThat(FossNotesArchiveCodec.isSafeId("../evil")).isFalse()
        assertThat(FossNotesArchiveCodec.isSafeId("a/b")).isFalse()
        assertThat(FossNotesArchiveCodec.isSafeId("a\\b")).isFalse()
        assertThat(FossNotesArchiveCodec.isSafeMediaFileName("img_01.png")).isTrue()
        assertThat(FossNotesArchiveCodec.isSafeMediaFileName("..")).isFalse()
        assertThat(FossNotesArchiveCodec.isSafeMediaFileName("dir/img.png")).isFalse()
        assertThat(FossNotesArchiveCodec.isSafeMediaFileName("img\u0000.png")).isFalse()
    }
}
