package com.fossnotes.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.ActivePdfTextSelection
import com.fossnotes.core.model.PageModel
import com.fossnotes.engine.canvas.FossNotesCanvasView
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Interactive PDF text selection overlay drawn directly over the live [FossNotesCanvasView]:
 * - Translucent blue highlight bands over selected lines/words
 * - Jitter-free draggable Start & End teardrop handles (tracking in static container coordinates)
 * - Floating context menu with Ask AI, Highlight, Underline, Copy, Translate, Dictionary, Select Line
 */
@Composable
internal fun PdfTextSelectionOverlay(
    selection: ActivePdfTextSelection,
    page: PageModel,
    canvasView: FossNotesCanvasView?,
    canvasBoxSize: IntSize,
    viewportTick: Int,
    onUpdateRange: (startIndex: Int, endIndex: Int) -> Unit,
    onExpandLine: () -> Unit,
    onExpandSentence: () -> Unit,
    onAskAi: (selectedText: String) -> Unit,
    onHighlight: () -> Unit,
    onUnderline: () -> Unit,
    onCopy: (selectedText: String) -> Unit,
    onTranslate: (selectedText: String) -> Unit,
    onDictionary: (selectedText: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (canvasView == null || selection.words.isEmpty()) return
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    val containerCoordsRef = remember { SelectionCoordsRef() }

    val (baseW, baseH) = page.resolvedSize()
    val marginL = page.marginLeftPx
    val marginT = page.marginTopPx

    fun normToScreen(nx: Float, ny: Float): Offset? {
        val px = marginL + nx * baseW
        val py = marginT + ny * baseH
        val pt = canvasView.pageToScreen(page.id, px, py) ?: return null
        return Offset(pt.x, pt.y)
    }

    fun screenToWordIndex(screenX: Float, screenY: Float): Int? {
        val pagePt = canvasView.screenToPage(page.id, screenX, screenY) ?: return null
        val nx = ((pagePt.x - marginL) / baseW.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val ny = ((pagePt.y - marginT) / baseH.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val idx = ActivePdfTextSelection.findNearestWordIndex(selection.words, nx, ny)
        return idx.takeIf { it >= 0 }
    }

    // Recompute screen highlight rectangles whenever selection or viewport changes
    val lineScreenRects = remember(selection, viewportTick, baseW, baseH, marginL, marginT) {
        selection.mergedLineRectsNormalized().mapNotNull { r ->
            val tl = normToScreen(r.left, r.top) ?: return@mapNotNull null
            val br = normToScreen(r.right, r.bottom) ?: return@mapNotNull null
            Pair(tl, br)
        }
    }

    val firstWord = selection.selectedWords.firstOrNull() ?: return
    val lastWord = selection.selectedWords.lastOrNull() ?: return
    val startAnchor = remember(firstWord, viewportTick, baseW, baseH, marginL, marginT) {
        normToScreen(firstWord.normLeft, firstWord.normBottom)
    }
    val endAnchor = remember(lastWord, viewportTick, baseW, baseH, marginL, marginT) {
        normToScreen(lastWord.normRight, lastWord.normBottom)
    }

    if (lineScreenRects.isEmpty()) return

    val minX = lineScreenRects.minOf { it.first.x }
    val minY = lineScreenRects.minOf { it.first.y }
    val maxX = lineScreenRects.maxOf { it.second.x }
    val maxY = lineScreenRects.maxOf { it.second.y }

    val selectedText = remember(selection) { selection.selectedText() }
    val latestSelection by rememberUpdatedState(selection)
    val latestOnUpdateRange by rememberUpdatedState(onUpdateRange)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { containerCoordsRef.value = it },
    ) {
        // Click outside selection dismisses cleanly
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        // Selection highlight rectangles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fill = Color(0x553E7BFA)
            val border = Color(0x993E7BFA)
            val cornerPx = 4.dp.toPx()
            lineScreenRects.forEach { (tl, br) ->
                val w = (br.x - tl.x).coerceAtLeast(4f)
                val h = (br.y - tl.y).coerceAtLeast(4f)
                drawRoundRect(
                    color = fill,
                    topLeft = tl,
                    size = Size(w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                drawLine(
                    color = border,
                    start = Offset(tl.x, br.y),
                    end = Offset(br.x, br.y),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
        }

        // Draggable Start Handle (teardrop pin)
        startAnchor?.let { anchor ->
            SelectionDragHandle(
                anchorX = anchor.x,
                anchorY = anchor.y,
                isStart = true,
                containerCoordsRef = containerCoordsRef,
                accentColor = colors.accentBlue,
                onDraggedToContainerPoint = { pt ->
                    val hitIdx = screenToWordIndex(pt.x, pt.y - with(density) { 14.dp.toPx() })
                    if (hitIdx != null) {
                        latestOnUpdateRange(hitIdx, latestSelection.endIndex)
                    }
                },
            )
        }

        // Draggable End Handle (teardrop pin)
        endAnchor?.let { anchor ->
            SelectionDragHandle(
                anchorX = anchor.x,
                anchorY = anchor.y,
                isStart = false,
                containerCoordsRef = containerCoordsRef,
                accentColor = colors.accentBlue,
                onDraggedToContainerPoint = { pt ->
                    val hitIdx = screenToWordIndex(pt.x, pt.y - with(density) { 14.dp.toPx() })
                    if (hitIdx != null) {
                        latestOnUpdateRange(latestSelection.startIndex, hitIdx)
                    }
                },
            )
        }

        // Floating Context Menu (smartly placed above or below the selected text)
        val menuHeightPx = with(density) { 54.dp.toPx() }
        val menuPadPx = with(density) { 12.dp.toPx() }
        val maxW = canvasBoxSize.width.toFloat().coerceAtLeast(with(density) { 320.dp.toPx() })
        val maxH = canvasBoxSize.height.toFloat().coerceAtLeast(with(density) { 320.dp.toPx() })
        val estimatedMenuW = with(density) { 340.dp.toPx() }.coerceAtMost(maxW - menuPadPx * 2f)

        val rawMenuX = (((minX + maxX) * 0.5f) - estimatedMenuW * 0.5f)
            .takeIf { it.isFinite() } ?: menuPadPx
        val menuX = rawMenuX
            .coerceIn(menuPadPx, (maxW - estimatedMenuW - menuPadPx).coerceAtLeast(menuPadPx))
        val rawMenuY = if (minY - menuHeightPx - menuPadPx >= menuPadPx) {
            minY - menuHeightPx - with(density) { 10.dp.toPx() }
        } else {
            (maxY + with(density) { 34.dp.toPx() })
        }
        val menuY = (rawMenuY.takeIf { it.isFinite() } ?: menuPadPx)
            .coerceIn(menuPadPx, (maxH - menuHeightPx - menuPadPx).coerceAtLeast(menuPadPx))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                .widthIn(max = with(density) { (maxW - menuPadPx * 2f).toDp() }),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SelectionMenuAction(
                    icon = LucideIcons.Sparkles,
                    label = tr("Ask AI"),
                    tint = colors.accentBlue,
                    emphasize = true,
                    onClick = { onAskAi(selectedText) },
                )
                SelectionMenuAction(
                    icon = LucideIcons.Highlighter,
                    label = tr("Highlight"),
                    tint = Color(0xFFFFD54F),
                    onClick = onHighlight,
                )
                SelectionMenuAction(
                    icon = LucideIcons.Underline,
                    label = tr("Underline"),
                    tint = colors.iconPrimary,
                    onClick = onUnderline,
                )
                SelectionMenuAction(
                    icon = LucideIcons.Copy,
                    label = tr("Copy"),
                    tint = colors.iconPrimary,
                    onClick = { onCopy(selectedText) },
                )
                SelectionMenuAction(
                    icon = LucideIcons.Languages,
                    label = tr("Translate"),
                    tint = colors.iconPrimary,
                    onClick = { onTranslate(selectedText) },
                )
                SelectionMenuAction(
                    icon = LucideIcons.BookOpen,
                    label = tr("Dictionary"),
                    tint = colors.iconPrimary,
                    onClick = { onDictionary(selectedText) },
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceBar,
                    modifier = Modifier.clickable(onClick = onExpandLine),
                ) {
                    Text(
                        text = tr("Line"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceBar,
                    modifier = Modifier.clickable(onClick = onExpandSentence),
                ) {
                    Text(
                        text = tr("Sentence"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = tr("Close"),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private class SelectionCoordsRef(var value: LayoutCoordinates? = null)

@Composable
private fun SelectionDragHandle(
    anchorX: Float,
    anchorY: Float,
    isStart: Boolean,
    containerCoordsRef: SelectionCoordsRef,
    accentColor: Color,
    onDraggedToContainerPoint: (Offset) -> Unit,
) {
    val density = LocalDensity.current
    val hitSizeDp = 30.dp
    val hitHalfPx = with(density) { (hitSizeDp / 2).toPx() }
    val handleCoordsRef = remember { SelectionCoordsRef() }
    val latestOnDrag by rememberUpdatedState(onDraggedToContainerPoint)

    val safeAnchorX = anchorX.takeIf { it.isFinite() } ?: 0f
    val safeAnchorY = anchorY.takeIf { it.isFinite() } ?: 0f
    val offsetX = (safeAnchorX - hitHalfPx).roundToInt()
    val offsetY = (safeAnchorY - with(density) { 2.dp.toPx() }).roundToInt()

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(hitSizeDp)
            .onGloballyPositioned { handleCoordsRef.value = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        val c = containerCoordsRef.value
                        val h = handleCoordsRef.value
                        if (c != null && h != null && c.isAttached && h.isAttached) {
                            val pt = runCatching {
                                c.localPositionOf(h, change.position)
                            }.getOrNull() ?: continue
                            latestOnDrag(pt)
                        }
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val dropShape = if (isStart) {
            RoundedCornerShape(topStart = 12.dp, topEnd = 2.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
        } else {
            RoundedCornerShape(topStart = 2.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
        }
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(dropShape)
                .background(accentColor),
        )
    }
}

@Composable
private fun SelectionMenuAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    emphasize: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (emphasize) colors.accentBlue.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Medium,
            color = if (emphasize) colors.accentBlue else colors.textPrimary,
            maxLines = 1,
        )
    }
}

/**
 * Brief floating "← Back to p. X" pill shown after jumping via a clickable internal PDF link.
 */
@Composable
internal fun InternalPdfLinkBackPill(
    returnPageIndex: Int,
    onJumpBack: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    LaunchedEffect(returnPageIndex) {
        delay(6_000L)
        onDismiss()
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfacePopover.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.65f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .navigationBarsPadding()
            .clickable { onJumpBack(returnPageIndex) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(
                imageVector = LucideIcons.CornerUpLeft,
                contentDescription = null,
                tint = colors.accentBlue,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "${tr("Back to p.")} ${returnPageIndex + 1}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Icon(
                imageVector = LucideIcons.X,
                contentDescription = tr("Close"),
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onDismiss),
            )
        }
    }
}
