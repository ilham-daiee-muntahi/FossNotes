package com.fossnotes.engine.ink

import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeSamplePoint
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class ShapeRecognizerTest {

    @Test
    fun recognize_detectsStraightLine() {
        val pts = (0..12).map { i -> Point2D(10f + i * 20f, 50f + (if (i % 2 == 0) 1.5f else -1.5f)) }
        val result = ShapeRecognizer.recognize(pts)
        assertThat(result).isNotNull()
        assertThat(result!!.kind).isEqualTo(ShapeKind.LINE)
    }

    @Test
    fun recognize_detectsCircle() {
        val pts = (0..36).map { i ->
            val a = Math.toRadians(i * 10.0)
            Point2D(200f + 80f * cos(a).toFloat(), 200f + 80f * sin(a).toFloat())
        }
        val result = ShapeRecognizer.recognize(pts)
        assertThat(result).isNotNull()
        assertThat(result!!.kind).isEqualTo(ShapeKind.ELLIPSE)
    }

    @Test
    fun recognize_detectsRectangle() {
        val pts = buildList {
            for (i in 0..8) add(Point2D(100f + i * 20f, 100f))
            for (i in 1..6) add(Point2D(260f, 100f + i * 20f))
            for (i in 1..8) add(Point2D(260f - i * 20f, 220f))
            for (i in 1..6) add(Point2D(100f, 220f - i * 20f))
        }
        val result = ShapeRecognizer.recognize(pts)
        assertThat(result).isNotNull()
        assertThat(result!!.kind).isEqualTo(ShapeKind.RECTANGLE)
    }

    @Test
    fun smoothPoints_reducesJitterWhileKeepingEndpoints() {
        val jittery = listOf(
            StrokeSamplePoint(0f, 50f, 0L),
            StrokeSamplePoint(10f, 65f, 5L),
            StrokeSamplePoint(20f, 35f, 10L),
            StrokeSamplePoint(30f, 65f, 15L),
            StrokeSamplePoint(40f, 50f, 20L),
        )
        val smoothed = ShapeRecognizer.smoothPoints(jittery, stability = 0.8f)
        assertThat(smoothed.first()).isEqualTo(jittery.first())
        assertThat(smoothed.last()).isEqualTo(jittery.last())
        assertThat(smoothed[2].y).isGreaterThan(35f)
    }

    @Test
    fun snapToStraightLine_locksNearHorizontalLine() {
        val pts = listOf(
            StrokeSamplePoint(10f, 100f, 0L),
            StrokeSamplePoint(100f, 105f, 20L),
            StrokeSamplePoint(210f, 104f, 40L),
        )
        val snapped = ShapeRecognizer.snapToStraightLine(pts)
        assertThat(snapped.first().y).isWithin(0.01f).of(100f)
        assertThat(snapped.last().y).isWithin(0.01f).of(100f)
    }

    @Test
    fun recognize_detectsCleanTriangle() {
        val pts = buildList {
            for (i in 0..8) add(Point2D(200f - i * 15f, 100f + i * 25f))
            for (i in 1..10) add(Point2D(80f + i * 24f, 300f))
            for (i in 1..8) add(Point2D(320f - i * 15f, 300f - i * 25f))
        }
        val result = ShapeRecognizer.recognize(pts)
        assertThat(result).isNotNull()
        assertThat(result!!.kind).isEqualTo(ShapeKind.TRIANGLE)
    }

    @Test
    fun recognize_rejectsNormalHandwrittenLettersWithoutFalseSnapping() {
        // Small handwritten letter 'o' (~32px tall) should never snap to ellipse/triangle/rectangle
        val smallO = (0..24).map { i ->
            val a = Math.toRadians(i * 15.0)
            Point2D(100f + 16f * cos(a).toFloat(), 100f + 18f * sin(a).toFloat())
        }
        assertThat(ShapeRecognizer.recognize(smallO)).isNull()

        // Handwritten letter 'a' / curved loop with a descending tail (historically snapped to triangle)
        val letterA = listOf(
            Point2D(140f, 110f), Point2D(120f, 105f), Point2D(102f, 120f),
            Point2D(100f, 145f), Point2D(118f, 155f), Point2D(140f, 138f),
            Point2D(144f, 115f), Point2D(144f, 156f), Point2D(156f, 160f),
        )
        assertThat(ShapeRecognizer.recognize(letterA)).isNull()

        // Handwritten capital 'A'-like chevron without closed straight bottom bar
        val openChevron = listOf(
            Point2D(100f, 200f), Point2D(125f, 150f), Point2D(150f, 105f),
            Point2D(175f, 150f), Point2D(198f, 198f), Point2D(180f, 170f),
        )
        assertThat(ShapeRecognizer.recognize(openChevron)).isNull()

        // Short vertical stem like letter 'l' or '1' (< 80px)
        val shortStem = (0..8).map { i -> Point2D(50f, 100f + i * 6f) }
        assertThat(ShapeRecognizer.recognize(shortStem)).isNull()
    }
}
