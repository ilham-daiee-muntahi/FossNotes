package com.fossnotes.engine.canvas

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.abs

class RulerGeometryTest {

    @Test
    fun snappedAngleLocksToCardinalAndDiagonalAngles() {
        val ruler = RulerState(visible = true, angleDeg = 0f)
        assertThat(ruler.snappedAngle(43.2f)).isEqualTo(45f)
        assertThat(ruler.snappedAngle(88.5f)).isEqualTo(90f)
        assertThat(ruler.snappedAngle(358.0f)).isEqualTo(0f)
        assertThat(ruler.snappedAngle(27f)).isEqualTo(27f)
    }

    @Test
    fun snapToEdgeProjectsPointsOntoHorizontalStraightedge() {
        val ruler = RulerState(visible = true, centerX = 500f, centerY = 500f, angleDeg = 0f, lengthPx = 600f, thicknessPx = 80f)
        // Top edge is at y = 460
        val snapped = ruler.snapToEdge(520f, 452f, snapMarginPx = 30f)
        assertThat(snapped).isNotNull()
        assertThat(abs(snapped!!.x - 520f)).isLessThan(0.01f)
        assertThat(abs(snapped.y - 460f)).isLessThan(0.01f)

        // Far outside snap margin -> null
        assertThat(ruler.snapToEdge(520f, 200f, snapMarginPx = 30f)).isNull()
    }

    @Test
    fun normalizedAngleHandlesNegativeAndOverflowDegrees() {
        assertThat(RulerState(angleDeg = -45f).normalizedAngleDeg()).isEqualTo(315)
        assertThat(RulerState(angleDeg = 405f).normalizedAngleDeg()).isEqualTo(45)
    }

    @Test
    fun thicknessHandlePositionedOnLeftEndAndThicknessClamped() {
        val ruler = RulerState(visible = true, centerX = 500f, centerY = 500f, angleDeg = 0f, lengthPx = 600f, thicknessPx = 120f)
        val thickHandle = ruler.thicknessHandleScreen(density = 1f)
        val lenHandle = ruler.resizeHandleScreen(density = 1f)
        assertThat(thickHandle.x).isLessThan(ruler.centerX)
        assertThat(lenHandle.x).isGreaterThan(ruler.centerX)
        assertThat(abs(thickHandle.y - ruler.centerY)).isLessThan(0.01f)

        assertThat(ruler.clampedThickness(10f, density = 1f)).isEqualTo(RulerState.MIN_THICKNESS_DP)
        assertThat(ruler.clampedThickness(999f, density = 1f)).isEqualTo(RulerState.MAX_THICKNESS_DP)
        assertThat(ruler.clampedThickness(140f, density = 1f)).isEqualTo(140f)
    }
}
