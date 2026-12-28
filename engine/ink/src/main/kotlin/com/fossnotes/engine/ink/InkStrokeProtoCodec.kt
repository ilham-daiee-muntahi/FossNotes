package com.fossnotes.engine.ink

import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.StrokeToolType
import com.fossnotes.core.proto.InkStrokeProto
import com.fossnotes.core.proto.InputToolType
import com.fossnotes.core.proto.StrokeMaskProto

/** Pure Kotlin protobuf codec for [RawStrokeData] (safe on JVM unit tests without libink.so). */
object InkStrokeProtoCodec {

    fun encode(stroke: RawStrokeData): ByteArray {
        val builder = InkStrokeProto.newBuilder()
            .setId(stroke.id)
            .setLayerId(stroke.layerId)
            .setCreationTimeMs(stroke.creationTimeMs)
            .setBrushSize(stroke.brushSize)
            .setBrushColorArgb(stroke.brushColorArgb.toLong())
            .setBrushEpsilon(stroke.brushEpsilon)
            .setBrushFamilyId(stroke.brushFamilyId)
            .setToolType(stroke.toolType.toProto())
            .setStrokeUnitLengthCm(stroke.strokeUnitLengthCm)

        for (pt in stroke.points) {
            builder.addInputXy(pt.x)
            builder.addInputXy(pt.y)
            builder.addInputAttrs(pt.elapsedTimeMs.toFloat())
            builder.addInputAttrs(pt.pressure)
            builder.addInputAttrs(pt.tiltRadians)
            builder.addInputAttrs(pt.orientationRadians)
        }

        if (!stroke.transform.isIdentity) {
            for (v in stroke.transform.toMatrix9()) {
                builder.addStrokeToWorld(v)
            }
        }

        for (mask in stroke.masks) {
            builder.addEraserMasks(
                StrokeMaskProto.newBuilder()
                    .setStartNorm(mask.startNorm)
                    .setEndNorm(mask.endNorm)
                    .build(),
            )
        }

        if (stroke.behaviorParams.isNotEmpty()) {
            builder.putAllBehaviorParams(stroke.behaviorParams)
        }
        if (stroke.zOrder != 0L) {
            builder.setZOrder(stroke.zOrder)
        }

        return builder.build().toByteArray()
    }

    fun decode(pageId: String, bytes: ByteArray): RawStrokeData {
        val proto = InkStrokeProto.parseFrom(bytes)
        val pointCount = proto.inputXyCount / 2
        val points = ArrayList<StrokeSamplePoint>(pointCount)
        for (i in 0 until pointCount) {
            val xyBase = i * 2
            val attrBase = i * 4
            val elapsed = if (attrBase < proto.inputAttrsCount) proto.getInputAttrs(attrBase).toLong() else 0L
            val pressure = if (attrBase + 1 < proto.inputAttrsCount) proto.getInputAttrs(attrBase + 1) else 0.5f
            val tilt = if (attrBase + 2 < proto.inputAttrsCount) proto.getInputAttrs(attrBase + 2) else 0f
            val orient = if (attrBase + 3 < proto.inputAttrsCount) proto.getInputAttrs(attrBase + 3) else 0f
            points.add(
                StrokeSamplePoint(
                    x = proto.getInputXy(xyBase),
                    y = proto.getInputXy(xyBase + 1),
                    elapsedTimeMs = elapsed,
                    pressure = pressure,
                    tiltRadians = tilt,
                    orientationRadians = orient,
                ),
            )
        }

        val transform = if (proto.strokeToWorldCount >= 9) {
            val mat = FloatArray(9) { idx -> proto.getStrokeToWorld(idx) }
            DisplayTransform.fromMatrix9(mat)
        } else {
            DisplayTransform.IDENTITY
        }

        val masks = proto.eraserMasksList.map {
            StrokeMask.clamped(it.startNorm, it.endNorm)
        }

        return RawStrokeData(
            id = proto.id,
            pageId = pageId,
            layerId = proto.layerId,
            creationTimeMs = proto.creationTimeMs,
            brushFamilyId = proto.brushFamilyId,
            brushSize = proto.brushSize,
            brushColorArgb = proto.brushColorArgb.toInt(),
            brushEpsilon = proto.brushEpsilon.takeIf { it > 0f } ?: 0.1f,
            toolType = proto.toolType.toModel(),
            strokeUnitLengthCm = proto.strokeUnitLengthCm,
            points = points,
            transform = transform,
            masks = masks,
            behaviorParams = proto.behaviorParamsMap,
            zOrder = proto.zOrder,
        )
    }

    private fun StrokeToolType.toProto(): InputToolType = when (this) {
        StrokeToolType.UNKNOWN -> InputToolType.TOOL_UNKNOWN
        StrokeToolType.STYLUS -> InputToolType.TOOL_STYLUS
        StrokeToolType.TOUCH -> InputToolType.TOOL_TOUCH
        StrokeToolType.MOUSE -> InputToolType.TOOL_MOUSE
    }

    private fun InputToolType.toModel(): StrokeToolType = when (this) {
        InputToolType.TOOL_STYLUS -> StrokeToolType.STYLUS
        InputToolType.TOOL_TOUCH -> StrokeToolType.TOUCH
        InputToolType.TOOL_MOUSE -> StrokeToolType.MOUSE
        else -> StrokeToolType.UNKNOWN
    }
}
