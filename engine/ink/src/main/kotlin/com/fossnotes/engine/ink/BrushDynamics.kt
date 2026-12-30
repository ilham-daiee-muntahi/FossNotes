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
     * Post-commit arc-length-weighted Gaussian + chord-angle bilateral smoothing
     * (modeled on Krita's distance-weighted Gaussian smoothing and `stroke-stabilizer`'s
     * corner-preserving bilateral kernel).
     *
     * Operates in physical arc-length units (`unitsPerDp`), so 60 Hz, 120 Hz, and 240 Hz
     * styluses receive identical physical smoothing while keeping intentional corners crisp
     * and exact start/end points anchored with smooth tapering.
     */
    fun smoothCommittedPoints(
        points: List<StrokeSamplePoint>,
        stability: Float,
        unitsPerDp: Float = 1f,
    ): List<StrokeSamplePoint> {
        val s = stability.coerceIn(0f, 1f)
        if (s <= 0.05f || points.size < 4) return points

        val n = points.size
        fun computeArcLengths(pts: List<StrokeSamplePoint>): FloatArray {
            val len = FloatArray(n)
            var total = 0f
            for (i in 1 until n) {
                total += hypot(
                    (pts[i].x - pts[i - 1].x).toDouble(),
                    (pts[i].y - pts[i - 1].y).toDouble(),
                ).toFloat()
                len[i] = total
            }
            return len
        }

        val initialArcLen = computeArcLengths(points)
        val initialTotalLen = initialArcLen[n - 1]
        if (initialTotalLen < 1e-3f) return points

        val safeScale = unitsPerDp.coerceAtLeast(0.01f)
        // Average segment spacing handles sparse synthetic strokes gracefully while staying
        // purely physical (dp-based) for dense 120-240 Hz stylus strokes.
        val initialAvgSeg = initialTotalLen / (n - 1).coerceAtLeast(1)
        val physicalSigma = (0.45f + s * 4.8f) * safeScale
        val sigma = maxOf(physicalSigma, initialAvgSeg * (0.45f + s * 0.65f))
        val windowRadius = sigma * 2.5f
        val invTwoSigmaSq = 1f / (2f * sigma * sigma)
        val chordDist = sigma * 1.8f
        val passes = if (s >= 0.65f) 2 else 1

        var current = points
        repeat(passes) { passIdx ->
            val arcLen = if (passIdx == 0) initialArcLen else computeArcLengths(current)
            val totalLen = arcLen[n - 1]
            if (totalLen < 1e-3f) return@repeat
            val avgSeg = totalLen / (n - 1).coerceAtLeast(1)
            val next = ArrayList<StrokeSamplePoint>(n)
            next.add(current.first())
            for (i in 1 until n - 1) {
                val p = current[i]
                val si = arcLen[i]

                // Detect intentional sharp corners over a smoothed chord (not 1-sample jitter)
                var li = i
                while (li > 0 && si - arcLen[li] < chordDist) li--
                var ri = i
                while (ri < n - 1 && arcLen[ri] - si < chordDist) ri++
                val v1x = p.x - current[li].x
                val v1y = p.y - current[li].y
                val v2x = current[ri].x - p.x
                val v2y = current[ri].y - p.y
                val l1 = hypot(v1x.toDouble(), v1y.toDouble()).toFloat()
                val l2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()
                val cornerAttenuation = if (l1 > sigma * 0.9f && l2 > sigma * 0.9f) {
                    val cosAngle = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1f, 1f)
                    // Sharp bends (< ~75° interior angle, cos < 0.25) stay crisp; smooth curves & tremor blend fully
                    when {
                        cosAngle < -0.15f -> 0.12f
                        cosAngle < 0.35f -> 0.12f + ((cosAngle + 0.15f) / 0.50f) * 0.88f
                        else -> 1f
                    }
                } else {
                    1f
                }

                // Taper blend gently to 0 at endpoints so fixed anchors never create kinks,
                // capped so higher stability never weakens smoothing near stroke ends.
                val distFromEnd = minOf(si, totalLen - si)
                val taperSpan = minOf(sigma * 1.0f, maxOf(2.0f * safeScale, avgSeg * 1.2f))
                val endTaper = (distFromEnd / taperSpan.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val blend = (cornerAttenuation * endTaper).coerceIn(0f, 1f)
                if (blend <= 0.001f) {
                    next.add(p)
                    continue
                }

                var wSum = 1f
                var sx = p.x
                var sy = p.y
                var sp = p.pressure
                var pWSum = 1f

                // Backward scan inside arc-length window
                var j = i - 1
                while (j >= 0) {
                    val ds = si - arcLen[j]
                    if (ds > windowRadius) break
                    val w = kotlin.math.exp((-ds * ds * invTwoSigmaSq).toDouble()).toFloat()
                    val q = current[j]
                    sx += q.x * w
                    sy += q.y * w
                    wSum += w
                    val pw = w * 0.6f
                    sp += q.pressure * pw
                    pWSum += pw
                    j--
                }
                // Forward scan inside arc-length window
                j = i + 1
                while (j < n) {
                    val ds = arcLen[j] - si
                    if (ds > windowRadius) break
                    val w = kotlin.math.exp((-ds * ds * invTwoSigmaSq).toDouble()).toFloat()
                    val q = current[j]
                    sx += q.x * w
                    sy += q.y * w
                    wSum += w
                    val pw = w * 0.6f
                    sp += q.pressure * pw
                    pWSum += pw
                    j++
                }

                val avgX = sx / wSum
                val avgY = sy / wSum
                val avgP = sp / pWSum
                next.add(
                    p.copy(
                        x = p.x + (avgX - p.x) * blend,
                        y = p.y + (avgY - p.y) * blend,
                        pressure = p.pressure + (avgP - p.pressure) * (blend * 0.5f),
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
 * Real-time hybrid stroke stabilizer combining two proven open-source algorithms:
 *  1) **Lazy Brush pulled-string deadzone** (`dulnan/lazy-brush`, MIT) — eliminates micro-tremors
 *     above 25% stability with a smooth tether between the stylus tip and brush anchor.
 *  2) **Isotropic 2D 1€ Filter** (Casiez, Roussel & Vogel, CHI 2012) — timestamp-adaptive
 *     speed-based low-pass filter so 60 Hz, 120 Hz, and 240 Hz styluses feel consistent:
 *     rock-steady at slow speeds, responsive on fast sweeps.
 *
 * Pass [unitsPerDp] (`density / zoom` on a zoomable canvas, `density` on a fixed test pad)
 * so stabilization feels identical across display densities and zoom levels.
 */
class RealTimeStrokeStabilizer(
    private val stability: Float,
    private val unitsPerDp: Float = 1f,
) {
    private val s: Float = stability.coerceIn(0f, 1f)
    private val safeUnitsPerDp: Float = unitsPerDp.coerceAtLeast(0.01f)

    // Pulled-string deadzone activates gently above 25% so light stabilization stays ultra-snappy
    private val lazyRadiusDp: Float = if (s <= 0.25f) {
        0f
    } else {
        ((s - 0.25f) / 0.75f).pow(1.45f) * 20f
    }
    private val lazyRadius: Float = lazyRadiusDp * safeUnitsPerDp

    // 1€ Filter parameters: logarithmic minCutoff from 12 Hz (0%) down to 0.65 Hz (100%)
    private val minCutoffHz: Float = 12f * (0.65f / 12f).pow(s)
    private val beta: Float = 0.015f * (1f - 0.70f * s)
    private val dCutoffHz: Float = 1.0f

    private var initialized = false
    private var lastTimestampMs = NO_TIMESTAMP

    // Raw pointer tip and Lazy Brush anchor positions (in caller coordinate space)
    private var rawX = 0f
    private var rawY = 0f
    private var anchorX = 0f
    private var anchorY = 0f

    // 1€ Filter state
    private var prevAnchorX = 0f
    private var prevAnchorY = 0f
    private var smoothX = 0f
    private var smoothY = 0f
    private var smoothSpeedDpPerSec = 0f
    private var smoothPressure = 0.5f

    // Trailing brush tangent for kink-free quadratic catch-up on pen-up
    private var lastStepDx = 0f
    private var lastStepDy = 0f
    private var hasBrushMoved = false

    val isLazyActive: Boolean get() = lazyRadius > 0f && initialized
    val lazyRadiusPage: Float get() = lazyRadius
    val currentPointerX: Float get() = rawX
    val currentPointerY: Float get() = rawY
    val currentBrushX: Float get() = smoothX
    val currentBrushY: Float get() = smoothY

    fun reset() {
        initialized = false
        lastTimestampMs = NO_TIMESTAMP
        smoothSpeedDpPerSec = 0f
        lastStepDx = 0f
        lastStepDy = 0f
        hasBrushMoved = false
    }

    fun filter(
        inputX: Float,
        inputY: Float,
        inputPressure: Float,
        timestampMs: Long = NO_TIMESTAMP,
    ): Triple<Float, Float, Float> {
        rawX = inputX
        rawY = inputY

        if (!initialized || s <= 0.01f) {
            initialized = true
            anchorX = inputX
            anchorY = inputY
            prevAnchorX = inputX
            prevAnchorY = inputY
            smoothX = inputX
            smoothY = inputY
            smoothPressure = inputPressure
            smoothSpeedDpPerSec = 0f
            lastStepDx = 0f
            lastStepDy = 0f
            hasBrushMoved = false
            lastTimestampMs = timestampMs
            return Triple(inputX, inputY, inputPressure)
        }

        // Compute dt in seconds (clamped for safety; defaults to 120 Hz if caller omits timestamps)
        val dtSec = if (timestampMs != NO_TIMESTAMP && lastTimestampMs != NO_TIMESTAMP && timestampMs > lastTimestampMs) {
            ((timestampMs - lastTimestampMs) / 1000f).coerceIn(0.001f, 0.1f)
        } else {
            DEFAULT_DT_SEC
        }
        lastTimestampMs = timestampMs

        // Stage 1: Lazy Brush pulled-string deadzone
        if (lazyRadius > 0f) {
            val dx = inputX - anchorX
            val dy = inputY - anchorY
            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
            if (dist > lazyRadius && dist > 1e-4f) {
                val pullRatio = (dist - lazyRadius) / dist
                anchorX += dx * pullRatio
                anchorY += dy * pullRatio
            }
        } else {
            anchorX = inputX
            anchorY = inputY
        }

        // Stage 2: Isotropic 2D 1€ Filter (Casiez et al., CHI 2012)
        val moveDp = hypot((anchorX - prevAnchorX).toDouble(), (anchorY - prevAnchorY).toDouble()).toFloat() / safeUnitsPerDp
        prevAnchorX = anchorX
        prevAnchorY = anchorY
        val rawSpeedDpPerSec = moveDp / dtSec
        val dAlpha = smoothingFactor(dCutoffHz, dtSec)
        smoothSpeedDpPerSec += (rawSpeedDpPerSec - smoothSpeedDpPerSec) * dAlpha

        val cutoffHz = (minCutoffHz + beta * smoothSpeedDpPerSec).coerceAtLeast(0.1f)
        val alpha = smoothingFactor(cutoffHz, dtSec)

        val prevSmoothX = smoothX
        val prevSmoothY = smoothY
        smoothX += (anchorX - smoothX) * alpha
        smoothY += (anchorY - smoothY) * alpha

        val stepDx = smoothX - prevSmoothX
        val stepDy = smoothY - prevSmoothY
        val stepLen = hypot(stepDx.toDouble(), stepDy.toDouble()).toFloat()
        if (stepLen > 0.15f * safeUnitsPerDp) {
            // Smooth tangent blend avoids noisy catch-up direction on lift
            lastStepDx = lastStepDx * 0.4f + (stepDx / stepLen) * 0.6f
            lastStepDy = lastStepDy * 0.4f + (stepDy / stepLen) * 0.6f
            hasBrushMoved = true
        }

        val pCutoffHz = (14f * (1.8f / 14f).pow(s))
        val pAlpha = smoothingFactor(pCutoffHz, dtSec)
        smoothPressure += (inputPressure - smoothPressure) * pAlpha
        return Triple(smoothX, smoothY, smoothPressure)
    }

    /**
     * Smoothly drains the trailing stabilizer gap to the exact lift position `(finalX, finalY)`
     * using a tangent-continuous quadratic Bezier curve so stabilized strokes never stop short,
     * never drop quick short ticks (e.g. `t` crossbars), and never snap with a sharp kink.
     */
    fun finishToward(finalX: Float, finalY: Float, finalPressure: Float): List<Triple<Float, Float, Float>> {
        if (!initialized || s <= 0.01f) return emptyList()
        val dx = finalX - smoothX
        val dy = finalY - smoothY
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist < maxOf(0.8f, 0.7f * safeUnitsPerDp)) return emptyList()

        val startX = smoothX
        val startY = smoothY
        val startP = smoothPressure
        val stepUnit = maxOf(2.5f * safeUnitsPerDp, 3f)
        val steps = (dist / stepUnit).toInt().coerceIn(3, 10)

        // Control point follows recent stroke tangent only when aligned with the gap direction
        val dirLen = hypot(lastStepDx.toDouble(), lastStepDy.toDouble()).toFloat()
        val useCurve = hasBrushMoved && dirLen > 0.1f && dist > 3f * safeUnitsPerDp
        val ctrlX: Float
        val ctrlY: Float
        if (useCurve) {
            val ux = lastStepDx / dirLen
            val uy = lastStepDy / dirLen
            val gx = dx / dist
            val gy = dy / dist
            val dot = (ux * gx + uy * gy).coerceIn(0f, 1f)
            val handleLen = dist * 0.45f * dot
            ctrlX = startX + ux * handleLen
            ctrlY = startY + uy * handleLen
        } else {
            ctrlX = (startX + finalX) * 0.5f
            ctrlY = (startY + finalY) * 0.5f
        }

        val out = ArrayList<Triple<Float, Float, Float>>(steps)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val omt = 1f - t
            val bx = omt * omt * startX + 2f * omt * t * ctrlX + t * t * finalX
            val by = omt * omt * startY + 2f * omt * t * ctrlY + t * t * finalY
            val bp = startP + (finalPressure - startP) * t
            out.add(Triple(bx, by, bp))
        }
        rawX = finalX
        rawY = finalY
        anchorX = finalX
        anchorY = finalY
        smoothX = finalX
        smoothY = finalY
        smoothPressure = finalPressure
        return out
    }

    private fun smoothingFactor(cutoffHz: Float, dtSec: Float): Float {
        val tau = 1.0 / (2.0 * PI * cutoffHz.toDouble().coerceAtLeast(0.05))
        return (1.0 / (1.0 + tau / dtSec.toDouble())).toFloat().coerceIn(0.001f, 1f)
    }

    companion object {
        const val NO_TIMESTAMP: Long = -1L
        private const val DEFAULT_DT_SEC: Float = 1f / 120f
    }
}
