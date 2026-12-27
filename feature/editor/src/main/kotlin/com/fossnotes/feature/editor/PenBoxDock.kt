package com.fossnotes.feature.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.CanvasInversionMode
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
    ToolKind.STUDY_TAPE,
    ToolKind.ERASER,
    ToolKind.LASSO,
    ToolKind.SHAPE,
    ToolKind.LASER,
)

private fun lucideIconForDockTool(tool: ToolKind): ImageVector = when (tool) {
    ToolKind.FOUNTAIN -> LucideIcons.PenTool
    ToolKind.CALLIGRAPHY -> LucideIcons.Feather
    ToolKind.BALLPOINT -> LucideIcons.PenLine
    ToolKind.PENCIL -> LucideIcons.Pencil
    ToolKind.HIGHLIGHTER -> LucideIcons.Highlighter
    ToolKind.STUDY_TAPE -> LucideIcons.StudyTape
    ToolKind.ERASER -> LucideIcons.Eraser
    ToolKind.LASSO -> LucideIcons.Lasso
    ToolKind.SHAPE -> LucideIcons.Shapes
    ToolKind.LASER -> LucideIcons.WandSparkles
    else -> LucideIcons.PenTool
}

private fun hasInkAccentBar(tool: ToolKind): Boolean = when (tool) {
    ToolKind.FOUNTAIN,
    ToolKind.CALLIGRAPHY,
    ToolKind.BALLPOINT,
    ToolKind.PENCIL,
    ToolKind.HIGHLIGHTER,
    ToolKind.STUDY_TAPE,
    ToolKind.SHAPE,
    ToolKind.LASER,
    -> true
    else -> false
}

private class DockCoordsRef(var value: LayoutCoordinates? = null)

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

/**
 * Jitter-free free 2D drag modifier that maps pointer events into the static parent container's
 * coordinate space (avoiding the self-cancelling local-offset feedback loop and deprecated
 * `Modifier.composed` SubcomposeLayout overhead).
 */
@Composable
private fun rememberFreeDockDragModifier(
    containerCoordsRef: DockCoordsRef,
    currentX: Float,
    currentY: Float,
    maxAvailX: Float,
    maxAvailY: Float,
    edgePadPx: Float,
    onDragStart: () -> Unit,
    onPositionFractionUpdate: (xFrac: Float, yFrac: Float) -> Unit,
    onDragCommit: (xFrac: Float, yFrac: Float) -> Unit,
    onTap: (() -> Unit)? = null,
): Modifier {
    val nodeCoordsRef = remember { DockCoordsRef() }
    val latestX by rememberUpdatedState(currentX)
    val latestY by rememberUpdatedState(currentY)
    val latestMaxAvailX by rememberUpdatedState(maxAvailX)
    val latestMaxAvailY by rememberUpdatedState(maxAvailY)
    val latestPad by rememberUpdatedState(edgePadPx)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnUpdate by rememberUpdatedState(onPositionFractionUpdate)
    val latestOnCommit by rememberUpdatedState(onDragCommit)
    val latestOnTap by rememberUpdatedState(onTap)

    return Modifier
        .onGloballyPositioned { nodeCoordsRef.value = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val cCoords = containerCoordsRef.value
                val nCoords = nodeCoordsRef.value
                if (cCoords == null || nCoords == null || !cCoords.isAttached || !nCoords.isAttached) {
                    return@awaitEachGesture
                }
                val startPointerInContainer = runCatching {
                    cCoords.localPositionOf(nCoords, down.position)
                }.getOrNull() ?: return@awaitEachGesture
                val startDockX = latestX.finiteOr(latestPad)
                val startDockY = latestY.finiteOr(latestPad)
                val touchSlop = viewConfiguration.touchSlop
                var dragged = false
                var committed = false
                val initAvailX = latestMaxAvailX.coerceAtLeast(1f)
                val initAvailY = latestMaxAvailY.coerceAtLeast(1f)
                var lastXFrac = ((startDockX - latestPad) / initAvailX).finiteOr(0f).coerceIn(0f, 1f)
                var lastYFrac = ((startDockY - latestPad) / initAvailY).finiteOr(0f).coerceIn(0f, 1f)

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (dragged) {
                            change.consume()
                            committed = true
                            latestOnCommit(lastXFrac, lastYFrac)
                        } else if (!change.isConsumed && latestOnTap != null) {
                            change.consume()
                            latestOnTap?.invoke()
                        }
                        break
                    }
                    // If a child drag handler (like the dedicated grip handle or inner scroll) already claimed this drag, yield
                    if (!dragged && change.isConsumed) {
                        continue
                    }
                    val curContainer = containerCoordsRef.value
                    val curNode = nodeCoordsRef.value
                    if (curContainer == null || curNode == null || !curContainer.isAttached || !curNode.isAttached) {
                        continue
                    }
                    val curPointerInContainer = runCatching {
                        curContainer.localPositionOf(curNode, change.position)
                    }.getOrNull() ?: continue
                    val totalDelta = curPointerInContainer - startPointerInContainer
                    if (!dragged && totalDelta.getDistance() > touchSlop) {
                        dragged = true
                        latestOnDragStart()
                    }
                    if (dragged) {
                        change.consume()
                        val availX = latestMaxAvailX.coerceAtLeast(1f)
                        val availY = latestMaxAvailY.coerceAtLeast(1f)
                        val pad = latestPad
                        val nextX = (startDockX + totalDelta.x).finiteOr(pad).coerceIn(pad, pad + availX)
                        val nextY = (startDockY + totalDelta.y).finiteOr(pad).coerceIn(pad, pad + availY)
                        lastXFrac = ((nextX - pad) / availX).finiteOr(0f).coerceIn(0f, 1f)
                        lastYFrac = ((nextY - pad) / availY).finiteOr(0f).coerceIn(0f, 1f)
                        latestOnUpdate(lastXFrac, lastYFrac)
                    }
                }
                if (dragged && !committed) {
                    latestOnCommit(lastXFrac, lastYFrac)
                }
            }
        }
}

