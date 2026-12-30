package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.AppStrings
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.ToolKind
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.engine.canvas.SelectedRichKind
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    noteId: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val ui = remember(context) { EditorUiOverlayState(checkMediaImagesPermission(context)) }
    val launchers = rememberEditorActivityLaunchers(context = context, ui = ui, viewModel = viewModel)
    val penDockExpanded = state.settings.penDockExpanded
    val setPenDockExpanded: (Boolean) -> Unit = { viewModel.setPenDockExpanded(it) }

    EditorScreenSideEffects(
        noteId = noteId,
        state = state,
        ui = ui,
        snackbarHostState = snackbarHostState,
        viewModel = viewModel,
    )

    // Hide Android status & navigation bars cleanly in Focus Mode (swipe from edge to peek)
    FocusModeSystemBarsEffect(enabled = state.focusMode)

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val handleToolbarItemClick: (ToolbarItemId) -> Unit = { item ->
        dispatchToolbarItemClick(
            item = item,
            state = state,
            ui = ui,
            launchers = launchers,
            context = context,
            viewModel = viewModel,
            penDockExpanded = penDockExpanded,
            setPenDockExpanded = setPenDockExpanded,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!state.focusMode) {
                EditorTopHeaderChrome(
                    state = state,
                    ui = ui,
                    context = context,
                    viewModel = viewModel,
                    isLandscape = isLandscape,
                    penDockExpanded = penDockExpanded,
                    onBack = onBack,
                    onClickToolbarItem = handleToolbarItemClick,
                )
            }

            // Workspace Box hosting Floating Pill Toolbar (Portrait only), Canvas, Movable Pen Box Dock, and Popovers
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.canvasBg),
            ) {
                EditorCanvasWorkspaceColumn(
                    state = state,
                    ui = ui,
                    context = context,
                    viewModel = viewModel,
                    isLandscape = isLandscape,
                    penDockExpanded = penDockExpanded,
                    onClickToolbarItem = handleToolbarItemClick,
                )

                EditorFloatingOverlaysLayer(
                    state = state,
                    ui = ui,
                    launchers = launchers,
                    context = context,
                    viewModel = viewModel,
                    isLandscape = isLandscape,
                    penDockExpanded = penDockExpanded,
                    onSetPenDockExpanded = setPenDockExpanded,
                )

                EditorPopoverMenusLayer(
                    state = state,
                    ui = ui,
                    viewModel = viewModel,
                    onOpenSettings = onOpenSettings,
                )
            }
        }

        // Full-Screen Image Cropping Modal (Rectangle + Freehand Lasso PNG cutout)
        ui.croppingImage?.let { img ->
            ImageCropModal(
                imageFilePath = img.filePath,
                onCancel = { ui.croppingImage = null },
                onConfirmCropped = { croppedBmp ->
                    ui.croppingImage = null
                    viewModel.cropImageWithBitmap(img, croppedBmp) { updated ->
                        ui.canvasRef?.invalidatePageVisual(updated.pageId)
                        ui.canvasRef?.selectRichElement(SelectedRichKind.IMAGE, updated.pageId, updated.id)
                    }
                },
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        )
    }

    EditorToolAndPageSheetsHost(
        state = state,
        ui = ui,
        launchers = launchers,
        context = context,
        viewModel = viewModel,
    )

    EditorInsertAndUtilityDialogsHost(
        state = state,
        ui = ui,
        launchers = launchers,
        context = context,
        viewModel = viewModel,
    )
}

