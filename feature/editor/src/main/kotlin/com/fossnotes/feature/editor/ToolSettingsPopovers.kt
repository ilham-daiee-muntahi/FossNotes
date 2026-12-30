package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.StrokeToolType
import com.fossnotes.engine.canvas.DynamicStrokeRenderer
import com.fossnotes.engine.ink.BrushDynamics
import com.fossnotes.engine.ink.BrushDynamicsParams
import com.fossnotes.engine.ink.BrushRegistry
import com.fossnotes.engine.ink.RealTimeStrokeStabilizer
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.LaserMode
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.ToolKind
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class ToolPopoverCallbacks(
    val onSelectColor: (Int) -> Unit,
    val onSelectWidth: (Float) -> Unit,
    val onSetStrokeLineStyle: (StrokeLineStyle) -> Unit,
    val onSetFountainPressure: (Float) -> Unit,
    val onSetFountainInkFlow: (Float) -> Unit,
    val onSetStrokeStability: (Float) -> Unit,
    val onSetCalligraphyNibAngle: (Float) -> Unit,
    val onSetCalligraphyNibWidth: (Float) -> Unit,
    val onSetPencilMode: (PencilMode) -> Unit,
    val onSetHighlighterTipStyle: (HighlighterTipStyle) -> Unit,
    val onToggleHighlighterStraightLine: () -> Unit,
    val onToggleAutoShapeRecognition: () -> Unit,
    val onSetEraserMode: (EraserMode) -> Unit,
    val onSetEraserRadius: (Float) -> Unit,
    val onToggleEraseHighlighterOnly: () -> Unit,
    val onToggleEraseTapeOnly: () -> Unit,
    val onToggleHoldToErase: () -> Unit,
    val onSetHoldToEraseSensitivity: (Float) -> Unit,
    val onToggleScribbleToErase: () -> Unit,
    val onClearCurrentPage: () -> Unit,
    val onSetLassoMode: (LassoMode) -> Unit,
    val onToggleLassoIncludeShapes: () -> Unit,
    val onToggleLassoIncludeTextBoxes: () -> Unit,
    val onToggleLassoIncludeImages: () -> Unit,
    val onSelectShapeKind: (ShapeKind) -> Unit,
    val onSetShapeLineStyle: (StrokeLineStyle) -> Unit,
    val onToggleShapeFillEnabled: () -> Unit,
    val onSetShapeStrokeWidth: (Float) -> Unit,
    val onToggleFavoriteTool: (ToolKind) -> Unit,
    val onPinFavoriteBrushPreset: () -> Unit = {},
    val onSaveCustomColor: (Int) -> Unit = {},
    val onRemoveCustomColor: (Int) -> Unit = {},
    val onSetLaserMode: (LaserMode) -> Unit = {},
    val onSetLaserColor: (Int) -> Unit = {},
    val onSetLaserFadeSeconds: (Float) -> Unit = {},
    val onSetStudyTapeColor: (Int) -> Unit = {},
    val onSelectQuickColor: (Int) -> Unit = onSelectColor,
    val onUpdateQuickColorSlot: (isHighlighter: Boolean, slotIndex: Int, colorArgb: Int, currentSlots: List<Int>) -> Unit = { _, _, _, _ -> },
    val onResetQuickColors: (isHighlighter: Boolean) -> Unit = {},
    val onEditQuickColorSlot: ((isHighlighter: Boolean, slotIndex: Int) -> Unit)? = null,
    val onToggleEraserAutoReturn: () -> Unit = {},
)

