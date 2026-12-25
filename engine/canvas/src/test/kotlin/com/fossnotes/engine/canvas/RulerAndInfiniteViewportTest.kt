package com.fossnotes.engine.canvas

import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.Rect2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulerAndInfiniteViewportTest {

    @Test
    fun `ruler resize button sits next to rotate button and edge lock never jumps sides`() {
        val ruler = RulerState(
            visible = true,
            centerX = 500f,
            centerY = 400f,
            angleDeg = 0f,
            lengthPx = 600f,
            thicknessPx = 120f,
        )
        val rot = ruler.rotateHandleScreen(density = 2f)
        val resize = ruler.resizeHandleScreen(density = 2f)
        assertTrue("Resize handle (${resize.x}) should sit to the right of rotate handle (${rot.x})", resize.x > rot.x)

        // Grab top edge (y = 400 - 60 = 340)
        val snap = ruler.snapToEdgeWithSide(450f, 332f, snapMarginPx = 30f)
        assertNotNull(snap)
        assertEquals(-1, snap!!.first)
        assertEquals(340f, snap.second.y, 1e-3f)

        // Even if stylus drags across the ruler body downward to y = 500, locked edge stays on top edge (y = 340)!
        val projected = ruler.projectOntoLockedEdge(600f, 500f, edgeSign = -1)
        assertEquals(340f, projected.y, 1e-3f)
        assertEquals(600f, projected.x, 1e-3f)
    }

    @Test
    fun `physical ruler collision slides freehand stroke along edge and blocks entering body`() {
        val ruler = RulerState(
            visible = true,
            centerX = 500f,
            centerY = 400f,
            angleDeg = 0f,
            lengthPx = 600f,
            thicknessPx = 120f,
        )
        // Pen approaches from above (y = 300) and moves downward into ruler body (y = 390)
        val deflected = ruler.resolveBodyCollision(prevScreenX = 480f, prevScreenY = 300f, currScreenX = 510f, currScreenY = 390f)
        assertEquals(510f, deflected.x, 1e-3f)
        assertEquals(340f, deflected.y, 1e-3f) // Pushed cleanly onto top edge, never inside body!

        // Pen jumping all the way across ruler from top (300) to bottom (500) is deflected onto top edge
        val jumpBlocked = ruler.resolveBodyCollision(prevScreenX = 480f, prevScreenY = 300f, currScreenX = 520f, currScreenY = 500f)
        assertEquals(340f, jumpBlocked.y, 1e-3f)
    }

    @Test
    fun `viewport supports 2D infinite negative panning and vertical scroll infinite downward`() {
        val vp2d = ViewportController()
        vp2d.setViewportSize(1080f, 1920f)
        val page2d = PageModel(id = "p1", noteId = "n1", paperSpec = PaperSpec.UNBOUNDED, unbounded = true)
        vp2d.setPages(listOf(page2d), unbounded = true)
        assertTrue(vp2d.isUnbounded)
        assertTrue(vp2d.isInfinite)
        assertFalse(vp2d.isVerticalScroll)

        // Pan freely into negative and positive coordinates
        vp2d.panBy(2500f, 2500f)
        val vis = vp2d.visibleWorldRect()
        assertTrue("Expected negative world X on 2D infinite canvas, got ${vis.left}", vis.left < -1000f)
        assertTrue("Expected negative world Y on 2D infinite canvas, got ${vis.top}", vis.top < -1000f)

        // Fit content bounds recenters viewport cleanly
        vp2d.fitWorldBounds(Rect2D(-500f, -500f, 500f, 500f))
        val centeredVis = vp2d.visibleWorldRect()
        assertTrue(centeredVis.intersects(Rect2D(-500f, -500f, 500f, 500f)))

        // Vertical scroll mode: fixed width, clamped top, unlimited downward scroll
        val vpVert = ViewportController()
        vpVert.setViewportSize(1080f, 1920f)
        val pageVert = PageModel(id = "pv", noteId = "n2", paperSpec = PaperSpec.VERTICAL_SCROLL, unbounded = true)
        vpVert.setPages(listOf(pageVert), unbounded = true)
        vpVert.fitPageWidth(0)
        assertTrue(vpVert.isVerticalScroll)
        assertTrue(vpVert.isInfinite)
        assertFalse(vpVert.isUnbounded)

        // Cannot scroll above top
        vpVert.panBy(0f, 5000f)
        assertTrue(vpVert.offsetY <= vpVert.pageGapPx + 1f)

        // Can scroll infinitely downward
        vpVert.panBy(0f, -20000f)
        assertTrue("Expected deep downward scroll in vertical scroll mode, got ${vpVert.offsetY}", vpVert.offsetY < -15000f)
    }
}
