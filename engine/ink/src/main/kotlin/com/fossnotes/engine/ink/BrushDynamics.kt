package com.fossnotes.engine.ink

import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.StrokeToolType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Kotlin brush dynamics math for stylus pressure sensitivity, ink flow,
 * real-time stroke stabilization, and calligraphy chisel nib projection.
 */
data class PencilSampleMetrics(
    val radius: Float,
    val opacityFraction: Float,
    val coreFillFraction: Float,
    val tiltFactor: Float,
)

data class BrushDynamicsParams(
    val pressureSensitivity: Float = 1.0f,
    val inkFlow: Float = 0.6f,
    val stability: Float = 0.5f,
    val nibAngleDeg: Float = -35f,
    val nibWidthRatio: Float = 0.15f,
    val lineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
) {
    fun toBehaviorParamsMap(): Map<String, Float> = mapOf(
        BrushDynamics.KEY_PRESSURE_SENSITIVITY to pressureSensitivity.coerceIn(0f, 1f),
        BrushDynamics.KEY_INK_FLOW to inkFlow.coerceIn(0f, 1f),
        BrushDynamics.KEY_STABILITY to stability.coerceIn(0f, 1f),
        BrushDynamics.KEY_NIB_ANGLE_DEG to nibAngleDeg.coerceIn(-90f, 90f),
        BrushDynamics.KEY_NIB_WIDTH_RATIO to nibWidthRatio.coerceIn(0.1f, 1f),
        BrushDynamics.KEY_LINE_STYLE to lineStyle.ordinal.toFloat(),
    )

    companion object {
        fun fromBehaviorParams(map: Map<String, Float>): BrushDynamicsParams {
            val styleOrdinal = map[BrushDynamics.KEY_LINE_STYLE]?.toInt() ?: 0
            val style = StrokeLineStyle.entries.getOrElse(styleOrdinal) { StrokeLineStyle.SOLID }
            return BrushDynamicsParams(
                pressureSensitivity = (map[BrushDynamics.KEY_PRESSURE_SENSITIVITY] ?: 1.0f).coerceIn(0f, 1f),
                inkFlow = (map[BrushDynamics.KEY_INK_FLOW] ?: 0.6f).coerceIn(0f, 1f),
                stability = (map[BrushDynamics.KEY_STABILITY] ?: 0.5f).coerceIn(0f, 1f),
                nibAngleDeg = (map[BrushDynamics.KEY_NIB_ANGLE_DEG] ?: -35f).coerceIn(-90f, 90f),
                nibWidthRatio = (map[BrushDynamics.KEY_NIB_WIDTH_RATIO] ?: 0.15f).coerceIn(0.1f, 1f),
                lineStyle = style,
            )
        }
    }
}

object BrushDynamics {
    const val KEY_PRESSURE_SENSITIVITY = "pressure_sensitivity"
    const val KEY_INK_FLOW = "ink_flow"
    const val KEY_STABILITY = "stability"
    const val KEY_NIB_ANGLE_DEG = "nib_angle_deg"
    const val KEY_NIB_WIDTH_RATIO = "nib_width_ratio"
    const val KEY_LINE_STYLE = "line_style"

    fun appliesInkFlow(brushFamilyId: String): Boolean =
        brushFamilyId == RawStrokeData.BRUSH_FOUNTAIN || brushFamilyId == RawStrokeData.BRUSH_CALLIGRAPHY

    fun supportsDynamicRendering(brushFamilyId: String): Boolean = when (brushFamilyId) {
        RawStrokeData.BRUSH_FOUNTAIN,
        RawStrokeData.BRUSH_CALLIGRAPHY,
        RawStrokeData.BRUSH_BALLPOINT,
        RawStrokeData.BRUSH_PENCIL,
        RawStrokeData.BRUSH_DASHED,
        -> true
        else -> false
    }

    /**
     * Remaps raw Android MotionEvent pressure (including Xiaomi Focus Pen & 4096/8192-level styluses)
     * into an expressive `[0.04, 1.0]` pressure value controlled by [sensitivity].
     *
     * - When `sensitivity == 0f`, returns constant `0.5f` (uniform stroke width).
     * - When `sensitivity == 1f`, expands typical stylus writing pressures (`0.04..0.85`)
     *   across the full dynamic range so light strokes are crisp hairlines and firm presses are bold.
     */
    fun remapStylusPressure(
        rawPressure: Float,
        sensitivity: Float,
        toolType: StrokeToolType,
        isFirstSample: Boolean = false,
    ): Float {
        val s = sensitivity.coerceIn(0f, 1f)
        if (s <= 0.001f) return 0.5f

        val finiteRaw = if (!rawPressure.isFinite() || rawPressure < 0f) 0.5f else rawPressure
        val guarded = if (isFirstSample && finiteRaw <= 0.005f) 0.22f else finiteRaw.coerceIn(0.01f, 1.0f)

        val curved = if (toolType == StrokeToolType.STYLUS) {
            // Typical Xiaomi/Wacom styluses sit in 0.04..0.85 for comfortable handwriting
            val stretched = ((guarded - 0.03f) / 0.82f).coerceIn(0.02f, 1.0f)
            stretched.pow(0.82f)
        } else {
            // Finger touch on Android frequently reports constant 1.0 or coarse 0.3..0.8
            val normalized = ((guarded - 0.05f) / 0.90f).coerceIn(0.15f, 1.0f)
            0.35f + 0.55f * normalized
        }

        return (0.5f * (1f - s) + curved * s).coerceIn(0.04f, 1.0f)
    }

