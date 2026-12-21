package com.fossnotes.engine.ink

import com.google.common.truth.Truth.assertThat
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.StrokeToolType
import org.junit.Test

class InkStrokeProtoCodecTest {

    @Test
    fun encodeDecode_roundTripsAllFields() {
        val original = RawStrokeData(
            id = "stroke-42",
            pageId = "page-1",
            layerId = "layer-1",
            creationTimeMs = 1_700_000_000_000L,
            brushFamilyId = RawStrokeData.BRUSH_FOUNTAIN,
            brushSize = 5.5f,
            brushColorArgb = 0xFF1565C0.toInt(),
            brushEpsilon = 0.08f,
            toolType = StrokeToolType.STYLUS,
            strokeUnitLengthCm = 0.026f,
            points = listOf(
                StrokeSamplePoint(10f, 20f, 0L, 0.3f, 0.1f, 1.2f),
                StrokeSamplePoint(50f, 60f, 16L, 0.7f, 0.2f, 1.3f),
                StrokeSamplePoint(90f, 80f, 32L, 0.5f, 0.15f, 1.25f),
            ),
            transform = DisplayTransform.IDENTITY.translated(12f, -4f).scaled(1.5f),
            masks = listOf(StrokeMask.clamped(0.25f, 0.5f)),
            behaviorParams = mapOf("stability" to 0.6f),
        )

        val encoded = InkStrokeProtoCodec.encode(original)
        val decoded = InkStrokeProtoCodec.decode("page-1", encoded)

        assertThat(decoded.id).isEqualTo(original.id)
        assertThat(decoded.layerId).isEqualTo(original.layerId)
        assertThat(decoded.creationTimeMs).isEqualTo(original.creationTimeMs)
        assertThat(decoded.brushFamilyId).isEqualTo(original.brushFamilyId)
        assertThat(decoded.brushSize).isWithin(1e-4f).of(original.brushSize)
        assertThat(decoded.brushColorArgb).isEqualTo(original.brushColorArgb)
        assertThat(decoded.toolType).isEqualTo(StrokeToolType.STYLUS)
        assertThat(decoded.points).hasSize(3)
        assertThat(decoded.points[1].pressure).isWithin(1e-4f).of(0.7f)
        assertThat(decoded.transform).isEqualTo(original.transform)
        assertThat(decoded.masks).containsExactly(StrokeMask.clamped(0.25f, 0.5f))
        assertThat(decoded.behaviorParams).containsEntry("stability", 0.6f)
    }
}
