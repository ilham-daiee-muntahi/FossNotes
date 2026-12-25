package com.fossnotes.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.Star
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.FavoriteBrushPreset
import com.fossnotes.core.model.PenPreset
import com.fossnotes.core.model.ToolKind
import java.util.Locale
import kotlin.math.roundToInt

enum class PenDockEdge {
    LEFT,
    RIGHT,
    TOP,
    BOTTOM;

    val isHorizontal: Boolean get() = this == TOP || this == BOTTOM

    companion object {
        fun fromName(name: String): PenDockEdge =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: LEFT
    }
}

private val DockTools: List<ToolKind> = listOf(
    ToolKind.FOUNTAIN,
    ToolKind.CALLIGRAPHY,
    ToolKind.BALLPOINT,
    ToolKind.PENCIL,
    ToolKind.HIGHLIGHTER,
    ToolKind.ERASER,
    ToolKind.LASSO,
    ToolKind.SHAPE,
    ToolKind.LASER,
)

@Composable
fun CollapsiblePenBoxDock(
    state: EditorUiState,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectTool: (ToolKind) -> Unit,
    popoverCallbacks: ToolPopoverCallbacks,
    dockEdge: PenDockEdge = PenDockEdge.fromName(state.settings.penDockEdge),
    dockOffsetFraction: Float = state.settings.penDockOffsetFraction,
    onDockPositionChanged: (edge: PenDockEdge, offsetFraction: Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    var showToolPopover by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var dockSize by remember { mutableStateOf(IntSize.Zero) }
    var popoverSize by remember { mutableStateOf(IntSize.Zero) }

    val activePreset: PenPreset? = state.activePreset
    fun presetColorFor(tool: ToolKind, fallback: Int): Color {
        val argb = state.presets.firstOrNull { it.toolKind == tool }?.activeColorArgb ?: fallback
        return Color(argb)
    }

    val indicatorColorArgb = remember(state.activeTool, state.presets, state.settings.laserColorArgb) {
        when (state.activeTool) {
            ToolKind.ERASER -> 0xFFF2918B.toInt()
            ToolKind.LASSO -> 0xFFD0D4DC.toInt()
            ToolKind.LASER -> state.settings.laserColorArgb
            ToolKind.SHAPE -> state.presets.firstOrNull { it.toolKind == ToolKind.SHAPE }?.activeColorArgb
                ?: state.presets.firstOrNull { it.toolKind == ToolKind.FOUNTAIN }?.activeColorArgb
                ?: 0xFF3E7BFA.toInt()
            else -> state.presets.firstOrNull { it.toolKind == state.activeTool }?.activeColorArgb
                ?: 0xFFE5E7EB.toInt()
        }
    }
    val indicatorOpacityPct = ((AndroidColor.alpha(indicatorColorArgb) / 255f) * 100f).roundToInt().coerceIn(0, 100)

    val thicknessReadout = remember(
        state.activeTool,
        activePreset,
        state.settings.eraserRadiusPx,
        state.settings.shapeStrokeWidth,
        state.settings.lassoMode,
        state.settings.laserFadeSeconds,
    ) {
        when (state.activeTool) {
            ToolKind.FOUNTAIN -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 4f) / 8f).coerceIn(0.1f, 10f))
            ToolKind.CALLIGRAPHY -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 8f) / 5.3f).coerceIn(0.2f, 10f))
            ToolKind.BALLPOINT, ToolKind.PENCIL -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 2.4f) / 12f).coerceIn(0.1f, 6f))
            ToolKind.HIGHLIGHTER -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 16f) / 16f).coerceIn(0.5f, 4f))
            ToolKind.ERASER -> "${(((state.settings.eraserRadiusPx - 10f) / 10f + 1f).toInt()).coerceIn(1, 6)}"
            ToolKind.SHAPE -> String.format(Locale.US, "%.1f", (state.settings.shapeStrokeWidth / 12f).coerceIn(0.1f, 5f))
            ToolKind.LASSO -> state.settings.lassoMode.displayName.take(4)
            ToolKind.LASER -> String.format(Locale.US, "%.1fs", state.settings.laserFadeSeconds)
            else -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 4f) / 8f).coerceIn(0.1f, 10f))
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        val boxMaxW = maxWidth
        val boxMaxH = maxHeight
        val containerW = with(density) { boxMaxW.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { boxMaxH.toPx() }.coerceAtLeast(1f)
        val edgePadPx = with(density) { 10.dp.toPx() }
        val bottomPadPx = with(density) { 14.dp.toPx() }
        val gapPx = with(density) { 10.dp.toPx() }

        val effDockW = dockSize.width.toFloat().coerceAtLeast(with(density) { 48.dp.toPx() })
        val effDockH = dockSize.height.toFloat().coerceAtLeast(with(density) { 48.dp.toPx() })

        val maxAvailX = (containerW - effDockW - edgePadPx * 2f).coerceAtLeast(0f)
        val maxAvailY = (containerH - effDockH - edgePadPx - bottomPadPx).coerceAtLeast(0f)

        val baseX = when (dockEdge) {
            PenDockEdge.LEFT -> edgePadPx
            PenDockEdge.RIGHT -> (containerW - effDockW - edgePadPx).coerceAtLeast(edgePadPx)
            PenDockEdge.TOP, PenDockEdge.BOTTOM -> edgePadPx + dockOffsetFraction.coerceIn(0.05f, 0.95f) * maxAvailX
        }
        val baseY = when (dockEdge) {
            PenDockEdge.TOP -> edgePadPx
            PenDockEdge.BOTTOM -> (containerH - effDockH - bottomPadPx).coerceAtLeast(edgePadPx)
            PenDockEdge.LEFT, PenDockEdge.RIGHT -> edgePadPx + dockOffsetFraction.coerceIn(0.05f, 0.95f) * maxAvailY
        }

        val currentX = (baseX + dragDelta.x).coerceIn(edgePadPx * 0.5f, (containerW - effDockW - edgePadPx * 0.5f).coerceAtLeast(0f))
        val currentY = (baseY + dragDelta.y).coerceIn(edgePadPx * 0.5f, (containerH - effDockH - edgePadPx * 0.5f).coerceAtLeast(0f))

        fun finishDockDrag() {
            val centerX = currentX + effDockW * 0.5f
            val centerY = currentY + effDockH * 0.5f
            val dLeft = centerX
            val dRight = containerW - centerX
            val dTop = centerY
            val dBottom = containerH - centerY
            val bestEdge = when (minOf(dLeft, dRight, dTop, dBottom)) {
                dLeft -> PenDockEdge.LEFT
                dRight -> PenDockEdge.RIGHT
                dTop -> PenDockEdge.TOP
                else -> PenDockEdge.BOTTOM
            }
            val newFrac = if (bestEdge.isHorizontal) {
                (centerX / containerW).coerceIn(0.08f, 0.92f)
            } else {
                (centerY / containerH).coerceIn(0.08f, 0.92f)
            }
            isDragging = false
            dragDelta = Offset.Zero
            onDockPositionChanged(bestEdge, newFrac)
        }

        // Click-outside scrim to close tool settings popover cleanly
        if (expanded && showToolPopover) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { showToolPopover = false },
            )
        }

        // Auto-anchored ToolSettingsPopover positioned cleanly beside whichever edge the toolbox is docked on
        if (expanded && showToolPopover && !isDragging) {
            val popW = popoverSize.width.toFloat().coerceAtLeast(with(density) { 268.dp.toPx() })
            val popH = popoverSize.height.toFloat().coerceAtLeast(with(density) { 260.dp.toPx() })
            val popX = when (dockEdge) {
                PenDockEdge.LEFT -> (currentX + effDockW + gapPx).coerceIn(edgePadPx, (containerW - popW - edgePadPx).coerceAtLeast(edgePadPx))
                PenDockEdge.RIGHT -> (currentX - popW - gapPx).coerceIn(edgePadPx, (containerW - popW - edgePadPx).coerceAtLeast(edgePadPx))
                PenDockEdge.TOP, PenDockEdge.BOTTOM -> (currentX + effDockW * 0.5f - popW * 0.5f).coerceIn(edgePadPx, (containerW - popW - edgePadPx).coerceAtLeast(edgePadPx))
            }
            val popY = when (dockEdge) {
                PenDockEdge.TOP -> (currentY + effDockH + gapPx).coerceIn(edgePadPx, (containerH - popH - edgePadPx).coerceAtLeast(edgePadPx))
                PenDockEdge.BOTTOM -> (currentY - popH - gapPx).coerceIn(edgePadPx, (containerH - popH - edgePadPx).coerceAtLeast(edgePadPx))
                PenDockEdge.LEFT, PenDockEdge.RIGHT -> (currentY + effDockH - popH).coerceIn(edgePadPx, (containerH - popH - edgePadPx).coerceAtLeast(edgePadPx))
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(popX.roundToInt(), popY.roundToInt()) }
                    .onSizeChanged { popoverSize = it },
            ) {
                ToolSettingsPopover(
                    state = state,
                    callbacks = popoverCallbacks,
                )
            }
        }

        // Main Dock (Collapsed draggable pill OR Expanded 4-edge adaptive vertical/horizontal toolbox)
        Box(
            modifier = Modifier
                .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
                .onSizeChanged { dockSize = it },
        ) {
            val activeBorderColor = if (isDragging) colors.accentBlue else colors.pillBorder

            if (!expanded) {
                // Collapsed floating pen pill — tap to expand, drag to dock to any of the 4 edges!
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceBar,
                    border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                    shadowElevation = if (isDragging) 14.dp else 8.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .pointerInput(dockEdge, dockOffsetFraction) {
                            detectDragGestures(
                                onDragStart = {
                                    isDragging = true
                                    showToolPopover = false
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragDelta += dragAmount
                                },
                                onDragEnd = { finishDockDrag() },
                                onDragCancel = {
                                    isDragging = false
                                    dragDelta = Offset.Zero
                                },
                            )
                        }
                        .clickable { onExpandedChange(true) },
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
                            val toolToShow = if (state.activeTool in DockTools) state.activeTool else ToolKind.FOUNTAIN
                            drawIllustratedTool(
                                tool = toolToShow,
                                accent = when (toolToShow) {
                                    ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                                    ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                                    ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF8D6E63.toInt())
                                    ToolKind.CALLIGRAPHY -> presetColorFor(ToolKind.CALLIGRAPHY, 0xFF3E7BFA.toInt())
                                    ToolKind.LASER -> Color(state.settings.laserColorArgb)
                                    else -> presetColorFor(toolToShow, 0xFFE5E7EB.toInt())
                                },
                            )
                        }
                    }
                }
            } else {
                val dragHandleModifier = Modifier.pointerInput(dockEdge, dockOffsetFraction, containerW, containerH) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            showToolPopover = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragDelta += dragAmount
                        },
                        onDragEnd = { finishDockDrag() },
                        onDragCancel = {
                            isDragging = false
                            dragDelta = Offset.Zero
                        },
                    )
                }

                val collapseIcon = when (dockEdge) {
                    PenDockEdge.LEFT -> Icons.Default.ChevronLeft
                    PenDockEdge.RIGHT -> Icons.Default.ChevronRight
                    PenDockEdge.TOP -> Icons.Default.ExpandLess
                    PenDockEdge.BOTTOM -> Icons.Default.ExpandMore
                }

                if (dockEdge.isHorizontal) {
                    // Horizontal Bar mode (docked on TOP or BOTTOM edge)
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                        shadowElevation = if (isDragging) 14.dp else 10.dp,
                        modifier = Modifier
                            .height(54.dp)
                            .widthIn(max = (boxMaxW - 20.dp).coerceAtLeast(240.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Drag handle
                            Box(
                                modifier = Modifier
                                    .size(width = 26.dp, height = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(dragHandleModifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.DragIndicator,
                                    contentDescription = "Drag toolbox",
                                    tint = if (isDragging) colors.accentBlue else colors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            DockTools.forEach { tool ->
                                val selected = state.activeTool == tool
                                val slideUp by animateDpAsState(
                                    targetValue = if (selected) (-4).dp else 0.dp,
                                    label = "bar_tool_slide",
                                )
                                val accent = when (tool) {
                                    ToolKind.FOUNTAIN -> presetColorFor(ToolKind.FOUNTAIN, 0xFFE5E7EB.toInt())
                                    ToolKind.CALLIGRAPHY -> presetColorFor(ToolKind.CALLIGRAPHY, 0xFF3E7BFA.toInt())
                                    ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                                    ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF8D6E63.toInt())
                                    ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                                    ToolKind.ERASER -> Color(0xFFF2918B)
                                    ToolKind.LASSO -> Color(0xFFD0D4DC)
                                    ToolKind.SHAPE -> presetColorFor(ToolKind.SHAPE, 0xFF3E7BFA.toInt())
                                    ToolKind.LASER -> Color(state.settings.laserColorArgb)
                                    else -> colors.accentBlue
                                }
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
                                        .clickable {
                                            if (selected) {
                                                showToolPopover = !showToolPopover
                                            } else {
                                                onSelectTool(tool)
                                                showToolPopover = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Canvas(
                                        modifier = Modifier
                                            .offset(y = slideUp)
                                            .width(24.dp)
                                            .height(36.dp),
                                    ) {
                                        drawIllustratedTool(tool = tool, accent = accent)
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(1.dp)
                                    .height(24.dp)
                                    .background(colors.popoverDivider),
                            )

                            Text(
                                text = thicknessReadout,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showToolPopover = !showToolPopover }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )

                            CheckeredColorDot(
                                colorArgb = indicatorColorArgb,
                                size = 22.dp,
                                borderColor = Color.White.copy(alpha = 0.85f),
                                borderWidth = 1.5.dp,
                                modifier = Modifier.clickable { showToolPopover = !showToolPopover },
                            )

                            Spacer(Modifier.width(4.dp))

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0xFF333338) else Color(0xFFE5E8EE))
                                    .clickable {
                                        showToolPopover = false
                                        onExpandedChange(false)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = collapseIcon,
                                    contentDescription = "Collapse tool dock",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                } else {
                    // Vertical Rail mode (docked on LEFT or RIGHT edge)
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                        shadowElevation = if (isDragging) 14.dp else 10.dp,
                        modifier = Modifier
                            .width(54.dp)
                            .heightIn(max = (boxMaxH - 28.dp).coerceAtLeast(220.dp)),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // Drag handle at top of vertical rail
                            Box(
                                modifier = Modifier
                                    .size(width = 40.dp, height = 24.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(dragHandleModifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.DragIndicator,
                                    contentDescription = "Drag toolbox",
                                    tint = if (isDragging) colors.accentBlue else colors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            DockTools.forEach { tool ->
                                val selected = state.activeTool == tool
                                val slideDir = if (dockEdge == PenDockEdge.RIGHT) -5.dp else 5.dp
                                val slideX by animateDpAsState(
                                    targetValue = if (selected) slideDir else 0.dp,
                                    label = "rail_tool_slide",
                                )
                                val accent = when (tool) {
                                    ToolKind.FOUNTAIN -> presetColorFor(ToolKind.FOUNTAIN, 0xFFE5E7EB.toInt())
                                    ToolKind.CALLIGRAPHY -> presetColorFor(ToolKind.CALLIGRAPHY, 0xFF3E7BFA.toInt())
                                    ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                                    ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF8D6E63.toInt())
                                    ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                                    ToolKind.ERASER -> Color(0xFFF2918B)
                                    ToolKind.LASSO -> Color(0xFFD0D4DC)
                                    ToolKind.SHAPE -> presetColorFor(ToolKind.SHAPE, 0xFF3E7BFA.toInt())
                                    ToolKind.LASER -> Color(state.settings.laserColorArgb)
                                    else -> colors.accentBlue
                                }
                                Box(
                                    modifier = Modifier
                                        .size(width = 46.dp, height = 36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
                                        .clickable {
                                            if (selected) {
                                                showToolPopover = !showToolPopover
                                            } else {
                                                onSelectTool(tool)
                                                showToolPopover = true
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Canvas(
                                        modifier = Modifier
                                            .offset(x = slideX)
                                            .width(40.dp)
                                            .height(26.dp),
                                    ) {
                                        val rotDeg = if (dockEdge == PenDockEdge.RIGHT) -90f else 90f
                                        rotate(degrees = rotDeg, pivot = Offset(size.width * 0.5f, size.height * 0.5f)) {
                                            drawIllustratedTool(tool = tool, accent = accent)
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                color = colors.popoverDivider,
                            )

                            Text(
                                text = thicknessReadout,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showToolPopover = !showToolPopover }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )

                            CheckeredColorDot(
                                colorArgb = indicatorColorArgb,
                                size = 22.dp,
                                borderColor = Color.White.copy(alpha = 0.85f),
                                borderWidth = 1.5.dp,
                                modifier = Modifier.clickable { showToolPopover = !showToolPopover },
                            )
                            if (indicatorOpacityPct < 100 && state.activeTool != ToolKind.ERASER && state.activeTool != ToolKind.LASSO) {
                                Text(
                                    text = "${indicatorOpacityPct}%",
                                    fontSize = 9.sp,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                )
                            }

                            Spacer(Modifier.height(2.dp))

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0xFF333338) else Color(0xFFE5E8EE))
                                    .clickable {
                                        showToolPopover = false
                                        onExpandedChange(false)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = collapseIcon,
                                    contentDescription = "Collapse tool dock",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact floating Quick Pen Favorites Bar displaying pinned brush+color+opacity+width presets.
 * 1-tap switches brush immediately; long-press unpins the preset.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickPenFavoritesStrip(
    favorites: List<FavoriteBrushPreset>,
    activeTool: ToolKind,
    activeColorArgb: Int,
    activeWidth: Float,
    onApply: (FavoriteBrushPreset) -> Unit,
    onUnpin: (FavoriteBrushPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (favorites.isEmpty()) return
    val colors = NoteinTheme.colors

    Surface(
        shape = CircleShape,
        color = colors.surfaceBar.copy(alpha = 0.94f),
        border = BorderStroke(0.75.dp, colors.pillBorder),
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Pinned brushes",
                tint = Color(0xFFFFC107),
                modifier = Modifier.size(14.dp),
            )
            favorites.forEach { fav ->
                val isSelected = activeTool == fav.toolKind &&
                    activeColorArgb == fav.colorArgb &&
                    kotlin.math.abs(activeWidth - fav.strokeWidth) < 0.25f
                val shortTool = when (fav.toolKind) {
                    ToolKind.FOUNTAIN -> "Ftn"
                    ToolKind.CALLIGRAPHY -> "Cal"
                    ToolKind.BALLPOINT -> "Pen"
                    ToolKind.PENCIL -> "Pnc"
                    ToolKind.HIGHLIGHTER -> "Hi"
                    else -> fav.toolKind.displayName.take(3)
                }
                val opacityPct = ((AndroidColor.alpha(fav.colorArgb) / 255f) * 100f).roundToInt()
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) colors.drawerSelectedItemBg else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.2.dp else 0.75.dp,
                            color = if (isSelected) colors.accentBlue else colors.pillBorder,
                            shape = CircleShape,
                        )
                        .combinedClickable(
                            onClick = { onApply(fav) },
                            onLongClick = { onUnpin(fav) },
                        )
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    CheckeredColorDot(colorArgb = fav.colorArgb, size = 14.dp, borderWidth = 1.dp)
                    Text(
                        text = if (opacityPct < 100) "$shortTool ${opacityPct}%" else shortTool,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) colors.accentBlue else colors.textPrimary,
                        maxLines = 1,
                    )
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

        ToolKind.CALLIGRAPHY, ToolKind.ANNOTATION -> {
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
            // Precision technical drafting stylus with geometric accent tip
            val tip = Path().apply {
                moveTo(cx, 2f)
                lineTo(cx + w * 0.16f, h * 0.30f)
                lineTo(cx - w * 0.16f, h * 0.30f)
                close()
            }
            drawPath(tip, color = accent)
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF4F5156), Color(0xFFEAEEF2), Color(0xFF3E4044), Color(0xFFC2C6CC), Color(0xFF3A3B3F)),
                    startX = cx - w * 0.24f,
                    endX = cx + w * 0.24f,
                ),
                topLeft = Offset(cx - w * 0.24f, h * 0.30f),
                size = Size(w * 0.48f, h * 0.70f),
            )
            // Mini triangle emblem
            val tri = Path().apply {
                moveTo(cx, h * 0.50f)
                lineTo(cx + w * 0.14f, h * 0.66f)
                lineTo(cx - w * 0.14f, h * 0.66f)
                close()
            }
            drawPath(tri, color = Color(0xFF1F2024), style = Stroke(width = 1.6f))
        }

        ToolKind.LASER -> {
            // Glowing neon emitter dot + brushed metallic presenter wand
            drawCircle(color = accent.copy(alpha = 0.32f), radius = w * 0.24f, center = Offset(cx, h * 0.14f))
            drawCircle(color = accent, radius = w * 0.12f, center = Offset(cx, h * 0.14f))
            drawCircle(color = Color.White, radius = w * 0.05f, center = Offset(cx, h * 0.14f))
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF28292E), Color(0xFF60636B), Color(0xFF232428)),
                    startX = cx - w * 0.22f,
                    endX = cx + w * 0.22f,
                ),
                topLeft = Offset(cx - w * 0.22f, h * 0.30f),
                size = Size(w * 0.44f, h * 0.70f),
            )
            drawRect(
                color = accent,
                topLeft = Offset(cx - w * 0.22f, h * 0.48f),
                size = Size(w * 0.44f, h * 0.08f),
            )
        }

        else -> {
            clipRect {
                drawRect(accent, Offset(cx - w * 0.2f, h * 0.2f), Size(w * 0.4f, h * 0.8f))
            }
        }
    }
}