@Composable
private fun EditorScreenSideEffects(
    noteId: String,
    state: EditorUiState,
    ui: EditorUiOverlayState,
    snackbarHostState: SnackbarHostState,
    viewModel: EditorViewModel,
) {
    LaunchedEffect(noteId) {
        viewModel.loadNote(noteId)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppStrings.translate(msg))
        viewModel.clearStatusMessage()
    }

    LaunchedEffect(ui.inlineTextBoxId, ui.inlineTableCell, ui.canvasRef) {
        ui.canvasRef?.setInlineEditingTarget(ui.inlineTextBoxId, ui.inlineTableCell)
    }

    // Push live Audio-Synced Ink Replay playhead state into FossNotesCanvasView
    LaunchedEffect(
        state.playingAudioId,
        state.audioPositionMs,
        state.activeAudioSyncMap,
        state.settings.audioInkSyncEnabled,
    ) {
        val activeSync = if (
            state.playingAudioId != null &&
            state.settings.audioInkSyncEnabled &&
            state.activeAudioSyncMap.isNotEmpty()
        ) {
            state.activeAudioSyncMap
        } else {
            null
        }
        ui.canvasRef?.setAudioReplayState(activeSync, state.audioPositionMs)
    }

    // Debounced outgoing page thumbnail capture (never stalls fast scrolling on large PDFs)
    LaunchedEffect(state.currentPageIndex, state.pages.size) {
        val curPage = state.pages.getOrNull(state.currentPageIndex)
        if (!ui.hasSeenInitialPage) {
            ui.hasSeenInitialPage = true
            ui.lastThumbCapturedPageId = curPage?.id
            return@LaunchedEffect
        }
        val prevId = ui.lastThumbCapturedPageId
        if (state.pages.size > 1 && state.settings.pageNumberPosition != PageNumberPosition.HIDDEN) {
            ui.showPageBadge = true
        }
        delay(650L)
        if (prevId != null && curPage != null && prevId != curPage.id) {
            ui.canvasRef?.renderPageThumbnail(prevId)?.let { bmp ->
                val isCover = state.pages.firstOrNull()?.id == prevId
                viewModel.saveThumbnailBitmap(prevId, bmp, isCoverPage = isCover)
            }
        }
        ui.lastThumbCapturedPageId = curPage?.id
        if (ui.showPageBadge) {
            delay(1800L)
            ui.showPageBadge = false
        }
    }

    LaunchedEffect(ui.showTableMoveTooltip) {
        if (ui.showTableMoveTooltip) {
            delay(3000L)
            ui.showTableMoveTooltip = false
        }
    }

    // Save current + cover thumbnails when leaving editor (uses non-cancelling persistScope in ViewModel)
    DisposableEffect(Unit) {
        onDispose {
            val view = ui.canvasRef
            val st = viewModel.uiState.value
            val coverPage = st.pages.firstOrNull()
            val curPage = st.currentPage
            if (view != null && coverPage != null) {
                view.renderPageThumbnail(coverPage.id)?.let { bmp ->
                    viewModel.saveThumbnailBitmap(coverPage.id, bmp, isCoverPage = true)
                }
            }
            if (view != null && curPage != null && curPage.id != coverPage?.id) {
                view.renderPageThumbnail(curPage.id)?.let { bmp ->
                    viewModel.saveThumbnailBitmap(curPage.id, bmp, isCoverPage = false)
                }
            }
        }
    }

    // Refresh canvas when PDF pages finish decoding (RenderNodePageCache auto-detects per-page bitmap identity)
    LaunchedEffect(state.pdfBitmapRefreshTick) {
        if (state.pdfBitmapRefreshTick > 0) {
            ui.canvasRef?.invalidateDryView()
        }
    }
}

