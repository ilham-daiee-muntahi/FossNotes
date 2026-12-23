package com.fossnotes.engine.ink

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.TextBoxItem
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

    @Test
    fun findSelectedRichElements_inPolygonSelectsShapesTextBoxesAndImages() {
        val polygon = listOf(
            Point2D(0f, 0f),
            Point2D(200f, 0f),
            Point2D(200f, 200f),
            Point2D(0f, 200f),
        )
        val shapeIn = ShapeItem("s1", "p1", "l1", ShapeKind.RECTANGLE, 20f, 20f, 80f, 80f, 0xFF000000.toInt())
        val shapeOut = ShapeItem("s2", "p1", "l1", ShapeKind.RECTANGLE, 300f, 300f, 360f, 360f, 0xFF000000.toInt())
        val tbIn = TextBoxItem("t1", "p1", "l1", x = 50f, y = 50f, width = 100f, height = 60f, text = "Hello")
        val tbOut = TextBoxItem("t2", "p1", "l1", x = 400f, y = 400f, width = 100f, height = 60f, text = "Far")
        val imgIn = ImageItem("i1", "p1", "l1", x = 40f, y = 40f, width = 80f, height = 80f, filePath = "/tmp/a.png")
        val imgOut = ImageItem("i2", "p1", "l1", x = 450f, y = 450f, width = 80f, height = 80f, filePath = "/tmp/b.png")

        assertThat(LassoHitTester.findSelectedShapeIds(listOf(shapeIn, shapeOut), polygon)).containsExactly("s1")
        assertThat(LassoHitTester.findSelectedTextBoxIds(listOf(tbIn, tbOut), polygon)).containsExactly("t1")
        assertThat(LassoHitTester.findSelectedImageIds(listOf(imgIn, imgOut), polygon)).containsExactly("i1")
    }

    @Test
    fun findSelectedStrokeIds_selectsCrossingTwoPointLineAndTransformedStroke() {
        val crossingLine = RawStrokeData(
            id = "cross",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 1L,
            brushFamilyId = RawStrokeData.BRUSH_BALLPOINT,
            brushSize = 4f,
            brushColorArgb = 0xFF000000.toInt(),
            points = listOf(
                StrokeSamplePoint(0f, 50f, 0L),
                StrokeSamplePoint(300f, 50f, 10L),
            ),
        )
        // Stroke drawn at (10,10)-(30,30) then moved +200x and scaled 2x -> sits around (210..250)
        val movedStroke = crossingLine.copy(
            id = "moved",
            points = listOf(
                StrokeSamplePoint(10f, 10f, 0L),
                StrokeSamplePoint(30f, 30f, 10L),
            ),
            transform = com.fossnotes.core.model.DisplayTransform.IDENTITY
                .translated(200f, 200f)
                .scaled(2f, pivotX = 210f, pivotY = 210f),
        )
        val middleLoop = listOf(
            Point2D(100f, 20f),
            Point2D(180f, 20f),
            Point2D(180f, 80f),
            Point2D(100f, 80f),
        )
        assertThat(LassoHitTester.findSelectedStrokeIds(listOf(crossingLine, movedStroke), middleLoop))
            .containsExactly("cross")

        val movedLoop = listOf(
            Point2D(190f, 190f),
            Point2D(270f, 190f),
            Point2D(270f, 270f),
            Point2D(190f, 270f),
        )
        assertThat(LassoHitTester.findSelectedStrokeIds(listOf(crossingLine, movedStroke), movedLoop))
            .containsExactly("moved")
    }

    @Test
    fun findTopmostStrokeAtPoint_picksTopmostTransformedStroke() {
        val bottom = RawStrokeData(
            id = "bottom",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 1L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 6f,
            brushColorArgb = 0xFF000000.toInt(),
            points = listOf(
                StrokeSamplePoint(100f, 100f, 0L),
                StrokeSamplePoint(200f, 100f, 10L),
            ),
        )
        val top = bottom.copy(id = "top", creationTimeMs = 2L)
        val hit = LassoHitTester.findTopmostStrokeAtPoint(listOf(bottom, top), Point2D(150f, 104f), hitRadius = 12f)
        assertThat(hit).isEqualTo("top")
        val miss = LassoHitTester.findTopmostStrokeAtPoint(listOf(bottom, top), Point2D(150f, 250f), hitRadius = 12f)
        assertThat(miss).isNull()
    }
}
