package com.fossnotes.engine.ink

import android.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.ToolKind

/**
 * Clean-room Jetpack Ink 1.0.0 brush registry mapping FossNotes [ToolKind] presets
 * to stock procedural brush families.
 */
object BrushRegistry {

    fun brushFamilyIdFor(toolKind: ToolKind): String = when (toolKind) {
        ToolKind.FOUNTAIN -> RawStrokeData.BRUSH_FOUNTAIN
        ToolKind.BALLPOINT -> RawStrokeData.BRUSH_BALLPOINT
        ToolKind.PENCIL -> RawStrokeData.BRUSH_PENCIL
        ToolKind.HIGHLIGHTER -> RawStrokeData.BRUSH_HIGHLIGHTER
        ToolKind.DASHED -> RawStrokeData.BRUSH_DASHED
        else -> RawStrokeData.BRUSH_FOUNTAIN
    }

    fun createBrush(
        toolKind: ToolKind,
        colorArgb: Int,
        size: Float,
        epsilon: Float = 0.1f,
    ): Brush {
        val familyId = brushFamilyIdFor(toolKind)
        return createBrushByFamilyId(familyId, colorArgb, size, epsilon)
    }

    fun createBrushByFamilyId(
        brushFamilyId: String,
        colorArgb: Int,
        size: Float,
        epsilon: Float = 0.1f,
    ): Brush {
        val safeSize = size.coerceAtLeast(0.5f)
        val safeEps = epsilon.coerceAtLeast(0.01f)
        return when (brushFamilyId) {
            RawStrokeData.BRUSH_BALLPOINT -> Brush.createWithColorIntArgb(
                family = StockBrushes.marker(),
                colorIntArgb = colorArgb,
                size = safeSize,
                epsilon = safeEps,
            )
            RawStrokeData.BRUSH_PENCIL -> {
                val translucent = Color.argb(
                    ((Color.alpha(colorArgb) * 0.72f).toInt()).coerceIn(40, 255),
                    Color.red(colorArgb),
                    Color.green(colorArgb),
                    Color.blue(colorArgb),
                )
                Brush.createWithColorIntArgb(
                    family = StockBrushes.pressurePen(),
                    colorIntArgb = translucent,
                    size = (safeSize * 0.85f).coerceAtLeast(0.5f),
                    epsilon = safeEps,
                )
            }
            RawStrokeData.BRUSH_HIGHLIGHTER -> Brush.createWithColorIntArgb(
                family = StockBrushes.highlighter(),
                colorIntArgb = colorArgb,
                size = safeSize.coerceAtLeast(6f),
                epsilon = safeEps,
            )
            RawStrokeData.BRUSH_DASHED -> Brush.createWithColorIntArgb(
                family = StockBrushes.dashedLine(),
                colorIntArgb = colorArgb,
                size = safeSize,
                epsilon = safeEps,
            )
            else -> Brush.createWithColorIntArgb(
                family = StockBrushes.pressurePen(),
                colorIntArgb = colorArgb,
                size = safeSize,
                epsilon = safeEps,
            )
        }
    }
}