private fun dispatchToolbarItemClick(
    item: ToolbarItemId,
    state: EditorUiState,
    ui: EditorUiOverlayState,
    launchers: EditorActivityLaunchers,
    context: Context,
    viewModel: EditorViewModel,
    penDockExpanded: Boolean,
    setPenDockExpanded: (Boolean) -> Unit,
) {
    ui.dismissPopovers()
    when (item) {
        ToolbarItemId.PEN_BOX -> {
            if (!state.activeTool.isInkTool) viewModel.selectTool(ToolKind.FOUNTAIN)
            setPenDockExpanded(!penDockExpanded)
        }
        ToolbarItemId.ERASER -> {
            if (state.activeTool == ToolKind.ERASER) setPenDockExpanded(true)
            else viewModel.selectTool(ToolKind.ERASER)
        }
        ToolbarItemId.LASSO -> viewModel.selectTool(ToolKind.LASSO)
        ToolbarItemId.TEXT_BOX -> viewModel.selectTool(ToolKind.TEXT_BOX)
        ToolbarItemId.SHAPE -> {
            if (state.activeTool == ToolKind.SHAPE) {
                ui.showShapePickerSheet = true
            } else {
                viewModel.selectTool(ToolKind.SHAPE)
            }
        }
        ToolbarItemId.STUDY_TAPE -> viewModel.selectTool(ToolKind.STUDY_TAPE)
        ToolbarItemId.INSERT_IMAGE -> {
            ui.hasMediaPermission = checkMediaImagesPermission(context)
            if (ui.hasMediaPermission) {
                ui.showImageInsertSheet = true
            } else {
                ui.showStorageRationale = true
            }
        }
        ToolbarItemId.INSERT_FILE -> launchers.launchFilePicker()
        ToolbarItemId.INSERT_STICKER -> ui.showStickerPicker = true
        ToolbarItemId.INSERT_AUDIO -> {
            if (state.isRecordingAudio) {
                viewModel.toggleAudioRecording()
                ui.showAudioRecorderPill = false
            } else {
                ui.showAudioRecorderPill = !ui.showAudioRecorderPill
            }
        }
        ToolbarItemId.AUDIO_PLAYBACK -> {
            if (state.audioAttachments.size == 1 && state.playingAudioId == null) {
                viewModel.playOrStopAudio(state.audioAttachments.first())
            } else {
                ui.overviewInitialTab = OverviewTab.AUDIO
                ui.showOverviewSheet = true
            }
        }
        ToolbarItemId.TABLE -> ui.showTableGridPicker = true
        ToolbarItemId.RULER -> viewModel.toggleRuler()
        ToolbarItemId.SNIP_BIDI_LINK -> viewModel.selectTool(ToolKind.SNIP_LINK)
        ToolbarItemId.SCREENSHOT -> {
            ui.showScreenCropOverlay = true
        }
        ToolbarItemId.RECOGNIZE_PAGE -> {
            val page = state.currentPage
            if (page != null) {
                ui.canvasRef?.renderPageBitmap(page, maxSidePx = 1400)?.let { bmp ->
                    viewModel.recognizePageBitmap(bmp)
                }
            }
        }
        ToolbarItemId.ANNOTATION -> {
            if (state.activeTool == ToolKind.ANNOTATION) {
                ui.showAnnotationSheet = true
            } else {
                viewModel.selectTool(ToolKind.ANNOTATION)
            }
        }
        ToolbarItemId.CIRCLE_TO_ASK -> {
            if (!state.settings.isAiConfigured || state.activeTool == ToolKind.CIRCLE_ASK) {
                ui.aiSheetInitialTab = 0
                ui.showAiSheet = true
            } else {
                viewModel.selectTool(ToolKind.CIRCLE_ASK)
            }
        }
        ToolbarItemId.LASER_POINTER -> viewModel.selectTool(ToolKind.LASER)
        ToolbarItemId.HAND -> viewModel.selectTool(ToolKind.HAND)
    }
}

