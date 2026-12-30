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

    @Test
    fun `lazy brush deadzone holds anchor inside radius and pulls smoothly once exceeded`() {
        val stab = RealTimeStrokeStabilizer(stability = 1f, unitsPerDp = 1f)
        val (x0, y0, _) = stab.filter(100f, 100f, 0.5f, timestampMs = 0L)
        assertEquals(100f, x0, 1e-4f)
        assertEquals(100f, y0, 1e-4f)
        assertTrue(stab.isLazyActive)

        // Move 12dp (< 20dp lazy radius) -> anchor stays pinned at (100, 100)
        val (x1, y1, _) = stab.filter(112f, 100f, 0.5f, timestampMs = 16L)
        assertEquals(100f, x1, 1e-4f)
        assertEquals(100f, y1, 1e-4f)

        // Move to 140 (> 20dp radius) -> pulled string advances toward pointer
        val (x2, y2, _) = stab.filter(140f, 100f, 0.5f, timestampMs = 32L)
        assertTrue("Expected pulled brush to move right (> 100), got $x2", x2 > 100f)
        assertTrue("Expected pulled brush to stay behind tip (< 140), got $x2", x2 < 140f)
        assertEquals(100f, y2, 1e-4f)
    }

    @Test
    fun `finishToward catches up short strokes entirely inside deadzone`() {
        val stab = RealTimeStrokeStabilizer(stability = 1f, unitsPerDp = 1f)
        stab.filter(50f, 50f, 0.5f, timestampMs = 0L)
        // Short 14dp stroke (e.g., t crossbar) completely inside 20dp deadzone
        val (mx, my, _) = stab.filter(64f, 50f, 0.5f, timestampMs = 20L)
        assertEquals(50f, mx, 1e-4f)
        assertEquals(50f, my, 1e-4f)

        val tail = stab.finishToward(64f, 50f, 0.5f)
        assertTrue("Short stroke catch-up must emit points", tail.isNotEmpty())
        assertEquals(64f, tail.last().first, 1e-3f)
        assertEquals(50f, tail.last().second, 1e-3f)
    }

    @Test
    fun `one euro filter yields consistent damping across 60Hz and 240Hz polling rates`() {
        fun runAtRate(intervalMs: Long, stabLevel: Float): Float {
            val stab = RealTimeStrokeStabilizer(stability = stabLevel, unitsPerDp = 2f)
            stab.filter(0f, 100f, 0.5f, timestampMs = 0L)
            var t = intervalMs
            var lastY = 100f
            while (t <= 240L) {
                val x = t * 0.5f // steady 120 px/s -> 60 dp/s
                val jitter = if (((t / intervalMs) % 2L) == 0L) 6f else -6f
                val (_, fy, _) = stab.filter(x, 100f + jitter, 0.5f, timestampMs = t)
                lastY = fy
                t += intervalMs
            }
            return lastY
        }

        val y60 = runAtRate(intervalMs = 16L, stabLevel = 0.5f)
        val y240 = runAtRate(intervalMs = 4L, stabLevel = 0.5f)
        assertTrue("60Hz output ($y60) should damp ±6px jitter close to 100", kotlin.math.abs(y60 - 100f) < 3.0f)
        assertTrue("240Hz output ($y240) should damp ±6px jitter close to 100", kotlin.math.abs(y240 - 100f) < 3.0f)
    }

    @Test
    fun `post-commit arc-length Gaussian smoothing reduces jitter monotonically and preserves corners`() {
        val raw = (0..40).map { i ->
            val x = i * 3f
            val wobble = if (i == 0 || i == 40) 0f else (kotlin.math.sin(i * 0.9) * 6.0).toFloat()
            com.fossnotes.core.model.StrokeSamplePoint(x, 100f + wobble, i * 4L)
        }
        fun energy(pts: List<com.fossnotes.core.model.StrokeSamplePoint>): Float =
            pts.sumOf { kotlin.math.abs((it.y - 100f).toDouble()) }.toFloat()

        val e0 = energy(BrushDynamics.smoothCommittedPoints(raw, stability = 0f, unitsPerDp = 2f))
        val e30 = energy(BrushDynamics.smoothCommittedPoints(raw, stability = 0.3f, unitsPerDp = 2f))
        val e70 = energy(BrushDynamics.smoothCommittedPoints(raw, stability = 0.7f, unitsPerDp = 2f))
        val e100 = energy(BrushDynamics.smoothCommittedPoints(raw, stability = 1.0f, unitsPerDp = 2f))
        assertTrue("Expected monotonic wobble reduction: $e0 > $e30 > $e70 > $e100", e0 > e30 && e30 > e70 && e70 > e100)
        assertTrue("High stability should eliminate >85% of wobble ($e100 vs $e0)", e100 < e0 * 0.15f)

        // Intentional 90-degree L-corner should stay crisp instead of collapsing heavily
        val lShape = buildList {
            for (i in 0..20) add(com.fossnotes.core.model.StrokeSamplePoint(0f, i * 4f, i * 4L))
            for (i in 1..20) add(com.fossnotes.core.model.StrokeSamplePoint(i * 4f, 80f, (20 + i) * 4L))
        }
        val smoothedL = BrushDynamics.smoothCommittedPoints(lShape, stability = 0.8f, unitsPerDp = 2f)
        val corner = smoothedL[20]
        assertTrue("Corner x (${corner.x}) should stay near 0", corner.x < 4.5f)
        assertTrue("Corner y (${corner.y}) should stay near 80", corner.y > 75.5f)
        assertEquals(lShape.first(), smoothedL.first())
        assertEquals(lShape.last(), smoothedL.last())
    }
}
