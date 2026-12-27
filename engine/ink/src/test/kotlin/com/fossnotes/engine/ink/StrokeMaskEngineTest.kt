package com.fossnotes.engine.ink

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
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
    fun eraseWithCapsule_splitsLongTwoPointSegmentAccurately() {
        val longLine = RawStrokeData(
            id = "long1",
            pageId = "p1",
            layerId = "l1",
            creationTimeMs = 100L,
            brushFamilyId = RawStrokeData.BRUSH_BALLPOINT,
            brushSize = 4f,
            brushColorArgb = 0xFF000000.toInt(),
            points = listOf(
                StrokeSamplePoint(0f, 50f, 0L, 0.5f),
                StrokeSamplePoint(200f, 50f, 100L, 0.5f),
            ),
        )
        val masks = StrokeMaskEngine.eraseWithCapsule(longLine, Point2D(100f, 30f), Point2D(100f, 70f), radius = 10f)
        assertThat(masks).isNotNull()
        val visible = StrokeMaskEngine.extractVisibleSubStrokes(longLine.copy(masks = masks!!))
        assertThat(visible).hasSize(2)
        assertThat(visible[0].last().x).isLessThan(92f)
        assertThat(visible[1].first().x).isGreaterThan(108f)
    }

    @Test
    fun eraseWithCapsule_missesWhenFarAway() {
        val stroke = horizontalStroke()
        val masks = StrokeMaskEngine.eraseWithCapsule(stroke, Point2D(50f, 200f), Point2D(60f, 210f), radius = 10f)
        assertThat(masks).isNull()
    }

    @Test
    fun hitTestRect_detectsIntersectionAndMiss() {
        val stroke = horizontalStroke()
        assertThat(StrokeMaskEngine.hitTestRect(stroke, Rect2D(40f, 20f, 60f, 80f))).isTrue()
        assertThat(StrokeMaskEngine.hitTestRect(stroke, Rect2D(40f, 100f, 60f, 150f))).isFalse()
    }

    @Test
    fun hitTestShape_hitsStudyTapeInsideBody() {
        val tape = ShapeItem(
            id = "t1",
            pageId = "p1",
            layerId = "l1",
            kind = ShapeKind.STUDY_TAPE,
            startX = 100f,
            startY = 100f,
            endX = 300f,
            endY = 160f,
            strokeColorArgb = 0xFF000000.toInt(),
            fillColorArgb = 0xF0FFCA28.toInt(),
        )
        assertThat(StrokeMaskEngine.hitTestShape(tape, Point2D(200f, 130f), Point2D(205f, 132f), 10f)).isTrue()
        assertThat(StrokeMaskEngine.hitTestShape(tape, Point2D(10f, 10f), Point2D(20f, 20f), 10f)).isFalse()
    }

    @Test
    fun isScribbleEraseGesture_recognizesZigZagAndRejectsLine() {
        val scribble = listOf(
            Point2D(0f, 0f), Point2D(40f, 4f), Point2D(80f, 8f),
            Point2D(40f, 14f), Point2D(5f, 18f),
            Point2D(45f, 24f), Point2D(85f, 28f),
            Point2D(40f, 34f), Point2D(0f, 38f),
            Point2D(50f, 44f), Point2D(90f, 48f),
        )
        val verticalScribble = listOf(
            Point2D(10f, 0f), Point2D(14f, 80f),
            Point2D(18f, 6f), Point2D(22f, 82f),
            Point2D(26f, 4f), Point2D(30f, 78f),
            Point2D(34f, 8f), Point2D(38f, 80f),
            Point2D(20f, 10f), Point2D(24f, 76f),
        )
        val straightLine = (0..12).map { i -> Point2D(i * 15f, 20f) }
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(scribble)).isTrue()
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(verticalScribble)).isTrue()
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(straightLine)).isFalse()
    }

    @Test
    fun isScribbleEraseGesture_rejectsCursiveHandwritingLikeRespiratOrNervo() {
        // Simulate cursive word progressing left-to-right with many vertical letter stems ("Respirat")
        val cursiveWord = ArrayList<Point2D>()
        for (i in 0..32) {
            val x = i * 10f
            val y = if (i % 2 == 0) 20f else 62f
            cursiveWord.add(Point2D(x, y))
        }
        // Shorter connected word with loops ("Nervo")
        val shortCursive = listOf(
            Point2D(0f, 50f), Point2D(8f, 15f), Point2D(22f, 48f), Point2D(30f, 18f),
            Point2D(44f, 46f), Point2D(52f, 22f), Point2D(66f, 48f), Point2D(76f, 20f),
            Point2D(90f, 48f), Point2D(102f, 22f), Point2D(118f, 46f), Point2D(132f, 24f),
        )
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(cursiveWord)).isFalse()
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(shortCursive)).isFalse()
    }

    @Test
    fun scribbleHitsStroke_onlyErasesCrossedStrokesNotBBoxNeighbors() {
        val crossed = horizontalStroke() // y = 50, x = 0..100
        val neighbor = horizontalStroke().copy(
            id = "s2",
            points = (0..10).map { i ->
                StrokeSamplePoint(x = i * 10f, y = 120f, elapsedTimeMs = i * 10L, pressure = 0.5f)
            },
        )
        val scribble = listOf(
            Point2D(10f, 35f), Point2D(90f, 45f), Point2D(10f, 55f),
            Point2D(90f, 60f), Point2D(10f, 42f), Point2D(90f, 52f),
        )
        assertThat(StrokeMaskEngine.scribbleHitsStroke(scribble, crossed)).isTrue()
        assertThat(StrokeMaskEngine.scribbleHitsStroke(scribble, neighbor)).isFalse()
    }

    @Test
    fun hitTestShape_hollowRectangleMissesCenterAndHitsBorder() {
        val rect = ShapeItem(
            id = "r1",
            pageId = "p1",
            layerId = "l1",
            kind = ShapeKind.RECTANGLE,
            startX = 100f,
            startY = 100f,
            endX = 400f,
            endY = 400f,
            strokeColorArgb = 0xFF000000.toInt(),
            fillColorArgb = 0,
            strokeWidth = 3f,
        )
        assertThat(StrokeMaskEngine.hitTestShape(rect, Point2D(250f, 250f), Point2D(255f, 255f), 10f)).isFalse()
        assertThat(StrokeMaskEngine.hitTestShape(rect, Point2D(102f, 200f), Point2D(104f, 210f), 10f)).isTrue()
    }

    @Test
    fun hitTestShape_diagonalLineOnlyHitsNearSegment() {
        val line = ShapeItem(
            id = "ln1",
            pageId = "p1",
            layerId = "l1",
            kind = ShapeKind.LINE,
            startX = 0f,
            startY = 0f,
            endX = 300f,
            endY = 300f,
            strokeColorArgb = 0xFF000000.toInt(),
            strokeWidth = 3f,
        )
        assertThat(StrokeMaskEngine.hitTestShape(line, Point2D(280f, 20f), Point2D(285f, 25f), 10f)).isFalse()
        assertThat(StrokeMaskEngine.hitTestShape(line, Point2D(150f, 152f), Point2D(155f, 155f), 10f)).isTrue()
    }

    @Test
    fun eraseWithCapsule_colinearBeyondEndpointsDoesNotErase() {
        val stroke = horizontalStroke() // y=50, x in 0..100
        val masks = StrokeMaskEngine.eraseWithCapsule(stroke, Point2D(150f, 50f), Point2D(200f, 50f), radius = 10f)
        assertThat(masks).isNull()
    }

    @Test
    fun isScribbleEraseGesture_detectsDiagonalAndQuickThreeReversalScratchOut() {
        // 45-degree diagonal back-and-forth scribble
        val diag45 = listOf(
            Point2D(0f, 0f), Point2D(50f, 50f),
            Point2D(8f, 22f), Point2D(58f, 72f),
            Point2D(14f, 44f), Point2D(66f, 94f),
            Point2D(22f, 64f), Point2D(72f, 112f),
        )
        // Quick 3-reversal horizontal scratch-out over a word
        val quick3 = listOf(
            Point2D(10f, 40f), Point2D(90f, 43f),
            Point2D(14f, 48f), Point2D(88f, 52f),
            Point2D(12f, 56f),
        )
        // Dense self-intersecting scribble loop over a small letter
        val denseCross = listOf(
            Point2D(20f, 20f), Point2D(70f, 50f), Point2D(22f, 52f),
            Point2D(68f, 22f), Point2D(24f, 36f), Point2D(72f, 38f),
            Point2D(20f, 48f), Point2D(66f, 24f),
        )
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(diag45)).isTrue()
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(quick3)).isTrue()
        assertThat(StrokeMaskEngine.isScribbleEraseGesture(denseCross)).isTrue()
    }

    @Test
    fun scribbleHitsShape_detectsCrossedShapeAndIgnoresDistantShape() {
        val nearRect = ShapeItem(
            id = "near",
            pageId = "p1",
            layerId = "l1",
            kind = ShapeKind.RECTANGLE,
            startX = 40f,
            startY = 40f,
            endX = 140f,
            endY = 120f,
            strokeColorArgb = 0xFF000000.toInt(),
        )
        val farRect = nearRect.copy(id = "far", startX = 400f, startY = 400f, endX = 500f, endY = 500f)
        val scribble = listOf(
            Point2D(20f, 60f), Point2D(120f, 65f),
            Point2D(25f, 75f), Point2D(125f, 80f),
            Point2D(22f, 90f),
        )
        assertThat(StrokeMaskEngine.scribbleHitsShape(scribble, nearRect)).isTrue()
        assertThat(StrokeMaskEngine.scribbleHitsShape(scribble, farRect)).isFalse()
    }
}