@Composable
private fun EditorCanvasWorkspaceColumn(
    state: EditorUiState,
    ui: EditorUiOverlayState,
    context: Context,
    viewModel: EditorViewModel,
    isLandscape: Boolean,
    penDockExpanded: Boolean,
    onClickToolbarItem: (ToolbarItemId) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        // Floating Rounded-Pill Core Toolbar (Portrait mode only; unified into Top Bar in Landscape!)
        if (!state.focusMode && !state.readingMode) {
            if (!isLandscape) {
                FloatingPillCoreToolbar(
                    items = state.settings.toolbarItems,
                    state = state,
                    penDockExpanded = penDockExpanded,
                    toolbarMoreOpen = ui.showToolbarMoreMenu,
                    onUndo = { ui.canvasRef?.undo() },
                    onRedo = { ui.canvasRef?.redo() },
                    onClickItem = onClickToolbarItem,
                    onClickMore = {
                        ui.showMoreMenu = false
                        ui.showQuickAddMenu = false
                        ui.showToolbarMoreMenu = !ui.showToolbarMoreMenu
                    },
                )
            }

            // Quick Pen Favorites Strip (pinned brush + color + opacity + width presets)
            if (state.favoritePresets.isNotEmpty()) {
                QuickPenFavoritesStrip(
                    favorites = state.favoritePresets,
                    activeTool = state.activeTool,
                    activeColorArgb = state.activePreset?.activeColorArgb ?: 0,
                    activeWidth = state.activePreset?.activeWidth ?: 4f,
                    onApply = viewModel::applyFavoriteBrushPreset,
                    onUnpin = viewModel::deleteFavoriteBrushPreset,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = if (isLandscape) 4.dp else 0.dp, bottom = 4.dp),
                )
            }
        }

        // Main Canvas Area (+ optional Split Screen)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.canvasBg),
        ) {
            if (state.isLoading || state.noteMeta == null) {
                CircularProgressIndicator(
                    color = colors.accentBlue,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                DualPaneSplitContainer(
                    splitEnabled = state.splitScreenEnabled,
                    orientation = state.splitOrientation,
                    dividerFraction = state.splitDividerFraction,
                    onDividerFractionChanged = viewModel::setSplitDividerFraction,
                    modifier = Modifier.fillMaxSize(),
                    primaryPane = { primaryModifier ->
                        EditorPrimaryCanvasPane(
                            state = state,
                            ui = ui,
                            context = context,
                            viewModel = viewModel,
                            modifier = primaryModifier,
                        )
                    },
                    secondaryPane = { secondaryModifier ->
                        SplitScreenSecondaryCanvasPane(
                            state = state,
                            viewModel = viewModel,
                            onSelectNote = { targetId, title ->
                                openOtherNoteWithLockCheck(context, viewModel, targetId, title) {
                                    viewModel.loadSplitSecondaryNote(targetId)
                                }
                            },
                            onSwapPanes = viewModel::swapSplitPanes,
                            onToggleOrientation = viewModel::toggleSplitOrientation,
                            onDropSnipLink = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) },
                            onDualLinkTapped = { link ->
                                val curState = viewModel.uiState.value
                                if (link.sourceNoteId == curState.noteMeta?.id) {
                                    val idx = curState.pages.indexOfFirst { it.id == link.sourcePageId }
                                    if (idx >= 0) ui.canvasRef?.jumpToPage(idx)
                                } else {
                                    openOtherNoteWithLockCheck(context, viewModel, link.sourceNoteId, link.label.ifBlank { "Linked Note" }) {
                                        viewModel.loadNote(link.sourceNoteId)
                                    }
                                }
                            },
                            onAskAiText = { txt, pageOneBased ->
                                viewModel.attachSelectedTextToAiChat(txt, pageOneBased)
                                ui.aiSheetInitialTab = 0
                                ui.showAiSheet = true
                            },
                            onCopyText = { txt ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", txt))
                                viewModel.clearPdfTextSelection()
                                viewModel.showStatusMessage("Copied to clipboard")
                            },
                            onTranslateText = { txt ->
                                ui.wordStudyInitialText = txt
                                ui.wordStudyAutoTranslate = true
                                viewModel.clearPdfTextSelection()
                                ui.showWordStudyDialog = true
                            },
                            onDictionaryText = { txt ->
                                ui.wordStudyInitialText = txt
                                ui.wordStudyAutoTranslate = false
                                viewModel.clearPdfTextSelection()
                                ui.showWordStudyDialog = true
                            },
                            onClose = { viewModel.toggleSplitScreen() },
                            modifier = secondaryModifier,
                        )
                    },
                )
            }
        }
    }
}

private class ScrollHandleCoordsRef(var value: LayoutCoordinates? = null)

