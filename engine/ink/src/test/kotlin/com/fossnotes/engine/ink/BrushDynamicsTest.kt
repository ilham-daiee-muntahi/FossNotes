package com.fossnotes.engine.ink

import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StrokeToolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrushDynamicsTest {

    @Test
    fun `zero pressure sensitivity keeps uniform pressure regardless of stylus force`() {
        val light = BrushDynamics.remapStylusPressure(0.05f, sensitivity = 0f, toolType = StrokeToolType.STYLUS)
        val heavy = BrushDynamics.remapStylusPressure(0.95f, sensitivity = 0f, toolType = StrokeToolType.STYLUS)
        assertEquals(0.5f, light, 1e-4f)
        assertEquals(0.5f, heavy, 1e-4f)
    }

    @Test
    fun `full pressure sensitivity produces wide thin-to-thick stylus range`() {
        val light = BrushDynamics.remapStylusPressure(0.08f, sensitivity = 1f, toolType = StrokeToolType.STYLUS)
        val heavy = BrushDynamics.remapStylusPressure(0.85f, sensitivity = 1f, toolType = StrokeToolType.STYLUS)
        val lightW = BrushDynamics.computeEffectiveDiameter(6f, light, 1f, 0.6f, appliesInkFlow = true)
        val heavyW = BrushDynamics.computeEffectiveDiameter(6f, heavy, 1f, 0.6f, appliesInkFlow = true)
        assertTrue("Expected heavy press ($heavyW) to be much thicker than light press ($lightW)", heavyW > lightW * 2.5f)
    }

    @Test
    fun `first sample zero pressure quirk is guarded`() {
        val p = BrushDynamics.remapStylusPressure(0.0f, sensitivity = 1f, toolType = StrokeToolType.STYLUS, isFirstSample = true)
        assertTrue("Expected guarded initial pressure > 0.15, got $p", p > 0.15f)
    }

    @Test
    fun `ink flow modulates width while preserving user-selected opacity for fountain and calligraphy`() {
        val opaqueColor = 0xFF1A1C1E.toInt()
        val dryColor = BrushDynamics.computeInkFlowColor(opaqueColor, inkFlow = 0f, appliesInkFlow = true)
        val wetColor = BrushDynamics.computeInkFlowColor(opaqueColor, inkFlow = 1f, appliesInkFlow = true)
        assertEquals(255, (dryColor ushr 24) and 0xFF)
        assertEquals(255, (wetColor ushr 24) and 0xFF)

        val translucent = 0x801A1C1E.toInt()
        assertEquals(translucent, BrushDynamics.computeInkFlowColor(translucent, inkFlow = 0.6f, appliesInkFlow = true))

        val dryW = BrushDynamics.computeEffectiveDiameter(6f, 0.5f, 0.5f, inkFlow = 0f, appliesInkFlow = true)
        val wetW = BrushDynamics.computeEffectiveDiameter(6f, 0.5f, 0.5f, inkFlow = 1f, appliesInkFlow = true)
        assertTrue("Wet ink width ($wetW) should exceed dry ink width ($dryW)", wetW > dryW * 1.6f)
    }

    @Test
    fun `calligraphy nib angle produces broad perpendicular and thin parallel strokes`() {
        // Nib at 0 degrees (horizontal chisel): vertical stroke (dy=10) is broad, horizontal stroke (dx=10) is thin
        val broad = BrushDynamics.computeCalligraphyDiameter(12f, dx = 0f, dy = 10f, nibAngleDeg = 0f, nibWidthRatio = 0.15f)
        val thin = BrushDynamics.computeCalligraphyDiameter(12f, dx = 10f, dy = 0f, nibAngleDeg = 0f, nibWidthRatio = 0.15f)
        assertEquals(12f, broad, 0.1f)
        assertEquals(1.8f, thin, 0.1f)
    }

    @Test
    fun `real-time stabilizer suppresses hand jitter while zero stability passes raw points`() {
        val rawStab = RealTimeStrokeStabilizer(0f)
        val (rx, ry, _) = rawStab.filter(10f, 10f, 0.5f)
        assertEquals(10f, rx, 1e-4f)
        assertEquals(10f, ry, 1e-4f)
        val (rx2, ry2, _) = rawStab.filter(18f, 22f, 0.5f)
        assertEquals(18f, rx2, 1e-4f)
        assertEquals(22f, ry2, 1e-4f)

        val highStab = RealTimeStrokeStabilizer(1f)
        highStab.filter(100f, 100f, 0.5f)
        // Jitter spike of +8px in Y
        val (_, sy1, _) = highStab.filter(102f, 108f, 0.5f)
        assertTrue("High stability should heavily damp +8px jitter, got $sy1", sy1 < 103f)
        val tail = highStab.finishToward(120f, 100f, 0.5f)
        assertTrue("finishToward should catch up cleanly to lift point", tail.isNotEmpty())
        assertEquals(120f, tail.last().first, 1e-3f)
    }

    @Test
    fun `behaviorParams round-trip preserves all brush dynamics`() {
        val orig = BrushDynamicsParams(
            pressureSensitivity = 0.82f,
            inkFlow = 0.45f,
            stability = 0.7f,
            nibAngleDeg = -45f,
            nibWidthRatio = 0.25f,
            lineStyle = StrokeLineStyle.DOTTED,
        )
        val restored = BrushDynamicsParams.fromBehaviorParams(orig.toBehaviorParamsMap())
        assertEquals(orig.pressureSensitivity, restored.pressureSensitivity, 1e-4f)
        assertEquals(orig.inkFlow, restored.inkFlow, 1e-4f)
        assertEquals(orig.stability, restored.stability, 1e-4f)
        assertEquals(orig.nibAngleDeg, restored.nibAngleDeg, 1e-4f)
        assertEquals(orig.nibWidthRatio, restored.nibWidthRatio, 1e-4f)
        assertEquals(orig.lineStyle, restored.lineStyle)
    }

    @Test
    fun `pencil tilt factor responds smoothly from upright to tilted shading angle`() {
        val upright = BrushDynamics.computePencilTiltFactor(0.05f)
        val medium = BrushDynamics.computePencilTiltFactor(0.65f)
        val steep = BrushDynamics.computePencilTiltFactor(1.25f)
        assertEquals(0f, upright, 1e-4f)
        assertTrue("Medium tilt ($medium) should be between 0.2 and 0.8", medium in 0.2f..0.8f)
        assertEquals(1f, steep, 1e-4f)
    }

    @Test
    fun `pencil metrics widen on tilt and darken with pressure`() {
        val uprightLight = BrushDynamics.computePencilMetrics(
            baseSize = 4f,
            remappedPressure = 0.25f,
            pressureSensitivity = 0.85f,
            tiltRadians = 0.05f,
        )
        val uprightHeavy = BrushDynamics.computePencilMetrics(
            baseSize = 4f,
            remappedPressure = 0.90f,
            pressureSensitivity = 0.85f,
            tiltRadians = 0.05f,
        )
        val tiltedShading = BrushDynamics.computePencilMetrics(
            baseSize = 4f,
            remappedPressure = 0.55f,
            pressureSensitivity = 0.85f,
            tiltRadians = 1.15f,
        )
        assertTrue(
            "Heavy pressure opacity (${uprightHeavy.opacityFraction}) should exceed light (${uprightLight.opacityFraction})",
            uprightHeavy.opacityFraction > uprightLight.opacityFraction + 0.25f,
        )
        assertTrue(
            "Tilted shading radius (${tiltedShading.radius}) should be >= 2.2x upright radius (${uprightLight.radius})",
            tiltedShading.radius >= uprightLight.radius * 2.2f,
        )
        assertTrue(
            "Tilted shading should reduce core fill vs upright heavy writing",
            tiltedShading.coreFillFraction < uprightHeavy.coreFillFraction,
        )
    }
}
