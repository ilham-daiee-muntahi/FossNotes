package com.fossnotes.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PaperModelsTest {

    @Test
    fun resolvedSize_handlesOrientationAndRotation() {
        val (pw, ph) = PaperSpec.A4.resolvedSize(PaperOrientation.PORTRAIT, PageRotation.DEG_0)
        assertThat(pw).isLessThan(ph)

        val (lw, lh) = PaperSpec.A4.resolvedSize(PaperOrientation.LANDSCAPE, PageRotation.DEG_0)
        assertThat(lw).isEqualTo(ph)
        assertThat(lh).isEqualTo(pw)

        val (rw, rh) = PaperSpec.A4.resolvedSize(PaperOrientation.PORTRAIT, PageRotation.DEG_90)
        assertThat(rw).isEqualTo(ph)
        assertThat(rh).isEqualTo(pw)

        val (r180w, r180h) = PaperSpec.A4.resolvedSize(PaperOrientation.PORTRAIT, PageRotation.DEG_180)
        assertThat(r180w).isEqualTo(pw)
        assertThat(r180h).isEqualTo(ph)
    }

    @Test
    fun pageRotation_wrapsClockwise() {
        assertThat(PageRotation.DEG_270.rotatedClockwise()).isEqualTo(PageRotation.DEG_0)
        assertThat(PageRotation.fromDegrees(-90)).isEqualTo(PageRotation.DEG_270)
    }
}