@Composable
internal fun DraggablePageScrollHandle(
    currentPageIndex: Int,
    totalPages: Int,
    isLeftEdge: Boolean,
    isActivelyScrolling: Boolean,
    onJumpToPage: (Int) -> Unit,
    onOpenOverview: () -> Unit,
    onDoubleTapGoToPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    val trackCoordsRef = remember { ScrollHandleCoordsRef() }
    val thumbCoordsRef = remember { ScrollHandleCoordsRef() }
    var trackHeightPx by remember { mutableIntStateOf(0) }
    var thumbHeightPx by remember { mutableIntStateOf(with(density) { 42.dp.roundToPx() }) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val latestTotalPages by rememberUpdatedState(totalPages)
    val latestCurrentIdx by rememberUpdatedState(currentPageIndex)
    val latestOnJump by rememberUpdatedState(onJumpToPage)
    val latestOnOverview by rememberUpdatedState(onOpenOverview)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTapGoToPage)
    val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1)
    val latestUsableTrack by rememberUpdatedState(usableTrackPx.toFloat())
    val latestThumbHeight by rememberUpdatedState(thumbHeightPx.toFloat())

    val effectiveFraction = if (isDragging) {
        dragFraction
    } else if (totalPages <= 1) {
        0.5f
    } else {
        (currentPageIndex.toFloat() / (totalPages - 1)).coerceIn(0f, 1f)
    }
    val safeFraction = if (effectiveFraction.isFinite()) effectiveFraction.coerceIn(0f, 1f) else 0f
    val thumbOffsetY = (safeFraction * usableTrackPx).roundToInt().coerceIn(0, usableTrackPx)
    val activePageOneBased = if (isDragging && totalPages > 1) {
        (safeFraction * (totalPages - 1)).roundToInt().coerceIn(0, totalPages - 1) + 1
    } else {
        (currentPageIndex + 1).coerceIn(1, totalPages.coerceAtLeast(1))
    }

    val thumbShape = if (isLeftEdge) {
        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }

    Box(
        modifier = modifier
            .onSizeChanged { trackHeightPx = it.height }
            .onGloballyPositioned { trackCoordsRef.value = it },
        contentAlignment = if (isLeftEdge) Alignment.TopStart else Alignment.TopEnd,
    ) {
        // Subtle vertical scroll rail shown while scrubbing through pages
        if (isDragging && totalPages > 1) {
            Box(
                modifier = Modifier
                    .align(if (isLeftEdge) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 3.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.accentBlue.copy(alpha = 0.28f)),
            )
        }

        // Thumb + optional floating preview bubble docked along the track
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .offset { IntOffset(0, thumbOffsetY) }
                .onSizeChanged { if (it.height > 0) thumbHeightPx = it.height },
        ) {
            if (!isLeftEdge && isDragging) {
                PageScrubPreviewBubble(current = activePageOneBased, total = totalPages)
            }

            Surface(
                shape = thumbShape,
                color = if (isDragging) {
                    colors.surfacePopover
                } else {
                    colors.surfaceBar.copy(alpha = if (isActivelyScrolling) 0.94f else 0.78f)
                },
                border = BorderStroke(
                    width = if (isDragging) 1.5.dp else 1.dp,
                    color = if (isDragging) colors.accentBlue else colors.pillBorder,
                ),
                shadowElevation = if (isDragging) 8.dp else 4.dp,
                modifier = Modifier
                    .onGloballyPositioned { thumbCoordsRef.value = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { latestOnOverview() },
                            onDoubleTap = { latestOnDoubleTap() },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val tCoords = trackCoordsRef.value
                            val bCoords = thumbCoordsRef.value
                            if (tCoords == null || bCoords == null || !tCoords.isAttached || !bCoords.isAttached) {
                                return@awaitEachGesture
                            }
                            val startYInTrack = runCatching {
                                tCoords.localPositionOf(bCoords, down.position).y
                            }.getOrNull() ?: return@awaitEachGesture
                            val touchSlop = viewConfiguration.touchSlop
                            var dragged = false
                            var lastJumped = latestCurrentIdx
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (dragged) {
                                        change.consume()
                                        isDragging = false
                                    }
                                    break
                                }
                                val curTrack = trackCoordsRef.value
                                val curThumb = thumbCoordsRef.value
                                if (curTrack == null || curThumb == null || !curTrack.isAttached || !curThumb.isAttached) continue
                                val curYInTrack = runCatching {
                                    curTrack.localPositionOf(curThumb, change.position).y
                                }.getOrNull() ?: continue
                                if (!dragged && kotlin.math.abs(curYInTrack - startYInTrack) > touchSlop * 0.5f) {
                                    dragged = true
                                    isDragging = true
                                    lastJumped = latestCurrentIdx
                                }
                                if (dragged) {
                                    change.consume()
                                    val count = latestTotalPages
                                    if (count > 1) {
                                        val track = latestUsableTrack.coerceAtLeast(1f)
                                        val frac = ((curYInTrack - latestThumbHeight * 0.5f) / track)
                                            .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                                        dragFraction = frac
                                        val target = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
                                        if (target != lastJumped) {
                                            lastJumped = target
                                            latestOnJump(target)
                                        }
                                    }
                                }
                            }
                            if (dragged) isDragging = false
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    if (totalPages > 1) {
                        Icon(
                            imageVector = LucideIcons.GripVertical,
                            contentDescription = null,
                            tint = if (isDragging) colors.accentBlue else colors.textSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = if (isDragging || isActivelyScrolling) "$activePageOneBased/$totalPages" else "$activePageOneBased",
                        fontSize = 12.sp,
                        fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                        color = if (isDragging) colors.accentBlue else colors.textPrimary,
                    )
                }
            }

            if (isLeftEdge && isDragging) {
                PageScrubPreviewBubble(current = activePageOneBased, total = totalPages)
            }
        }
    }
}