    /**
     * Computes final stroke diameter in page coordinates at a given sample point.
     */
    fun computeEffectiveDiameter(
        baseSize: Float,
        remappedPressure: Float,
        pressureSensitivity: Float,
        inkFlow: Float,
        appliesInkFlow: Boolean,
    ): Float {
        val safeBase = baseSize.coerceAtLeast(0.6f)
        val s = pressureSensitivity.coerceIn(0f, 1f)
        val p = remappedPressure.coerceIn(0.04f, 1.0f)
        // At p=0.5 -> 1.0x; at p=0.04 -> 0.26x; at p=1.0 -> 1.88x (blended by sensitivity)
        val pressureScale = if (s <= 0.001f) {
            1.0f
        } else {
            val dynamicMult = 0.22f + 1.66f * p
            1.0f * (1f - s) + dynamicMult * s
        }
        val flowScale = if (appliesInkFlow) {
            0.60f + 0.68f * inkFlow.coerceIn(0f, 1f)
        } else {
            1.0f
        }
        return (safeBase * pressureScale * flowScale).coerceAtLeast(0.5f)
    }

    /**
     * Preserves the user's selected color opacity for Fountain & Calligraphy pens so crossing
     * separate strokes never creates darker translucent overlap artifacts (ink flow modulates
     * nib wetness/width via [computeEffectiveDiameter]; users control opacity explicitly via
     * the color/opacity picker).
     */
    fun computeInkFlowColor(
        colorArgb: Int,
        inkFlow: Float,
        appliesInkFlow: Boolean,
        isPencil: Boolean = false,
    ): Int {
        if (!isPencil) return colorArgb
        val baseAlpha = (colorArgb ushr 24) and 0xFF
        val newAlpha = (baseAlpha * 0.80f).toInt().coerceIn(18, 255)
        return (colorArgb and 0x00FFFFFF) or (newAlpha shl 24)
    }

    /**
     * Computes chisel-nib projected stroke diameter for Calligraphy pen given stroke direction `(dx, dy)`.
     * Perpendicular to [nibAngleDeg] produces full [diameter]; parallel produces `diameter * nibWidthRatio`.
     */
    fun computeCalligraphyDiameter(
        diameter: Float,
        dx: Float,
        dy: Float,
        nibAngleDeg: Float,
        nibWidthRatio: Float,
    ): Float {
        val minRatio = nibWidthRatio.coerceIn(0.08f, 1.0f)
        if (abs(dx) < 1e-4f && abs(dy) < 1e-4f) return diameter * ((1f + minRatio) * 0.5f)
        val strokeAngle = atan2(dy.toDouble(), dx.toDouble())
        val nibRad = nibAngleDeg.toDouble() * PI / 180.0
        val delta = strokeAngle - nibRad
        val broad = abs(sin(delta)).toFloat()
        val edge = abs(cos(delta)).toFloat()
        val factor = (broad + minRatio * edge).coerceIn(minRatio, 1.0f)
        return (diameter * factor).coerceAtLeast(0.5f)
    }

    /**
     * Maps Android MotionEvent `AXIS_TILT` (0 = upright, ~1.2 rad = tilted flat on side)
     * into a smooth `[0f, 1f]` shading factor, ignoring minor accidental writing tilt (<18°).
     */
    fun computePencilTiltFactor(tiltRadians: Float): Float {
        if (!tiltRadians.isFinite() || tiltRadians <= 0.32f) return 0f
        return ((tiltRadians - 0.32f) / 0.73f).coerceIn(0f, 1f)
    }

    /**
     * Computes physical graphite pencil stroke metrics for a sample point:
     * - Pressure controls graphite density/darkness (light dusty gray -> rich 4B graphite) and subtle width.
     * - Stylus tilt widens the contact patch up to ~3.15x and softens opacity for velvety side-shading.
     */
    fun computePencilMetrics(
        baseSize: Float,
        remappedPressure: Float,
        pressureSensitivity: Float,
        tiltRadians: Float,
    ): PencilSampleMetrics {
        val safeBase = baseSize.coerceAtLeast(0.8f)
        val s = pressureSensitivity.coerceIn(0f, 1f)
        val p = remappedPressure.coerceIn(0.04f, 1.0f)
        val tiltFactor = computePencilTiltFactor(tiltRadians)

        // Upright pencil widens subtly with pressure; tilting lays the side of the lead flat for broad shading
        val pressureWidthMult = 1.0f * (1f - s) + (0.62f + 0.72f * p) * s
        val tiltWidthMult = 1.0f + tiltFactor * 2.15f
        val diameter = (safeBase * pressureWidthMult * tiltWidthMult).coerceAtLeast(0.75f)

        // Light pressure = dusty faint graphite; heavy pressure = dense dark graphite; tilt softens shading
        val pressureOpacity = 0.74f * (1f - s) + (0.28f + 0.70f * p.pow(0.85f)) * s
        val tiltOpacityMult = 1.0f - 0.38f * tiltFactor
        val opacityFraction = (pressureOpacity * tiltOpacityMult).coerceIn(0.16f, 0.98f)

        // Higher pressure pushes graphite deeper into paper tooth valleys (stronger dense core)
        val coreFillFraction = (((p - 0.32f) / 0.68f).coerceIn(0f, 1f) * (1f - 0.65f * tiltFactor) * s +
            0.35f * (1f - s) * (1f - 0.65f * tiltFactor)).coerceIn(0f, 0.85f)

        return PencilSampleMetrics(
            radius = (diameter * 0.5f).coerceAtLeast(0.45f),
            opacityFraction = opacityFraction,
            coreFillFraction = coreFillFraction,
            tiltFactor = tiltFactor,
        )
    }

