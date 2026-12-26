package com.fossnotes.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SortAndPdfSelectionTest {

    @Test
    fun librarySortBy_sortsNotesAndFoldersAcrossModes() {
        val pdfNote = NoteMeta(
            id = "n1",
            title = "Beta Manual",
            isPdfDocument = true,
            totalPagesCount = 87,
            createdAt = 100L,
            modifiedAt = 300L,
        )
        val regularNote = NoteMeta(
            id = "n2",
            title = "alpha sketch",
            isPdfDocument = false,
            totalPagesCount = 5,
            createdAt = 200L,
            modifiedAt = 500L,
        )
        val notes = listOf(pdfNote, regularNote)

        assertThat(LibrarySortBy.NAME_ASC.sortNotes(notes).map { it.id }).containsExactly("n2", "n1").inOrder()
        assertThat(LibrarySortBy.NAME_DESC.sortNotes(notes).map { it.id }).containsExactly("n1", "n2").inOrder()
        assertThat(LibrarySortBy.MODIFIED_DESC.sortNotes(notes).map { it.id }).containsExactly("n2", "n1").inOrder()
        assertThat(LibrarySortBy.CREATED_ASC.sortNotes(notes).map { it.id }).containsExactly("n1", "n2").inOrder()
        assertThat(LibrarySortBy.PAGES_DESC.sortNotes(notes).map { it.id }).containsExactly("n1", "n2").inOrder()
        assertThat(LibrarySortBy.TYPE_PDF_FIRST.sortNotes(notes).map { it.id }).containsExactly("n1", "n2").inOrder()
        assertThat(LibrarySortBy.TYPE_NOTE_FIRST.sortNotes(notes).map { it.id }).containsExactly("n2", "n1").inOrder()

        val folders = listOf(
            Folder(id = "f1", title = "Zoology", createdAt = 200L, modifiedAt = 100L),
            Folder(id = "f2", title = "Anatomy", createdAt = 100L, modifiedAt = 400L),
        )
        assertThat(LibrarySortBy.NAME_ASC.sortFolders(folders).map { it.id }).containsExactly("f2", "f1").inOrder()
        assertThat(LibrarySortBy.MODIFIED_DESC.sortFolders(folders).map { it.id }).containsExactly("f2", "f1").inOrder()
        assertThat(LibrarySortBy.CREATED_DESC.sortFolders(folders).map { it.id }).containsExactly("f1", "f2").inOrder()
    }

    @Test
    fun activePdfTextSelection_expandsLineAndSentenceAndMergesLineRects() {
        val words = listOf(
            PdfWordBox(0, lineIndex = 0, text = "Homeostasis", normLeft = 0.10f, normTop = 0.10f, normRight = 0.30f, normBottom = 0.14f),
            PdfWordBox(1, lineIndex = 0, text = "maintains", normLeft = 0.32f, normTop = 0.10f, normRight = 0.50f, normBottom = 0.14f),
            PdfWordBox(2, lineIndex = 1, text = "stability.", normLeft = 0.10f, normTop = 0.16f, normRight = 0.28f, normBottom = 0.20f),
            PdfWordBox(3, lineIndex = 1, text = "Cells", normLeft = 0.30f, normTop = 0.16f, normRight = 0.42f, normBottom = 0.20f),
            PdfWordBox(4, lineIndex = 1, text = "adapt.", normLeft = 0.44f, normTop = 0.16f, normRight = 0.58f, normBottom = 0.20f),
        )

        val hit = ActivePdfTextSelection.findHitWordIndex(words, 0.35f, 0.12f)
        assertThat(hit).isEqualTo(1)

        val single = ActivePdfTextSelection(pageId = "p1", words = words, startIndex = 1, endIndex = 1)
        assertThat(single.selectedText()).isEqualTo("maintains")

        val lineExpanded = single.expandedToLine()
        assertThat(lineExpanded.selectedText()).isEqualTo("Homeostasis maintains")
        val mergedSingleLine = lineExpanded.mergedLineRectsNormalized()
        assertThat(mergedSingleLine).hasSize(1)
        assertThat(mergedSingleLine.first().left).isWithin(1e-4f).of(0.10f)
        assertThat(mergedSingleLine.first().right).isWithin(1e-4f).of(0.50f)

        val sentenceExpanded = single.expandedToSentence()
        assertThat(sentenceExpanded.selectedText()).isEqualTo("Homeostasis maintains\nstability.")
        assertThat(sentenceExpanded.mergedLineRectsNormalized()).hasSize(2)

        val nearest = ActivePdfTextSelection.findNearestWordIndex(words, 0.52f, 0.18f)
        assertThat(nearest).isEqualTo(4)
    }
}
