package com.fossnotes.engine.ink

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeSamplePoint
import org.junit.Test

class LassoHitTesterTest {

    @Test
    fun findSelectedStrokeIds_selectsOnlyStrokesInsidePolygon() {
        val inside = RawStrokeData(
            id = "inside",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 1L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 4f,
            brushColorArgb = 0xFF000000.toInt(),
            points = listOf(
                StrokeSamplePoint(50f, 50f, 0L),
                StrokeSamplePoint(60f, 60f, 10L),
                StrokeSamplePoint(70f, 55f, 20L),
            ),
        )
        val outside = inside.copy(
            id = "outside",
            points = listOf(
                StrokeSamplePoint(250f, 250f, 0L),
                StrokeSamplePoint(260f, 260f, 10L),
            ),
        )
        val polygon = listOf(
            Point2D(0f, 0f),
            Point2D(120f, 0f),
            Point2D(120f, 120f),
            Point2D(0f, 120f),
        )

        val selected = LassoHitTester.findSelectedStrokeIds(listOf(inside, outside), polygon)
        assertThat(selected).containsExactly("inside")
    }
}
