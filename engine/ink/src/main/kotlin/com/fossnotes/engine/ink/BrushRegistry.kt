package com.fossnotes.engine.ink

import android.content.Context
import android.graphics.Color
import androidx.ink.brush.Brush
import androidx.ink.brush.StockBrushes
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.ink.notein.NoteinBrushFamilyIds
import com.fossnotes.engine.ink.notein.NoteinBrushFamilyLoader

/**
 * Jetpack Ink 1.0.0 brush registry mapping FossNotes [ToolKind] presets and tool modifiers
 * (Calligraphy, Rainbow Pencil, Flat/Round Highlighter, Solid/Dashed/Dotted line styles)
 * to procedural stock & bundled Notein brush families.
 */
object BrushRegistry {

    @Volatile
    private var noteinLoader: NoteinBrushFamilyLoader? = null

    fun init(context: Context) {
        if (noteinLoader == null) {
            synchronized(this) {
                if (noteinLoader == null) {
                    noteinLoader = NoteinBrushFamilyLoader(context.applicationContext)
                }
            }
        }
    }

    fun brushFamilyIdFor(
        toolKind: ToolKind,
        lineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
        pencilMode: PencilMode = PencilMode.PENCIL,
        highlighterTipStyle: HighlighterTipStyle = HighlighterTipStyle.FLAT,
    ): String {
        if (toolKind != ToolKind.HIGHLIGHTER && lineStyle != StrokeLineStyle.SOLID) {
            return RawStrokeData.BRUSH_DASHED
        }
        return when (toolKind) {
            ToolKind.FOUNTAIN -> RawStrokeData.BRUSH_FOUNTAIN
            ToolKind.CALLIGRAPHY -> RawStrokeData.BRUSH_CALLIGRAPHY
            ToolKind.BALLPOINT -> RawStrokeData.BRUSH_BALLPOINT
            ToolKind.PENCIL -> if (pencilMode == PencilMode.RAINBOW) {
                RawStrokeData.BRUSH_RAINBOW_PENCIL
            } else {
                RawStrokeData.BRUSH_PENCIL
            }
            ToolKind.HIGHLIGHTER -> if (highlighterTipStyle == HighlighterTipStyle.ROUND) {
                "fossnotes-highlighter-round-v1"
            } else {
                RawStrokeData.BRUSH_HIGHLIGHTER
            }
            ToolKind.DASHED -> RawStrokeData.BRUSH_DASHED
            else -> RawStrokeData.BRUSH_FOUNTAIN
        }
    }

    fun createBrush(
        toolKind: ToolKind,
        colorArgb: Int,
        size: Float,
        epsilon: Float = 0.1f,
        lineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
        pencilMode: PencilMode = PencilMode.PENCIL,
        highlighterTipStyle: HighlighterTipStyle = HighlighterTipStyle.FLAT,
    ): Brush {
        val familyId = brushFamilyIdFor(toolKind, lineStyle, pencilMode, highlighterTipStyle)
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
            RawStrokeData.BRUSH_CALLIGRAPHY -> Brush.createWithColorIntArgb(
                family = StockBrushes.pressurePen(),
                colorIntArgb = colorArgb,
                size = (safeSize * 1.15f).coerceAtLeast(0.8f),
                epsilon = safeEps,
            )
            RawStrokeData.BRUSH_PENCIL -> {
                val customFamily = runCatching {
                    noteinLoader?.getBrushFamily(NoteinBrushFamilyIds.INK_PENCIL_BRUSH_FAMILY_ID_V2)
                }.getOrNull()
                if (customFamily != null) {
                    Brush.createWithColorIntArgb(
                        family = customFamily,
                        colorIntArgb = colorArgb,
                        size = safeSize,
                        epsilon = safeEps,
                    )
                } else {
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
            }
            RawStrokeData.BRUSH_RAINBOW_PENCIL -> {
                val customFamily = runCatching {
                    noteinLoader?.getBrushFamily(NoteinBrushFamilyIds.INK_RAINBOW_BRUSH_FAMILY_ID_V2)
                }.getOrNull()
                val rainbowFallbackColor = if (customFamily != null) colorArgb else 0xFFFF6D00.toInt()
                Brush.createWithColorIntArgb(
                    family = customFamily ?: StockBrushes.pressurePen(),
                    colorIntArgb = rainbowFallbackColor,
                    size = safeSize,
                    epsilon = safeEps,
                )
            }
            RawStrokeData.BRUSH_HIGHLIGHTER -> Brush.createWithColorIntArgb(
                family = StockBrushes.highlighter(),
                colorIntArgb = colorArgb,
                size = safeSize.coerceAtLeast(6f),
                epsilon = safeEps,
            )
            "fossnotes-highlighter-round-v1" -> {
                val translucent = Color.argb(
                    ((Color.alpha(colorArgb).takeIf { it < 200 } ?: 110)).coerceIn(50, 140),
                    Color.red(colorArgb),
                    Color.green(colorArgb),
                    Color.blue(colorArgb),
                )
                Brush.createWithColorIntArgb(
                    family = StockBrushes.marker(),
                    colorIntArgb = translucent,
                    size = safeSize.coerceAtLeast(6f),
                    epsilon = safeEps,
                )
            }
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