private val LaserNeonColors = listOf(
    0xFFFF1744.toInt(), // Neon Crimson
    0xFF00B0FF.toInt(), // Electric Cyan/Blue
    0xFF00E676.toInt(), // Neon Green
    0xFFFFC400.toInt(), // Vivid Amber
    0xFFD500F9.toInt(), // Neon Magenta
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolSettingsPopover(
    state: EditorUiState,
    callbacks: ToolPopoverCallbacks,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val tool = state.activeTool
    val settings = state.settings
    val preset = state.activePreset
    val isPinnedInkPreset = tool.isInkTool && state.favoritePresets.any { fav ->
        fav.toolKind == tool &&
            fav.colorArgb == (preset?.activeColorArgb ?: 0) &&
            kotlin.math.abs(fav.strokeWidth - (preset?.activeWidth ?: 4f)) < 0.25f
    }
    val isFav = isPinnedInkPreset || tool.name in settings.favoriteToolNames
    val activeColor = Color(preset?.activeColorArgb ?: 0xFFE5E7EB.toInt())

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfacePopover,
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 12.dp,
        modifier = modifier
            .width(300.dp)
            .heightIn(max = 540.dp),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header with Tool Name + Favorite Star (pins brush preset to Quick Favorites bar for ink tools)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = tr(tool.displayName),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                IconButton(
                    onClick = {
                        if (tool.isInkTool) {
                            callbacks.onPinFavoriteBrushPreset()
                        } else {
                            callbacks.onToggleFavoriteTool(tool)
                        }
                    },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (tool.isInkTool) "Pin brush preset" else "Favorite tool",
                        tint = if (isFav) Color(0xFFFFC107) else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            when (tool) {
                ToolKind.FOUNTAIN -> {
                    val widthVal = (preset?.activeWidth ?: 4f)
                    val displayMm = (widthVal / 8f).coerceIn(0.1f, 10f)
                    LiveStylusTestStrip(
                        toolKind = ToolKind.FOUNTAIN,
                        colorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        brushSize = widthVal,
                        pressureSensitivity = settings.fountainPressureSensitivity,
                        inkFlow = settings.fountainInkFlow,
                        stability = settings.strokeStability,
                        nibAngleDeg = settings.calligraphyNibAngleDeg,
                        nibWidthRatio = settings.calligraphyNibWidthRatio,
                        lineStyle = settings.strokeLineStyle,
                    )
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = widthVal.coerceIn(0.8f, 32f),
                        range = 0.8f..32f,
                        onValueChange = callbacks.onSelectWidth,
                    )
                    PopoverSliderRow(
                        label = "Pressure Sensitivity",
                        valueText = "${(settings.fountainPressureSensitivity * 100).roundToInt()}%",
                        value = settings.fountainPressureSensitivity,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainPressure,
                    )
                    PopoverSliderRow(
                        label = "Ink Flow",
                        valueText = "${(settings.fountainInkFlow * 100).roundToInt()}%",
                        value = settings.fountainInkFlow,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainInkFlow,
                    )
                    PopoverSliderRow(
                        label = "Stability",
                        valueText = "${(settings.strokeStability * 100).roundToInt()}%",
                        value = settings.strokeStability,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetStrokeStability,
                    )
                    LineStyleWaveSelector(
                        selected = settings.strokeLineStyle,
                        onSelect = callbacks.onSetStrokeLineStyle,
                    )
                    PopoverToggleRow(
                        label = "Auto Shape Recognition",
                        checked = settings.autoShapeRecognition,
                        onCheckedChange = { callbacks.onToggleAutoShapeRecognition() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.PEN_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }

                ToolKind.CALLIGRAPHY -> {
                    val widthVal = (preset?.activeWidth ?: 8f)
                    val displayMm = (widthVal / 5.3f).coerceIn(0.2f, 10f)
                    // Interactive Live Calligraphy Stylus Test Pad
                    LiveStylusTestStrip(
                        toolKind = ToolKind.CALLIGRAPHY,
                        colorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        brushSize = widthVal,
                        pressureSensitivity = settings.fountainPressureSensitivity,
                        inkFlow = settings.fountainInkFlow,
                        stability = settings.strokeStability,
                        nibAngleDeg = settings.calligraphyNibAngleDeg,
                        nibWidthRatio = settings.calligraphyNibWidthRatio,
                        lineStyle = settings.strokeLineStyle,
                    )
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = widthVal.coerceIn(1.2f, 36f),
                        range = 1.2f..36f,
                        onValueChange = callbacks.onSelectWidth,
                    )
                    PopoverSliderRow(
                        label = "Pressure Sensitivity",
                        valueText = "${(settings.fountainPressureSensitivity * 100).roundToInt()}%",
                        value = settings.fountainPressureSensitivity,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainPressure,
                    )
                    PopoverSliderRow(
                        label = "Ink Flow",
                        valueText = "${(settings.fountainInkFlow * 100).roundToInt()}%",
                        value = settings.fountainInkFlow,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainInkFlow,
                    )
                    PopoverSliderRow(
                        label = "Nib Angle",
                        valueText = "${settings.calligraphyNibAngleDeg.roundToInt()}°",
                        value = settings.calligraphyNibAngleDeg,
                        range = -90f..90f,
                        onValueChange = callbacks.onSetCalligraphyNibAngle,
                    )
                    PopoverSliderRow(
                        label = "Nib Width",
                        valueText = "${(settings.calligraphyNibWidthRatio * 100).roundToInt()}%",
                        value = settings.calligraphyNibWidthRatio,
                        range = 0.1f..1.0f,
                        onValueChange = callbacks.onSetCalligraphyNibWidth,
                    )
                    PopoverSliderRow(
                        label = "Stability",
                        valueText = "${(settings.strokeStability * 100).roundToInt()}%",
                        value = settings.strokeStability,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetStrokeStability,
                    )
                    LineStyleWaveSelector(
                        selected = settings.strokeLineStyle,
                        onSelect = callbacks.onSetStrokeLineStyle,
                    )
                    PopoverToggleRow(
                        label = "Auto Shape Recognition",
                        checked = settings.autoShapeRecognition,
                        onCheckedChange = { callbacks.onToggleAutoShapeRecognition() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.PEN_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }

                ToolKind.BALLPOINT -> {
                    val widthVal = (preset?.activeWidth ?: 2.4f)
                    val displayMm = (widthVal / 12f).coerceIn(0.1f, 6f)
                    LiveStylusTestStrip(
                        toolKind = ToolKind.BALLPOINT,
                        colorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        brushSize = widthVal,
                        pressureSensitivity = settings.fountainPressureSensitivity,
                        inkFlow = settings.fountainInkFlow,
                        stability = settings.strokeStability,
                        nibAngleDeg = settings.calligraphyNibAngleDeg,
                        nibWidthRatio = settings.calligraphyNibWidthRatio,
                        lineStyle = settings.strokeLineStyle,
                    )
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = widthVal.coerceIn(1f, 24f),
                        range = 1f..24f,
                        onValueChange = callbacks.onSelectWidth,
                    )
                    PopoverSliderRow(
                        label = "Pressure Sensitivity",
                        valueText = "${(settings.fountainPressureSensitivity * 100).roundToInt()}%",
                        value = settings.fountainPressureSensitivity,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainPressure,
                    )
                    PopoverSliderRow(
                        label = "Stability",
                        valueText = "${(settings.strokeStability * 100).roundToInt()}%",
                        value = settings.strokeStability,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetStrokeStability,
                    )
                    LineStyleWaveSelector(
                        selected = settings.strokeLineStyle,
                        onSelect = callbacks.onSetStrokeLineStyle,
                    )
                    PopoverToggleRow(
                        label = "Auto Shape Recognition",
                        checked = settings.autoShapeRecognition,
                        onCheckedChange = { callbacks.onToggleAutoShapeRecognition() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.PEN_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }

                ToolKind.PENCIL -> {
                    val widthVal = (preset?.activeWidth ?: 2.4f)
                    val displayMm = (widthVal / 12f).coerceIn(0.1f, 6f)
                    LiveStylusTestStrip(
                        toolKind = ToolKind.PENCIL,
                        colorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        brushSize = widthVal,
                        pressureSensitivity = settings.fountainPressureSensitivity,
                        inkFlow = settings.fountainInkFlow,
                        stability = settings.strokeStability,
                        nibAngleDeg = settings.calligraphyNibAngleDeg,
                        nibWidthRatio = settings.calligraphyNibWidthRatio,
                        lineStyle = settings.strokeLineStyle,
                    )
                    PopoverSegmentedTabs(
                        options = PencilMode.entries.map { it.displayName },
                        selectedIndex = PencilMode.entries.indexOf(settings.pencilMode).coerceAtLeast(0),
                        onSelect = { callbacks.onSetPencilMode(PencilMode.entries[it]) },
                    )
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = widthVal.coerceIn(1f, 24f),
                        range = 1f..24f,
                        onValueChange = callbacks.onSelectWidth,
                    )
                    PopoverSliderRow(
                        label = "Pressure Sensitivity",
                        valueText = "${(settings.fountainPressureSensitivity * 100).roundToInt()}%",
                        value = settings.fountainPressureSensitivity,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetFountainPressure,
                    )
                    PopoverSliderRow(
                        label = "Stability",
                        valueText = "${(settings.strokeStability * 100).roundToInt()}%",
                        value = settings.strokeStability,
                        range = 0f..1f,
                        onValueChange = callbacks.onSetStrokeStability,
                    )
                    LineStyleWaveSelector(
                        selected = settings.strokeLineStyle,
                        onSelect = callbacks.onSetStrokeLineStyle,
                    )
                    PopoverToggleRow(
                        label = "Auto Shape Recognition",
                        checked = settings.autoShapeRecognition,
                        onCheckedChange = { callbacks.onToggleAutoShapeRecognition() },
                    )
                    if (settings.pencilMode == PencilMode.PENCIL) {
                        HorizontalDivider(color = colors.popoverDivider)
                        UnifiedColorOpacityPicker(
                            presetColors = InkColorPalette.PEN_COLORS,
                            selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                            customColors = settings.customPaletteColors,
                            onSelectColor = callbacks.onSelectColor,
                            onSaveCustomColor = callbacks.onSaveCustomColor,
                            onRemoveCustomColor = callbacks.onRemoveCustomColor,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFFFF5252),
                                            Color(0xFFFFCA28),
                                            Color(0xFF66BB6A),
                                            Color(0xFF42A5F5),
                                            Color(0xFFAB47BC),
                                        ),
                                    ),
                                ),
                        )
                    }
                }

                ToolKind.HIGHLIGHTER -> {
                    val widthVal = (preset?.activeWidth ?: 16f)
                    val displayScale = (widthVal / 16f).coerceIn(0.5f, 4f)
                    PopoverSegmentedTabs(
                        options = HighlighterTipStyle.entries.map { it.displayName },
                        selectedIndex = HighlighterTipStyle.entries.indexOf(settings.highlighterTipStyle).coerceAtLeast(0),
                        onSelect = { callbacks.onSetHighlighterTipStyle(HighlighterTipStyle.entries[it]) },
                    )
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayScale),
                        value = widthVal.coerceIn(8f, 48f),
                        range = 8f..48f,
                        onValueChange = callbacks.onSelectWidth,
                    )
                    PopoverToggleRow(
                        label = "Draw Straight Lines",
                        checked = settings.highlighterStraightLine,
                        onCheckedChange = { callbacks.onToggleHighlighterStraightLine() },
                    )
                    PopoverToggleRow(
                        label = "Auto Shape Recognition",
                        checked = settings.autoShapeRecognition,
                        onCheckedChange = { callbacks.onToggleAutoShapeRecognition() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.HIGHLIGHTER_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.HIGHLIGHTER_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }

                ToolKind.ERASER -> {
                    PopoverSegmentedTabs(
                        options = EraserMode.entries.map { it.displayName },
                        selectedIndex = EraserMode.entries.indexOf(settings.eraserMode).coerceAtLeast(0),
                        onSelect = { callbacks.onSetEraserMode(EraserMode.entries[it]) },
                    )
                    val sizeDisabled = settings.eraserMode == EraserMode.STROKE
                    val sizeStep = ((settings.eraserRadiusPx - 10f) / 10f + 1f).roundToInt().coerceIn(1, 6)
                    PopoverSliderRow(
                        label = "Size",
                        valueText = "$sizeStep",
                        value = settings.eraserRadiusPx.coerceIn(10f, 64f),
                        range = 10f..64f,
                        enabled = !sizeDisabled,
                        onValueChange = callbacks.onSetEraserRadius,
                    )
                    PopoverToggleRow(
                        label = "Erase Highlighter Only",
                        checked = settings.eraseHighlighterOnly,
                        onCheckedChange = { callbacks.onToggleEraseHighlighterOnly() },
                    )
                    PopoverToggleRow(
                        label = "Erase Tape Only",
                        checked = settings.eraseTapeOnly,
                        onCheckedChange = { callbacks.onToggleEraseTapeOnly() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    PopoverToggleRow(
                        label = "Hold to Erase",
                        checked = settings.holdToErase,
                        onCheckedChange = { callbacks.onToggleHoldToErase() },
                    )
                    PopoverSliderRow(
                        label = "Sensitivity",
                        valueText = "${(settings.holdToEraseSensitivity * 100).roundToInt()}%",
                        value = settings.holdToEraseSensitivity,
                        range = 0f..1f,
                        enabled = settings.holdToErase,
                        onValueChange = callbacks.onSetHoldToEraseSensitivity,
                    )
                    PopoverToggleRow(
                        label = "Scribble to Erase",
                        checked = settings.scribbleToErase,
                        onCheckedChange = { callbacks.onToggleScribbleToErase() },
                    )
                    PopoverToggleRow(
                        label = "Auto-Return to Last Tool",
                        checked = settings.eraserAutoReturn,
                        onCheckedChange = { callbacks.onToggleEraserAutoReturn() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    Button(
                        onClick = callbacks.onClearCurrentPage,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD93829).copy(alpha = 0.16f),
                            contentColor = Color(0xFFFF6B63),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    ) {
                        Text(tr("Clear Current Page"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                ToolKind.LASSO -> {
                    PopoverSegmentedTabs(
                        options = LassoMode.entries.map { it.displayName },
                        selectedIndex = LassoMode.entries.indexOf(settings.lassoMode).coerceAtLeast(0),
                        onSelect = { callbacks.onSetLassoMode(LassoMode.entries[it]) },
                    )
                    val togglesEnabled = settings.lassoMode != LassoMode.SNIP
                    PopoverToggleRow(
                        label = "Include Shapes",
                        checked = settings.lassoIncludeShapes,
                        enabled = togglesEnabled,
                        onCheckedChange = { callbacks.onToggleLassoIncludeShapes() },
                    )
                    PopoverToggleRow(
                        label = "Include Text Boxes",
                        checked = settings.lassoIncludeTextBoxes,
                        enabled = togglesEnabled,
                        onCheckedChange = { callbacks.onToggleLassoIncludeTextBoxes() },
                    )
                    PopoverToggleRow(
                        label = "Include Images",
                        checked = settings.lassoIncludeImages,
                        enabled = togglesEnabled,
                        onCheckedChange = { callbacks.onToggleLassoIncludeImages() },
                    )
                }

                ToolKind.SHAPE -> {
                    val lineShapes = listOf(ShapeKind.LINE, ShapeKind.ARROW, ShapeKind.DOUBLE_ARROW, ShapeKind.CURVED_LINE)
                    val flatShapes = listOf(
                        ShapeKind.ELLIPSE, ShapeKind.PLUS, ShapeKind.TRIANGLE, ShapeKind.RECTANGLE,
                        ShapeKind.DIAMOND, ShapeKind.PENTAGON, ShapeKind.TRAPEZOID, ShapeKind.CLOUD,
                        ShapeKind.STAR, ShapeKind.HEART,
                    )
                    val solid3DShapes = listOf(
                        ShapeKind.CUBE_3D, ShapeKind.CYLINDER_3D, ShapeKind.CONE_3D,
                        ShapeKind.HEMISPHERE_TOP_3D, ShapeKind.HEMISPHERE_BOTTOM_3D,
                    )

                    ShapeCategoryGrid("Lines & Arrows", lineShapes, state.activeShapeKind, callbacks.onSelectShapeKind)
                    ShapeCategoryGrid("2D Shapes", flatShapes, state.activeShapeKind, callbacks.onSelectShapeKind)
                    ShapeCategoryGrid("3D Solids", solid3DShapes, state.activeShapeKind, callbacks.onSelectShapeKind)

                    HorizontalDivider(color = colors.popoverDivider)
                    val displayMm = (settings.shapeStrokeWidth / 12f).coerceIn(0.1f, 5f)
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = settings.shapeStrokeWidth.coerceIn(1.2f, 20f),
                        range = 1.2f..20f,
                        onValueChange = callbacks.onSetShapeStrokeWidth,
                    )
                    LineStyleWaveSelector(
                        selected = settings.shapeLineStyle,
                        onSelect = callbacks.onSetShapeLineStyle,
                    )
                    PopoverToggleRow(
                        label = "Fill Shape With Color",
                        checked = settings.shapeFillEnabled,
                        onCheckedChange = { callbacks.onToggleShapeFillEnabled() },
                    )
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.PEN_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }

                ToolKind.STUDY_TAPE -> {
                    val tapeColor = settings.studyTapeColorArgb
                    val tapeAlphaPct = ((android.graphics.Color.alpha(tapeColor) / 255f) * 100f).roundToInt().coerceIn(5, 100)
                    StudyTapeLivePreviewCard(
                        tapeColorArgb = tapeColor,
                        opacityPct = tapeAlphaPct,
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.STUDY_TAPE_COLORS,
                        selectedColorArgb = tapeColor,
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSetStudyTapeColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                        title = tr("Tape Color & Opacity"),
                    )
                    Text(
                        text = tr("Drag across text to cover it for active recall. Tap any tape to reveal or hide."),
                        fontSize = 11.sp,
                        color = colors.textMuted,
                    )
                }

                ToolKind.LASER -> {
                    PopoverSegmentedTabs(
                        options = LaserMode.entries.map { it.displayName },
                        selectedIndex = LaserMode.entries.indexOf(settings.laserMode).coerceAtLeast(0),
                        onSelect = { callbacks.onSetLaserMode(LaserMode.entries[it]) },
                    )
                    PopoverSliderRow(
                        label = "Fade Duration",
                        valueText = String.format(Locale.US, "%.1fs", settings.laserFadeSeconds),
                        value = settings.laserFadeSeconds.coerceIn(1f, 4f),
                        range = 1f..4f,
                        onValueChange = callbacks.onSetLaserFadeSeconds,
                    )
                    Text(tr("Beam Color"), fontSize = 12.sp, color = colors.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LaserNeonColors.forEach { argb ->
                            val isSel = (settings.laserColorArgb and 0x00FFFFFF) == (argb and 0x00FFFFFF)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isSel) 2.5.dp else 1.dp,
                                        color = if (isSel) Color.White else colors.pillBorder,
                                        shape = CircleShape,
                                    )
                                    .clickable { callbacks.onSetLaserColor(argb) },
                            )
                        }
                    }
                    Text(
                        text = tr("Temporary presentation beam — never modifies your notes."),
                        fontSize = 11.sp,
                        color = colors.textMuted,
                    )
                }

                else -> {
                    UnifiedColorOpacityPicker(
                        presetColors = InkColorPalette.PEN_COLORS,
                        selectedColorArgb = preset?.activeColorArgb ?: InkColorPalette.PEN_COLORS.first(),
                        customColors = settings.customPaletteColors,
                        onSelectColor = callbacks.onSelectColor,
                        onSaveCustomColor = callbacks.onSaveCustomColor,
                        onRemoveCustomColor = callbacks.onRemoveCustomColor,
                    )
                }
            }

            // Discoverable "Quick Colors" editor strip for ink & shape tools
            val showQuickSlotEditor = callbacks.onEditQuickColorSlot != null &&
                (tool == ToolKind.FOUNTAIN ||
                    tool == ToolKind.CALLIGRAPHY ||
                    tool == ToolKind.BALLPOINT ||
                    (tool == ToolKind.PENCIL && settings.pencilMode == PencilMode.PENCIL) ||
                    tool == ToolKind.HIGHLIGHTER ||
                    tool == ToolKind.SHAPE)
            if (showQuickSlotEditor) {
                val isHl = tool == ToolKind.HIGHLIGHTER
                val isDarkCanvas = settings.effectiveCanvasInversionMode() != com.fossnotes.core.model.CanvasInversionMode.OFF
                val slots = resolveQuickColorSlots(
                    isHighlighter = isHl,
                    savedPenSlots = settings.quickPenColors,
                    savedHighlighterSlots = settings.quickHighlighterColors,
                    isDarkUiOrCanvas = colors.isDark || isDarkCanvas,
                )
                HorizontalDivider(color = colors.popoverDivider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = tr("Quick Color Slots"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = tr("Tap a slot to customize"),
                            fontSize = 10.sp,
                            color = colors.textMuted,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        slots.forEachIndexed { idx, slotArgb ->
                            CheckeredColorDot(
                                colorArgb = slotArgb,
                                size = 24.dp,
                                borderColor = colors.pillBorder,
                                borderWidth = 1.4.dp,
                                modifier = Modifier.clickable {
                                    callbacks.onEditQuickColorSlot?.invoke(isHl, idx)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyTapeLivePreviewCard(
    tapeColorArgb: Int,
    opacityPct: Int,
) {
    val colors = NoteinTheme.colors
    val lum = 0.299f * android.graphics.Color.red(tapeColorArgb) +
        0.587f * android.graphics.Color.green(tapeColorArgb) +
        0.114f * android.graphics.Color.blue(tapeColorArgb)
    val baseAlpha = android.graphics.Color.alpha(tapeColorArgb) / 255f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (colors.isDark) Color(0xFF1A1A1E) else Color(0xFFF3F5F9))
            .border(1.dp, colors.pillBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tr("Hidden Answer · Active Recall"),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(30.dp)
                .clip(RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = Color(tapeColorArgb))
                val stripeAlpha = (baseAlpha * 0.24f).coerceIn(0.08f, 0.25f)
                val stripeColor = (if (lum < 90f) Color.White else Color.Black).copy(alpha = stripeAlpha)
                var sx = 14f
                while (sx < size.width + 16f) {
                    drawLine(
                        color = stripeColor,
                        start = Offset(sx, 2f),
                        end = Offset(sx - 10f, size.height - 2f),
                        strokeWidth = 3f,
                    )
                    sx += 20f
                }
            }
            Text(
                text = "${opacityPct}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (lum < 120f) Color.White.copy(alpha = 0.9f) else Color.Black.copy(alpha = 0.75f),
            )
        }
    }
}

internal fun resolveQuickColorSlots(
    isHighlighter: Boolean,
    savedPenSlots: List<Int>,
    savedHighlighterSlots: List<Int>,
    isDarkUiOrCanvas: Boolean,
): List<Int> {
    if (isHighlighter) {
        if (savedHighlighterSlots.size == 4) return savedHighlighterSlots
        return listOf(
            0x66FFEB3B,
            0x664CAF50,
            0x66FF80AB,
            0x6640C4FF,
        )
    }
    if (savedPenSlots.size == 4) return savedPenSlots
    return listOf(
        if (isDarkUiOrCanvas) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(),
        0xFF3E7BFA.toInt(),
        0xFFE53935.toInt(),
        0xFF43A047.toInt(),
    )
}

@Composable
private fun PopoverSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (colors.isDark) Color(0xFF1A1A1D) else Color(0xFFE9ECF2))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) colors.segmentSelected else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tr(label),
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PopoverSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr(label), fontSize = 12.sp, color = colors.textSecondary)
            Text(valueText, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { if (enabled) onValueChange(it) },
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = colors.accentBlue,
                inactiveTrackColor = if (colors.isDark) Color(0xFF3E3E44) else Color(0xFFD0D5DD),
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}

@Composable
private fun PopoverToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(tr(label), fontSize = 13.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.accentBlue,
            ),
        )
    }
}

@Composable
private fun LineStyleWaveSelector(
    selected: StrokeLineStyle,
    onSelect: (StrokeLineStyle) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("Line Style"), fontSize = 12.sp, color = colors.textSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StrokeLineStyle.entries.forEach { style ->
                val isSel = selected == style
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSel) colors.drawerSelectedItemBg else Color(0xFF1C1C20))
                        .border(
                            width = if (isSel) 1.5.dp else 1.dp,
                            color = if (isSel) colors.accentBlue else colors.pillBorder,
                            shape = RoundedCornerShape(9.dp),
                        )
                        .clickable { onSelect(style) },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth(0.74f).height(14.dp)) {
                        val path = Path().apply {
                            moveTo(0f, size.height * 0.55f)
                            cubicTo(
                                size.width * 0.28f, 0f,
                                size.width * 0.72f, size.height,
                                size.width, size.height * 0.45f,
                            )
                        }
                        val effect = when (style) {
                            StrokeLineStyle.SOLID -> null
                            StrokeLineStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            StrokeLineStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(2f, 8f), 0f)
                        }
                        drawPath(
                            path = path,
                            color = if (isSel) Color.White else colors.textSecondary,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, pathEffect = effect),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalligraphyLivePreview(
    color: Color,
    thickness: Float,
    nibAngleDeg: Float,
    nibWidthRatio: Float,
    lineStyle: StrokeLineStyle,
) {
    val colors = NoteinTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (colors.isDark) Color(0xFF1B1B1F) else Color(0xFFF3F5F9)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth(0.86f).height(34.dp)) {
            val steps = 36
            val angleRad = Math.toRadians(nibAngleDeg.toDouble())
            val maxW = (thickness * 1.15f).coerceIn(3f, 22f)
            val minW = (maxW * nibWidthRatio.coerceIn(0.1f, 1f)).coerceAtLeast(1.2f)
            val previewColor = if (color == Color(0xFF1A1C1E) && colors.isDark) Color(0xFFE5E7EB) else color

            var prev = Offset(0f, size.height * 0.55f)
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                val x = t * size.width
                val y = size.height * 0.5f + sin(t * 2.0 * PI).toFloat() * (size.height * 0.36f)
                val cur = Offset(x, y)
                val drawSeg = when (lineStyle) {
                    StrokeLineStyle.SOLID -> true
                    StrokeLineStyle.DASHED -> (i / 3) % 2 == 0
                    StrokeLineStyle.DOTTED -> i % 3 == 0
                }
                if (drawSeg) {
                    val segAngle = atan2((cur.y - prev.y).toDouble(), (cur.x - prev.x).toDouble())
                    val factor = kotlin.math.abs(sin(segAngle - angleRad)).toFloat()
                    val w = minW + (maxW - minW) * factor
                    drawLine(
                        color = previewColor,
                        start = prev,
                        end = cur,
                        strokeWidth = w,
                        cap = StrokeCap.Round,
                    )
                }
                prev = cur
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShapeCategoryGrid(
    title: String,
    shapes: List<ShapeKind>,
    activeKind: ShapeKind,
    onSelect: (ShapeKind) -> Unit,
    tileSizeDp: Int = 46,
) {
    val colors = NoteinTheme.colors
    val idleTileBg = if (colors.isDark) Color(0xFF1D1D21) else Color(0xFFF1F3F7)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr(title), fontSize = 11.sp, color = colors.textSecondary, fontWeight = FontWeight.Medium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shapes.forEach { kind ->
                val selected = activeKind == kind
                Box(
                    modifier = Modifier
                        .size(tileSizeDp.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.drawerSelectedItemBg else idleTileBg)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) colors.accentBlue else colors.pillBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(kind) },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier.size((tileSizeDp - 18).coerceAtLeast(22).dp),
                        contentDescription = tr(kind.displayName),
                    ) {
                        drawShapeThumbnail(kind, if (selected) colors.accentBlue else colors.iconPrimary)
                    }
                }
            }
        }
    }
}

