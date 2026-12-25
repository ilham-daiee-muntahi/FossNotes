package com.fossnotes.feature.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.MutationDelta

private val SplitDividerThickness = 14.dp
private const val MIN_SPLIT_FRACTION = 0.20f
private const val MAX_SPLIT_FRACTION = 0.80f

/**
 * Hosts either a single full-size primary document canvas, or two live documents arranged
 * side-by-side ([SplitOrientation.HORIZONTAL]) or top-to-bottom ([SplitOrientation.VERTICAL])
 * separated by a smoothly draggable resize divider (double-tap divider to reset to 50/50).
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
    var liveFraction by remember { mutableFloatStateOf(dividerFraction.coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(dividerFraction) {
        if (!isDragging) {
            liveFraction = dividerFraction.coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val dividerPx = with(density) { SplitDividerThickness.toPx() }
        if (orientation == SplitOrientation.HORIZONTAL) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val usableWidthPx = (totalWidthPx - dividerPx).coerceAtLeast(1f)
            val primaryWidthDp = with(density) { (usableWidthPx * liveFraction).toDp() }

            Row(modifier = Modifier.fillMaxSize()) {
                primaryPane(
                    Modifier
                        .width(primaryWidthDp)
                        .fillMaxHeight(),
                )
                SplitResizeDivider(
                    orientation = SplitOrientation.HORIZONTAL,
                    usableSpanPx = usableWidthPx,
                    isDragging = isDragging,
                    onDragStart = { isDragging = true },
                    onDragDeltaFraction = { deltaFrac ->
                        liveFraction = (liveFraction + deltaFrac).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                    },
                    onDragEnd = {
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
            val primaryHeightDp = with(density) { (usableHeightPx * liveFraction).toDp() }

            Column(modifier = Modifier.fillMaxSize()) {
                primaryPane(
                    Modifier
                        .fillMaxWidth()
                        .height(primaryHeightDp),
                )
                SplitResizeDivider(
                    orientation = SplitOrientation.VERTICAL,
                    usableSpanPx = usableHeightPx,
                    isDragging = isDragging,
                    onDragStart = { isDragging = true },
                    onDragDeltaFraction = { deltaFrac ->
                        liveFraction = (liveFraction + deltaFrac).coerceIn(MIN_SPLIT_FRACTION, MAX_SPLIT_FRACTION)
                    },
                    onDragEnd = {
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
    usableSpanPx: Float,
    isDragging: Boolean,
    onDragStart: () -> Unit,
    onDragDeltaFraction: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDoubleTapReset: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val isHorizontalSplit = orientation == SplitOrientation.HORIZONTAL
    val barBg = if (isDragging) colors.accentBlue.copy(alpha = 0.16f) else colors.surfaceBar
    val handleColor = if (isDragging) colors.accentBlue else colors.textSecondary.copy(alpha = 0.55f)
    val edgeLineColor = colors.popoverDivider

    val dragModifier = if (isHorizontalSplit) {
        Modifier
            .width(SplitDividerThickness)
            .fillMaxHeight()
            .pointerInput(orientation, usableSpanPx) {
                detectHorizontalDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        onDragDeltaFraction(dragAmount / usableSpanPx)
                    },
                )
            }
    } else {
        Modifier
            .fillMaxWidth()
            .height(SplitDividerThickness)
            .pointerInput(orientation, usableSpanPx) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        onDragDeltaFraction(dragAmount / usableSpanPx)
                    },
                )
            }
    }

    Box(
        modifier = dragModifier
            .background(barBg)
            .pointerInput(orientation) {
                detectTapGestures(onDoubleTap = { onDoubleTapReset() })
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
 * Renders a live [FossNotesCanvasView] with crisp zoom tiles, multi-page scrolling,
 * ink/shape annotation persistence, a document picker for all PDFs/notes, and a
 * 1-tap Horizontal ↔ Vertical split layout toggle.
 */
