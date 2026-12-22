package com.fossnotes.feature.editor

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
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinTheme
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
                    text = tool.displayName,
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
                    // Live Calligraphy Stroke Preview at top of panel
                    CalligraphyLivePreview(
                        color = activeColor,
                        thickness = widthVal,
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
                    PopoverSliderRow(
                        label = "Brush Thickness",
                        valueText = String.format(Locale.US, "%.1f", displayMm),
                        value = widthVal.coerceIn(1f, 24f),
                        range = 1f..24f,
                        onValueChange = callbacks.onSelectWidth,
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
                        Text("Clear Current Page", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("Beam Color", fontSize = 12.sp, color = colors.textSecondary)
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
                        text = "Temporary presentation beam — never modifies your notes.",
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
        }
    }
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
                    text = label,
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
            Text(label, fontSize = 12.sp, color = colors.textSecondary)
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
        Text(label, fontSize = 13.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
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
        Text("Line Style", fontSize = 12.sp, color = colors.textSecondary)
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
private fun ShapeCategoryGrid(
    title: String,
    shapes: List<ShapeKind>,
    activeKind: ShapeKind,
    onSelect: (ShapeKind) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontSize = 11.sp, color = colors.textSecondary, fontWeight = FontWeight.Medium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shapes.forEach { kind ->
                val selected = activeKind == kind
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.drawerSelectedItemBg else Color(0xFF1D1D21))
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) colors.accentBlue else colors.pillBorder,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(kind) },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(28.dp)) {
                        drawShapeThumbnail(kind, if (selected) colors.accentBlue else colors.iconPrimary)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawShapeThumbnail(kind: ShapeKind, tint: Color) {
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