@Composable
fun CollapsiblePenBoxDock(
    state: EditorUiState,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectTool: (ToolKind) -> Unit,
    popoverCallbacks: ToolPopoverCallbacks,
    freeXFraction: Float = state.settings.penDockFreeX,
    freeYFraction: Float = state.settings.penDockFreeY,
    isHorizontal: Boolean = state.settings.penDockHorizontal,
    onFreePositionChanged: (xFraction: Float, yFraction: Float, horizontal: Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    var showToolPopover by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    val containerCoordsRef = remember { DockCoordsRef() }
    var dockSize by remember { mutableStateOf(IntSize.Zero) }
    var popoverSize by remember { mutableStateOf(IntSize.Zero) }
    var liveXFrac by remember { mutableFloatStateOf(freeXFraction.finiteOr(0f).coerceIn(0f, 1f)) }
    var liveYFrac by remember { mutableFloatStateOf(freeYFraction.finiteOr(0.5f).coerceIn(0f, 1f)) }
    var liveHorizontal by remember { mutableStateOf(isHorizontal) }

    LaunchedEffect(freeXFraction, freeYFraction, isHorizontal) {
        if (!isDragging) {
            liveXFrac = freeXFraction.finiteOr(0f).coerceIn(0f, 1f)
            liveYFrac = freeYFraction.finiteOr(0.5f).coerceIn(0f, 1f)
            liveHorizontal = isHorizontal
        }
    }

    val activePreset: PenPreset? = state.activePreset
    // Display the true selected color without substituting black with gray
    fun presetColorFor(tool: ToolKind, fallback: Int): Color {
        val argb = state.presets.firstOrNull { it.toolKind == tool }?.activeColorArgb ?: fallback
        return Color(argb).copy(alpha = 1f)
    }

    var editingQuickSlot by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }

    val indicatorColorArgb = remember(
        state.activeTool,
        state.presets,
        state.settings.laserColorArgb,
        state.settings.studyTapeColorArgb,
    ) {
        when (state.activeTool) {
            ToolKind.ERASER -> 0xFFF2918B.toInt()
            ToolKind.LASSO -> 0xFFD0D4DC.toInt()
            ToolKind.LASER -> state.settings.laserColorArgb
            ToolKind.STUDY_TAPE -> state.settings.studyTapeColorArgb
            ToolKind.SHAPE -> state.presets.firstOrNull { it.toolKind == ToolKind.SHAPE }?.activeColorArgb
                ?: state.presets.firstOrNull { it.toolKind == ToolKind.FOUNTAIN }?.activeColorArgb
                ?: 0xFF3E7BFA.toInt()
            else -> state.presets.firstOrNull { it.toolKind == state.activeTool }?.activeColorArgb
                ?: 0xFF000000.toInt()
        }
    }
    val indicatorOpacityPct = ((AndroidColor.alpha(indicatorColorArgb) / 255f) * 100f).roundToInt().coerceIn(0, 100)

    // 4 quick-switch color dots right on the Pen Box rail (customizable via long-press or popover!)
    val isDarkCanvas = state.settings.effectiveCanvasInversionMode() != CanvasInversionMode.OFF
    val quickColorSwatches = remember(
        state.activeTool,
        state.settings.quickPenColors,
        state.settings.quickHighlighterColors,
        colors.isDark,
        isDarkCanvas,
    ) {
        when (state.activeTool) {
            ToolKind.HIGHLIGHTER -> resolveQuickColorSlots(
                isHighlighter = true,
                savedPenSlots = state.settings.quickPenColors,
                savedHighlighterSlots = state.settings.quickHighlighterColors,
                isDarkUiOrCanvas = colors.isDark || isDarkCanvas,
            )
            ToolKind.STUDY_TAPE -> listOf(
                0xF0FFCA28.toInt(),
                0xF042A5F5.toInt(),
                0xF066BB6A.toInt(),
                0xF0F06292.toInt(),
            )
            ToolKind.LASER -> listOf(
                0xFFFF1744.toInt(),
                0xFF3E7BFA.toInt(),
                0xFF00E676.toInt(),
                0xFFFFEA00.toInt(),
            )
            else -> resolveQuickColorSlots(
                isHighlighter = false,
                savedPenSlots = state.settings.quickPenColors,
                savedHighlighterSlots = state.settings.quickHighlighterColors,
                isDarkUiOrCanvas = colors.isDark || isDarkCanvas,
            )
        }
    }
    val canCustomizeCurrentQuickSlots = state.activeTool != ToolKind.LASER && state.activeTool != ToolKind.STUDY_TAPE

    val thicknessReadout = remember(
        state.activeTool,
        activePreset,
        state.settings.eraserRadiusPx,
        state.settings.shapeStrokeWidth,
        state.settings.lassoMode,
        state.settings.laserFadeSeconds,
        state.settings.studyTapeColorArgb,
    ) {
        when (state.activeTool) {
            ToolKind.FOUNTAIN -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 4f) / 8f).coerceIn(0.1f, 10f))
            ToolKind.CALLIGRAPHY -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 8f) / 5.3f).coerceIn(0.2f, 10f))
            ToolKind.BALLPOINT, ToolKind.PENCIL -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 2.4f) / 12f).coerceIn(0.1f, 6f))
            ToolKind.HIGHLIGHTER -> String.format(Locale.US, "%.1f", ((activePreset?.activeWidth ?: 16f) / 16f).coerceIn(0.5f, 4f))
            ToolKind.STUDY_TAPE -> "${((AndroidColor.alpha(state.settings.studyTapeColorArgb) / 255f) * 100f).roundToInt().coerceIn(5, 100)}%"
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
            .navigationBarsPadding()
            .onGloballyPositioned { containerCoordsRef.value = it },
    ) {
        val boxMaxW = maxWidth
        val boxMaxH = maxHeight
        val containerW = with(density) { boxMaxW.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { boxMaxH.toPx() }.coerceAtLeast(1f)
        val edgePadPx = with(density) { 8.dp.toPx() }
        val bottomPadPx = with(density) { 12.dp.toPx() }
        val gapPx = with(density) { 10.dp.toPx() }

        val effDockW = dockSize.width.toFloat().coerceAtLeast(with(density) { 46.dp.toPx() })
        val effDockH = dockSize.height.toFloat().coerceAtLeast(with(density) { 46.dp.toPx() })

        val maxAvailX = (containerW - effDockW - edgePadPx * 2f).coerceAtLeast(0f)
        val maxAvailY = (containerH - effDockH - edgePadPx - bottomPadPx).coerceAtLeast(0f)

        val currentX = (edgePadPx + liveXFrac.finiteOr(0f).coerceIn(0f, 1f) * maxAvailX).finiteOr(edgePadPx)
        val currentY = (edgePadPx + liveYFrac.finiteOr(0.5f).coerceIn(0f, 1f) * maxAvailY).finiteOr(edgePadPx)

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

        // Smart auto-anchored ToolSettingsPopover around any freely floating dock position
        if (expanded && showToolPopover && !isDragging) {
            val popW = popoverSize.width.toFloat().coerceAtLeast(with(density) { 268.dp.toPx() })
            val popH = popoverSize.height.toFloat().coerceAtLeast(with(density) { 260.dp.toPx() })
            val spaceRight = containerW - (currentX + effDockW + gapPx) - edgePadPx
            val spaceLeft = currentX - gapPx - edgePadPx
            val spaceBelow = containerH - (currentY + effDockH + gapPx) - bottomPadPx
            val spaceAbove = currentY - gapPx - edgePadPx

            val (popX, popY) = if (liveHorizontal) {
                val px = (currentX + effDockW * 0.5f - popW * 0.5f)
                    .finiteOr(edgePadPx)
                    .coerceIn(edgePadPx, (containerW - popW - edgePadPx).coerceAtLeast(edgePadPx))
                val py = if (spaceBelow >= popH || spaceBelow >= spaceAbove) {
                    (currentY + effDockH + gapPx).finiteOr(edgePadPx)
                        .coerceIn(edgePadPx, (containerH - popH - bottomPadPx).coerceAtLeast(edgePadPx))
                } else {
                    (currentY - popH - gapPx).finiteOr(edgePadPx)
                        .coerceIn(edgePadPx, (containerH - popH - bottomPadPx).coerceAtLeast(edgePadPx))
                }
                px to py
            } else {
                val px = when {
                    spaceRight >= popW -> currentX + effDockW + gapPx
                    spaceLeft >= popW -> currentX - popW - gapPx
                    spaceRight >= spaceLeft -> (currentX + effDockW + gapPx)
                    else -> (currentX - popW - gapPx)
                }.finiteOr(edgePadPx)
                    .coerceIn(edgePadPx, (containerW - popW - edgePadPx).coerceAtLeast(edgePadPx))
                val py = (currentY + effDockH * 0.5f - popH * 0.5f)
                    .finiteOr(edgePadPx)
                    .coerceIn(edgePadPx, (containerH - popH - bottomPadPx).coerceAtLeast(edgePadPx))
                px to py
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(popX.roundToInt(), popY.roundToInt()) }
                    .onSizeChanged { popoverSize = it },
            ) {
                ToolSettingsPopover(
                    state = state,
                    callbacks = popoverCallbacks.copy(
                        onEditQuickColorSlot = { isHl, slotIdx ->
                            editingQuickSlot = isHl to slotIdx
                        },
                    ),
                )
            }
        }

        // Main Dock (Collapsed freely draggable pill OR Expanded freely movable floating toolbox)
        Box(
            modifier = Modifier
                .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
                .onSizeChanged { dockSize = it },
        ) {
            val activeBorderColor = if (isDragging) colors.accentBlue else colors.pillBorder

            val bodyDragModifier = rememberFreeDockDragModifier(
                containerCoordsRef = containerCoordsRef,
                currentX = currentX,
                currentY = currentY,
                maxAvailX = maxAvailX,
                maxAvailY = maxAvailY,
                edgePadPx = edgePadPx,
                onDragStart = {
                    isDragging = true
                    showToolPopover = false
                },
                onPositionFractionUpdate = { xf, yf ->
                    liveXFrac = xf
                    liveYFrac = yf
                },
                onDragCommit = { xf, yf ->
                    liveXFrac = xf
                    liveYFrac = yf
                    isDragging = false
                    onFreePositionChanged(xf, yf, liveHorizontal)
                },
                onTap = null,
            )

            if (!expanded) {
                val toolToShow = if (state.activeTool in DockTools) state.activeTool else ToolKind.FOUNTAIN
                val collapsedDragModifier = rememberFreeDockDragModifier(
                    containerCoordsRef = containerCoordsRef,
                    currentX = currentX,
                    currentY = currentY,
                    maxAvailX = maxAvailX,
                    maxAvailY = maxAvailY,
                    edgePadPx = edgePadPx,
                    onDragStart = {
                        isDragging = true
                        showToolPopover = false
                    },
                    onPositionFractionUpdate = { xf, yf ->
                        liveXFrac = xf
                        liveYFrac = yf
                    },
                    onDragCommit = { xf, yf ->
                        liveXFrac = xf
                        liveYFrac = yf
                        isDragging = false
                        onFreePositionChanged(xf, yf, liveHorizontal)
                    },
                    onTap = { onExpandedChange(true) },
                )
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceBar,
                    border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                    shadowElevation = if (isDragging) 14.dp else 8.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .then(collapsedDragModifier),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = lucideIconForDockTool(toolToShow),
                            contentDescription = toolToShow.displayName,
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                        if (hasInkAccentBar(toolToShow)) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(7.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(indicatorColorArgb).copy(alpha = 1f))
                                    .border(1.dp, colors.surfaceBar, CircleShape),
                            )
                        }
                    }
                }
            } else {
                val gripDragModifier = rememberFreeDockDragModifier(
                    containerCoordsRef = containerCoordsRef,
                    currentX = currentX,
                    currentY = currentY,
                    maxAvailX = maxAvailX,
                    maxAvailY = maxAvailY,
                    edgePadPx = edgePadPx,
                    onDragStart = {
                        isDragging = true
                        showToolPopover = false
                    },
                    onPositionFractionUpdate = { xf, yf ->
                        liveXFrac = xf
                        liveYFrac = yf
                    },
                    onDragCommit = { xf, yf ->
                        liveXFrac = xf
                        liveYFrac = yf
                        isDragging = false
                        onFreePositionChanged(xf, yf, liveHorizontal)
                    },
                    onTap = {
                        val toggled = !liveHorizontal
                        liveHorizontal = toggled
                        onFreePositionChanged(liveXFrac, liveYFrac, toggled)
                    },
                )

                val collapseIcon = when {
                    liveHorizontal && liveYFrac < 0.5f -> LucideIcons.ChevronUp
                    liveHorizontal -> LucideIcons.ChevronDown
                    liveXFrac > 0.5f -> LucideIcons.ChevronRight
                    else -> LucideIcons.ChevronLeft
                }

                fun accentColorFor(tool: ToolKind): Color = when (tool) {
                    ToolKind.FOUNTAIN -> presetColorFor(ToolKind.FOUNTAIN, 0xFF000000.toInt())
                    ToolKind.CALLIGRAPHY -> presetColorFor(ToolKind.CALLIGRAPHY, 0xFF3E7BFA.toInt())
                    ToolKind.BALLPOINT -> presetColorFor(ToolKind.BALLPOINT, 0xFF4C6EF5.toInt())
                    ToolKind.PENCIL -> presetColorFor(ToolKind.PENCIL, 0xFF8D6E63.toInt())
                    ToolKind.HIGHLIGHTER -> presetColorFor(ToolKind.HIGHLIGHTER, 0xFFF5BE18.toInt())
                    ToolKind.STUDY_TAPE -> Color(state.settings.studyTapeColorArgb).copy(alpha = 1f)
                    ToolKind.ERASER -> Color(0xFFF2918B)
                    ToolKind.LASSO -> Color(0xFFD0D4DC)
                    ToolKind.SHAPE -> presetColorFor(ToolKind.SHAPE, 0xFF3E7BFA.toInt())
                    ToolKind.LASER -> Color(state.settings.laserColorArgb)
                    else -> colors.accentBlue
                }

                fun onTapQuickColor(argb: Int) {
                    popoverCallbacks.onSelectQuickColor(argb)
                }

                if (liveHorizontal) {
                    val hScroll = rememberScrollState()
                    // Horizontal Floating Bar mode (movable anywhere on screen)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                        shadowElevation = if (isDragging) 14.dp else 10.dp,
                        modifier = Modifier
                            .height(50.dp)
                            .widthIn(max = (boxMaxW - 16.dp).coerceAtLeast(240.dp))
                            .then(bodyDragModifier),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            // Dedicated Grip Handle pinned outside scroll area (drag = move, tap = flip vertical)
                            Box(
                                modifier = Modifier
                                    .size(width = 30.dp, height = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(gripDragModifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LucideIcons.GripVertical,
                                    contentDescription = "Drag toolbox anywhere or tap to rotate",
                                    tint = if (isDragging) colors.accentBlue else colors.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .horizontalScroll(hScroll),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                DockTools.forEach { tool ->
                                    val selected = state.activeTool == tool
                                    MinimalistDockToolButton(
                                        tool = tool,
                                        selected = selected,
                                        accent = accentColorFor(tool),
                                        onClick = {
                                            if (selected) {
                                                showToolPopover = !showToolPopover
                                            } else {
                                                onSelectTool(tool)
                                                showToolPopover = false
                                            }
                                        },
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .width(1.dp)
                                        .height(22.dp)
                                        .background(colors.popoverDivider),
                                )

                                // 4 Quick Favorite Color Dots (tap to apply, long-press to customize slot)
                                quickColorSwatches.forEachIndexed { slotIdx, swatchArgb ->
                                    val isCurrentColor = if (state.activeTool == ToolKind.HIGHLIGHTER) {
                                        swatchArgb == indicatorColorArgb
                                    } else {
                                        (swatchArgb and 0x00FFFFFF) == (indicatorColorArgb and 0x00FFFFFF) &&
                                            state.activeTool != ToolKind.ERASER &&
                                            state.activeTool != ToolKind.LASSO
                                    }
                                    QuickRailColorDot(
                                        colorArgb = swatchArgb,
                                        selected = isCurrentColor,
                                        accentBorder = colors.accentBlue,
                                        touchSize = 24.dp,
                                        dotSize = 18.dp,
                                        onClick = { onTapQuickColor(swatchArgb) },
                                        onLongClick = if (canCustomizeCurrentQuickSlots) {
                                            { editingQuickSlot = (state.activeTool == ToolKind.HIGHLIGHTER) to slotIdx }
                                        } else {
                                            null
                                        },
                                    )
                                }

                                Spacer(Modifier.width(3.dp))

                                Text(
                                    text = thicknessReadout,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showToolPopover = !showToolPopover }
                                        .padding(horizontal = 5.dp, vertical = 4.dp),
                                )

                                CheckeredColorDot(
                                    colorArgb = indicatorColorArgb,
                                    size = 20.dp,
                                    borderColor = Color.White.copy(alpha = 0.85f),
                                    borderWidth = 1.5.dp,
                                    modifier = Modifier.clickable { showToolPopover = !showToolPopover },
                                )
                            }

                            Spacer(Modifier.width(2.dp))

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
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                } else {
                    val vScroll = rememberScrollState()
                    // Vertical Floating Rail mode (movable anywhere on screen)
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(if (isDragging) 2.dp else 1.dp, activeBorderColor),
                        shadowElevation = if (isDragging) 14.dp else 10.dp,
                        modifier = Modifier
                            .width(54.dp)
                            .heightIn(max = (boxMaxH - 24.dp).coerceAtLeast(240.dp))
                            .then(bodyDragModifier),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            // Dedicated Grip Handle pinned outside scroll area (drag = move, tap = flip horizontal)
                            Box(
                                modifier = Modifier
                                    .size(width = 40.dp, height = 28.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(gripDragModifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LucideIcons.GripHorizontal,
                                    contentDescription = "Drag toolbox anywhere or tap to rotate",
                                    tint = if (isDragging) colors.accentBlue else colors.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(vScroll),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                DockTools.forEach { tool ->
                                    val selected = state.activeTool == tool
                                    MinimalistDockToolButton(
                                        tool = tool,
                                        selected = selected,
                                        accent = accentColorFor(tool),
                                        onClick = {
                                            if (selected) {
                                                showToolPopover = !showToolPopover
                                            } else {
                                                onSelectTool(tool)
                                                showToolPopover = false
                                            }
                                        },
                                    )
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                    color = colors.popoverDivider,
                                )

                                // 4 Quick Favorite Color Dots in a compact 2×2 grid (tap = select, long-press = customize)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(vertical = 2.dp),
                                ) {
                                    quickColorSwatches.chunked(2).forEachIndexed { rowIdx, rowColors ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            rowColors.forEachIndexed { colIdx, swatchArgb ->
                                                val slotIdx = rowIdx * 2 + colIdx
                                                val isCurrentColor = if (state.activeTool == ToolKind.HIGHLIGHTER) {
                                                    swatchArgb == indicatorColorArgb
                                                } else {
                                                    (swatchArgb and 0x00FFFFFF) == (indicatorColorArgb and 0x00FFFFFF) &&
                                                        state.activeTool != ToolKind.ERASER &&
                                                        state.activeTool != ToolKind.LASSO
                                                }
                                                QuickRailColorDot(
                                                    colorArgb = swatchArgb,
                                                    selected = isCurrentColor,
                                                    accentBorder = colors.accentBlue,
                                                    touchSize = 22.dp,
                                                    dotSize = 16.dp,
                                                    onClick = { onTapQuickColor(swatchArgb) },
                                                    onLongClick = if (canCustomizeCurrentQuickSlots) {
                                                        { editingQuickSlot = (state.activeTool == ToolKind.HIGHLIGHTER) to slotIdx }
                                                    } else {
                                                        null
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    text = thicknessReadout,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showToolPopover = !showToolPopover }
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                )

                                CheckeredColorDot(
                                    colorArgb = indicatorColorArgb,
                                    size = 20.dp,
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
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingQuickSlot?.let { (isHl, slotIdx) ->
        val currentSlots = resolveQuickColorSlots(
            isHighlighter = isHl,
            savedPenSlots = state.settings.quickPenColors,
            savedHighlighterSlots = state.settings.quickHighlighterColors,
            isDarkUiOrCanvas = colors.isDark || isDarkCanvas,
        )
        val initialSlotColor = currentSlots.getOrElse(slotIdx) {
            if (isHl) InkColorPalette.HIGHLIGHTER_COLORS.first() else 0xFF000000.toInt()
        }
        var pickedColor by remember(isHl, slotIdx, initialSlotColor) { mutableStateOf(initialSlotColor) }
        AlertDialog(
            onDismissRequest = { editingQuickSlot = null },
            containerColor = colors.surfacePopover,
            title = {
                Text(
                    text = "${tr("Edit Quick Color")} #${slotIdx + 1}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
            },
            text = {
                UnifiedColorOpacityPicker(
                    presetColors = if (isHl) InkColorPalette.HIGHLIGHTER_COLORS else InkColorPalette.PEN_COLORS,
                    selectedColorArgb = pickedColor,
                    customColors = state.settings.customPaletteColors,
                    onSelectColor = { next ->
                        pickedColor = next
                        popoverCallbacks.onUpdateQuickColorSlot(isHl, slotIdx, next, currentSlots)
                    },
                    onSaveCustomColor = popoverCallbacks.onSaveCustomColor,
                    onRemoveCustomColor = popoverCallbacks.onRemoveCustomColor,
                )
            },
            confirmButton = {
                TextButton(onClick = { editingQuickSlot = null }) {
                    Text(tr("Done"), color = colors.accentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        popoverCallbacks.onResetQuickColors(isHl)
                        editingQuickSlot = null
                    },
                ) {
                    Text(tr("Reset All"), color = colors.textSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickRailColorDot(
    colorArgb: Int,
    selected: Boolean,
    accentBorder: Color,
    touchSize: Dp = 24.dp,
    dotSize: Dp = 18.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = NoteinTheme.colors
    val idleBorder = if (colors.isDark) Color.White.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.25f)
    Box(
        modifier = Modifier
            .size(touchSize)
            .clip(CircleShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.2.dp else 1.dp,
                    color = if (selected) accentBorder else idleBorder,
                    shape = CircleShape,
                )
                .padding(if (selected) 2.dp else 1.dp)
                .clip(CircleShape)
                .background(Color(colorArgb).copy(alpha = 1f)),
        )
    }
}

@Composable
private fun MinimalistDockToolButton(
    tool: ToolKind,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val accentLum = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) colors.drawerSelectedItemBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = lucideIconForDockTool(tool),
                contentDescription = tool.displayName,
                tint = if (selected) colors.accentBlue else colors.iconPrimary,
                modifier = Modifier.size(18.dp),
            )
            if (hasInkAccentBar(tool)) {
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .width(13.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .then(
                            if (colors.isDark && accentLum < 0.2f) {
                                Modifier.border(0.6.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                )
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
                imageVector = LucideIcons.Star,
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
