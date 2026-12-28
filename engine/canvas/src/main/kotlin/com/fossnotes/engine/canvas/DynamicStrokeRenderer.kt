package com.fossnotes.engine.canvas

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Shader
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.engine.ink.BrushDynamics
import com.fossnotes.engine.ink.BrushDynamicsParams
import com.fossnotes.engine.ink.PencilSampleMetrics
import com.fossnotes.engine.ink.StrokeMaskEngine
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Hardware-accelerated variable-width ribbon stroke renderer for FossNotes brushes.
 *
 * Renders Fountain, Calligraphy (true angled chisel nib), Ballpoint, and realistic
 * cold-press graphite Pencil (with pressure density + Xiaomi Focus Pen tilt-to-shade)
 * identically across wet preview, committed dry pages, and the live stylus test strip.
 */
object DynamicStrokeRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // Lazily generated seamless world-anchored cold-press paper-tooth graphite shaders
    private val coldPressShader: BitmapShader by lazy {
        val bmp = generatePaperGrainBitmap(size = 256, coarseSeed = 1337, contrastPower = 1.48f, minTooth = 14)
        BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    private val fineGraphiteShader: BitmapShader by lazy {
        val bmp = generatePaperGrainBitmap(size = 128, coarseSeed = 9001, contrastPower = 1.05f, minTooth = 88)
        BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(0.65f, 0.65f) })
        }
    }

    private val pencilGrainPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pencilCorePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pencilDustPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pencilDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private var cachedTintRgb: Int = Int.MIN_VALUE
    private var cachedTintFilter: PorterDuffColorFilter? = null

    @Synchronized
    private fun tintFilterFor(colorArgb: Int): PorterDuffColorFilter {
        val opaqueRgb = colorArgb or 0xFF000000.toInt()
        val existing = cachedTintFilter
        if (existing != null && cachedTintRgb == opaqueRgb) return existing
        val created = PorterDuffColorFilter(opaqueRgb, PorterDuff.Mode.SRC_IN)
        cachedTintRgb = opaqueRgb
        cachedTintFilter = created
        return created
    }

    fun shouldRenderDynamically(raw: RawStrokeData): Boolean {
        if (raw.brushFamilyId == RawStrokeData.BRUSH_HIGHLIGHTER ||
            raw.brushFamilyId == RawStrokeData.BRUSH_HIGHLIGHTER_ROUND ||
            raw.brushFamilyId == RawStrokeData.BRUSH_RAINBOW_PENCIL
        ) {
            return false
        }
        val hasDynamicBehaviorParams = raw.behaviorParams.any { it.key != RawStrokeData.PARAM_DRAWN_ON_DARK }
        return BrushDynamics.supportsDynamicRendering(raw.brushFamilyId) || hasDynamicBehaviorParams
    }

    @Synchronized
    fun drawCommittedStroke(
        canvas: Canvas,
        raw: RawStrokeData,
        effectiveColorArgb: Int,
    ) {
        val subPolylines = StrokeMaskEngine.extractVisibleSubStrokes(raw)
        if (subPolylines.isEmpty()) return
        val params = BrushDynamicsParams.fromBehaviorParams(raw.behaviorParams)
        val effectiveStyle = if (raw.brushFamilyId == RawStrokeData.BRUSH_DASHED && params.lineStyle == StrokeLineStyle.SOLID) {
            StrokeLineStyle.DASHED
        } else {
            params.lineStyle
        }
        for (poly in subPolylines) {
            if (poly.isEmpty()) continue
            drawPolyline(
                canvas = canvas,
                points = poly,
                brushFamilyId = raw.brushFamilyId,
                baseSize = raw.brushSize,
                colorArgb = effectiveColorArgb,
                params = params.copy(lineStyle = effectiveStyle),
            )
        }
    }

    fun drawPolyline(
        canvas: Canvas,
        points: List<StrokeSamplePoint>,
        brushFamilyId: String,
        baseSize: Float,
        colorArgb: Int,
        params: BrushDynamicsParams,
    ) {
        if (points.isEmpty()) return
        if (brushFamilyId == RawStrokeData.BRUSH_PENCIL) {
            drawGraphitePencilPolyline(canvas, points, baseSize, colorArgb, params)
            return
        }

        val appliesInkFlow = BrushDynamics.appliesInkFlow(brushFamilyId)
        val isCalligraphy = brushFamilyId == RawStrokeData.BRUSH_CALLIGRAPHY
        val finalColor = BrushDynamics.computeInkFlowColor(
            colorArgb = colorArgb,
            inkFlow = params.inkFlow,
            appliesInkFlow = appliesInkFlow,
            isPencil = false,
        )

        // Dashed / Dotted line styles use smooth quadratic Bezier stroked Path with DashPathEffect
        if (params.lineStyle != StrokeLineStyle.SOLID) {
            val avgPressure = points.fold(0f) { acc, pt -> acc + pt.pressure.coerceIn(0.04f, 1f) } / points.size
            val strokeW = BrushDynamics.computeEffectiveDiameter(
                baseSize = baseSize,
                remappedPressure = avgPressure,
                pressureSensitivity = params.pressureSensitivity,
                inkFlow = params.inkFlow,
                appliesInkFlow = appliesInkFlow,
            )
            dashedPaint.color = finalColor
            dashedPaint.strokeWidth = strokeW
            dashedPaint.pathEffect = when (params.lineStyle) {
                StrokeLineStyle.DASHED -> DashPathEffect(floatArrayOf(strokeW * 3.2f, strokeW * 2.2f), 0f)
                StrokeLineStyle.DOTTED -> DashPathEffect(floatArrayOf(1f, strokeW * 2.3f), 0f)
                StrokeLineStyle.SOLID -> null
            }
            if (points.size == 1) {
                fillPaint.color = finalColor
                canvas.drawCircle(points[0].x, points[0].y, strokeW * 0.5f, fillPaint)
                return
            }
            val path = Path()
            path.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size - 1) {
                val midX = (points[i].x + points[i + 1].x) * 0.5f
                val midY = (points[i].y + points[i + 1].y) * 0.5f
                path.quadTo(points[i].x, points[i].y, midX, midY)
            }
            val last = points.last()
            path.lineTo(last.x, last.y)
            canvas.drawPath(path, dashedPaint)
            return
        }

        fillPaint.color = finalColor

        if (points.size == 1) {
            val pt = points[0]
            val d = BrushDynamics.computeEffectiveDiameter(
                baseSize = baseSize,
                remappedPressure = pt.pressure,
                pressureSensitivity = params.pressureSensitivity,
                inkFlow = params.inkFlow,
                appliesInkFlow = appliesInkFlow,
            )
            canvas.drawCircle(pt.x, pt.y, d * 0.5f, fillPaint)
            return
        }

        // Compute per-point radii using pressure sensitivity, ink flow, and (for calligraphy) chisel nib angle
        val n = points.size
        val radii = FloatArray(n)
        for (i in 0 until n) {
            val pt = points[i]
            var d = BrushDynamics.computeEffectiveDiameter(
                baseSize = baseSize,
                remappedPressure = pt.pressure,
                pressureSensitivity = params.pressureSensitivity,
                inkFlow = params.inkFlow,
                appliesInkFlow = appliesInkFlow,
            )
            if (isCalligraphy) {
                val prev = points[(i - 1).coerceAtLeast(0)]
                val next = points[(i + 1).coerceAtMost(n - 1)]
                d = BrushDynamics.computeCalligraphyDiameter(
                    diameter = d,
                    dx = next.x - prev.x,
                    dy = next.y - prev.y,
                    nibAngleDeg = params.nibAngleDeg,
                    nibWidthRatio = params.nibWidthRatio,
                )
            }
            radii[i] = (d * 0.5f).coerceAtLeast(0.35f)
        }

        // Smooth radii slightly across adjacent samples to prevent stair-stepping on pressure changes
        if (n >= 3) {
            val smoothed = FloatArray(n)
            smoothed[0] = radii[0]
            smoothed[n - 1] = radii[n - 1]
            for (i in 1 until n - 1) {
                smoothed[i] = radii[i - 1] * 0.2f + radii[i] * 0.6f + radii[i + 1] * 0.2f
            }
            smoothed.copyInto(radii)
        }

        // Build closed variable-width ribbon outline (left flank forward, rounded end cap, right flank backward, rounded start cap)
        val leftX = FloatArray(n)
        val leftY = FloatArray(n)
        val rightX = FloatArray(n)
        val rightY = FloatArray(n)
        var startNx = 0f
        var startNy = 1f
        var startTx = 1f
        var startTy = 0f
        var endNx = 0f
        var endNy = 1f
        var endTx = 1f
        var endTy = 0f

        var lastNx = 0f
        var lastNy = 1f
        var lastTx = 1f
        var lastTy = 0f
        for (i in 0 until n) {
            val prev = points[(i - 1).coerceAtLeast(0)]
            val next = points[(i + 1).coerceAtMost(n - 1)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = hypot(tx.toDouble(), ty.toDouble()).toFloat()
            val nx: Float
            val ny: Float
            val ux: Float
            val uy: Float
            if (len > 1e-4f) {
                ux = tx / len
                uy = ty / len
                nx = -uy
                ny = ux
                lastTx = ux
                lastTy = uy
                lastNx = nx
                lastNy = ny
            } else {
                ux = lastTx
                uy = lastTy
                nx = lastNx
                ny = lastNy
            }
            if (i == 0) {
                startNx = nx
                startNy = ny
                startTx = ux
                startTy = uy
            }
            if (i == n - 1) {
                endNx = nx
                endNy = ny
                endTx = ux
                endTy = uy
            }
            val r = radii[i]
            leftX[i] = points[i].x + nx * r
            leftY[i] = points[i].y + ny * r
            rightX[i] = points[i].x - nx * r
            rightY[i] = points[i].y - ny * r
        }

        val ribbon = Path()
        ribbon.moveTo(leftX[0], leftY[0])
        for (i in 1 until n - 1) {
            val mx = (leftX[i] + leftX[i + 1]) * 0.5f
            val my = (leftY[i] + leftY[i + 1]) * 0.5f
            ribbon.quadTo(leftX[i], leftY[i], mx, my)
        }
        ribbon.lineTo(leftX[n - 1], leftY[n - 1])

        // Integrated rounded end cap from +normal through +tangent to -normal (single path -> zero cap overdraw)
        val endCenter = points[n - 1]
        val endR = radii[n - 1]
        for (step in 1..5) {
            val theta = step * (Math.PI / 6.0)
            val c = kotlin.math.cos(theta).toFloat()
            val s = kotlin.math.sin(theta).toFloat()
            val dx = c * endNx + s * endTx
            val dy = c * endNy + s * endTy
            ribbon.lineTo(endCenter.x + dx * endR, endCenter.y + dy * endR)
        }

        ribbon.lineTo(rightX[n - 1], rightY[n - 1])
        for (i in n - 2 downTo 1) {
            val mx = (rightX[i] + rightX[i - 1]) * 0.5f
            val my = (rightY[i] + rightY[i - 1]) * 0.5f
            ribbon.quadTo(rightX[i], rightY[i], mx, my)
        }
        ribbon.lineTo(rightX[0], rightY[0])

        // Integrated rounded start cap from -normal through -tangent back to +normal
        val startCenter = points[0]
        val startR = radii[0]
        for (step in 1..5) {
            val theta = step * (Math.PI / 6.0)
            val c = kotlin.math.cos(theta).toFloat()
            val s = kotlin.math.sin(theta).toFloat()
            val dx = -c * startNx - s * startTx
            val dy = -c * startNy - s * startTy
            ribbon.lineTo(startCenter.x + dx * startR, startCenter.y + dy * startR)
        }
        ribbon.close()

        canvas.drawPath(ribbon, fillPaint)
    }

    /**
     * Multi-pass procedural cold-press graphite renderer:
     * 1) World-anchored cold-press paper-tooth shader with per-segment pressure darkness & tilt-to-shade width.
     * 2) Narrower fine-grain dense graphite core on firm upright strokes for sharp handwriting legibility.
     * 3) Deterministic gritty edge-tooth micro-stipple so pencil flanks never look like smooth vector markers.
     */
    private fun drawGraphitePencilPolyline(
        canvas: Canvas,
        points: List<StrokeSamplePoint>,
        baseSize: Float,
        colorArgb: Int,
        params: BrushDynamicsParams,
    ) {
        val baseAlpha = Color.alpha(colorArgb).coerceIn(1, 255)
        val tint = tintFilterFor(colorArgb)
        val opaqueRgb = colorArgb or 0xFF000000.toInt()

        pencilGrainPaint.shader = coldPressShader
        pencilGrainPaint.colorFilter = tint
        pencilCorePaint.shader = fineGraphiteShader
        pencilCorePaint.colorFilter = tint

        if (params.lineStyle != StrokeLineStyle.SOLID) {
            val avgP = points.fold(0f) { acc, pt -> acc + pt.pressure.coerceIn(0.04f, 1f) } / points.size
            val avgTilt = points.fold(0f) { acc, pt -> acc + pt.tiltRadians } / points.size
            val m = BrushDynamics.computePencilMetrics(baseSize, avgP, params.pressureSensitivity, avgTilt)
            val strokeW = (m.radius * 2f).coerceAtLeast(1f)
            pencilDashedPaint.shader = coldPressShader
            pencilDashedPaint.colorFilter = tint
            pencilDashedPaint.alpha = (baseAlpha * m.opacityFraction).roundToInt().coerceIn(24, 255)
            pencilDashedPaint.strokeWidth = strokeW
            pencilDashedPaint.pathEffect = when (params.lineStyle) {
                StrokeLineStyle.DASHED -> DashPathEffect(floatArrayOf(strokeW * 3.0f, strokeW * 2.1f), 0f)
                StrokeLineStyle.DOTTED -> DashPathEffect(floatArrayOf(1.2f, strokeW * 2.2f), 0f)
                StrokeLineStyle.SOLID -> null
            }
            if (points.size == 1) {
                pencilGrainPaint.alpha = pencilDashedPaint.alpha
                canvas.drawCircle(points[0].x, points[0].y, m.radius, pencilGrainPaint)
                return
            }
            val path = Path()
            path.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size - 1) {
                val midX = (points[i].x + points[i + 1].x) * 0.5f
                val midY = (points[i].y + points[i + 1].y) * 0.5f
                path.quadTo(points[i].x, points[i].y, midX, midY)
            }
            path.lineTo(points.last().x, points.last().y)
            canvas.drawPath(path, pencilDashedPaint)
            return
        }

        val n = points.size
        val metrics = Array<PencilSampleMetrics>(n) { i ->
            val pt = points[i]
            BrushDynamics.computePencilMetrics(
                baseSize = baseSize,
                remappedPressure = pt.pressure,
                pressureSensitivity = params.pressureSensitivity,
                tiltRadians = pt.tiltRadians,
            )
        }

        if (n == 1) {
            val pt = points[0]
            val m = metrics[0]
            pencilGrainPaint.alpha = (baseAlpha * m.opacityFraction).roundToInt().coerceIn(22, 255)
            canvas.drawCircle(pt.x, pt.y, m.radius * 1.12f, pencilGrainPaint)
            if (m.coreFillFraction > 0.1f) {
                pencilCorePaint.alpha = (baseAlpha * m.coreFillFraction * 0.65f).roundToInt().coerceIn(16, 220)
                canvas.drawCircle(pt.x, pt.y, m.radius * 0.55f, pencilCorePaint)
            }
            return
        }

        val radii = FloatArray(n) { metrics[it].radius }
        if (n >= 3) {
            val smoothed = FloatArray(n)
            smoothed[0] = radii[0]
            smoothed[n - 1] = radii[n - 1]
            for (i in 1 until n - 1) {
                smoothed[i] = radii[i - 1] * 0.2f + radii[i] * 0.6f + radii[i + 1] * 0.2f
            }
            smoothed.copyInto(radii)
        }

        val normX = FloatArray(n)
        val normY = FloatArray(n)
        var lastNx = 0f
        var lastNy = 1f
        for (i in 0 until n) {
            val prev = points[(i - 1).coerceAtLeast(0)]
            val next = points[(i + 1).coerceAtMost(n - 1)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = hypot(tx.toDouble(), ty.toDouble()).toFloat()
            if (len > 1e-4f) {
                lastNx = -ty / len
                lastNy = tx / len
            }
            normX[i] = lastNx
            normY[i] = lastNy
        }

        val segPath = Path()
        val corePath = Path()

        // Group consecutive segments with similar opacity into ribbon runs for crisp performance & smooth pressure shading
        var runStart = 0
        while (runStart < n - 1) {
            val refOpacity = (metrics[runStart].opacityFraction + metrics[runStart + 1].opacityFraction) * 0.5f
            val refCore = (metrics[runStart].coreFillFraction + metrics[runStart + 1].coreFillFraction) * 0.5f
            var runEnd = runStart + 1
            while (runEnd < n - 1 && (runEnd - runStart) < 12) {
                val nextOp = (metrics[runEnd].opacityFraction + metrics[runEnd + 1].opacityFraction) * 0.5f
                val nextCore = (metrics[runEnd].coreFillFraction + metrics[runEnd + 1].coreFillFraction) * 0.5f
                if (abs(nextOp - refOpacity) > 0.06f || abs(nextCore - refCore) > 0.12f) break
                runEnd++
            }

            // Pass 1: Cold-press textured graphite body (world-anchored paper tooth)
            buildRibbonSubPath(segPath, points, normX, normY, radii, runStart, runEnd, widthScale = 1.08f)
            pencilGrainPaint.alpha = (baseAlpha * refOpacity).roundToInt().coerceIn(22, 255)
            canvas.drawPath(segPath, pencilGrainPaint)

            // Pass 2: Fine-grain inner graphite core for firm upright writing crispness
            if (refCore > 0.08f) {
                buildRibbonSubPath(corePath, points, normX, normY, radii, runStart, runEnd, widthScale = 0.56f)
                pencilCorePaint.alpha = (baseAlpha * refCore * 0.62f).roundToInt().coerceIn(14, 215)
                canvas.drawPath(corePath, pencilCorePaint)
            }

            runStart = runEnd
        }

        // Textured end caps
        pencilGrainPaint.alpha = (baseAlpha * metrics[0].opacityFraction).roundToInt().coerceIn(22, 255)
        canvas.drawCircle(points[0].x, points[0].y, radii[0] * 1.04f, pencilGrainPaint)
        pencilGrainPaint.alpha = (baseAlpha * metrics[n - 1].opacityFraction).roundToInt().coerceIn(22, 255)
        canvas.drawCircle(points[n - 1].x, points[n - 1].y, radii[n - 1] * 1.04f, pencilGrainPaint)

        // Pass 3: Deterministic rough edge-tooth graphite micro-specks along flanks (breaks up vector edges)
        var distAccum = 0f
        for (i in 1 until n) {
            val p0 = points[i - 1]
            val p1 = points[i]
            val segLen = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
            if (segLen < 0.2f) continue
            val m = metrics[i]
            val step = (max(2.0f, radii[i] * 0.65f)).coerceAtMost(7.5f)
            var d = step - distAccum
            while (d <= segLen) {
                val t = d / segLen
                val cx = p0.x + (p1.x - p0.x) * t
                val cy = p0.y + (p1.y - p0.y) * t
                val nx = normX[i]
                val ny = normY[i]
                val r = radii[i]

                // Two deterministic flank grains per step (more scattered when tilted for shading)
                val seedBase = (floor(cx * 2f).toInt() * 73856093) xor (floor(cy * 2f).toInt() * 19349663)
                val speckCount = if (m.tiltFactor > 0.25f) 3 else 2
                for (k in 0 until speckCount) {
                    val h1 = hashFloat(seedBase + k * 911)
                    val h2 = hashFloat(seedBase + k * 2741 + 17)
                    val h3 = hashFloat(seedBase + k * 5381 + 53)
                    val side = if ((k and 1) == 0) 1f else -1f
                    val edgeSpread = 0.72f + h1 * (0.48f + m.tiltFactor * 0.42f)
                    val alongJitter = (h2 - 0.5f) * step * 0.75f
                    val tx = (p1.x - p0.x) / segLen
                    val ty = (p1.y - p0.y) / segLen
                    val sx = cx + nx * (side * r * edgeSpread) + tx * alongJitter
                    val sy = cy + ny * (side * r * edgeSpread) + ty * alongJitter
                    val grainR = (0.42f + h3 * (0.68f + m.tiltFactor * 0.55f)).coerceAtMost(max(1.2f, r * 0.34f))
                    val speckAlpha = (baseAlpha * m.opacityFraction * (0.28f + 0.50f * h2)).roundToInt().coerceIn(14, 195)
                    pencilDustPaint.color = (opaqueRgb and 0x00FFFFFF) or (speckAlpha shl 24)
                    canvas.drawCircle(sx, sy, grainR, pencilDustPaint)
                }
                d += step
            }
            distAccum = (segLen - (d - step)).coerceAtLeast(0f)
        }
    }

    private fun buildRibbonSubPath(
        outPath: Path,
        points: List<StrokeSamplePoint>,
        normX: FloatArray,
        normY: FloatArray,
        radii: FloatArray,
        startIdx: Int,
        endIdx: Int,
        widthScale: Float,
    ) {
        outPath.reset()
        val r0 = radii[startIdx] * widthScale
        outPath.moveTo(points[startIdx].x + normX[startIdx] * r0, points[startIdx].y + normY[startIdx] * r0)
        for (i in startIdx + 1..endIdx) {
            val r = radii[i] * widthScale
            outPath.lineTo(points[i].x + normX[i] * r, points[i].y + normY[i] * r)
        }
        for (i in endIdx downTo startIdx) {
            val r = radii[i] * widthScale
            outPath.lineTo(points[i].x - normX[i] * r, points[i].y - normY[i] * r)
        }
        outPath.close()
    }

    private fun hashFloat(seed: Int): Float {
        var x = seed
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        return ((x and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat())
    }

    private fun periodicNoise(x: Int, y: Int, period: Int, seed: Int): Float {
        val wx = ((x % period) + period) % period
        val wy = ((y % period) + period) % period
        return hashFloat(wx * 374761393 + wy * 668265263 + seed * 1442695041)
    }

    private fun smoothValueNoise(px: Float, py: Float, cellSize: Int, gridPeriod: Int, seed: Int): Float {
        val gx = px / cellSize
        val gy = py / cellSize
        val x0 = floor(gx).toInt()
        val y0 = floor(gy).toInt()
        val fx = gx - x0
        val fy = gy - y0
        val sx = fx * fx * (3f - 2f * fx)
        val sy = fy * fy * (3f - 2f * fy)

        val n00 = periodicNoise(x0, y0, gridPeriod, seed)
        val n10 = periodicNoise(x0 + 1, y0, gridPeriod, seed)
        val n01 = periodicNoise(x0, y0 + 1, gridPeriod, seed)
        val n11 = periodicNoise(x0 + 1, y0 + 1, gridPeriod, seed)

        val nx0 = n00 + (n10 - n00) * sx
        val nx1 = n01 + (n11 - n01) * sx
        return nx0 + (nx1 - nx0) * sy
    }

    /**
     * Synthesizes a seamless tileable cold-press paper-tooth alpha mask (white RGB + gritty tooth alpha)
     * so graphite catches raised paper peaks and skips deep valleys just like real pencil on paper.
     */
    private fun generatePaperGrainBitmap(
        size: Int,
        coarseSeed: Int,
        contrastPower: Float,
        minTooth: Int,
    ): Bitmap {
        val pixels = IntArray(size * size)
        val coarseGrid = (size / 16).coerceAtLeast(2)
        val medGrid = (size / 4).coerceAtLeast(4)
        val fineGrid = (size / 2).coerceAtLeast(8)
        for (y in 0 until size) {
            val rowOffset = y * size
            for (x in 0 until size) {
                val coarse = smoothValueNoise(x.toFloat(), y.toFloat(), 16, coarseGrid, coarseSeed)
                val medium = smoothValueNoise(x.toFloat(), y.toFloat(), 4, medGrid, coarseSeed + 101)
                val fine = smoothValueNoise(x.toFloat(), y.toFloat(), 2, fineGrid, coarseSeed + 307)
                val micro = periodicNoise(x, y, size, coarseSeed + 719)
                // Cold-press tooth combines strong medium paper dimples + crisp micro mineral sparkle
                val combined = (coarse * 0.18f + medium * 0.42f + fine * 0.24f + micro * 0.16f).coerceIn(0f, 1f)
                // Carve authentic paper valleys where graphite skips lightly
                val shaped = if (combined < 0.26f) {
                    (combined / 0.26f).pow(2.2f) * 0.22f
                } else {
                    (0.22f + ((combined - 0.26f) / 0.74f).pow(contrastPower) * 0.78f)
                }.coerceIn(0f, 1f)
                val alpha = (minTooth + shaped * (255 - minTooth)).roundToInt().coerceIn(minTooth, 255)
                pixels[rowOffset + x] = (alpha shl 24) or 0x00FFFFFF
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}
