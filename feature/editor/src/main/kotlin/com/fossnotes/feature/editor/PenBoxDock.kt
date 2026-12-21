package com.fossnotes.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.ColorSwatchPicker
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.StrokeWidthSlider
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.PenPreset
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.ToolKind

private val DockTools: List<ToolKind> = listOf(
    ToolKind.FOUNTAIN,
    ToolKind.ANNOTATION,
    ToolKind.BALLPOINT,
    ToolKind.PENCIL,
    ToolKind.HIGHLIGHTER,
    ToolKind.ERASER,
    ToolKind.LASSO,
    ToolKind.DASHED,
    ToolKind.STUDY_TAPE,
    ToolKind.SHAPE,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollapsiblePenBoxDock(
    state: EditorUiState,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectTool: (ToolKind) -> Unit,
    onSelectColor: (Int) -> Unit,
    onSelectWidth: (Float) -> Unit,
    onSelectWidthIndex: (Int) -> Unit,
    onCycleWidthIndex: () -> Unit,
    onSetEraserMode: (EraserMode) -> Unit,
    onToggleEraseHighlighterOnly: () -> Unit,
    onSetEraserRadius: (Float) -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onSelectAnnotationStyle: (QuoteMarkupKind, Int) -> Unit,
    onOpenWordLookup: () -> Unit,
    onOpenFullPenSheet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var showInlineConfig by remember { mutableStateOf(false) }

    val activePreset: PenPreset? = state.activePreset
    val indicatorColor = remember(state.activeTool, state.presets, state.activeAnnotationColorArgb) {
        when (state.activeTool) {
            ToolKind.ERASER -> Color(0xFFF2918B)
            ToolKind.LASSO -> Color(0xFFD0D4DC)
            ToolKind.STUDY_TAPE -> Color(0xFF8EB3F5)
            ToolKind.SHAPE -> Color(0xFFD93829)
            ToolKind.ANNOTATION -> Color(state.activeAnnotationColorArgb or 0xFF000000.toInt())
            ToolKind.HIGHLIGHTER -> Color(
                state.presets.firstOrNull { it.toolKind == ToolKind.HIGHLIGHTER }?.activeColorArgb ?: 0xFFF5BE18.toInt(),
            )
            else -> Color(
                state.presets.firstOrNull { it.toolKind == state.activeTool }?.activeColorArgb ?: 0xFFF5BE18.toInt(),
            )
        }
    }

    fun presetColorFor(tool: ToolKind, fallback: Int): Color {
        val argb = state.presets.firstOrNull { it.toolKind == tool }?.activeColorArgb ?: fallback
        return Color(argb)
    }

    Box(modifier = modifier) {
        if (!expanded) {
            // Collapsed floating circle pill (matches Screenshot 3 bottom-left)
            Surface(
                onClick = { onExpandedChange(true) },
                shape = CircleShape,
                color = colors.surfaceBar,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 6.dp,
                modifier = Modifier.size(48.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Canvas(
                        modifier = Modifier
                            .width(26.dp)
                            .height(42.dp)
                            .offset(y = 5.dp),
                    ) {
                        val toolToShow = if (state.activeTool in DockTools) state.activeTool else ToolKind.HIGHLIGHTER
                        drawIllustratedTool(
                            tool = toolToShow,
                            accent = when (toolToShow) {
                                ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                                ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                                ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF5D4037.toInt())
                                ToolKind.DASHED -> presetColorFor(ToolKind.DASHED, 0xFF8E54E9.toInt())
                                ToolKind.ANNOTATION -> Color(state.activeAnnotationColorArgb or 0xFF000000.toInt())
                                else -> presetColorFor(toolToShow, 0xFF1A1C1E.toInt())
                            },
                        )
                    }
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.Start) {
                // Inline config popover above the expanded dock
                AnimatedVisibility(
                    visible = showInlineConfig,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .width(310.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            when {
                                state.activeTool == ToolKind.ERASER -> {
                                    Text("Eraser", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        EraserMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = state.settings.eraserMode == mode,
                                                onClick = { onSetEraserMode(mode) },
                                                label = { Text(mode.displayName) },
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("Erase Highlighter Only", fontSize = 13.sp, color = colors.textPrimary)
                                        Switch(
                                            checked = state.settings.eraseHighlighterOnly,
                                            onCheckedChange = { onToggleEraseHighlighterOnly() },
                                        )
                                    }
                                    StrokeWidthSlider(
                                        label = "Eraser Radius",
                                        value = state.settings.eraserRadiusPx,
                                        range = 8f..80f,
                                        onValueChange = onSetEraserRadius,
                                    )
                                }

                                state.activeTool == ToolKind.SHAPE -> {
                                    Text("Shape Style", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ShapeKind.entries.filter { it != ShapeKind.STUDY_TAPE }.forEach { kind ->
                                            FilterChip(
                                                selected = state.activeShapeKind == kind,
                                                onClick = { onSelectShapeKind(kind) },
                                                label = { Text(kind.displayName) },
                                            )
                                        }
                                    }
                                }

                                state.activeTool == ToolKind.ANNOTATION -> {
                                    Text("Annotation Style", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        QuoteMarkupKind.entries.forEach { kind ->
                                            FilterChip(
                                                selected = state.activeAnnotationKind == kind,
                                                onClick = { onSelectAnnotationStyle(kind, state.activeAnnotationColorArgb) },
                                                label = { Text(kind.displayName) },
                                            )
                                        }
                                    }
                                    ColorSwatchPicker(
                                        colors = InkColorPalette.HIGHLIGHTER_COLORS,
                                        selectedColorArgb = state.activeAnnotationColorArgb,
                                        onSelect = { c -> onSelectAnnotationStyle(state.activeAnnotationKind, c) },
                                    )
                                    Button(onClick = { showInlineConfig = false; onOpenWordLookup() }) {
                                        Text("Word Lookup & Translate")
                                    }
                                }

                                else -> {
                                    val palette = if (state.activeTool == ToolKind.HIGHLIGHTER) {
                                        InkColorPalette.HIGHLIGHTER_COLORS
                                    } else {
                                        InkColorPalette.PEN_COLORS
                                    }
                                    Text(
                                        text = state.activeTool.displayName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                    )
                                    ColorSwatchPicker(
                                        colors = palette,
                                        selectedColorArgb = activePreset?.activeColorArgb ?: palette.first(),
                                        onSelect = onSelectColor,
                                    )
                                    // 5 numbered width preset buttons (1..5)
                                    val widthCount = activePreset?.widths?.size ?: 5
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        for (i in 0 until widthCount) {
                                            val sel = (activePreset?.widthIndex ?: 0) == i
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(if (sel) colors.drawerSelectedItemBg else Color(0xFF323236))
                                                    .border(
                                                        width = if (sel) 1.5.dp else 0.dp,
                                                        color = if (sel) colors.accentBlue else Color.Transparent,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable { onSelectWidthIndex(i) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "${i + 1}",
                                                    fontSize = 13.sp,
                                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = colors.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                    StrokeWidthSlider(
                                        label = "Stroke Width",
                                        value = activePreset?.activeWidth ?: 4f,
                                        range = if (state.activeTool == ToolKind.HIGHLIGHTER) 8f..48f else 1.5f..24f,
                                        onValueChange = onSelectWidth,
                                    )
                                }
                            }
                        }
                    }
                }

                // Expanded dock wrapper with centered top collapse grab handle
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Top collapse handle (matches Screenshot 4)
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(14.dp)
                                .clickable {
                                    showInlineConfig = false
                                    onExpandedChange(false)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0xFF3E3E42) else Color(0xFFC5C7CE)),
                            )
                        }

                        // Main floating horizontal capsule dock
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceBar,
                            border = BorderStroke(1.dp, colors.pillBorder),
                            shadowElevation = 8.dp,
                            modifier = Modifier.height(66.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .height(66.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Left cap button: PenStyleAdd
                                Box(
                                    modifier = Modifier
                                        .padding(start = 12.dp, end = 4.dp)
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .clickable { onOpenFullPenSheet() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = NoteinIcons.PenStyleAdd,
                                        contentDescription = "Pen Box Settings",
                                        tint = colors.iconPrimary,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }

                                // 10 illustrated vertical tool stems
                                DockTools.forEach { tool ->
                                    val selected = state.activeTool == tool
                                    val lift by animateDpAsState(
                                        targetValue = if (selected) (-9).dp else 0.dp,
                                        label = "pen_lift",
                                    )
                                    val accent = when (tool) {
                                        ToolKind.FOUNTAIN -> presetColorFor(ToolKind.FOUNTAIN, 0xFF1A1C1E.toInt())
                                        ToolKind.ANNOTATION -> Color(state.activeAnnotationColorArgb or 0xFF000000.toInt())
                                        ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                                        ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF5D4037.toInt())
                                        ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                                        ToolKind.ERASER -> Color(0xFFF2918B)
                                        ToolKind.LASSO -> Color(0xFFB5BBC6)
                                        ToolKind.DASHED -> presetColorFor(ToolKind.DASHED, 0xFF8E54E9.toInt())
                                        ToolKind.STUDY_TAPE -> Color(0xFF8EB3F5)
                                        ToolKind.SHAPE -> Color(0xFFD93829)
                                        else -> Color(0xFF81A6FF)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(36.dp)
                                            .height(66.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                if (selected) {
                                                    showInlineConfig = !showInlineConfig
                                                } else {
                                                    showInlineConfig = false
                                                    onSelectTool(tool)
                                                }
                                            },
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Canvas(
                                            modifier = Modifier
                                                .width(26.dp)
                                                .height(62.dp)
                                                .offset(y = lift + 12.dp),
                                        ) {
                                            drawIllustratedTool(tool = tool, accent = accent)
                                        }
                                    }
                                }

                                // Right cap: diagonal color nib circle + width index number ("1")
                                Column(
                                    modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1C1C1E))
                                            .border(1.dp, Color(0xFF424246), CircleShape)
                                            .clickable { showInlineConfig = !showInlineConfig },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Canvas(modifier = Modifier.size(16.dp)) {
                                            drawLine(
                                                color = indicatorColor,
                                                start = Offset(2.5f, size.height - 2.5f),
                                                end = Offset(size.width - 2.5f, 2.5f),
                                                strokeWidth = 5.5f,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${(activePreset?.widthIndex ?: 0) + 1}",
                                        fontSize = 15.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = colors.textPrimary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onCycleWidthIndex() }
                                            .padding(horizontal = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawIllustratedTool(tool: ToolKind, accent: Color) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f

    when (tool) {
        ToolKind.FOUNTAIN -> {
            // Pointed metallic fountain nib with breather hole, slit, dark grip & ink band
            val nib = Path().apply {
                moveTo(cx, 0f)
                lineTo(cx + w * 0.28f, h * 0.28f)
                lineTo(cx + w * 0.19f, h * 0.44f)
                lineTo(cx - w * 0.19f, h * 0.44f)
                lineTo(cx - w * 0.28f, h * 0.28f)
                close()
            }
            drawPath(
                nib,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF9AA0A6), Color(0xFFE8EAED), Color(0xFF8C9197)),
                    startX = cx - w * 0.28f,
                    endX = cx + w * 0.28f,
                ),
            )
            drawLine(Color(0xFF202124), Offset(cx, 1.5f), Offset(cx, h * 0.26f), strokeWidth = 1.4f)
            drawCircle(Color(0xFF202124), radius = 2.0f, center = Offset(cx, h * 0.27f))
            // Barrel
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2A2A2E), Color(0xFF56565C), Color(0xFF232326)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.43f),
                size = Size(w * 0.48f, h * 0.57f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.24f, h * 0.58f),
                size = Size(w * 0.48f, h * 0.08f),
            )
        }

        ToolKind.ANNOTATION -> {
            // Broad split calligraphy/markup nib
            val nib = Path().apply {
                moveTo(cx - w * 0.09f, 0f)
                lineTo(cx + w * 0.09f, 0f)
                lineTo(cx + w * 0.28f, h * 0.30f)
                lineTo(cx + w * 0.19f, h * 0.44f)
                lineTo(cx - w * 0.19f, h * 0.44f)
                lineTo(cx - w * 0.28f, h * 0.30f)
                close()
            }
            drawPath(
                nib,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF8C9197), Color(0xFFF1F3F4), Color(0xFF7D8288)),
                    startX = cx - w * 0.28f,
                    endX = cx + w * 0.28f,
                ),
            )
            drawLine(Color(0xFF1F2024), Offset(cx, 0f), Offset(cx, h * 0.27f), strokeWidth = 1.6f)
            drawCircle(Color(0xFF1F2024), radius = 1.8f, center = Offset(cx, h * 0.27f))
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF333438), Color(0xFF6B6D73), Color(0xFF28292D)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.43f),
                size = Size(w * 0.48f, h * 0.57f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.24f, h * 0.55f),
                size = Size(w * 0.48f, h * 0.07f),
            )
        }

        ToolKind.BALLPOINT -> {
            // Matte tapered cone pen with active ballpoint color tip & barrel ring
            val tip = Path().apply {
                moveTo(cx, 2f)
                lineTo(cx + w * 0.07f, h * 0.12f)
                lineTo(cx - w * 0.07f, h * 0.12f)
                close()
            }
            drawPath(tip, color = accent)
            val cone = Path().apply {
                moveTo(cx - w * 0.07f, h * 0.12f)
                lineTo(cx + w * 0.07f, h * 0.12f)
                lineTo(cx + w * 0.24f, h * 0.44f)
                lineTo(cx - w * 0.24f, h * 0.44f)
                close()
            }
            drawPath(
                cone,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF34353A), Color(0xFF5D5F66), Color(0xFF2B2C30)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2B2C30), Color(0xFF4F5157), Color(0xFF222327)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.44f),
                size = Size(w * 0.48f, h * 0.56f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.24f, h * 0.56f),
                size = Size(w * 0.48f, h * 0.09f),
            )
        }

        ToolKind.PENCIL -> {
            // Shaved wood cone, colored graphite lead, dark ferrule & body
            val wood = Path().apply {
                moveTo(cx, 3f)
                lineTo(cx + w * 0.24f, h * 0.40f)
                lineTo(cx - w * 0.24f, h * 0.40f)
                close()
            }
            drawPath(wood, color = Color(0xFFDFC0A5))
            val lead = Path().apply {
                moveTo(cx, 2f)
                lineTo(cx + w * 0.08f, h * 0.14f)
                lineTo(cx - w * 0.08f, h * 0.14f)
                close()
            }
            drawPath(lead, color = accent)
            // Barrel
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2E2F34), Color(0xFF56585F), Color(0xFF26272B)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.40f),
                size = Size(w * 0.48f, h * 0.60f),
            )
            drawRect(
                color = accent.copy(alpha = 0.9f),
                topLeft = Offset(cx - w * 0.24f, h * 0.46f),
                size = Size(w * 0.48f, h * 0.07f),
            )
        }

        ToolKind.HIGHLIGHTER -> {
            // Angled bright chisel nib, dark collar, gray barrel with color band
            val chisel = Path().apply {
                moveTo(cx - w * 0.12f, h * 0.04f)
                lineTo(cx + w * 0.14f, 0f)
                lineTo(cx + w * 0.14f, h * 0.17f)
                lineTo(cx - w * 0.12f, h * 0.17f)
                close()
            }
            drawPath(chisel, color = accent)
            val neck = Path().apply {
                moveTo(cx - w * 0.18f, h * 0.17f)
                lineTo(cx + w * 0.18f, h * 0.17f)
                lineTo(cx + w * 0.27f, h * 0.34f)
                lineTo(cx - w * 0.27f, h * 0.34f)
                close()
            }
            drawPath(
                neck,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF333438), Color(0xFF5A5C62), Color(0xFF27282C)),
                    startX = cx - w * 0.27f,
                    endX = cx + w * 0.27f,
                ),
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF3A3B40), Color(0xFF686A70), Color(0xFF2E2F34)),
                    startX = cx - w * 0.27f,
                    endX = cx + w * 0.27f,
                ),
                topLeft = Offset(cx - w * 0.27f, h * 0.34f),
                size = Size(w * 0.54f, h * 0.66f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.27f, h * 0.52f),
                size = Size(w * 0.54f, h * 0.09f),
            )
        }

        ToolKind.ERASER -> {
            // Coral-pink rounded rubber tip, metallic ferrule band, dark gray barrel
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFFE07D77), Color(0xFFF6A5A0), Color(0xFFD6726C)),
                    startX = cx - w * 0.25f,
                    endX = cx + w * 0.25f,
                ),
                topLeft = Offset(cx - w * 0.25f, h * 0.08f),
                size = Size(w * 0.50f, h * 0.34f),
                cornerRadius = CornerRadius(10f, 10f),
            )
            drawRect(
                color = Color(0xFFC8CCD0),
                topLeft = Offset(cx - w * 0.25f, h * 0.34f),
                size = Size(w * 0.50f, h * 0.08f),
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2C2D32), Color(0xFF56585F), Color(0xFF232428)),
                    startX = cx - w * 0.25f,
                    endX = cx + w * 0.25f,
                ),
                topLeft = Offset(cx - w * 0.25f, h * 0.42f),
                size = Size(w * 0.50f, h * 0.58f),
            )
        }

        ToolKind.LASSO -> {
            // Diagonal white-and-dark striped cone tip with gray barrel + mini lasso icon
            val cone = Path().apply {
                moveTo(cx, 3f)
                lineTo(cx + w * 0.24f, h * 0.40f)
                lineTo(cx - w * 0.24f, h * 0.40f)
                close()
            }
            clipPath(cone) {
                drawRect(Color(0xFFF2F3F6), Offset(0f, 0f), Size(w, h * 0.42f))
                var y = -6f
                while (y < h * 0.46f) {
                    drawLine(
                        Color(0xFF3A3C42),
                        Offset(0f, y),
                        Offset(w, y + 10f),
                        strokeWidth = 3.2f,
                    )
                    y += 8f
                }
            }
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2F3035), Color(0xFF5B5D64), Color(0xFF25262A)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.40f),
                size = Size(w * 0.48f, h * 0.60f),
            )
            // Small lasso loop emblem
            drawOval(
                color = Color(0xFFE0E2E6),
                topLeft = Offset(cx - 5f, h * 0.53f),
                size = Size(10f, 7f),
                style = Stroke(width = 1.4f),
            )
        }

        ToolKind.DASHED -> {
            // Fine cylindrical felt nib, tapered neck, dark barrel with color ring
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - w * 0.055f, 2f),
                size = Size(w * 0.11f, h * 0.22f),
                cornerRadius = CornerRadius(4f, 4f),
            )
            val neck = Path().apply {
                moveTo(cx - w * 0.14f, h * 0.22f)
                lineTo(cx + w * 0.14f, h * 0.22f)
                lineTo(cx + w * 0.24f, h * 0.36f)
                lineTo(cx - w * 0.24f, h * 0.36f)
                close()
            }
            drawPath(neck, color = Color(0xFF3E4046))
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2E2F34), Color(0xFF575960), Color(0xFF242529)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.36f),
                size = Size(w * 0.48f, h * 0.64f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.24f, h * 0.54f),
                size = Size(w * 0.48f, h * 0.09f),
            )
        }

        ToolKind.STUDY_TAPE -> {
            // Rounded vertical capsule with diagonal sky-blue & white candy stripes
            val capsule = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - w * 0.28f,
                        top = h * 0.06f,
                        right = cx + w * 0.28f,
                        bottom = h + 6f,
                        topLeftCornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
                        topRightCornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
                    ),
                )
            }
            clipPath(capsule) {
                drawRect(Color(0xFFF5F7FA), Offset(0f, 0f), Size(w, h + 6f))
                var y = -12f
                while (y < h + 24f) {
                    drawLine(
                        Color(0xFF8EB3F5),
                        Offset(-4f, y + 14f),
                        Offset(w + 4f, y - 4f),
                        strokeWidth = 6.5f,
                    )
                    y += 14f
                }
            }
        }

        ToolKind.SHAPE -> {
            // Chrome metallic cylinder barrel with red pointed laser/pointer tip
            val tip = Path().apply {
                moveTo(cx, 2f)
                lineTo(cx + w * 0.08f, h * 0.30f)
                lineTo(cx - w * 0.08f, h * 0.30f)
                close()
            }
            drawPath(tip, color = Color(0xFFD93829))
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF4F5156), Color(0xFFEAEEF2), Color(0xFF3E4044), Color(0xFFC2C6CC), Color(0xFF3A3B3F)),
                    startX = cx - w * 0.26f,
                    endX = cx + w * 0.26f,
                ),
                topLeft = Offset(cx - w * 0.26f, h * 0.30f),
                size = Size(w * 0.52f, h * 0.70f),
            )
            drawRect(
                color = Color(0xFF1F2024),
                topLeft = Offset(cx - w * 0.26f, h * 0.58f),
                size = Size(w * 0.52f, 2.5f),
            )
        }

        else -> {
            clipRect {
                drawRect(accent, Offset(cx - w * 0.2f, h * 0.2f), Size(w * 0.4f, h * 0.8f))
            }
        }
    }
}
