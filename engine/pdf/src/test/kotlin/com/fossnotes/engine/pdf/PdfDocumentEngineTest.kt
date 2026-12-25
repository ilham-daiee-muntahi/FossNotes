package com.fossnotes.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfDocumentEngineTest {

    @Test
    fun `computeUniformTargetSize preserves aspect ratio on tall pages under height cap`() {
        // Very tall 1:4 poster page
        val (w, h) = PdfDocumentEngine.computeUniformTargetSize(
            pageWidthPt = 500,
            pageHeightPt = 2000,
            targetWidthPx = 1400,
            maxWidthPx = 2400,
            maxHeightPx = 3400,
        )
        assertTrue("Height ($h) must not exceed 3400px cap", h <= 3400)
        assertEquals(0.25f, w.toFloat() / h.toFloat(), 0.01f)
    }

    @Test
    fun `computeUniformTargetSize preserves aspect ratio on standard A4 and landscape slides`() {
        val (a4W, a4H) = PdfDocumentEngine.computeUniformTargetSize(
            pageWidthPt = 595,
            pageHeightPt = 842,
            targetWidthPx = 1320,
        )
        assertEquals(1320, a4W)
        assertEquals(595f / 842f, a4W.toFloat() / a4H.toFloat(), 0.01f)

        val (slideW, slideH) = PdfDocumentEngine.computeUniformTargetSize(
            pageWidthPt = 960,
            pageHeightPt = 540,
            targetWidthPx = 3000,
            maxWidthPx = 2400,
            maxHeightPx = 3400,
        )
        assertEquals(2400, slideW)
        assertEquals(1350, slideH)
    }
}
