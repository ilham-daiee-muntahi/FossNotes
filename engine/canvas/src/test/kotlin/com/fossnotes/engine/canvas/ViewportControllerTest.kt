package com.fossnotes.engine.canvas

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperSpec
import org.junit.Test

class ViewportControllerTest {

    @Test
    fun paginatedLayout_roundTripsCoordinatesAndCullsVisiblePages() {
        val pages = (1..5).map { idx -> PageModel(id = "p$idx", noteId = "n1", paperSpec = PaperSpec.A4) }
        val vp = ViewportController()
        vp.setViewportSize(1080f, 1920f)
        vp.setPages(pages, unbounded = false)
        vp.fitPageWidth(0)

        val visibleAtTop = vp.visiblePageIndices()
        assertThat(visibleAtTop.first).isEqualTo(0)
        assertThat(visibleAtTop.last).isLessThan(4)

        val pagePt = vp.screenToPage("p1", 500f, 600f)!!
        val screenBack = vp.pageToScreenTransform("p1")!!.mapPoint(pagePt)
        assertThat(screenBack.x).isWithin(1e-2f).of(500f)
        assertThat(screenBack.y).isWithin(1e-2f).of(600f)
    }

    @Test
    fun zoomAt_keepsFocusWorldPointAnchored() {
        val page = PageModel(id = "p1", noteId = "n1", paperSpec = PaperSpec.A4)
        val vp = ViewportController()
        vp.setViewportSize(1080f, 1920f)
        vp.setPages(listOf(page), unbounded = false)
        vp.fitPageWidth(0)

        val worldBefore = vp.screenToWorld(540f, 960f)
        vp.zoomAt(2.0f, 540f, 960f)
        val worldAfter = vp.screenToWorld(540f, 960f)

        assertThat(worldAfter.x).isWithin(1e-2f).of(worldBefore.x)
        assertThat(worldAfter.y).isWithin(1e-2f).of(worldBefore.y)
    }

    @Test
    fun zoomAt_supportsUpTo10xForCrispPdfInspection() {
        val page = PageModel(id = "p1", noteId = "n1", paperSpec = PaperSpec.A4)
        val vp = ViewportController()
        vp.setViewportSize(1080f, 1920f)
        vp.setPages(listOf(page), unbounded = false)
        vp.fitPageWidth(0)

        vp.zoomAt(20.0f, 540f, 960f)
        assertThat(vp.zoom).isWithin(1e-3f).of(10.0f)
    }

    @Test
    fun setPages_withExtendedMarginsUpdatesPageWorldFrameAndClampsSafely() {
        val base = PageModel(id = "p1", noteId = "n1", paperSpec = PaperSpec.A4)
        val expanded = base.copy(marginLeftPx = 200f, marginRightPx = 240f, marginTopPx = 120f, marginBottomPx = 180f)
        val vp = ViewportController()
        vp.setViewportSize(1080f, 1920f)
        vp.setPages(listOf(base), unbounded = false)
        val frameBefore = vp.getPageWorldFrame("p1")!!

        vp.setPages(listOf(expanded), unbounded = false)
        val frameAfter = vp.getPageWorldFrame("p1")!!
        assertThat(frameAfter.width).isWithin(1e-2f).of(frameBefore.width + 440f)
        assertThat(frameAfter.height).isWithin(1e-2f).of(frameBefore.height + 300f)
    }

    @Test
    fun toggleDoubleTapFitWidth_fitsWidthAndTogglesZoomInWhenAlreadyFitted() {
        val page = PageModel(id = "p1", noteId = "n1", paperSpec = PaperSpec.A4)
        val vp = ViewportController()
        vp.setViewportSize(1080f, 1920f)
        vp.setPages(listOf(page), unbounded = false)
        vp.fitPageWidth(0)
        val fitZoom = vp.zoom

        // Already at fit-width -> double-tap zooms in (~1.8x)
        vp.toggleDoubleTapFitWidth(540f, 960f)
        assertThat(vp.zoom).isGreaterThan(fitZoom * 1.5f)

        // Zoomed in -> double-tap snaps cleanly back to fit-width
        vp.toggleDoubleTapFitWidth(540f, 960f)
        assertThat(vp.zoom).isWithin(0.02f).of(fitZoom)
    }
}
