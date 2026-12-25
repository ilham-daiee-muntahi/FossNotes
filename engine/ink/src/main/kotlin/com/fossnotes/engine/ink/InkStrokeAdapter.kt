package com.fossnotes.engine.ink

import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.StrokeToolType
import java.util.UUID
import kotlin.math.abs

/**
 * Android JNI adapter translating between Jetpack Ink [Stroke] objects and pure Kotlin
 * [RawStrokeData] models. Kept out of JVM unit tests where `libink.so` is unavailable.
 */
object InkStrokeAdapter {

    fun toRawStrokeData(
        stroke: Stroke,
        pageId: String,
        layerId: String,
        brushFamilyId: String,
        id: String = UUID.randomUUID().toString(),
        creationTimeMs: Long = System.currentTimeMillis(),
        transform: DisplayTransform = DisplayTransform.IDENTITY,
    ): RawStrokeData {
        val batch = stroke.inputs
        val scratch = StrokeInput()
        val points = ArrayList<StrokeSamplePoint>(batch.size)
        var detectedTool = StrokeToolType.UNKNOWN
        for (i in 0 until batch.size) {
            batch.populate(i, scratch)
            if (i == 0) detectedTool = scratch.toolType.toModel()
            points.add(
                StrokeSamplePoint(
                    x = scratch.x,
                    y = scratch.y,
                    elapsedTimeMs = scratch.elapsedTimeMillis,
                    pressure = scratch.pressure,
                    tiltRadians = scratch.tiltRadians,
                    orientationRadians = scratch.orientationRadians,
                ),
            )
        }
        return RawStrokeData(
            id = id,
            pageId = pageId,
            layerId = layerId,
            creationTimeMs = creationTimeMs,
            brushFamilyId = brushFamilyId,
            brushSize = stroke.brush.size,
            brushColorArgb = stroke.brush.colorIntArgb,
            brushEpsilon = stroke.brush.epsilon,
            toolType = detectedTool,
            strokeUnitLengthCm = batch.getStrokeUnitLengthCm(),
            points = points,
            transform = transform,
        )
    }

    fun buildRenderableStrokes(
        raw: RawStrokeData,
        overrideColorArgb: Int? = null,
    ): List<Stroke> {
        val subPolylines = StrokeMaskEngine.extractVisibleSubStrokes(raw)
        if (subPolylines.isEmpty()) return emptyList()
        val brush = BrushRegistry.createBrushByFamilyId(
            brushFamilyId = raw.brushFamilyId,
            colorArgb = overrideColorArgb ?: raw.brushColorArgb,
            size = raw.brushSize,
            epsilon = raw.brushEpsilon,
        )
        val inkTool = raw.toolType.toInk()
        val unitLengthCm = if (raw.strokeUnitLengthCm.isFinite() && raw.strokeUnitLengthCm > 0f) {
            raw.strokeUnitLengthCm
        } else {
            StrokeInput.NO_STROKE_UNIT_LENGTH
        }
        val result = ArrayList<Stroke>(subPolylines.size)
        for (poly in subPolylines) {
            if (poly.isEmpty()) continue
            val built = buildSingleStroke(poly, brush, inkTool, unitLengthCm)
            if (built != null) result.add(built)
        }
        return result
    }

    private fun buildSingleStroke(
        poly: List<StrokeSamplePoint>,
        brush: androidx.ink.brush.Brush,
        inkTool: InputToolType,
        unitLengthCm: Float,
    ): Stroke? {
        val baseTime = poly.first().elapsedTimeMs
        val batch = MutableStrokeInputBatch()
        var lastTime = -1L
        var lastX = Float.NaN
        var lastY = Float.NaN

        for (pt in poly) {
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            val rawRelTime = (pt.elapsedTimeMs - baseTime).coerceAtLeast(0L)
            // Skip exact duplicate (x, y, t) points which Jetpack Ink rejects on split sub-strokes
            if (lastTime >= 0L && abs(pt.x - lastX) < 1e-4f && abs(pt.y - lastY) < 1e-4f && rawRelTime <= lastTime) {
                continue
            }
            val safeTime = if (lastTime < 0L) 0L else maxOf(rawRelTime, lastTime)
            val safePressure = if (pt.pressure < 0f || !pt.pressure.isFinite()) {
                StrokeInput.NO_PRESSURE
            } else {
                pt.pressure.coerceIn(0f, 1f)
            }
            val safeTilt = if (pt.tiltRadians < 0f || !pt.tiltRadians.isFinite()) {
                StrokeInput.NO_TILT
            } else {
                pt.tiltRadians.coerceIn(0f, (Math.PI * 0.5).toFloat())
            }
            val twoPi = (Math.PI * 2.0).toFloat()
            val safeOrientation = if (pt.orientationRadians < 0f || !pt.orientationRadians.isFinite()) {
                StrokeInput.NO_ORIENTATION
            } else {
                ((pt.orientationRadians % twoPi) + twoPi) % twoPi
            }
            val added = runCatching {
                batch.add(
                    type = inkTool,
                    x = pt.x,
                    y = pt.y,
                    elapsedTimeMillis = safeTime,
                    strokeUnitLengthCm = unitLengthCm,
                    pressure = safePressure,
                    tiltRadians = safeTilt,
                    orientationRadians = safeOrientation,
                )
            }.isSuccess
            if (added) {
                lastTime = safeTime
                lastX = pt.x
                lastY = pt.y
            }
        }
        if (batch.isEmpty()) return null
        return runCatching { Stroke(brush = brush, inputs = batch) }.getOrNull()
            ?: runCatching {
                // Retry preserving stylus tool type & pressure, dropping only tilt/orientation
                val pressureSafe = MutableStrokeInputBatch()
                var t = 0L
                for (pt in poly) {
                    if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                    val p = if (pt.pressure < 0f || !pt.pressure.isFinite()) 0.5f else pt.pressure.coerceIn(0.01f, 1f)
                    runCatching {
                        pressureSafe.add(
                            type = inkTool,
                            x = pt.x,
                            y = pt.y,
                            elapsedTimeMillis = t,
                            pressure = p,
                        )
                    }
                    t += 4L
                }
                if (pressureSafe.isEmpty()) null else Stroke(brush = brush, inputs = pressureSafe)
            }.getOrNull()
            ?: runCatching {
                // Ultimate fallback without stylus metadata
                val fallback = MutableStrokeInputBatch()
                var t = 0L
                for (pt in poly) {
                    if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                    runCatching {
                        fallback.add(
                            type = InputToolType.UNKNOWN,
                            x = pt.x,
                            y = pt.y,
                            elapsedTimeMillis = t,
                        )
                    }
                    t += 4L
                }
                if (fallback.isEmpty()) null else Stroke(brush = brush, inputs = fallback)
            }.getOrNull()
    }

    private fun InputToolType.toModel(): StrokeToolType = when (this) {
        InputToolType.STYLUS -> StrokeToolType.STYLUS
        InputToolType.TOUCH -> StrokeToolType.TOUCH
        InputToolType.MOUSE -> StrokeToolType.MOUSE
        else -> StrokeToolType.UNKNOWN
    }

    private fun StrokeToolType.toInk(): InputToolType = when (this) {
        StrokeToolType.STYLUS -> InputToolType.STYLUS
        StrokeToolType.TOUCH -> InputToolType.TOUCH
        StrokeToolType.MOUSE -> InputToolType.MOUSE
        StrokeToolType.UNKNOWN -> InputToolType.UNKNOWN
    }
}
