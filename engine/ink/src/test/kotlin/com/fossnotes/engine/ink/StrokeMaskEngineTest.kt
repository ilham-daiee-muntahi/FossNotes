package com.fossnotes.engine.ink

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import org.junit.Test

class StrokeMaskEngineTest {

    private fun horizontalStroke(): RawStrokeData = RawStrokeData(
        id = "s1",
        pageId = "p1",
        layerId = "l1",
        creationTimeMs = 100L,
        brushFamilyId = RawStrokeData.BRUSH_BALLPOINT,
        brushSize = 4f,
        brushColorArgb = 0xFF000000.toInt(),
        points = (0..10).map { i ->
            StrokeSamplePoint(x = i * 10f, y = 50f, elapsedTimeMs = i * 10L, pressure = 0.5f)
        },
    )

    @Test
    fun mergeMasks_mergesOverlappingAndAdjacentIntervals() {
        val merged = StrokeMaskEngine.mergeMasks(
            listOf(
                StrokeMask(0.1f, 0.3f),
                StrokeMask(0.25f, 0.5f),
                StrokeMask(0.7f, 0.9f),
            ),
        )
        assertThat(merged).containsExactly(
            StrokeMask(0.1f, 0.5f),
            StrokeMask(0.7f, 0.9f),
        ).inOrder()
    }

    @Test
    fun eraseWithCapsule_splitsStrokeMidwayWithoutMutatingRawPoints() {
        val stroke = horizontalStroke()
        val masks = StrokeMaskEngine.eraseWithCapsule(stroke, Point2D(50f, 30f), Point2D(50f, 70f), radius = 6f)
        assertThat(masks).isNotNull()

        val erasedStroke = stroke.copy(masks = masks!!)
        val visible = StrokeMaskEngine.extractVisibleSubStrokes(erasedStroke)

        assertThat(erasedStroke.points).hasSize(11)
        assertThat(visible).hasSize(2)
        assertThat(visible[0].first().x).isWithin(1e-2f).of(0f)
        assertThat(visible[1].last().x).isWithin(1e-2f).of(100f)
    }

    @Test
    fun eraseWithCapsule_missesWhenFarAway() {
        val stroke = horizontalStroke()
        val masks = StrokeMaskEngine.eraseWithCapsule(stroke, Point2D(50f, 200f), Point2D(60f, 210f), radius = 10f)
        assertThat(masks).isNull()
    }
}