@Composable
internal fun SplitScreenSecondaryCanvasPane(
    state: EditorUiState,
    viewModel: EditorViewModel,
    onSelectNote: (noteId: String, title: String) -> Unit,
    onToggleOrientation: () -> Unit,
    onDropSnipLink: () -> Unit,
    onDualLinkTapped: (DualLinkItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var pickerExpanded by remember { mutableStateOf(false) }
    var secondaryCanvasRef by remember { mutableStateOf<FossNotesCanvasView?>(null) }

    val secNote = state.splitSecondaryNote
    val secContent = state.splitSecondaryContent

    LaunchedEffect(state.pdfBitmapRefreshTick) {
        if (state.pdfBitmapRefreshTick > 0) {
            secondaryCanvasRef?.invalidateDryView()
        }
    }

    // Build picker list: PDFs first (so picking a second PDF is effortless), then notes
    val availableDocs = remember(state.allActiveNotes, state.openTabs) {
        val merged = (state.openTabs + state.allActiveNotes).distinctBy { it.id }
        merged.sortedWith(compareByDescending<com.fossnotes.core.model.NoteMeta> { it.isPdfDocument }.thenByDescending { it.modifiedAt })
    }

    Column(
        modifier = modifier.background(colors.canvasBg),
    ) {
        // Compact Split-Pane Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(colors.surfaceBar)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Document / PDF Picker Trigger
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfacePopover,
                    border = BorderStroke(0.5.dp, colors.pillBorder),
                    modifier = Modifier
                        .clickable { pickerExpanded = true },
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

                DropdownMenu(
                    expanded = pickerExpanded,
                    onDismissRequest = { pickerExpanded = false },
                    containerColor = colors.surfacePopover,
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 290.dp)
                        .heightIn(max = 360.dp),
                ) {
                    availableDocs.forEach { doc ->
                        val selected = doc.id == secNote?.id
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = if (doc.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                                        contentDescription = null,
                                        tint = if (doc.isPdfDocument) Color(0xFFE57373) else colors.accentBlue,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = doc.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) colors.accentBlue else colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (doc.isPdfDocument) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color(0xFFE57373).copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                text = "PDF",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFE57373),
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    if (doc.isLocked) {
                                        Icon(
                                            imageVector = LucideIcons.Lock,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            },
                            onClick = {
                                pickerExpanded = false
                                onSelectNote(doc.id, doc.title)
                            },
                        )
                    }
                }
            }

            // Live Page Indicator
            if (state.splitSecondaryPages.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.surfacePopover,
                ) {
                    Text(
                        text = "${state.splitSecondaryPageIndex + 1}/${state.splitSecondaryPages.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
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
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            // Switch Horizontal <-> Vertical Split button
            val isHoriz = state.splitOrientation == SplitOrientation.HORIZONTAL
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleOrientation),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isHoriz) LucideIcons.Rows2 else LucideIcons.Columns2,
                    contentDescription = tr(if (isHoriz) "Vertical Split" else "Horizontal Split"),
                    tint = colors.iconPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }

            // Close Split Screen button
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LucideIcons.X,
                    contentDescription = tr("Close Split Screen"),
                    tint = colors.iconPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = colors.popoverDivider)

        // Secondary Live PDF / Note Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.canvasBg),
        ) {
            when {
                state.splitSecondaryLoading -> {
                    CircularProgressIndicator(
                        color = colors.accentBlue,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                secNote != null && secContent != null && state.splitSecondaryPages.isNotEmpty() -> {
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

                                    override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = Unit

                                    override fun onCurrentPageChanged(pageIndex: Int) =
                                        viewModel.setSplitSecondaryPage(pageIndex)

                                    override fun onSelectionChanged(selectedCount: Int) = Unit

                                    override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) =
                                        viewModel.onSecondaryViewportChanged(pageIndex, zoom, offsetX, offsetY)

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
                                    override fun onDualLinkTapped(item: DualLinkItem) = onDualLinkTapped(item)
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
                            view.setToolState(
                                toolKind = state.activeTool,
                                colorArgb = preset?.activeColorArgb ?: 0xFF1A1C1E.toInt(),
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
                            )
                        },
                    )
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
}