@Composable
private fun PageScrubPreviewBubble(current: Int, total: Int) {
    val colors = NoteinTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.accentBlue,
        shadowElevation = 6.dp,
    ) {
        Text(
            text = "${tr("Page")} $current / $total",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/**
 * Draggable edge scrollbar for Vertical-Scroll Infinite notes matching [DraggablePageScrollHandle].
 * Auto-fades gently when idle, brightens during scrolling/dragging, scrubs smoothly through the
 * continuous vertical strip, and double-taps back to the top.
 */
@Composable
internal fun DraggableVerticalInfiniteScrollHandle(
    topWorldY: Float,
    viewportHeightWorld: Float,
    contentBottomWorldY: Float,
    isLeftEdge: Boolean,
    isActivelyScrolling: Boolean,
    onScrollToWorldY: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    val trackCoordsRef = remember { ScrollHandleCoordsRef() }
    val thumbCoordsRef = remember { ScrollHandleCoordsRef() }
    var trackHeightPx by remember { mutableIntStateOf(0) }
    var thumbHeightPx by remember { mutableIntStateOf(with(density) { 46.dp.roundToPx() }) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val maxScrollTop = (contentBottomWorldY - viewportHeightWorld).coerceAtLeast(1f)
    val latestMaxScrollTop by rememberUpdatedState(maxScrollTop)
    val latestOnScroll by rememberUpdatedState(onScrollToWorldY)
    val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1)
    val latestUsableTrack by rememberUpdatedState(usableTrackPx.toFloat())
    val latestThumbHeight by rememberUpdatedState(thumbHeightPx.toFloat())

    val liveFraction = (topWorldY / maxScrollTop).takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val safeFraction = if (isDragging) dragFraction.coerceIn(0f, 1f) else liveFraction
    val thumbOffsetY = (safeFraction * usableTrackPx).roundToInt().coerceIn(0, usableTrackPx)
    val percent = (safeFraction * 100f).roundToInt().coerceIn(0, 100)

    val thumbShape = if (isLeftEdge) {
        RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }
    val thumbAlpha = when {
        isDragging -> 1f
        isActivelyScrolling -> 0.94f
        else -> 0.42f
    }

    Box(
        modifier = modifier
            .onSizeChanged { trackHeightPx = it.height }
            .onGloballyPositioned { trackCoordsRef.value = it },
        contentAlignment = if (isLeftEdge) Alignment.TopStart else Alignment.TopEnd,
    ) {
        if (isDragging || isActivelyScrolling) {
            Box(
                modifier = Modifier
                    .align(if (isLeftEdge) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 3.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.accentBlue.copy(alpha = if (isDragging) 0.32f else 0.16f)),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .offset { IntOffset(0, thumbOffsetY) }
                .onSizeChanged { if (it.height > 0) thumbHeightPx = it.height },
        ) {
            if (!isLeftEdge && isDragging) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentBlue,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = "$percent%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            Surface(
                shape = thumbShape,
                color = if (isDragging) {
                    colors.surfacePopover
                } else {
                    colors.surfaceBar.copy(alpha = thumbAlpha)
                },
                border = BorderStroke(
                    width = if (isDragging) 1.5.dp else 1.dp,
                    color = if (isDragging) colors.accentBlue else colors.pillBorder.copy(alpha = thumbAlpha),
                ),
                shadowElevation = if (isDragging) 8.dp else 3.dp,
                modifier = Modifier
                    .onGloballyPositioned { thumbCoordsRef.value = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { latestOnScroll(0f) },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val tCoords = trackCoordsRef.value
                            val bCoords = thumbCoordsRef.value
                            if (tCoords == null || bCoords == null || !tCoords.isAttached || !bCoords.isAttached) {
                                return@awaitEachGesture
                            }
                            val startYInTrack = runCatching {
                                tCoords.localPositionOf(bCoords, down.position).y
                            }.getOrNull() ?: return@awaitEachGesture
                            val touchSlop = viewConfiguration.touchSlop
                            var dragged = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (dragged) {
                                        change.consume()
                                        isDragging = false
                                    }
                                    break
                                }
                                val curTrack = trackCoordsRef.value
                                val curThumb = thumbCoordsRef.value
                                if (curTrack == null || curThumb == null || !curTrack.isAttached || !curThumb.isAttached) continue
                                val curYInTrack = runCatching {
                                    curTrack.localPositionOf(curThumb, change.position).y
                                }.getOrNull() ?: continue
                                if (!dragged && kotlin.math.abs(curYInTrack - startYInTrack) > touchSlop * 0.45f) {
                                    dragged = true
                                    isDragging = true
                                }
                                if (dragged) {
                                    change.consume()
                                    val track = latestUsableTrack.coerceAtLeast(1f)
                                    val frac = ((curYInTrack - latestThumbHeight * 0.5f) / track)
                                        .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                                    dragFraction = frac
                                    latestOnScroll(frac * latestMaxScrollTop)
                                }
                            }
                            if (dragged) isDragging = false
                        }
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = LucideIcons.GripVertical,
                        contentDescription = tr("Scroll"),
                        tint = if (isDragging) colors.accentBlue else colors.textSecondary.copy(alpha = if (isActivelyScrolling) 0.9f else 0.7f),
                        modifier = Modifier.size(13.dp),
                    )
                    if (isDragging || isActivelyScrolling) {
                        Text(
                            text = "$percent%",
                            fontSize = 11.sp,
                            fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium,
                            color = if (isDragging) colors.accentBlue else colors.textPrimary,
                        )
                    }
                }
            }

            if (isLeftEdge && isDragging) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accentBlue,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = "$percent%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun GoToPageDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onGoToPage: (Int) -> Unit,
) {
    val colors = NoteinTheme.colors
    val focusRequester = remember { FocusRequester() }
    var inputValue by remember {
        val initial = currentPage.toString()
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun trySubmit() {
        val parsed = inputValue.text.trim().toIntOrNull()
        if (parsed == null || parsed !in 1..totalPages) {
            errorText = "${AppStrings.translate("Enter a page between")} 1 – $totalPages"
        } else {
            onGoToPage(parsed)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = {
            Text(
                text = tr("Go to Page"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${tr("Enter page number")} (1 – $totalPages)",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                )
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { next ->
                        val digitsOnly = next.text.filter { it.isDigit() }.take(5)
                        inputValue = next.copy(text = digitsOnly, selection = TextRange(digitsOnly.length))
                        errorText = null
                    },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { err -> { Text(err, fontSize = 11.sp) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { trySubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
                if (totalPages > 2) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val quickTargets = listOf(
                            1 to tr("First"),
                            ((totalPages + 1) / 2) to tr("Middle"),
                            totalPages to tr("Last"),
                        )
                        quickTargets.forEach { (pg, label) ->
                            FilterChip(
                                selected = inputValue.text.toIntOrNull() == pg,
                                onClick = { onGoToPage(pg) },
                                label = { Text("$label ($pg)", fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { trySubmit() },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
            ) {
                Text(tr("Go"), color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancel"), color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun FloatingPillCoreToolbar(
    items: List<ToolbarItemId>,
    state: EditorUiState,
    penDockExpanded: Boolean,
    toolbarMoreOpen: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClickItem: (ToolbarItemId) -> Unit,
    onClickMore: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceBar,
            border = BorderStroke(0.75.dp, colors.pillBorder),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
        ) {
            var leftWidthPx by remember { mutableIntStateOf(0) }
            var rightWidthPx by remember { mutableIntStateOf(0) }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
            ) {
                val pillInnerW = maxWidth
                val leftDp = with(density) { leftWidthPx.toDp() }
                val rightDp = with(density) { rightWidthPx.toDp() }
                val symPadDp = maxOf(leftDp, rightDp)
                val symAvailDp = (pillInnerW - symPadDp * 2).coerceAtLeast(0.dp)
                val fullAvailDp = (pillInnerW - leftDp - rightDp).coerceAtLeast(0.dp)
                // Each toolbar icon button is 36.dp + 2.dp gap
                val neededStripDp = if (items.isEmpty()) 0.dp else (items.size * 38 - 2).dp
                val (startPad, endPad) = when {
                    neededStripDp <= symAvailDp -> symPadDp to symPadDp
                    neededStripDp < fullAvailDp -> {
                        if (leftDp >= rightDp) {
                            leftDp to (pillInnerW - leftDp - neededStripDp).coerceAtLeast(rightDp)
                        } else {
                            (pillInnerW - rightDp - neededStripDp).coerceAtLeast(leftDp) to rightDp
                        }
                    }
                    else -> leftDp to rightDp
                }

                // Pinned Undo / Redo + divider (left)
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .onSizeChanged { leftWidthPx = it.width },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(enabled = state.canUndo, onClick = onUndo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LucideIcons.Undo2,
                            contentDescription = "Undo",
                            tint = if (state.canUndo) colors.iconPrimary else colors.iconDisabled,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(enabled = state.canRedo, onClick = onRedo),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LucideIcons.Redo2,
                            contentDescription = "Redo",
                            tint = if (state.canRedo) colors.iconPrimary else colors.iconDisabled,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(20.dp)
                            .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                    )
                }

                // Scrollable icon-only tool strip (mathematically centered when fitting)
                ScrollableToolbarStrip(
                    items = items,
                    state = state,
                    penDockExpanded = penDockExpanded,
                    onClickItem = onClickItem,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(start = startPad, end = endPad),
                )

                // Right divider + More button
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .onSizeChanged { rightWidthPx = it.width },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(20.dp)
                            .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClickMore),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LucideIcons.Ellipsis,
                            contentDescription = "More Tools",
                            tint = if (toolbarMoreOpen) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScrollableToolbarStrip(
    items: List<ToolbarItemId>,
    state: EditorUiState,
    penDockExpanded: Boolean,
    onClickItem: (ToolbarItemId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = when (item) {
                    ToolbarItemId.PEN_BOX -> state.activeTool.isInkTool || penDockExpanded
                    ToolbarItemId.ERASER -> state.activeTool == ToolKind.ERASER
                    ToolbarItemId.LASSO -> state.activeTool == ToolKind.LASSO
                    ToolbarItemId.TEXT_BOX -> state.activeTool == ToolKind.TEXT_BOX
                    ToolbarItemId.SHAPE -> state.activeTool == ToolKind.SHAPE
                    ToolbarItemId.STUDY_TAPE -> state.activeTool == ToolKind.STUDY_TAPE
                    ToolbarItemId.RULER -> state.rulerVisible
                    ToolbarItemId.SNIP_BIDI_LINK -> state.activeTool == ToolKind.SNIP_LINK
                    ToolbarItemId.ANNOTATION -> state.activeTool == ToolKind.ANNOTATION
                    ToolbarItemId.CIRCLE_TO_ASK -> state.activeTool == ToolKind.CIRCLE_ASK
                    ToolbarItemId.LASER_POINTER -> state.activeTool == ToolKind.LASER
                    ToolbarItemId.HAND -> state.activeTool == ToolKind.HAND
                    ToolbarItemId.INSERT_AUDIO -> state.isRecordingAudio
                    else -> false
                }
                val icon: ImageVector = when (item) {
                    ToolbarItemId.PEN_BOX -> LucideIcons.PenTool
                    ToolbarItemId.ERASER -> LucideIcons.Eraser
                    ToolbarItemId.LASSO -> LucideIcons.Lasso
                    ToolbarItemId.TEXT_BOX -> LucideIcons.Type
                    ToolbarItemId.SHAPE -> LucideIcons.Shapes
                    ToolbarItemId.STUDY_TAPE -> LucideIcons.StudyTape
                    ToolbarItemId.INSERT_IMAGE -> LucideIcons.Image
                    ToolbarItemId.INSERT_FILE -> LucideIcons.Paperclip
                    ToolbarItemId.INSERT_STICKER -> LucideIcons.Sticker
                    ToolbarItemId.INSERT_AUDIO -> LucideIcons.Mic
                    ToolbarItemId.AUDIO_PLAYBACK -> LucideIcons.Volume2
                    ToolbarItemId.TABLE -> LucideIcons.Table2
                    ToolbarItemId.RULER -> LucideIcons.Ruler
                    ToolbarItemId.SNIP_BIDI_LINK -> LucideIcons.Crop
                    ToolbarItemId.SCREENSHOT -> LucideIcons.SquareDashed
                    ToolbarItemId.RECOGNIZE_PAGE -> LucideIcons.ScanText
                    ToolbarItemId.ANNOTATION -> LucideIcons.Bookmark
                    ToolbarItemId.CIRCLE_TO_ASK -> LucideIcons.Sparkles
                    ToolbarItemId.LASER_POINTER -> LucideIcons.WandSparkles
                    ToolbarItemId.HAND -> LucideIcons.Hand
                }
                val tint = when {
                    item == ToolbarItemId.INSERT_AUDIO && state.isRecordingAudio -> Color(0xFFFF5C77)
                    selected -> colors.accentBlue
                    else -> colors.iconPrimary
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { onClickItem(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = item.displayName,
                        tint = tint,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun PopoverModeItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) colors.accentBlue else colors.iconPrimary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (active) colors.accentBlue else colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PopoverActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.iconPrimary,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            fontSize = 16.sp,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

