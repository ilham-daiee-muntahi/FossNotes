package com.fossnotes.feature.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.LibrarySortBy
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.MutationDelta
import kotlinx.coroutines.delay

private val SplitDividerThickness = 14.dp
private const val MIN_SPLIT_FRACTION = 0.20f
private const val MAX_SPLIT_FRACTION = 0.80f

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class SplitCoordsRef(var value: LayoutCoordinates? = null)

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback

/**
 * Toggles Android immersive fullscreen (hiding status & navigation bars with transient swipe-to-peek)
 * while Focus Mode is active, and always restores system bars cleanly on exit or disposal.
 */
@Composable
internal fun FocusModeSystemBarsEffect(enabled: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    var didHide by remember { mutableStateOf(false) }

    DisposableEffect(enabled, view) {
        val window = context.findActivity()?.window
        if (enabled && window != null && view.isAttachedToWindow) {
            val hidden = runCatching {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                true
            }.getOrDefault(false)
            if (hidden) {
                didHide = true
            }
        } else if (!enabled && didHide && window != null) {
            runCatching {
                WindowCompat.getInsetsController(window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
            didHide = false
        }
        onDispose {
            if (didHide && window != null) {
                runCatching {
                    WindowCompat.getInsetsController(window, view)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
                didHide = false
            }
        }
    }
}

/**
 * Hosts either a single full-size primary document canvas, or two live documents arranged
 * side-by-side ([SplitOrientation.HORIZONTAL]) or top-to-bottom ([SplitOrientation.VERTICAL])
 * separated by a jitter-free draggable resize divider (double-tap divider to reset to 50/50).
 */
@Composable
internal fun DualPaneSplitContainer(
    splitEnabled: Boolean,
    orientation: SplitOrientation,
    dividerFraction: Float,
    onDividerFractionChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    primaryPane: @Composable (Modifier) -> Unit,
    secondaryPane: @Composable (Modifier) -> Unit,
) {
    if (!splitEnabled) {
        primaryPane(modifier.fillMaxSize())
        return
    }

    val density = LocalDensity.current
    val containerCoordsRef = remember { SplitCoordsRef() }
    val safeInitialFrac = dividerFraction.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
    var liveFraction by remember { mutableFloatStateOf(safeInitialFrac) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(dividerFraction) {
        if (!isDragging) {
            liveFraction = dividerFraction.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { containerCoordsRef.value = it },
    ) {
        val dividerPx = with(density) { SplitDividerThickness.toPx() }
        val safeLiveFraction = liveFraction.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
        if (orientation == SplitOrientation.HORIZONTAL) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val usableWidthPx = (totalWidthPx - dividerPx).coerceAtLeast(1f)
            val primaryWidthDp = with(density) { (usableWidthPx * safeLiveFraction).finiteOr(usableWidthPx * 0.5f).toDp() }

            Row(modifier = Modifier.fillMaxSize()) {
                primaryPane(
                    Modifier
                        .width(primaryWidthDp)
                        .fillMaxHeight(),
                )
                SplitResizeDivider(
                    orientation = SplitOrientation.HORIZONTAL,
                    containerCoordsRef = containerCoordsRef,
                    dividerPx = dividerPx,
                    usableSpanPx = usableWidthPx,
                    isDragging = isDragging,
                    onDragStart = { isDragging = true },
                    onFractionUpdate = { frac ->
                        liveFraction = frac.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                    },
                    onDragEnd = { frac ->
                        liveFraction = frac.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                        isDragging = false
                        onDividerFractionChanged(liveFraction)
                    },
                    onDoubleTapReset = {
                        liveFraction = 0.5f
                        onDividerFractionChanged(0.5f)
                    },
                )
                secondaryPane(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            val totalHeightPx = constraints.maxHeight.toFloat()
            val usableHeightPx = (totalHeightPx - dividerPx).coerceAtLeast(1f)
            val primaryHeightDp = with(density) { (usableHeightPx * safeLiveFraction).finiteOr(usableHeightPx * 0.5f).toDp() }

            Column(modifier = Modifier.fillMaxSize()) {
                primaryPane(
                    Modifier
                        .fillMaxWidth()
                        .height(primaryHeightDp),
                )
                SplitResizeDivider(
                    orientation = SplitOrientation.VERTICAL,
                    containerCoordsRef = containerCoordsRef,
                    dividerPx = dividerPx,
                    usableSpanPx = usableHeightPx,
                    isDragging = isDragging,
                    onDragStart = { isDragging = true },
                    onFractionUpdate = { frac ->
                        liveFraction = frac.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                    },
                    onDragEnd = { frac ->
                        liveFraction = frac.finiteOr(0.5f).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                        isDragging = false
                        onDividerFractionChanged(liveFraction)
                    },
                    onDoubleTapReset = {
                        liveFraction = 0.5f
                        onDividerFractionChanged(0.5f)
                    },
                )
                secondaryPane(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SplitResizeDivider(
    orientation: SplitOrientation,
    containerCoordsRef: SplitCoordsRef,
    dividerPx: Float,
    usableSpanPx: Float,
    isDragging: Boolean,
    onDragStart: () -> Unit,
    onFractionUpdate: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDoubleTapReset: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val isHorizontalSplit = orientation == SplitOrientation.HORIZONTAL
    val barBg = if (isDragging) colors.accentBlue.copy(alpha = 0.16f) else colors.surfaceBar
    val handleColor = if (isDragging) colors.accentBlue else colors.textSecondary.copy(alpha = 0.55f)
    val edgeLineColor = colors.popoverDivider

    val dividerCoordsRef = remember { SplitCoordsRef() }
    val latestUsableSpan by rememberUpdatedState(usableSpanPx)
    val latestDividerPx by rememberUpdatedState(dividerPx)
    val latestIsHoriz by rememberUpdatedState(isHorizontalSplit)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnUpdate by rememberUpdatedState(onFractionUpdate)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)

    val sizeMod = if (isHorizontalSplit) {
        Modifier
            .width(SplitDividerThickness)
            .fillMaxHeight()
    } else {
        Modifier
            .fillMaxWidth()
            .height(SplitDividerThickness)
    }

    Box(
        modifier = sizeMod
            .background(barBg)
            .onGloballyPositioned { dividerCoordsRef.value = it }
            .pointerInput(orientation) {
                detectTapGestures(onDoubleTap = { onDoubleTapReset() })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cCoords = containerCoordsRef.value
                    val dCoords = dividerCoordsRef.value
                    if (cCoords == null || dCoords == null || !cCoords.isAttached || !dCoords.isAttached) {
                        return@awaitEachGesture
                    }
                    val startInContainer = runCatching {
                        cCoords.localPositionOf(dCoords, down.position)
                    }.getOrNull() ?: return@awaitEachGesture
                    val touchSlop = viewConfiguration.touchSlop
                    var dragged = false
                    var lastFrac = 0.5f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (dragged) {
                                change.consume()
                                latestOnDragEnd(lastFrac)
                            }
                            break
                        }
                        val curC = containerCoordsRef.value
                        val curD = dividerCoordsRef.value
                        if (curC == null || curD == null || !curC.isAttached || !curD.isAttached) continue
                        val curInContainer = runCatching {
                            curC.localPositionOf(curD, change.position)
                        }.getOrNull() ?: continue
                        val dist = (curInContainer - startInContainer).getDistance()
                        if (!dragged && dist > touchSlop * 0.5f) {
                            dragged = true
                            latestOnDragStart()
                        }
                        if (dragged) {
                            change.consume()
                            val span = latestUsableSpan.coerceAtLeast(1f)
                            val halfDiv = latestDividerPx * 0.5f
                            val axisPos = if (latestIsHoriz) curInContainer.x else curInContainer.y
                            lastFrac = ((axisPos - halfDiv) / span).finiteOr(0.5f)
                                .coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                            latestOnUpdate(lastFrac)
                        }
                    }
                    if (dragged) {
                        latestOnDragEnd(lastFrac)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isHorizontalSplit) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(edgeLineColor),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(edgeLineColor),
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(handleColor),
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(edgeLineColor),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(edgeLineColor),
            )
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(handleColor),
            )
        }
    }
}

/**
 * Full-featured secondary PDF / note pane inside Split Screen.
 * Renders a live [FossNotesCanvasView] with crisp zoom tiles, its own independent draggable
 * page scrollbar + Go-to-Page dialog, independent Undo/Redo, Swap Panes, a searchable & sortable
 * PDF/Note picker, and 1-tap Horizontal ↔ Vertical split layout switching.
 */
@Composable
internal fun SplitScreenSecondaryCanvasPane(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onSelectNote: (noteId: String, title: String) -> Unit,
    onSwapPanes: () -> Unit,
    onToggleOrientation: () -> Unit,
    onDropSnipLink: () -> Unit,
    onDualLinkTapped: (DualLinkItem) -> Unit,
    onAskAiText: (text: String, pageOneBased: Int?) -> Unit = { _, _ -> },
    onCopyText: (String) -> Unit = {},
    onTranslateText: (String) -> Unit = {},
    onDictionaryText: (String) -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var showDocPicker by remember { mutableStateOf(false) }
    var showSecondaryGoToPage by remember { mutableStateOf(false) }
    var secondaryCanvasRef by remember { mutableStateOf<FossNotesCanvasView?>(null) }
    var secondaryBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var secondaryViewportTick by remember { mutableIntStateOf(0) }
    var secondaryLinkBackPage by remember { mutableStateOf<Int?>(null) }
    var secondaryCanUndo by remember { mutableStateOf(false) }
    var secondaryCanRedo by remember { mutableStateOf(false) }
    var secondaryScrolling by remember { mutableStateOf(false) }

    val secNote = state.splitSecondaryNote
    val secContent = state.splitSecondaryContent

    LaunchedEffect(state.pdfBitmapRefreshTick) {
        if (state.pdfBitmapRefreshTick > 0) {
            secondaryCanvasRef?.invalidateDryView()
        }
    }

    LaunchedEffect(state.splitSecondaryPageIndex) {
        secondaryScrolling = true
        delay(1200L)
        secondaryScrolling = false
    }

    val needsFocusTopInset = state.focusMode && state.splitOrientation == SplitOrientation.HORIZONTAL

    Column(
        modifier = modifier.background(colors.canvasBg),
    ) {
        // Compact Split-Pane Header Bar (respects status bar / cutout in Focus Mode Horizontal Split)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceBar)
                .then(if (needsFocusTopInset) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Document / PDF Picker Trigger (opens searchable & sortable picker dialog)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfacePopover,
                    border = BorderStroke(0.5.dp, colors.pillBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showDocPicker = true },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = if (secNote?.isPdfDocument == true) LucideIcons.FileText else LucideIcons.NotebookPen,
                            contentDescription = null,
                            tint = if (secNote?.isPdfDocument == true) Color(0xFFE57373) else colors.accentBlue,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = secNote?.title ?: tr("Pick PDF / Note"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = LucideIcons.ChevronDown,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                // Independent Undo & Redo for Pane 2
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(enabled = secondaryCanUndo) { secondaryCanvasRef?.undo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.Undo2,
                        contentDescription = tr("Undo"),
                        tint = if (secondaryCanUndo) colors.iconPrimary else colors.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(14.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(enabled = secondaryCanRedo) { secondaryCanvasRef?.redo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.Redo2,
                        contentDescription = tr("Redo"),
                        tint = if (secondaryCanRedo) colors.iconPrimary else colors.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(14.dp),
                    )
                }

                // Swap Panes button
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(enabled = secNote != null && secNote.id != state.noteMeta?.id, onClick = onSwapPanes),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.ArrowLeftRight,
                        contentDescription = tr("Swap Panes"),
                        tint = if (secNote != null && secNote.id != state.noteMeta?.id) colors.iconPrimary else colors.textMuted.copy(alpha = 0.4f),
                        modifier = Modifier.size(14.dp),
                    )
                }

                // Drop Snip button when a snip is ready
                if (state.pendingSnip != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.accentBlue,
                        modifier = Modifier.clickable(onClick = onDropSnipLink),
                    ) {
                        Text(
                            text = tr("Drop Snip"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }

                // Switch Horizontal <-> Vertical Split button
                val isHoriz = state.splitOrientation == SplitOrientation.HORIZONTAL
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleOrientation),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isHoriz) LucideIcons.Rows2 else LucideIcons.Columns2,
                        contentDescription = tr(if (isHoriz) "Vertical Split" else "Horizontal Split"),
                        tint = colors.iconPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }

                // Close Split Screen button
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = tr("Close Split Screen"),
                        tint = colors.iconPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.popoverDivider)

        // Secondary Live PDF / Note Canvas + Independent Right-Edge Page Scrollbar
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.canvasBg)
                .onSizeChanged { secondaryBoxSize = it },
        ) {
            when {
                state.splitSecondaryLoading -> {
                    CircularProgressIndicator(
                        color = colors.accentBlue,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                secNote != null && secContent != null && state.splitSecondaryPages.isNotEmpty() -> {
                    val externalOnDualLinkTapped = onDualLinkTapped
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            FossNotesCanvasView(ctx).also { view ->
                                secondaryCanvasRef = view
                                view.pdfPageBitmapProvider = { pdfIdx ->
                                    val path = viewModel.uiState.value.splitSecondaryNote?.pdfFilePath
                                    viewModel.getPdfPageBitmap(pdfIdx, fallbackPdfPath = path)
                                }
                                view.pagePdfBitmapProvider = { page ->
                                    val path = viewModel.uiState.value.splitSecondaryNote?.pdfFilePath
                                    viewModel.getPdfPageBitmapForPage(page, fallbackPdfPath = path)
                                }
                                view.pdfZoomTileProvider = { page -> viewModel.getPdfZoomTileForPage(page) }
                                view.callbacks = object : FossNotesCanvasView.Callbacks {
                                    override fun onStrokesChanged(delta: MutationDelta) =
                                        viewModel.persistSecondaryStrokesDelta(delta)

                                    override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) {
                                        secondaryCanUndo = canUndo
                                        secondaryCanRedo = canRedo
                                    }

                                    override fun onCurrentPageChanged(pageIndex: Int) =
                                        viewModel.setSplitSecondaryPage(pageIndex)

                                    override fun onSelectionChanged(selectedCount: Int) = Unit

                                    override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
                                        secondaryViewportTick++
                                        viewModel.onSecondaryViewportChanged(pageIndex, zoom, offsetX, offsetY)
                                    }

                                    override fun onPdfZoomTileNeeded(
                                        page: PageModel,
                                        normLeft: Float,
                                        normTop: Float,
                                        normRight: Float,
                                        normBottom: Float,
                                        tileWidthPx: Int,
                                        tileHeightPx: Int,
                                        zoom: Float,
                                    ) {
                                        val path = viewModel.uiState.value.splitSecondaryNote?.pdfFilePath
                                        viewModel.requestPdfZoomTile(
                                            page = page,
                                            normLeft = normLeft,
                                            normTop = normTop,
                                            normRight = normRight,
                                            normBottom = normBottom,
                                            tileWidthPx = tileWidthPx,
                                            tileHeightPx = tileHeightPx,
                                            zoom = zoom,
                                            fallbackPdfPath = path,
                                            isSecondary = true,
                                        )
                                    }

                                    override fun onShapeCreated(shape: ShapeItem) = viewModel.saveSecondaryShape(shape)
                                    override fun onShapeUpdated(shape: ShapeItem) = viewModel.saveSecondaryShape(shape)
                                    override fun onStudyTapeToggled(shape: ShapeItem) = viewModel.saveSecondaryShape(shape)
                                    override fun onDeleteShape(shapeId: String) = viewModel.deleteSecondaryShape(shapeId)
                                    override fun onPageRichElementsReplaced(pageId: String, rich: com.fossnotes.core.model.PageRichElements) =
                                        viewModel.replaceSecondaryPageRichElementsAndSyncDb(pageId, rich)
                                    override fun onDualLinkTapped(item: DualLinkItem) = externalOnDualLinkTapped(item)
                                    override fun onTryFollowPdfLink(pageId: String, pageX: Float, pageY: Float): Boolean {
                                        val target = viewModel.tryFollowSecondaryInternalPdfLink(pageId, pageX, pageY) ?: return false
                                        val curIdx = viewModel.uiState.value.splitSecondaryPageIndex
                                        if (target != curIdx) {
                                            secondaryLinkBackPage = curIdx
                                            view.jumpToPage(target)
                                            viewModel.setSplitSecondaryPage(target)
                                            return true
                                        }
                                        return false
                                    }
                                    override fun onPageLongPressed(
                                        pageId: String,
                                        pageX: Float,
                                        pageY: Float,
                                        screenX: Float,
                                        screenY: Float,
                                    ) {
                                        viewModel.trySelectPdfWordAt(pageId, pageX, pageY, isSecondaryPane = true) {}
                                    }

                                    override fun onEraserStrokeCompleted() = viewModel.onEraserGestureFinished()
                                }
                            }
                        },
                        update = { view ->
                            val currentSecNote = state.splitSecondaryNote ?: return@AndroidView
                            val currentSecContent = state.splitSecondaryContent ?: return@AndroidView
                            view.bindDocument(
                                noteId = currentSecNote.id,
                                newPages = state.splitSecondaryPages,
                                newLayers = state.splitSecondaryLayers,
                                newActiveLayerId = currentSecContent.activeLayerId,
                                newStrokes = state.splitSecondaryStrokesByPage,
                                newRichElements = state.splitSecondaryRichElements,
                                unbounded = currentSecContent.unboundedNote,
                                savedPageIndex = currentSecContent.savedPageIndex,
                                savedZoom = currentSecContent.zoom,
                                savedOffsetX = currentSecContent.offsetX,
                                savedOffsetY = currentSecContent.offsetY,
                            )
                            val preset = state.activePreset
                            val hlPreset = state.presets.firstOrNull { it.toolKind == ToolKind.HIGHLIGHTER }
                            view.setToolState(
                                toolKind = state.activeTool,
                                colorArgb = preset?.activeColorArgb ?: 0xFF000000.toInt(),
                                brushSize = preset?.activeWidth ?: 4f,
                                newEraserMode = state.settings.eraserMode,
                                newEraseHighlighterOnly = state.settings.eraseHighlighterOnly,
                                newEraserRadiusPx = state.settings.eraserRadiusPx,
                                shapeKind = state.activeShapeKind,
                                annotationKind = state.activeAnnotationKind,
                                annotationColorArgb = state.activeAnnotationColorArgb,
                                newEraseTapeOnly = state.settings.eraseTapeOnly,
                                newHoldToErase = state.settings.holdToErase,
                                newHoldToEraseSensitivity = state.settings.holdToEraseSensitivity,
                                newScribbleToErase = state.settings.scribbleToErase,
                                newStrokeLineStyle = state.settings.strokeLineStyle,
                                newPressureSensitivity = state.settings.fountainPressureSensitivity,
                                newInkFlow = state.settings.fountainInkFlow,
                                newStrokeStability = state.settings.strokeStability,
                                newCalligraphyNibAngleDeg = state.settings.calligraphyNibAngleDeg,
                                newCalligraphyNibWidthRatio = state.settings.calligraphyNibWidthRatio,
                                newPencilMode = state.settings.pencilMode,
                                newHighlighterTipStyle = state.settings.highlighterTipStyle,
                                newHighlighterStraightLine = state.settings.highlighterStraightLine,
                                newAutoShapeRecognition = state.settings.autoShapeRecognition,
                                newLassoMode = state.settings.lassoMode,
                                newLassoIncludeShapes = state.settings.lassoIncludeShapes,
                                newLassoIncludeTextBoxes = state.settings.lassoIncludeTextBoxes,
                                newLassoIncludeImages = state.settings.lassoIncludeImages,
                                newShapeLineStyle = state.settings.shapeLineStyle,
                                newShapeFillEnabled = state.settings.shapeFillEnabled,
                                newShapeStrokeWidth = state.settings.shapeStrokeWidth,
                                newStudyTapeColorArgb = state.settings.studyTapeColorArgb,
                                newHighlighterPresetColorArgb = hlPreset?.activeColorArgb ?: 0x66FFEB3B,
                                newHighlighterPresetSize = hlPreset?.activeWidth ?: 16f,
                                newLaserMode = state.settings.laserMode,
                                newLaserColorArgb = state.settings.laserColorArgb,
                                newLaserFadeSeconds = state.settings.laserFadeSeconds,
                            )
                            view.setEditorOptions(
                                darkInversion = state.settings.darkCanvasInversion,
                                stylusOnly = state.settings.stylusOnlyMode,
                                undoGestureEnabled = state.settings.undoGestureEnabled,
                                readingMode = state.readingMode,
                                freeMovingPage = state.settings.freeMovingPage,
                                dragResistance = state.settings.dragResistance,
                                adaptiveStrokeWidth = state.settings.adaptiveStrokeWidth,
                                swipeUpToAddPage = state.settings.addPageMode == AddPageMode.SWIPE_UP,
                                showMiniMap = false,
                                canvasInversionMode = state.settings.effectiveCanvasInversionMode(),
                                pdfInversionMode = state.settings.effectivePdfInversionMode(),
                                stylusButtonAction = state.settings.stylusButtonAction,
                                stylusSecondaryButtonAction = state.settings.stylusSecondaryButtonAction,
                            )
                        },
                    )

                    // Secondary Pane PDF Text Selection Overlay
                    val secSelection = state.activePdfTextSelection?.takeIf { it.isSecondaryPane }
                    val secSelPage = secSelection?.let { sel -> state.splitSecondaryPages.firstOrNull { it.id == sel.pageId } }
                    if (secSelection != null && secSelPage != null) {
                        val secPageOneBased = state.splitSecondaryPages.indexOfFirst { it.id == secSelPage.id }.takeIf { it >= 0 }?.plus(1)
                        PdfTextSelectionOverlay(
                            selection = secSelection,
                            page = secSelPage,
                            canvasView = secondaryCanvasRef,
                            canvasBoxSize = secondaryBoxSize,
                            viewportTick = secondaryViewportTick,
                            onUpdateRange = viewModel::updatePdfTextSelectionRange,
                            onExpandLine = viewModel::expandPdfTextSelectionToLine,
                            onExpandSentence = viewModel::expandPdfTextSelectionToSentence,
                            onAskAi = { txt -> onAskAiText(txt, secPageOneBased) },
                            onHighlight = { viewModel.markupActivePdfSelection(QuoteMarkupKind.HIGHLIGHT, 0x66FFEB3B) },
                            onUnderline = { viewModel.markupActivePdfSelection(QuoteMarkupKind.UNDERLINE, 0xFF3E7BFA.toInt()) },
                            onCopy = onCopyText,
                            onTranslate = onTranslateText,
                            onDictionary = onDictionaryText,
                            onDismiss = viewModel::clearPdfTextSelection,
                        )
                    }

                    // Brief "← Back to p. X" pill for Secondary Pane internal PDF link jumps
                    secondaryLinkBackPage?.let { returnIdx ->
                        InternalPdfLinkBackPill(
                            returnPageIndex = returnIdx,
                            onJumpBack = { idx ->
                                secondaryCanvasRef?.jumpToPage(idx)
                                viewModel.setSplitSecondaryPage(idx)
                                secondaryLinkBackPage = null
                            },
                            onDismiss = { secondaryLinkBackPage = null },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp),
                        )
                    }

                    // Independent Right-Edge Draggable Scrollbar for the Split PDF / Note
                    val secIsVerticalInfinite = state.splitSecondaryPages.firstOrNull()?.paperSpec?.isVerticalScroll == true
                    if (!secContent.unboundedNote &&
                        state.splitSecondaryPages.isNotEmpty() &&
                        state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
                    ) {
                        DraggablePageScrollHandle(
                            currentPageIndex = state.splitSecondaryPageIndex,
                            totalPages = state.splitSecondaryPages.size,
                            isLeftEdge = false,
                            isActivelyScrolling = secondaryScrolling,
                            onJumpToPage = { idx ->
                                secondaryCanvasRef?.jumpToPage(idx)
                                viewModel.setSplitSecondaryPage(idx)
                            },
                            onOpenOverview = { showSecondaryGoToPage = true },
                            onDoubleTapGoToPage = { showSecondaryGoToPage = true },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(top = 24.dp, bottom = 24.dp),
                        )
                    } else if (secIsVerticalInfinite &&
                        state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
                    ) {
                        val (secTopY, secVh, secBottomY) = remember(secondaryViewportTick, state.splitSecondaryRichElements) {
                            secondaryCanvasRef?.getVerticalScrollMetrics() ?: Triple(0f, 1200f, 2400f)
                        }
                        DraggableVerticalInfiniteScrollHandle(
                            topWorldY = secTopY,
                            viewportHeightWorld = secVh,
                            contentBottomWorldY = secBottomY,
                            isLeftEdge = false,
                            isActivelyScrolling = secondaryScrolling,
                            onScrollToWorldY = { wy -> secondaryCanvasRef?.scrollToVerticalWorldY(wy) },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(top = 24.dp, bottom = 24.dp),
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.FileText,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = tr("Pick a PDF or note above to view side-by-side"),
                            fontSize = 13.sp,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }
    }

    if (showSecondaryGoToPage && state.splitSecondaryPages.isNotEmpty()) {
        GoToPageDialog(
            currentPage = state.splitSecondaryPageIndex + 1,
            totalPages = state.splitSecondaryPages.size,
            onDismiss = { showSecondaryGoToPage = false },
            onGoToPage = { oneBased ->
                showSecondaryGoToPage = false
                val target = (oneBased - 1).coerceIn(0, state.splitSecondaryPages.lastIndex)
                secondaryCanvasRef?.jumpToPage(target)
                viewModel.setSplitSecondaryPage(target)
            },
        )
    }

    if (showDocPicker) {
        val mergedDocs = remember(state.allActiveNotes, state.openTabs) {
            (state.openTabs + state.allActiveNotes).distinctBy { it.id }
        }
        SplitDocumentPickerDialog(
            documents = mergedDocs,
            currentSelectedId = secNote?.id,
            currentSort = state.settings.librarySortBy,
            onChangeSort = viewModel::setLibrarySortBy,
            onSelect = { doc ->
                showDocPicker = false
                onSelectNote(doc.id, doc.title)
            },
            onDismiss = { showDocPicker = false },
        )
    }
}

@Composable
private fun SplitDocumentPickerDialog(
    documents: List<NoteMeta>,
    currentSelectedId: String?,
    currentSort: LibrarySortBy,
    onChangeSort: (LibrarySortBy) -> Unit,
    onSelect: (NoteMeta) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var query by remember { mutableStateOf("") }
    var typeTab by remember { mutableStateOf(0) } // 0 = All, 1 = PDF, 2 = Note
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val filtered = remember(documents, query, typeTab, currentSort) {
        val q = query.trim().lowercase()
        val matching = documents.filter { doc ->
            val typeOk = when (typeTab) {
                1 -> doc.isPdfDocument
                2 -> !doc.isPdfDocument
                else -> true
            }
            typeOk && (q.isEmpty() || doc.title.lowercase().contains(q))
        }
        currentSort.sortNotes(matching)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = tr("Pick PDF / Note"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceBar,
                            border = BorderStroke(0.5.dp, colors.pillBorder),
                            modifier = Modifier.clickable { sortMenuExpanded = true },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = LucideIcons.ArrowUpDown,
                                    contentDescription = tr("Sort by"),
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = tr(currentSort.shortLabel),
                                    fontSize = 11.sp,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = colors.surfaceBar,
                        ) {
                            LibrarySortBy.entries.forEach { opt ->
                                val active = opt == currentSort
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = tr(opt.displayName),
                                            fontSize = 13.sp,
                                            color = if (active) colors.accentBlue else colors.textPrimary,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                    },
                                    trailingIcon = {
                                        if (active) {
                                            Icon(LucideIcons.Check, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                                        }
                                    },
                                    onClick = {
                                        sortMenuExpanded = false
                                        onChangeSort(opt)
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LucideIcons.X, contentDescription = tr("Close"), tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }

                // Search Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceBar)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(LucideIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.accentBlue),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text(tr("Search notes & PDFs…"), color = colors.textMuted, fontSize = 13.sp)
                            }
                            inner()
                        },
                    )
                    if (query.isNotEmpty()) {
                        Icon(
                            LucideIcons.X,
                            contentDescription = "Clear",
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { query = "" },
                        )
                    }
                }

                // Filter Tabs: All | PDF | Note
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("All", "PDF", "Note").forEachIndexed { idx, label ->
                        val active = typeTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) colors.accentBlue.copy(alpha = 0.2f) else colors.surfaceBar,
                            border = BorderStroke(0.75.dp, if (active) colors.accentBlue else colors.pillBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { typeTab = idx },
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tr(label),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) colors.accentBlue else colors.textPrimary,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.popoverDivider)

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tr("No matching documents"), fontSize = 13.sp, color = colors.textSecondary)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false),
                    ) {
                        items(filtered, key = { it.id }) { doc ->
                            val selected = doc.id == currentSelectedId
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) colors.accentBlue.copy(alpha = 0.14f) else Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(doc) },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                ) {
                                    Icon(
                                        imageVector = if (doc.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                                        contentDescription = null,
                                        tint = if (doc.isPdfDocument) Color(0xFFE57373) else colors.accentBlue,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) colors.accentBlue else colors.textPrimary,
                                        )
                                        Text(
                                            text = "${doc.totalPagesCount}P" + if (doc.isPdfDocument) " · PDF" else "",
                                            fontSize = 11.sp,
                                            color = colors.textMuted,
                                        )
                                    }
                                    if (doc.isLocked) {
                                        Icon(LucideIcons.Lock, null, tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                                    }
                                    if (selected) {
                                        Icon(LucideIcons.Check, null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
