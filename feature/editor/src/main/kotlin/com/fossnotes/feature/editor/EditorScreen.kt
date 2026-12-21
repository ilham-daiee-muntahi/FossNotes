package com.fossnotes.feature.editor

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.ColorSwatchPicker
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.StrokeWidthSlider
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.canvas.FossNotesCanvasView
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    noteId: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(noteId) {
        viewModel.loadNote(noteId)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    var canvasRef by remember { mutableStateOf<FossNotesCanvasView?>(null) }
    var showPenBoxSheet by remember { mutableStateOf(false) }
    var showShapePickerSheet by remember { mutableStateOf(false) }
    var showAnnotationSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showOverviewSheet by remember { mutableStateOf(false) }
    var overviewInitialTab by remember { mutableStateOf(OverviewTab.PAGES) }
    var showTableGridPicker by remember { mutableStateOf(false) }
    var showStickerPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showMarginsDialog by remember { mutableStateOf(false) }
    var showWordStudyDialog by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var aiSheetInitialTab by remember { mutableStateOf(0) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    var editingTextBox by remember { mutableStateOf<Pair<TextBoxItem, Boolean>?>(null) }
    var editingTable by remember { mutableStateOf<TableItem?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.insertImageFromUri(it) }
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.attachAudioFromUri(it) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggleAudioRecording()
    }

    // Save cover thumbnail when leaving editor
    DisposableEffect(Unit) {
        onDispose {
            val view = canvasRef
            val coverPage = viewModel.uiState.value.pages.firstOrNull()
            if (view != null && coverPage != null) {
                view.renderPageThumbnail(coverPage.id)?.let { bmp ->
                    viewModel.saveThumbnailBitmap(coverPage.id, bmp, isCoverPage = true)
                }
            }
        }
    }

    // Refresh canvas when PDF pages finish decoding
    LaunchedEffect(state.pdfBitmapRefreshTick) {
        if (state.pdfBitmapRefreshTick > 0) {
            canvasRef?.invalidateAllPages()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!state.focusMode) {
                Column {
                    // Open-note Tabs Bar
                    if (state.settings.showTabsBar && state.openTabs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            state.openTabs.forEach { tab ->
                                val active = tab.id == state.noteMeta?.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    tonalElevation = if (active) 2.dp else 0.dp,
                                    modifier = Modifier.clickable {
                                        if (!active) viewModel.loadNote(tab.id)
                                    },
                                ) {
                                    Text(
                                        text = tab.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        title = {
                            Text(
                                text = state.noteMeta?.title ?: "Loading…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { showRenameDialog = true },
                            )
                        },
                        actions = {
                            IconButton(onClick = { canvasRef?.undo() }, enabled = state.canUndo) {
                                Icon(Icons.Default.Undo, contentDescription = "Undo")
                            }
                            IconButton(onClick = { canvasRef?.redo() }, enabled = state.canRedo) {
                                Icon(Icons.Default.Redo, contentDescription = "Redo")
                            }
                            IconButton(onClick = {
                                overviewInitialTab = OverviewTab.PAGES
                                showOverviewSheet = true
                            }) {
                                Icon(Icons.Default.ViewSidebar, contentDescription = "Page Overview")
                            }
                            IconButton(onClick = viewModel::toggleSplitScreen) {
                                Icon(
                                    Icons.Default.Splitscreen,
                                    contentDescription = "Split Screen",
                                    tint = if (state.splitScreenEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { showExportDialog = true }) {
                                Icon(Icons.Default.IosShare, contentDescription = "Export")
                            }
                            Box {
                                IconButton(onClick = { showMoreMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Document Actions")
                                }
                                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.MenuBook, null) },
                                        text = { Text(if (state.readingMode) "Exit Reading Mode" else "Reading Mode") },
                                        onClick = { showMoreMenu = false; viewModel.toggleReadingMode() },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Fullscreen, null) },
                                        text = { Text("Focus Mode") },
                                        onClick = { showMoreMenu = false; viewModel.toggleFocusMode() },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.ViewSidebar, null) },
                                        text = { Text(if (state.settings.showTabsBar) "Hide Tabs Bar" else "Show Tabs Bar") },
                                        onClick = { showMoreMenu = false; viewModel.toggleTabsBar() },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.GridOn, null) },
                                        text = { Text("Change Template") },
                                        onClick = { showMoreMenu = false; showTemplateDialog = true },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Crop, null) },
                                        text = { Text("Adjust Margins") },
                                        onClick = { showMoreMenu = false; showMarginsDialog = true },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.RotateRight, null) },
                                        text = { Text("Rotate Page") },
                                        onClick = {
                                            showMoreMenu = false
                                            state.currentPage?.let { p ->
                                                viewModel.rotatePage(p.id) { canvasRef?.invalidatePageVisual(p.id) }
                                            }
                                        },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Layers, null) },
                                        text = { Text("Layers") },
                                        onClick = { showMoreMenu = false; showLayersSheet = true },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Translate, null) },
                                        text = { Text("Dictionary & Translate") },
                                        onClick = { showMoreMenu = false; showWordStudyDialog = true },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null) },
                                        text = { Text("AI Document Summary") },
                                        onClick = { showMoreMenu = false; aiSheetInitialTab = 1; showAiSheet = true },
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(if (state.settings.darkCanvasInversion) Icons.Default.LightMode else Icons.Default.DarkMode, null) },
                                        text = { Text(if (state.settings.darkCanvasInversion) "Disable Dark Inversion" else "Dark Canvas Inversion") },
                                        onClick = { showMoreMenu = false; viewModel.toggleDarkInversion() },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.CloudSync, null) },
                                        text = { Text("Cloud Sync") },
                                        onClick = { showMoreMenu = false; viewModel.triggerCloudSync() },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(if (state.noteMeta?.isLocked == true) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                                        text = { Text(if (state.noteMeta?.isLocked == true) "Unlock Note" else "Lock Note") },
                                        onClick = { showMoreMenu = false; viewModel.toggleNoteLocked() },
                                    )
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.Settings, null) },
                                        text = { Text("Settings") },
                                        onClick = { showMoreMenu = false; onOpenSettings() },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        },
        bottomBar = {
            if (!state.focusMode && !state.readingMode) {
                CustomizableCoreToolbar(
                    items = state.settings.toolbarItems,
                    state = state,
                    onClickItem = { item ->
                        when (item) {
                            ToolbarItemId.PEN_BOX -> {
                                if (!state.activeTool.isInkTool) viewModel.selectTool(ToolKind.FOUNTAIN)
                                showPenBoxSheet = true
                            }
                            ToolbarItemId.ERASER -> {
                                if (state.activeTool == ToolKind.ERASER) showPenBoxSheet = true
                                else viewModel.selectTool(ToolKind.ERASER)
                            }
                            ToolbarItemId.LASSO -> viewModel.selectTool(ToolKind.LASSO)
                            ToolbarItemId.TEXT_BOX -> viewModel.selectTool(ToolKind.TEXT_BOX)
                            ToolbarItemId.SHAPE -> {
                                viewModel.selectTool(ToolKind.SHAPE)
                                showShapePickerSheet = true
                            }
                            ToolbarItemId.STUDY_TAPE -> viewModel.selectTool(ToolKind.STUDY_TAPE)
                            ToolbarItemId.INSERT_IMAGE -> imagePickerLauncher.launch("image/*")
                            ToolbarItemId.INSERT_STICKER -> showStickerPicker = true
                            ToolbarItemId.INSERT_AUDIO -> {
                                overviewInitialTab = OverviewTab.AUDIO
                                showOverviewSheet = true
                            }
                            ToolbarItemId.TABLE -> showTableGridPicker = true
                            ToolbarItemId.RULER -> viewModel.toggleRuler()
                            ToolbarItemId.SNIP_BIDI_LINK -> viewModel.selectTool(ToolKind.SNIP_LINK)
                            ToolbarItemId.SCREENSHOT -> {
                                canvasRef?.captureCurrentViewportBitmap()?.let { bmp ->
                                    viewModel.insertBitmapAsImage(bmp, "Screenshot")
                                }
                            }
                            ToolbarItemId.RECOGNIZE_PAGE -> {
                                val page = state.currentPage
                                if (page != null) {
                                    canvasRef?.renderPageBitmap(page, maxSidePx = 1400)?.let { bmp ->
                                        viewModel.recognizePageBitmap(bmp)
                                    }
                                }
                            }
                            ToolbarItemId.ANNOTATION -> {
                                viewModel.selectTool(ToolKind.ANNOTATION)
                                showAnnotationSheet = true
                            }
                            ToolbarItemId.CIRCLE_TO_ASK -> viewModel.selectTool(ToolKind.CIRCLE_ASK)
                            ToolbarItemId.HAND -> viewModel.selectTool(ToolKind.HAND)
                        }
                    },
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(if (state.settings.darkCanvasInversion) Color(0xFF14171C) else Color(0xFFE9ECF2)),
        ) {
            if (state.isLoading || state.noteMeta == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Primary Canvas Pane
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                FossNotesCanvasView(ctx).also { view ->
                                    canvasRef = view
                                    view.pdfPageBitmapProvider = { pdfIdx -> viewModel.getPdfPageBitmap(pdfIdx) }
                                    view.callbacks = object : FossNotesCanvasView.Callbacks {
                                        override fun onStrokesChanged(delta: MutationDelta) = viewModel.persistStrokesDelta(delta)
                                        override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = viewModel.onHistoryStateChanged(canUndo, canRedo)
                                        override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onCurrentPageChanged(pageIndex)
                                        override fun onSelectionChanged(selectedCount: Int) = viewModel.onSelectionChanged(selectedCount)
                                        override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) =
                                            viewModel.onViewportChanged(pageIndex, zoom, offsetX, offsetY)

                                        override fun onSwipeUpAddPage() {
                                            viewModel.addPage { idx -> view.jumpToPage(idx) }
                                        }

                                        override fun onShapeCreated(shape: ShapeItem) = viewModel.saveShape(shape)
                                        override fun onStudyTapeToggled(shape: ShapeItem) = viewModel.saveShape(shape)
                                        override fun onTapPlaceTextBox(pageId: String, pageX: Float, pageY: Float) {
                                            val currentState = viewModel.uiState.value
                                            val fresh = TextBoxItem(
                                                id = UUID.randomUUID().toString(),
                                                pageId = pageId,
                                                layerId = currentState.activeLayerId,
                                                text = "",
                                                x = pageX,
                                                y = pageY,
                                                createdAt = System.currentTimeMillis(),
                                                modifiedAt = System.currentTimeMillis(),
                                            )
                                            editingTextBox = fresh to false
                                        }

                                        override fun onTextBoxTapped(item: TextBoxItem) {
                                            editingTextBox = item to true
                                        }

                                        override fun onTableTapped(item: TableItem) {
                                            editingTable = item
                                        }

                                        override fun onDualLinkTapped(item: DualLinkItem) {
                                            val currentState = viewModel.uiState.value
                                            if (item.sourceNoteId == currentState.noteMeta?.id) {
                                                val idx = currentState.pages.indexOfFirst { it.id == item.sourcePageId }
                                                if (idx >= 0) view.jumpToPage(idx)
                                            } else {
                                                viewModel.loadNote(item.sourceNoteId)
                                            }
                                        }

                                        override fun onAnnotationCreated(quote: QuoteMarkupItem) = viewModel.saveQuote(quote)

                                        override fun onRegionSnipped(pageId: String, pageRect: Rect2D, croppedBitmap: Bitmap?, isCircleToAsk: Boolean) {
                                            viewModel.onRegionSnipped(pageId, pageRect, croppedBitmap, isCircleToAsk)
                                            if (isCircleToAsk) {
                                                aiSheetInitialTab = 0
                                                showAiSheet = true
                                            }
                                        }
                                    }
                                }
                            },
                            update = { view ->
                                val meta = state.noteMeta ?: return@AndroidView
                                val content = state.content ?: return@AndroidView
                                view.bindDocument(
                                    noteId = meta.id,
                                    newPages = state.pages,
                                    newLayers = state.layers,
                                    newActiveLayerId = state.activeLayerId,
                                    newStrokes = state.initialStrokesByPage,
                                    newRichElements = state.richElementsByPage,
                                    unbounded = content.unboundedNote,
                                    savedPageIndex = content.savedPageIndex,
                                    savedZoom = content.zoom,
                                    savedOffsetX = content.offsetX,
                                    savedOffsetY = content.offsetY,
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
                                    showMiniMap = state.settings.showMiniMap,
                                )
                                view.setRulerVisible(state.rulerVisible)
                            },
                        )
                    }

                    // Split-Screen Secondary Pane (for side-by-side study & Snip + Bidi-Link)
                    if (state.splitScreenEnabled) {
                        VerticalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
                        SplitScreenSecondaryPane(
                            state = state,
                            modifier = Modifier.weight(0.85f).fillMaxHeight(),
                            onSelectNote = viewModel::loadSplitSecondaryNote,
                            onChangePage = viewModel::setSplitSecondaryPage,
                            onDropSnipLink = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) },
                            onClose = viewModel::toggleSplitScreen,
                        )
                    }
                }

                // Floating Focus / Reading mode exit pill
                if (state.focusMode || state.readingMode) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (state.readingMode) {
                                TextButton(onClick = { showWordStudyDialog = true }) { Text("Study / Translate") }
                                TextButton(onClick = viewModel::toggleReadingMode) { Text("Exit Reading") }
                            }
                            if (state.focusMode) {
                                IconButton(onClick = viewModel::toggleFocusMode) {
                                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Focus")
                                }
                            }
                        }
                    }
                }

                // Pending Snip & Bidi-Link Floating Action Bar
                state.pendingSnip?.let { snip ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 8.dp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Snip ready", fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = false) }) {
                                Text("Insert Bidi-Link Here")
                            }
                            if (state.splitScreenEnabled) {
                                Button(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) }) {
                                    Text("Drop to Split Pane")
                                }
                            }
                            IconButton(onClick = viewModel::clearPendingSnip) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel Snip")
                            }
                        }
                    }
                }

                // Lasso Selection Floating Bar
                if (state.selectedStrokeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 6.dp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("${state.selectedStrokeCount} selected", style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = { canvasRef?.recolorSelection(0xFFC62828.toInt()) }) { Text("Red") }
                            TextButton(onClick = { canvasRef?.recolorSelection(0xFF1565C0.toInt()) }) { Text("Blue") }
                            IconButton(onClick = { canvasRef?.deleteSelection() }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete selection")
                            }
                        }
                    }
                }

                // Active Audio Recording / Playback Capsule
                if (state.isRecordingAudio || state.playingAudioId != null) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (state.isRecordingAudio) Color(0xFFC62828) else MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 6.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.isRecordingAudio) {
                                Text("● Recording (Syncing Ink)", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                TextButton(onClick = viewModel::toggleAudioRecording) {
                                    Text("Stop", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Text("Playing Audio", style = MaterialTheme.typography.labelLarge)
                                TextButton(onClick = viewModel::cyclePlaybackSpeed) {
                                    Icon(Icons.Default.Speed, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${state.audioPlaybackSpeed}x")
                                }
                                IconButton(onClick = {
                                    state.audioAttachments.firstOrNull { it.id == state.playingAudioId }?.let { viewModel.playOrStopAudio(it) }
                                }) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop playback")
                                }
                            }
                        }
                    }
                }

                // Page Indicator Pill respecting PageNumberPosition
                if (state.content?.unboundedNote == false && state.settings.pageNumberPosition != PageNumberPosition.HIDDEN) {
                    val align = if (state.settings.pageNumberPosition == PageNumberPosition.REVERSED) {
                        Alignment.BottomStart
                    } else {
                        Alignment.BottomEnd
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        tonalElevation = 3.dp,
                        modifier = Modifier
                            .align(align)
                            .padding(14.dp)
                            .clickable {
                                overviewInitialTab = OverviewTab.PAGES
                                showOverviewSheet = true
                            },
                    ) {
                        Text(
                            text = "${state.currentPageIndex + 1} / ${state.pages.size}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    // Pen Box & Eraser Config Sheet
    if (showPenBoxSheet) {
        ModalBottomSheet(onDismissRequest = { showPenBoxSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Pen Box & Eraser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ToolKind.FOUNTAIN, ToolKind.BALLPOINT, ToolKind.PENCIL, ToolKind.HIGHLIGHTER, ToolKind.DASHED, ToolKind.ERASER).forEach { tk ->
                        FilterChip(
                            selected = state.activeTool == tk,
                            onClick = { viewModel.selectTool(tk) },
                            label = { Text(tk.displayName) },
                        )
                    }
                }
                if (state.activeTool == ToolKind.ERASER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EraserMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.eraserMode == mode,
                                onClick = { viewModel.setEraserMode(mode) },
                                label = { Text(mode.displayName) },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Erase Highlighter Only")
                        Switch(checked = state.settings.eraseHighlighterOnly, onCheckedChange = { viewModel.toggleEraseHighlighterOnly() })
                    }
                    StrokeWidthSlider(
                        label = "Eraser Radius",
                        value = state.settings.eraserRadiusPx,
                        range = 8f..80f,
                        onValueChange = viewModel::setEraserRadius,
                    )
                } else {
                    val preset = state.activePreset
                    val palette = if (state.activeTool == ToolKind.HIGHLIGHTER) InkColorPalette.HIGHLIGHTER_COLORS else InkColorPalette.PEN_COLORS
                    ColorSwatchPicker(
                        colors = palette,
                        selectedColorArgb = preset?.activeColorArgb ?: palette.first(),
                        onSelect = viewModel::updateActivePresetColor,
                    )
                    StrokeWidthSlider(
                        label = "Stroke Width",
                        value = preset?.activeWidth ?: 4f,
                        range = if (state.activeTool == ToolKind.HIGHLIGHTER) 8f..48f else 1.5f..24f,
                        onValueChange = viewModel::updateActivePresetWidth,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Shape Kind Picker Sheet
    if (showShapePickerSheet) {
        ModalBottomSheet(onDismissRequest = { showShapePickerSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select Shape", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShapeKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.activeShapeKind == kind,
                            onClick = { viewModel.selectShapeKind(kind); showShapePickerSheet = false },
                            label = { Text(kind.displayName) },
                        )
                    }
                }
            }
        }
    }

    // Annotation Markup Picker Sheet
    if (showAnnotationSheet) {
        ModalBottomSheet(onDismissRequest = { showAnnotationSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PDF & Page Annotation Style", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuoteMarkupKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.activeAnnotationKind == kind,
                            onClick = { viewModel.selectAnnotationStyle(kind, state.activeAnnotationColorArgb) },
                            label = { Text(kind.displayName) },
                        )
                    }
                }
                ColorSwatchPicker(
                    colors = InkColorPalette.HIGHLIGHTER_COLORS,
                    selectedColorArgb = state.activeAnnotationColorArgb,
                    onSelect = { c -> viewModel.selectAnnotationStyle(state.activeAnnotationKind, c) },
                )
                Button(onClick = { showAnnotationSheet = false; showWordStudyDialog = true }) {
                    Text("Open Word Lookup & Translate")
                }
            }
        }
    }

    // Layers Sheet
    if (showLayersSheet) {
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Layers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { viewModel.addLayer("Layer ${state.layers.size + 1}") }) { Text("+ Add Layer") }
                }
                state.layers.forEach { layer ->
                    val isActive = layer.id == state.activeLayerId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.setActiveLayer(layer.id) },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(layer.name, modifier = Modifier.weight(1f), fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
                            IconButton(onClick = { viewModel.toggleLayerVisibility(layer) }) {
                                Icon(if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = "Toggle visibility")
                            }
                            if (state.layers.size > 1) {
                                IconButton(onClick = { viewModel.deleteLayer(layer.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete layer")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Page Overview Panel (Pages, Outlines, Audio, Bookmarks + Search)
    if (showOverviewSheet) {
        PageOverviewSheet(
            state = state,
            initialTab = overviewInitialTab,
            onDismiss = { showOverviewSheet = false },
            onJumpPage = { idx -> canvasRef?.jumpToPage(idx) },
            onAddPage = { viewModel.addPage { idx -> canvasRef?.jumpToPage(idx) } },
            onDuplicatePage = viewModel::duplicatePage,
            onRotatePage = { pid -> viewModel.rotatePage(pid) { canvasRef?.invalidatePageVisual(pid) } },
            onToggleBookmark = viewModel::toggleBookmark,
            onDeletePage = viewModel::deletePage,
            onAddOutline = viewModel::addOutlineForCurrentPage,
            onDeleteOutline = viewModel::deleteOutline,
            onToggleRecordAudio = {
                if (state.isRecordingAudio) viewModel.toggleAudioRecording()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onAttachAudio = { audioPickerLauncher.launch("audio/*") },
            onPlayAudio = viewModel::playOrStopAudio,
            onDeleteAudio = viewModel::deleteAudio,
            onSearchQueryChange = viewModel::searchInDocument,
        )
    }

    // TextBox Dialog
    editingTextBox?.let { (tb, existing) ->
        TextBoxEditorDialog(
            initial = tb,
            isExisting = existing,
            onDismiss = { editingTextBox = null },
            onSave = { updated ->
                viewModel.saveTextBox(updated)
                editingTextBox = null
            },
            onDelete = if (existing) {
                {
                    viewModel.deleteTextBox(tb.pageId, tb.id)
                    editingTextBox = null
                }
            } else null,
        )
    }

    // Table Grid Picker & Table Cell Editor
    if (showTableGridPicker) {
        TableGridPickerDialog(
            onDismiss = { showTableGridPicker = false },
            onInsert = { rows, cols ->
                showTableGridPicker = false
                val page = state.currentPage ?: return@TableGridPickerDialog
                val tbl = TableItem(
                    id = UUID.randomUUID().toString(),
                    pageId = page.id,
                    layerId = state.activeLayerId,
                    x = 120f,
                    y = 200f,
                    width = (cols * 145f).coerceIn(320f, 960f),
                    height = (rows * 72f).coerceIn(180f, 640f),
                    rows = rows,
                    cols = cols,
                    cells = List(rows) { r -> List(cols) { c -> if (r == 0) "Col ${c + 1}" else "" } },
                    createdAt = System.currentTimeMillis(),
                )
                viewModel.saveTable(tbl)
                editingTable = tbl
            },
        )
    }

    editingTable?.let { tbl ->
        TableCellEditorDialog(
            table = tbl,
            onDismiss = { editingTable = null },
            onSave = { updated ->
                viewModel.saveTable(updated)
                editingTable = null
            },
            onDelete = {
                viewModel.deleteTable(tbl.pageId, tbl.id)
                editingTable = null
            },
        )
    }

    if (showStickerPicker) {
        StickerPickerDialog(
            onDismiss = { showStickerPicker = false },
            onPick = { emoji ->
                showStickerPicker = false
                viewModel.insertSticker(emoji)
            },
        )
    }

    if (showExportDialog) {
        ExportDialog(
            pageCount = state.pages.size,
            currentPageIndex = state.currentPageIndex,
            onDismiss = { showExportDialog = false },
            onExport = { options ->
                showExportDialog = false
                val snapshot = canvasRef?.getAllStrokesSnapshot() ?: state.initialStrokesByPage
                viewModel.exportDocument(
                    options = options,
                    strokesSnapshot = snapshot,
                    bitmapRenderer = { page, withBg, withEl, incMargins ->
                        canvasRef?.renderPageBitmap(page, 1400, withBg, withEl, incMargins)
                    },
                    onExported = { exportedFile ->
                        runCatching {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportedFile)
                            val mime = when (exportedFile.extension.lowercase()) {
                                "pdf" -> "application/pdf"
                                "jpg", "jpeg" -> "image/jpeg"
                                "zip" -> "application/zip"
                                else -> "application/octet-stream"
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Share Exported Note"))
                        }
                    },
                )
            },
        )
    }

    if (showTemplateDialog) {
        val page = state.currentPage
        if (page != null) {
            ChangeTemplateDialog(
                currentTheme = page.paperTheme,
                onDismiss = { showTemplateDialog = false },
                onApply = { theme ->
                    showTemplateDialog = false
                    viewModel.changePageTemplate(page.id, theme) { canvasRef?.invalidatePageVisual(page.id) }
                },
            )
        }
    }

    if (showMarginsDialog) {
        val page = state.currentPage
        if (page != null) {
            AdjustMarginsDialog(
                page = page,
                onDismiss = { showMarginsDialog = false },
                onApply = { l, t, r, b ->
                    showMarginsDialog = false
                    viewModel.adjustPageMargins(page.id, l, t, r, b) { canvasRef?.invalidatePageVisual(page.id) }
                },
            )
        }
    }

    if (showWordStudyDialog) {
        WordStudyPopupDialog(
            pageText = state.currentPageExtractedText.ifBlank {
                state.currentPage?.let { p ->
                    state.richElementsByPage[p.id]?.textBoxes?.joinToString(" ") { it.text }.orEmpty()
                }.orEmpty()
            },
            instantDictionaryEnabled = state.settings.instantDictionaryEnabled,
            dictionaryResult = state.dictionaryResult,
            translatedText = state.translatedText,
            isTranslating = state.isTranslating,
            defaultTargetLang = state.settings.translationTargetLang,
            onDismiss = { showWordStudyDialog = false },
            onLookupWord = viewModel::lookupDictionary,
            onTranslate = viewModel::translateSelection,
            onMarkupText = { kind, color, quoted, comment ->
                val page = state.currentPage ?: return@WordStudyPopupDialog
                val quote = QuoteMarkupItem(
                    id = UUID.randomUUID().toString(),
                    pageId = page.id,
                    kind = kind,
                    colorArgb = color,
                    rects = listOf(Rect2D(80f, 120f, 520f, 160f)),
                    quotedText = quoted,
                    noteComment = comment,
                    createdAt = System.currentTimeMillis(),
                )
                viewModel.saveQuote(quote)
                showWordStudyDialog = false
            },
        )
    }

    if (showAiSheet) {
        AiAssistantSheet(
            state = state,
            initialTab = aiSheetInitialTab,
            onDismiss = { showAiSheet = false },
            onRunCircleAction = viewModel::runCircleToAskAction,
            onGenerateSummary = viewModel::generateDocumentSummary,
            onInsertAnswerAsTextBox = { answer ->
                val page = state.currentPage ?: return@AiAssistantSheet
                viewModel.saveTextBox(
                    TextBoxItem(
                        id = UUID.randomUUID().toString(),
                        pageId = page.id,
                        layerId = state.activeLayerId,
                        text = answer,
                        x = 100f,
                        y = 140f,
                        width = 640f,
                        height = 280f,
                        backgroundColorArgb = 0xEEF3E5F5.toInt(),
                        createdAt = System.currentTimeMillis(),
                        modifiedAt = System.currentTimeMillis(),
                    ),
                )
                showAiSheet = false
            },
        )
    }

    if (showRenameDialog) {
        var title by remember(state.noteMeta?.title) { mutableStateOf(state.noteMeta?.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Note") },
            text = { OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { viewModel.renameNote(title); showRenameDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun CustomizableCoreToolbar(
    items: List<ToolbarItemId>,
    state: EditorUiState,
    onClickItem: (ToolbarItemId) -> Unit,
) {
    Surface(tonalElevation = 4.dp, shadowElevation = 4.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = when (item) {
                    ToolbarItemId.PEN_BOX -> state.activeTool.isInkTool
                    ToolbarItemId.ERASER -> state.activeTool == ToolKind.ERASER
                    ToolbarItemId.LASSO -> state.activeTool == ToolKind.LASSO
                    ToolbarItemId.TEXT_BOX -> state.activeTool == ToolKind.TEXT_BOX
                    ToolbarItemId.SHAPE -> state.activeTool == ToolKind.SHAPE
                    ToolbarItemId.STUDY_TAPE -> state.activeTool == ToolKind.STUDY_TAPE
                    ToolbarItemId.RULER -> state.rulerVisible
                    ToolbarItemId.SNIP_BIDI_LINK -> state.activeTool == ToolKind.SNIP_LINK
                    ToolbarItemId.ANNOTATION -> state.activeTool == ToolKind.ANNOTATION
                    ToolbarItemId.CIRCLE_TO_ASK -> state.activeTool == ToolKind.CIRCLE_ASK
                    ToolbarItemId.HAND -> state.activeTool == ToolKind.HAND
                    ToolbarItemId.INSERT_AUDIO -> state.isRecordingAudio
                    else -> false
                }
                val icon: ImageVector = when (item) {
                    ToolbarItemId.PEN_BOX -> Icons.Default.Draw
                    ToolbarItemId.ERASER -> Icons.Default.BorderColor
                    ToolbarItemId.LASSO -> Icons.Default.SelectAll
                    ToolbarItemId.TEXT_BOX -> Icons.Default.TextFields
                    ToolbarItemId.SHAPE -> Icons.Default.Edit
                    ToolbarItemId.STUDY_TAPE -> Icons.Default.Highlight
                    ToolbarItemId.INSERT_IMAGE -> Icons.Default.Image
                    ToolbarItemId.INSERT_STICKER -> Icons.AutoMirrored.Filled.StickyNote2
                    ToolbarItemId.INSERT_AUDIO -> Icons.Default.Mic
                    ToolbarItemId.TABLE -> Icons.Default.TableChart
                    ToolbarItemId.RULER -> Icons.Default.Straighten
                    ToolbarItemId.SNIP_BIDI_LINK -> Icons.Default.ContentCut
                    ToolbarItemId.SCREENSHOT -> Icons.Default.Screenshot
                    ToolbarItemId.RECOGNIZE_PAGE -> Icons.Default.Brush
                    ToolbarItemId.ANNOTATION -> Icons.Default.Highlight
                    ToolbarItemId.CIRCLE_TO_ASK -> Icons.Default.AutoAwesome
                    ToolbarItemId.HAND -> Icons.Default.PanTool
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier.clickable { onClickItem(item) },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = item.displayName,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = item.displayName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitScreenSecondaryPane(
    state: EditorUiState,
    modifier: Modifier = Modifier,
    onSelectNote: (String) -> Unit,
    onChangePage: (Int) -> Unit,
    onDropSnipLink: () -> Unit,
    onClose: () -> Unit,
) {
    var pickerExpanded by remember { mutableStateOf(false) }
    val secNote = state.splitSecondaryNote
    val secPage = state.splitSecondaryPages.getOrNull(state.splitSecondaryPageIndex)
    val secRich = secPage?.let { state.splitSecondaryRichElements[it.id] }

    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f)) {
                TextButton(onClick = { pickerExpanded = true }) {
                    Text(secNote?.title ?: "Pick Split Note", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = pickerExpanded, onDismissRequest = { pickerExpanded = false }) {
                    state.openTabs.forEach { tab ->
                        DropdownMenuItem(text = { Text(tab.title) }, onClick = { pickerExpanded = false; onSelectNote(tab.id) })
                    }
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close split") }
        }

        if (state.pendingSnip != null) {
            Button(onClick = onDropSnipLink, modifier = Modifier.fillMaxWidth()) {
                Text("Drop Snip Here (Bidi-Link)")
            }
        }

        if (secNote != null && secPage != null) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    enabled = state.splitSecondaryPageIndex > 0,
                    onClick = { onChangePage(state.splitSecondaryPageIndex - 1) },
                ) { Text("Prev") }
                Text("P${state.splitSecondaryPageIndex + 1}/${state.splitSecondaryPages.size}")
                OutlinedButton(
                    enabled = state.splitSecondaryPageIndex < state.splitSecondaryPages.lastIndex,
                    onClick = { onChangePage(state.splitSecondaryPageIndex + 1) },
                ) { Text("Next") }
            }

            // Show linked snips & text boxes on this split pane page
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                secRich?.dualLinks?.forEach { link ->
                    Surface(shape = RoundedCornerShape(10.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⇄ ${link.label}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            if (link.snippetPath.isNotBlank() && File(link.snippetPath).exists()) {
                                val bmp = remember(link.snippetPath) { BitmapFactory.decodeFile(link.snippetPath)?.asImageBitmap() }
                                bmp?.let { Image(it, null, modifier = Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(8.dp))) }
                            }
                        }
                    }
                }
                secRich?.textBoxes?.forEach { tb ->
                    Surface(shape = RoundedCornerShape(10.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                        Text(tb.text, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (secRich == null || (secRich.dualLinks.isEmpty() && secRich.textBoxes.isEmpty())) {
                    Text(
                        "Use Snip & Bidi-Link in the left pane to drop linked study excerpts here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
