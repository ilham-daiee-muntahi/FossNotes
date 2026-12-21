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
        val result = ArrayList<Stroke>(subPolylines.size)
        for (poly in subPolylines) {
            if (poly.isEmpty()) continue
            val batch = MutableStrokeInputBatch()
            var lastTime = -1L
            for (pt in poly) {
                val safeTime = if (pt.elapsedTimeMs < lastTime) lastTime else pt.elapsedTimeMs
                lastTime = safeTime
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
                batch.add(
                    type = inkTool,
                    x = pt.x,
                    y = pt.y,
                    elapsedTimeMillis = safeTime,
                    pressure = safePressure,
                    tiltRadians = safeTilt,
                    orientationRadians = safeOrientation,
                )
            }
            if (!batch.isEmpty()) {
                result.add(Stroke(brush = brush, inputs = batch))
            }
        }
        return result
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
