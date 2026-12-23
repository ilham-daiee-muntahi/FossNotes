package com.fossnotes.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DisplayTransformTest {

    @Test
    fun identity_roundTripsAndSerializesNull() {
        val id = DisplayTransform.IDENTITY
        assertThat(id.isIdentity).isTrue()
        assertThat(id.serialize()).isNull()
        assertThat(DisplayTransform.fromSerialized(null)).isEqualTo(id)
        assertThat(DisplayTransform.fromSerialized("")).isEqualTo(id)
        assertThat(id.mapPoint(12f, -34f)).isEqualTo(Point2D(12f, -34f))
    }

    @Test
    fun translateScaleRotateInvert_roundTripPoint() {
        val t = DisplayTransform.IDENTITY
            .translated(40f, -15f)
            .scaled(2.5f, pivotX = 40f, pivotY = -15f)
            .rotated(90f, pivotX = 100f, pivotY = 50f)

        val original = Point2D(25f, 80f)
        val mapped = t.mapPoint(original)
        val inv = t.invert()
        assertThat(inv).isNotNull()
        val back = inv!!.mapPoint(mapped)

        assertThat(back.x).isWithin(1e-3f).of(original.x)
        assertThat(back.y).isWithin(1e-3f).of(original.y)
    }

    @Test
    fun flipHorizontal_preservesCenterAndSetsMirrored() {
        val bounds = Rect2D(10f, 20f, 110f, 70f)
        val flipped = DisplayTransform.IDENTITY.flippedInWorld(bounds, horizontal = true)

        assertThat(flipped.isMirrored).isTrue()
        val center = flipped.mapPoint(bounds.centerX, bounds.centerY)
        assertThat(center.x).isWithin(1e-3f).of(bounds.centerX)
        assertThat(center.y).isWithin(1e-3f).of(bounds.centerY)

        val leftCorner = flipped.mapPoint(bounds.left, bounds.top)
        assertThat(leftCorner.x).isWithin(1e-3f).of(bounds.right)
        assertThat(leftCorner.y).isWithin(1e-3f).of(bounds.top)
    }

    @Test
    fun serialize_deserializesIdenticalMatrix() {
        val t = DisplayTransform.IDENTITY
            .rotated(35f, 100f, 200f)
            .translated(-12.5f, 44.25f)
        val encoded = t.serialize()
        assertThat(encoded).isNotNull()
        val decoded = DisplayTransform.fromSerialized(encoded)
        assertThat(decoded).isEqualTo(t)
    }

    @Test
    fun scaledXY_nonUniformResizeKeepsAnchorFixed() {
        val box = Rect2D(100f, 200f, 300f, 300f)
        val stretched = DisplayTransform.IDENTITY.scaledXY(
            scaleX = 2.0f,
            scaleY = 0.5f,
            pivotX = box.left,
            pivotY = box.bottom,
        )
        val mapped = stretched.mapBoundingBox(box)
        assertThat(mapped.left).isWithin(1e-3f).of(100f)
        assertThat(mapped.right).isWithin(1e-3f).of(500f)
        assertThat(mapped.bottom).isWithin(1e-3f).of(300f)
        assertThat(mapped.top).isWithin(1e-3f).of(250f)
    }

    @Test
    fun repeatedMoveThenResizeThenMove_composesAccurately() {
        val moved = DisplayTransform.IDENTITY.translated(50f, 30f)
        val resized = moved.scaled(1.5f, pivotX = 150f, pivotY = 130f)
        val movedAgain = resized.translated(-20f, 10f)

        // Original point (100, 100) -> moved (150, 130) [at pivot] -> resized (150, 130) -> movedAgain (130, 140)
        val pAnchor = movedAgain.mapPoint(100f, 100f)
        assertThat(pAnchor.x).isWithin(1e-3f).of(130f)
        assertThat(pAnchor.y).isWithin(1e-3f).of(140f)

        // Original point (200, 100) -> moved (250, 130) -> resized (150 + 100*1.5 = 300, 130) -> movedAgain (280, 140)
        val pOther = movedAgain.mapPoint(200f, 100f)
        assertThat(pOther.x).isWithin(1e-3f).of(280f)
        assertThat(pOther.y).isWithin(1e-3f).of(140f)
    }
}
