package com.fossnotes.engine.canvas

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.engine.ink.BrushDynamics
import com.fossnotes.engine.ink.BrushDynamicsParams
import com.fossnotes.engine.ink.StrokeMaskEngine
import kotlin.math.hypot

/**
 * Hardware-accelerated variable-width ribbon stroke renderer for FossNotes brushes.
 *
 * Renders Fountain, Calligraphy (true angled chisel nib), Ballpoint, and Pencil strokes with
 * exact per-sample pressure sensitivity, ink flow wetness & opacity, real-time smoothness,
 * and solid/dashed/dotted line styles — identical between wet preview and committed dry pages.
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

    fun shouldRenderDynamically(raw: RawStrokeData): Boolean {
        if (raw.brushFamilyId == RawStrokeData.BRUSH_HIGHLIGHTER ||
            raw.brushFamilyId == RawStrokeData.BRUSH_HIGHLIGHTER_ROUND ||
            raw.brushFamilyId == RawStrokeData.BRUSH_RAINBOW_PENCIL
        ) {
            return false
        }
        return BrushDynamics.supportsDynamicRendering(raw.brushFamilyId) || raw.behaviorParams.isNotEmpty()
    }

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
        val appliesInkFlow = BrushDynamics.appliesInkFlow(brushFamilyId)
        val isCalligraphy = brushFamilyId == RawStrokeData.BRUSH_CALLIGRAPHY
        val isPencil = brushFamilyId == RawStrokeData.BRUSH_PENCIL
        val finalColor = BrushDynamics.computeInkFlowColor(
            colorArgb = colorArgb,
            inkFlow = params.inkFlow,
            appliesInkFlow = appliesInkFlow,
            isPencil = isPencil,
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

        // Build closed variable-width ribbon outline (left flank forward, right flank backward) + rounded end caps
        val leftX = FloatArray(n)
        val leftY = FloatArray(n)
        val rightX = FloatArray(n)
        val rightY = FloatArray(n)

        var lastNx = 0f
        var lastNy = 1f
        for (i in 0 until n) {
            val prev = points[(i - 1).coerceAtLeast(0)]
            val next = points[(i + 1).coerceAtMost(n - 1)]
            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val len = hypot(tx.toDouble(), ty.toDouble()).toFloat()
            val nx: Float
            val ny: Float
            if (len > 1e-4f) {
                nx = -ty / len
                ny = tx / len
                lastNx = nx
                lastNy = ny
            } else {
                nx = lastNx
                ny = lastNy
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
        ribbon.lineTo(rightX[n - 1], rightY[n - 1])
        for (i in n - 2 downTo 1) {
            val mx = (rightX[i] + rightX[i - 1]) * 0.5f
            val my = (rightY[i] + rightY[i - 1]) * 0.5f
            ribbon.quadTo(rightX[i], rightY[i], mx, my)
        }
        ribbon.lineTo(rightX[0], rightY[0])
        ribbon.close()

        canvas.drawPath(ribbon, fillPaint)
        // Smooth round start/end caps (and subtle joint fill on sharp bends)
        canvas.drawCircle(points[0].x, points[0].y, radii[0], fillPaint)
        canvas.drawCircle(points[n - 1].x, points[n - 1].y, radii[n - 1], fillPaint)
    }
}