internal fun DrawScope.drawShapeThumbnail(kind: ShapeKind, tint: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val dashed = Stroke(
        width = 1.8f,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
    )
    val pad = 3f
    val l = pad
    val t = pad
    val r = w - pad
    val b = h - pad
    val cx = w * 0.5f
    val cy = h * 0.5f

    when (kind) {
        ShapeKind.LINE -> drawLine(tint, Offset(l, b), Offset(r, t), strokeWidth = 2.6f, cap = StrokeCap.Round)
        ShapeKind.ARROW -> {
            drawLine(tint, Offset(l, b), Offset(r, t), strokeWidth = 2.6f, cap = StrokeCap.Round)
            drawLine(tint, Offset(r, t), Offset(r - 8f, t + 1f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawLine(tint, Offset(r, t), Offset(r - 1f, t + 8f), strokeWidth = 2.4f, cap = StrokeCap.Round)
        }
        ShapeKind.DOUBLE_ARROW -> {
            drawLine(tint, Offset(l, b), Offset(r, t), strokeWidth = 2.5f, cap = StrokeCap.Round)
            drawLine(tint, Offset(r, t), Offset(r - 7f, t + 1f), strokeWidth = 2.2f)
            drawLine(tint, Offset(r, t), Offset(r - 1f, t + 7f), strokeWidth = 2.2f)
            drawLine(tint, Offset(l, b), Offset(l + 7f, b - 1f), strokeWidth = 2.2f)
            drawLine(tint, Offset(l, b), Offset(l + 1f, b - 7f), strokeWidth = 2.2f)
        }
        ShapeKind.CURVED_LINE -> {
            val p = Path().apply {
                moveTo(l, b)
                quadraticTo(l + (r - l) * 0.25f, t, r, t + (b - t) * 0.2f)
            }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.ELLIPSE -> drawOval(tint, topLeft = Offset(l, t), size = Size(r - l, b - t), style = stroke)
        ShapeKind.RECTANGLE, ShapeKind.STUDY_TAPE -> drawRect(tint, topLeft = Offset(l, t + 2f), size = Size(r - l, b - t - 4f), style = stroke)
        ShapeKind.PLUS -> {
            drawLine(tint, Offset(cx, t), Offset(cx, b), strokeWidth = 2.8f, cap = StrokeCap.Round)
            drawLine(tint, Offset(l, cy), Offset(r, cy), strokeWidth = 2.8f, cap = StrokeCap.Round)
        }
        ShapeKind.TRIANGLE -> {
            val p = Path().apply { moveTo(cx, t); lineTo(l, b); lineTo(r, b); close() }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.DIAMOND -> {
            val p = Path().apply { moveTo(cx, t); lineTo(r, cy); lineTo(cx, b); lineTo(l, cy); close() }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.PENTAGON -> {
            val p = Path()
            for (i in 0 until 5) {
                val a = Math.toRadians(-90.0 + i * 72.0)
                val px = cx + (w * 0.4f) * cos(a).toFloat()
                val py = cy + (h * 0.4f) * sin(a).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.TRAPEZOID -> {
            val p = Path().apply { moveTo(l + 5f, t + 3f); lineTo(r - 5f, t + 3f); lineTo(r, b - 2f); lineTo(l, b - 2f); close() }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.CLOUD -> {
            val p = Path().apply {
                moveTo(l + 5f, b - 3f)
                cubicTo(l, b - 3f, l, cy, l + 5f, cy)
                cubicTo(l + 5f, t + 2f, cx + 4f, t, cx + 6f, t + 6f)
                cubicTo(r, t + 4f, r, b - 3f, r - 5f, b - 3f)
                close()
            }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.STAR -> {
            val p = Path()
            for (i in 0 until 10) {
                val a = Math.toRadians(-90.0 + i * 36.0)
                val rad = if (i % 2 == 0) w * 0.42f else w * 0.18f
                val px = cx + rad * cos(a).toFloat()
                val py = cy + rad * sin(a).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.HEART -> {
            val p = Path().apply {
                moveTo(cx, b)
                cubicTo(l, cy + 4f, l, t + 2f, cx, t + 9f)
                cubicTo(r, t + 2f, r, cy + 4f, cx, b)
                close()
            }
            drawPath(p, tint, style = stroke)
        }
        ShapeKind.CUBE_3D -> {
            val dx = 6f
            val dy = 5f
            drawRect(tint, topLeft = Offset(l, t + dy), size = Size(r - l - dx, b - t - dy), style = stroke)
            drawLine(tint, Offset(l, t + dy), Offset(l + dx, t), strokeWidth = 2.2f)
            drawLine(tint, Offset(r - dx, t + dy), Offset(r, t), strokeWidth = 2.2f)
            drawLine(tint, Offset(r - dx, b), Offset(r, b - dy), strokeWidth = 2.2f)
            drawLine(tint, Offset(l + dx, t), Offset(r, t), strokeWidth = 2.2f)
            drawLine(tint, Offset(r, t), Offset(r, b - dy), strokeWidth = 2.2f)
            drawPath(Path().apply { moveTo(l + dx, t); lineTo(l + dx, b - dy); lineTo(r, b - dy) }, tint.copy(alpha = 0.55f), style = dashed)
        }
        ShapeKind.CYLINDER_3D -> {
            val ry = 4.5f
            drawOval(tint, topLeft = Offset(l, t), size = Size(r - l, ry * 2f), style = stroke)
            drawLine(tint, Offset(l, t + ry), Offset(l, b - ry), strokeWidth = 2.2f)
            drawLine(tint, Offset(r, t + ry), Offset(r, b - ry), strokeWidth = 2.2f)
            drawArc(tint, 0f, 180f, false, topLeft = Offset(l, b - ry * 2f), size = Size(r - l, ry * 2f), style = stroke)
            drawArc(tint.copy(alpha = 0.55f), 180f, 180f, false, topLeft = Offset(l, b - ry * 2f), size = Size(r - l, ry * 2f), style = dashed)
        }
        ShapeKind.CONE_3D -> {
            val ry = 4.5f
            drawLine(tint, Offset(cx, t), Offset(l, b - ry), strokeWidth = 2.2f)
            drawLine(tint, Offset(cx, t), Offset(r, b - ry), strokeWidth = 2.2f)
            drawArc(tint, 0f, 180f, false, topLeft = Offset(l, b - ry * 2f), size = Size(r - l, ry * 2f), style = stroke)
            drawArc(tint.copy(alpha = 0.55f), 180f, 180f, false, topLeft = Offset(l, b - ry * 2f), size = Size(r - l, ry * 2f), style = dashed)
        }
        ShapeKind.HEMISPHERE_TOP_3D -> {
            val ry = 5f
            val eqY = b - ry
            drawArc(tint, 180f, 180f, false, topLeft = Offset(l, t), size = Size(r - l, (eqY - t) * 2f), style = stroke)
            drawArc(tint, 0f, 180f, false, topLeft = Offset(l, eqY - ry), size = Size(r - l, ry * 2f), style = stroke)
            drawArc(tint.copy(alpha = 0.55f), 180f, 180f, false, topLeft = Offset(l, eqY - ry), size = Size(r - l, ry * 2f), style = dashed)
        }
        ShapeKind.HEMISPHERE_BOTTOM_3D -> {
            val ry = 5f
            val eqY = t + ry
            drawArc(tint, 0f, 180f, false, topLeft = Offset(l, eqY - ry), size = Size(r - l, ry * 2f), style = stroke)
            drawArc(tint.copy(alpha = 0.55f), 180f, 180f, false, topLeft = Offset(l, eqY - ry), size = Size(r - l, ry * 2f), style = dashed)
            drawArc(tint, 0f, 180f, false, topLeft = Offset(l, eqY - (b - eqY)), size = Size(r - l, (b - eqY) * 2f), style = stroke)
        }
    }
}

/**
 * Interactive mini stylus test strip embedded in pen settings popovers.
 * Captures real Android stylus MotionEvents (pressure, 240Hz history) and renders with
 * the exact same DynamicStrokeRenderer + RealTimeStrokeStabilizer used on the main canvas.
 */
@Composable
private fun LiveStylusTestStrip(
    toolKind: ToolKind,
    colorArgb: Int,
    brushSize: Float,
    pressureSensitivity: Float,
    inkFlow: Float,
    stability: Float,
    nibAngleDeg: Float,
    nibWidthRatio: Float,
    lineStyle: StrokeLineStyle,
) {
    val colors = NoteinTheme.colors
    var livePressurePct by remember { mutableIntStateOf(-1) }
    var hasUserStrokes by remember { mutableStateOf(false) }
    var testViewRef by remember { mutableStateOf<StylusTestPadView?>(null) }

    val params = BrushDynamicsParams(
        pressureSensitivity = pressureSensitivity,
        inkFlow = inkFlow,
        stability = stability,
        nibAngleDeg = nibAngleDeg,
        nibWidthRatio = nibWidthRatio,
        lineStyle = lineStyle,
    )
    val familyId = BrushRegistry.brushFamilyIdFor(toolKind = toolKind, lineStyle = lineStyle)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceCard)
            .border(1.dp, colors.pillBorder, RoundedCornerShape(10.dp)),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                StylusTestPadView(ctx).also { v ->
                    testViewRef = v
                    v.onLivePressureChanged = { pct -> livePressurePct = pct }
                    v.onHasStrokesChanged = { has -> hasUserStrokes = has }
                }
            },
            update = { v ->
                v.updateBrush(familyId, colorArgb, brushSize, params)
            },
        )
        if (!hasUserStrokes) {
            Text(
                text = tr("Test pen here"),
                fontSize = 10.sp,
                color = colors.textMuted,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (livePressurePct >= 0) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.surfacePopover.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
            ) {
                Text(
                    text = "P: $livePressurePct%",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.accentBlue,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        if (hasUserStrokes) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(colors.surfacePopover.copy(alpha = 0.85f))
                    .clickable { testViewRef?.clearStrokes() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Clear test pad",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
private class StylusTestPadView(context: Context) : View(context) {
    private data class PadStroke(
        val familyId: String,
        val colorArgb: Int,
        val size: Float,
        val params: BrushDynamicsParams,
        val points: MutableList<StrokeSamplePoint>,
    )

    private var currentFamilyId: String = com.fossnotes.core.model.RawStrokeData.BRUSH_FOUNTAIN
    private var currentColorArgb: Int = 0xFFFFFFFF.toInt()
    private var currentSize: Float = 4f
    private var currentParams: BrushDynamicsParams = BrushDynamicsParams()

    private var strokes = ArrayList<PadStroke>()
    private var activeStroke: PadStroke? = null
    private var stabilizer: RealTimeStrokeStabilizer? = null
    private var activeToolType: StrokeToolType = StrokeToolType.STYLUS
    private var strokeDownEventTimeMs: Long = 0L

    private val tetherLinePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val tetherDotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
    }

    var onLivePressureChanged: ((Int) -> Unit)? = null
    var onHasStrokesChanged: ((Boolean) -> Unit)? = null

    fun updateBrush(familyId: String, colorArgb: Int, size: Float, params: BrushDynamicsParams) {
        currentFamilyId = familyId
        // Ensure dark strokes remain visible on the dark test strip card
        val r = android.graphics.Color.red(colorArgb)
        val g = android.graphics.Color.green(colorArgb)
        val b = android.graphics.Color.blue(colorArgb)
        val lum = (0.299f * r + 0.587f * g + 0.114f * b)
        currentColorArgb = if (lum < 48f) {
            android.graphics.Color.argb(android.graphics.Color.alpha(colorArgb), 235, 238, 245)
        } else {
            colorArgb
        }
        currentSize = size
        currentParams = params
        invalidate()
    }

    fun clearStrokes() {
        strokes.clear()
        activeStroke = null
        stabilizer = null
        onHasStrokesChanged?.invoke(false)
        onLivePressureChanged?.invoke(-1)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeToolType = when (event.getToolType(0)) {
                    MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> StrokeToolType.STYLUS
                    MotionEvent.TOOL_TYPE_FINGER -> StrokeToolType.TOUCH
                    MotionEvent.TOOL_TYPE_MOUSE -> StrokeToolType.MOUSE
                    else -> StrokeToolType.UNKNOWN
                }
                strokeDownEventTimeMs = event.eventTime
                val rawP = event.pressure
                val rawTilt = event.getAxisValue(MotionEvent.AXIS_TILT, 0)
                val rawOrient = event.orientation
                val remapped = BrushDynamics.remapStylusPressure(rawP, currentParams.pressureSensitivity, activeToolType, isFirstSample = true)
                val stab = RealTimeStrokeStabilizer(currentParams.stability, unitsPerDp = density)
                stabilizer = stab
                val (fx, fy, fp) = stab.filter(event.x, event.y, remapped, timestampMs = event.eventTime)
                val padStroke = PadStroke(
                    familyId = currentFamilyId,
                    colorArgb = currentColorArgb,
                    size = currentSize,
                    params = currentParams,
                    points = mutableListOf(StrokeSamplePoint(fx, fy, 0L, fp, rawTilt, rawOrient)),
                )
                activeStroke = padStroke
                strokes.add(padStroke)
                if (strokes.size > 8) strokes.removeAt(0)
                onHasStrokesChanged?.invoke(true)
                onLivePressureChanged?.invoke((rawP.coerceIn(0f, 1f) * 100f).toInt())
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val s = activeStroke ?: return true
                val stab = stabilizer ?: return true
                val hist = event.historySize
                for (h in 0..hist) {
                    val hx = if (h < hist) event.getHistoricalX(0, h) else event.x
                    val hy = if (h < hist) event.getHistoricalY(0, h) else event.y
                    val hp = if (h < hist) event.getHistoricalPressure(0, h) else event.pressure
                    val ht = if (h < hist) event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, 0, h) else event.getAxisValue(MotionEvent.AXIS_TILT, 0)
                    val ho = if (h < hist) event.getHistoricalOrientation(0, h) else event.orientation
                    val hTime = if (h < hist) event.getHistoricalEventTime(h) else event.eventTime
                    val remapped = BrushDynamics.remapStylusPressure(hp, s.params.pressureSensitivity, activeToolType, isFirstSample = false)
                    val (fx, fy, fp) = stab.filter(hx, hy, remapped, timestampMs = hTime)
                    val lastPt = s.points.lastOrNull()
                    if (lastPt == null || kotlin.math.hypot((fx - lastPt.x).toDouble(), (fy - lastPt.y).toDouble()) >= 0.4) {
                        val relMs = (hTime - strokeDownEventTimeMs).coerceAtLeast(0L)
                        s.points.add(StrokeSamplePoint(fx, fy, relMs, fp, ht, ho))
                    }
                }
                onLivePressureChanged?.invoke((event.pressure.coerceIn(0f, 1f) * 100f).toInt())
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val s = activeStroke
                val stab = stabilizer
                if (s != null && stab != null) {
                    val lastP = s.points.lastOrNull()?.pressure ?: 0.5f
                    val lastTilt = s.points.lastOrNull()?.tiltRadians ?: 0f
                    val relMs = (event.eventTime - strokeDownEventTimeMs).coerceAtLeast(0L)
                    for ((fx, fy, fp) in stab.finishToward(event.x, event.y, lastP)) {
                        s.points.add(StrokeSamplePoint(fx, fy, relMs, fp, lastTilt, 0f))
                    }
                    if (s.params.stability > 0.05f && s.points.size >= 4) {
                        val smoothed = BrushDynamics.smoothCommittedPoints(s.points.toList(), s.params.stability, unitsPerDp = density)
                        s.points.clear()
                        s.points.addAll(smoothed)
                    }
                }
                activeStroke = null
                stabilizer = null
                onLivePressureChanged?.invoke(-1)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: AndroidCanvas) {
        super.onDraw(canvas)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        if (strokes.isEmpty()) {
            // Draw live synthetic pressure (and tilt for Pencil) wave preview
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 20f || h <= 10f) return
            val isPencil = currentFamilyId == com.fossnotes.core.model.RawStrokeData.BRUSH_PENCIL
            val samplePts = ArrayList<StrokeSamplePoint>(36)
            val padX = w * 0.12f
            val rawWobbleAmp = h * 0.055f * (1f - currentParams.stability.coerceIn(0f, 1f))
            for (i in 0..35) {
                val t = i / 35f
                val px = padX + (w - padX * 2f) * t
                val wobble = if (rawWobbleAmp > 0.1f) {
                    kotlin.math.sin(i * 1.9).toFloat() * rawWobbleAmp
                } else 0f
                val py = h * 0.52f + kotlin.math.sin(t * Math.PI * 2.0).toFloat() * (h * 0.24f) + wobble
                val simRawP = (0.14f + 0.78f * kotlin.math.sin(t * Math.PI).toFloat()).coerceIn(0.05f, 1f)
                val p = BrushDynamics.remapStylusPressure(simRawP, currentParams.pressureSensitivity, StrokeToolType.STYLUS)
                // For Pencil, gently showcase upright tip on left transitioning to tilted shading on right
                val simTilt = if (isPencil) ((t - 0.45f) * 1.45f).coerceIn(0f, 0.85f) else 0f
                samplePts.add(StrokeSamplePoint(px, py, i * 8L, p, simTilt, 0f))
            }
            DynamicStrokeRenderer.drawPolyline(
                canvas = canvas,
                points = samplePts,
                brushFamilyId = currentFamilyId,
                baseSize = currentSize,
                colorArgb = currentColorArgb,
                params = currentParams,
            )
            return
        }
        for (s in strokes) {
            DynamicStrokeRenderer.drawPolyline(
                canvas = canvas,
                points = s.points,
                brushFamilyId = s.familyId,
                baseSize = s.size,
                colorArgb = s.colorArgb,
                params = s.params,
            )
        }
        // Subtle Lazy Brush pulled-string tether while actively dragging above 25% stability
        val stab = stabilizer
        if (stab != null && stab.isLazyActive) {
            val bx = stab.currentBrushX
            val by = stab.currentBrushY
            val px = stab.currentPointerX
            val py = stab.currentPointerY
            if (kotlin.math.hypot((px - bx).toDouble(), (py - by).toDouble()) > 1.5 * density) {
                tetherLinePaint.color = 0x883E7BFA.toInt()
                tetherLinePaint.strokeWidth = 1.2f * density
                canvas.drawLine(bx, by, px, py, tetherLinePaint)
                tetherDotPaint.color = 0xAA3E7BFA.toInt()
                tetherDotPaint.strokeWidth = 1.2f * density
                canvas.drawCircle(px, py, 3.5f * density, tetherDotPaint)
            }
        }
    }
}