    /**
     * Post-commit multi-pass weighted smoothing scaled to high-refresh styluses (120–240 Hz).
     */
    fun smoothCommittedPoints(
        points: List<StrokeSamplePoint>,
        stability: Float,
    ): List<StrokeSamplePoint> {
        val s = stability.coerceIn(0f, 1f)
        if (s < 0.08f || points.size < 4) return points
        val passes = when {
            s >= 0.75f -> 4
            s >= 0.45f -> 3
            s >= 0.20f -> 2
            else -> 1
        }
        val weight = (0.18f + s * 0.34f).coerceIn(0.15f, 0.48f)
        var current = points
        repeat(passes) {
            val next = ArrayList<StrokeSamplePoint>(current.size)
            next.add(current.first())
            for (i in 1 until current.size - 1) {
                val p0 = current[i - 1]
                val p1 = current[i]
                val p2 = current[i + 1]
                val avgX = (p0.x + p2.x) * 0.5f
                val avgY = (p0.y + p2.y) * 0.5f
                val avgP = (p0.pressure + p1.pressure + p2.pressure) / 3f
                next.add(
                    p1.copy(
                        x = p1.x + (avgX - p1.x) * weight,
                        y = p1.y + (avgY - p1.y) * weight,
                        pressure = p1.pressure + (avgP - p1.pressure) * (weight * 0.5f),
                    ),
                )
            }
            next.add(current.last())
            current = next
        }
        return current
    }
}

/**
 * Stateful real-time stroke stabilizer applied during `ACTION_MOVE` so stylus strokes
 * feel noticeably smoother as you write (eliminating hand jitter on 120-240 Hz pens).
 */
class RealTimeStrokeStabilizer(
    private val stability: Float,
) {
    private var initialized = false
    private var smoothX = 0f
    private var smoothY = 0f
    private var smoothPressure = 0.5f

    fun reset() {
        initialized = false
    }

    fun filter(
        rawX: Float,
        rawY: Float,
        rawPressure: Float,
    ): Triple<Float, Float, Float> {
        val s = stability.coerceIn(0f, 1f)
        if (!initialized || s <= 0.01f) {
            initialized = true
            smoothX = rawX
            smoothY = rawY
            smoothPressure = rawPressure
            return Triple(rawX, rawY, rawPressure)
        }
        val dist = hypot((rawX - smoothX).toDouble(), (rawY - smoothY).toDouble()).toFloat()
        // Strong stabilization at low speeds (jitter removal), gently catches up on fast long strokes
        val baseAlpha = 0.82f * (1f - s) + 0.11f * s
        val speedBoost = ((dist / 42f).coerceIn(0f, 1f)) * (0.28f * s)
        val alpha = (baseAlpha + speedBoost).coerceIn(0.08f, 0.95f)

        smoothX += (rawX - smoothX) * alpha
        smoothY += (rawY - smoothY) * alpha
        val pAlpha = (0.35f + 0.45f * (1f - s)).coerceIn(0.20f, 0.85f)
        smoothPressure += (rawPressure - smoothPressure) * pAlpha
        return Triple(smoothX, smoothY, smoothPressure)
    }

    /**
     * Generates 1-3 gentle catch-up points toward the final lift location so stabilized strokes
     * end cleanly at the stylus tip without clipping short or snapping harshly.
     */
    fun finishToward(finalX: Float, finalY: Float, finalPressure: Float): List<Triple<Float, Float, Float>> {
        if (!initialized || stability <= 0.01f) return emptyList()
        val dist = hypot((finalX - smoothX).toDouble(), (finalY - smoothY).toDouble()).toFloat()
        if (dist < 1.5f) return emptyList()
        val steps = if (dist > 14f) 3 else 2
        val out = ArrayList<Triple<Float, Float, Float>>(steps)
        val startX = smoothX
        val startY = smoothY
        val startP = smoothPressure
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            out.add(
                Triple(
                    startX + (finalX - startX) * t,
                    startY + (finalY - startY) * t,
                    startP + (finalPressure - startP) * t,
                ),
            )
        }
        smoothX = finalX
        smoothY = finalY
        smoothPressure = finalPressure
        return out
    }
}
