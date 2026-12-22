package com.fossnotes.feature.editor

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.ColorSwatchPicker
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinIcons
import com.fossnotes.core.designsystem.NoteinTheme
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
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.canvas.SelectedRichKind
import kotlinx.coroutines.delay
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
    val colors = NoteinTheme.colors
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
    var penDockExpanded by remember { mutableStateOf(false) }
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
    var showQuickAddMenu by remember { mutableStateOf(false) }
    var showToolbarMoreMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showPageBadge by remember { mutableStateOf(false) }
    var hasSeenInitialPage by remember { mutableStateOf(false) }

    var editingTextBox by remember { mutableStateOf<Pair<TextBoxItem, Boolean>?>(null) }
    var editingTable by remember { mutableStateOf<TableItem?>(null) }
    var showStorageRationale by remember { mutableStateOf(false) }
    var showImageInsertSheet by remember { mutableStateOf(false) }
    var showOverlayRationale by remember { mutableStateOf(false) }
    var showScreenCropOverlay by remember { mutableStateOf(false) }
    var pendingCropNormRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var selectedRichKind by remember { mutableStateOf<com.fossnotes.engine.canvas.SelectedRichKind?>(null) }
    var selectedRichPageId by remember { mutableStateOf<String?>(null) }
    var selectedRichId by remember { mutableStateOf<String?>(null) }
    var selectedRichBounds by remember { mutableStateOf<android.graphics.RectF?>(null) }
    var showTableMoveTooltip by remember { mutableStateOf(false) }

    // Auto-fade page indicator pill after page switches
    LaunchedEffect(state.currentPageIndex, state.pages.size) {
        if (!hasSeenInitialPage) {
            hasSeenInitialPage = true
            return@LaunchedEffect
        }
        if (state.pages.size > 1 && state.settings.pageNumberPosition != PageNumberPosition.HIDDEN) {
            showPageBadge = true
            delay(2200L)
            showPageBadge = false
        }
    }

    LaunchedEffect(showTableMoveTooltip) {
        if (showTableMoveTooltip) {
            delay(3000L)
            showTableMoveTooltip = false
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.insertImageFromUri(it) }
    }
    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            viewModel.showStatusMessage("File not selected")
        } else {
            viewModel.insertFileAttachment(uri)
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            viewModel.insertBitmapAsImage(bmp, "Photo")
        }
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        showImageInsertSheet = true
    }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val norm = pendingCropNormRect
        pendingCropNormRect = null
        val fullBmp = canvasRef?.captureCurrentViewportBitmap()
        if (fullBmp != null && norm != null) {
            val l = (norm.left * fullBmp.width).toInt().coerceIn(0, (fullBmp.width - 1).coerceAtLeast(0))
            val t = (norm.top * fullBmp.height).toInt().coerceIn(0, (fullBmp.height - 1).coerceAtLeast(0))
            val w = (norm.width * fullBmp.width).toInt().coerceIn(1, (fullBmp.width - l).coerceAtLeast(1))
            val h = (norm.height * fullBmp.height).toInt().coerceIn(1, (fullBmp.height - t).coerceAtLeast(1))
            val cropped = Bitmap.createBitmap(fullBmp, l, t, w, h)
            fullBmp.recycle()
            viewModel.insertBitmapAsImage(cropped, "Screen Snip")
        } else if (res.resultCode != android.app.Activity.RESULT_OK) {
            viewModel.showStatusMessage("Screen capture cancelled")
        }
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

    // Refresh canvas when PDF pages finish decoding (RenderNodePageCache auto-detects per-page bitmap identity)
    LaunchedEffect(state.pdfBitmapRefreshTick) {
        if (state.pdfBitmapRefreshTick > 0) {
            canvasRef?.invalidateDryView()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header Bar (matches Screenshots 3-6: #2C2C2E bar, 3 left icons, empty center, 3 right icons)
            if (!state.focusMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceBar),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .height(46.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left group: BackArrow, PageGrid, StylusSquiggle
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.BackArrow,
                                    contentDescription = "Back",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    overviewInitialTab = OverviewTab.PAGES
                                    showOverviewSheet = true
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.PageGrid,
                                    contentDescription = "Page Overview",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = viewModel::toggleStylusOnly,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.StylusSquiggle,
                                    contentDescription = "Stylus-Only Mode",
                                    tint = if (state.settings.stylusOnlyMode) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        // Right group: Plus, ShareExport, MoreHorizontal
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    showMoreMenu = false
                                    showToolbarMoreMenu = false
                                    showQuickAddMenu = !showQuickAddMenu
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.Plus,
                                    contentDescription = "Quick Add",
                                    tint = if (showQuickAddMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            IconButton(
                                onClick = { showExportDialog = true },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.ShareExport,
                                    contentDescription = "Export",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    showQuickAddMenu = false
                                    showToolbarMoreMenu = false
                                    showMoreMenu = !showMoreMenu
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.MoreHorizontal,
                                    contentDescription = "Document Actions",
                                    tint = if (showMoreMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                    }
                    // Subtle bottom edge separator matching crop_editor_top.png
                    HorizontalDivider(
                        color = if (colors.isDark) Color(0xFF19191B) else colors.divider,
                        thickness = 0.5.dp,
                    )
                }

                // Optional Open-Note Tabs Bar (hidden by default; toggleable via ⋯ -> Tabs Bar)
                if (state.settings.showTabsBar && state.openTabs.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (colors.isDark) Color(0xFF232325) else Color(0xFFE9ECF2))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.openTabs.forEach { tab ->
                            val active = tab.id == state.noteMeta?.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.surfaceBar else Color.Transparent,
                                border = if (active) BorderStroke(0.5.dp, colors.pillBorder) else null,
                                modifier = Modifier.clickable {
                                    if (!active) viewModel.loadNote(tab.id)
                                },
                            ) {
                                Text(
                                    text = tab.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                    color = if (active) colors.textPrimary else colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Workspace Box hosting Floating Pill Toolbar, Canvas, Pen Box Dock, and Popovers
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.canvasBg),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Floating Rounded-Pill Core Toolbar (matches Screenshots 3-6)
                    if (!state.focusMode && !state.readingMode) {
                        FloatingPillCoreToolbar(
                            items = state.settings.toolbarItems,
                            state = state,
                            penDockExpanded = penDockExpanded,
                            toolbarMoreOpen = showToolbarMoreMenu,
                            onUndo = { canvasRef?.undo() },
                            onRedo = { canvasRef?.redo() },
                            onClickItem = { item ->
                                showMoreMenu = false
                                showQuickAddMenu = false
                                showToolbarMoreMenu = false
                                when (item) {
                                    ToolbarItemId.PEN_BOX -> {
                                        if (!state.activeTool.isInkTool) viewModel.selectTool(ToolKind.FOUNTAIN)
                                        penDockExpanded = !penDockExpanded
                                    }
                                    ToolbarItemId.ERASER -> {
                                        if (state.activeTool == ToolKind.ERASER) penDockExpanded = true
                                        else viewModel.selectTool(ToolKind.ERASER)
                                    }
                                    ToolbarItemId.LASSO -> viewModel.selectTool(ToolKind.LASSO)
                                    ToolbarItemId.TEXT_BOX -> viewModel.selectTool(ToolKind.TEXT_BOX)
                                    ToolbarItemId.SHAPE -> {
                                        viewModel.selectTool(ToolKind.SHAPE)
                                        showShapePickerSheet = true
                                    }
                                    ToolbarItemId.STUDY_TAPE -> viewModel.selectTool(ToolKind.STUDY_TAPE)
                                    ToolbarItemId.INSERT_IMAGE -> {
                                        val imgPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            Manifest.permission.READ_MEDIA_IMAGES
                                        } else {
                                            Manifest.permission.READ_EXTERNAL_STORAGE
                                        }
                                        if (ContextCompat.checkSelfPermission(context, imgPerm) == PackageManager.PERMISSION_GRANTED) {
                                            showImageInsertSheet = true
                                        } else {
                                            showStorageRationale = true
                                        }
                                    }
                                    ToolbarItemId.INSERT_FILE -> filePickerLauncher.launch(arrayOf("*/*"))
                                    ToolbarItemId.INSERT_STICKER -> showStickerPicker = true
                                    ToolbarItemId.INSERT_AUDIO -> {
                                        if (state.isRecordingAudio) viewModel.toggleAudioRecording()
                                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                    ToolbarItemId.AUDIO_PLAYBACK -> {
                                        overviewInitialTab = OverviewTab.AUDIO
                                        showOverviewSheet = true
                                    }
                                    ToolbarItemId.TABLE -> showTableGridPicker = true
                                    ToolbarItemId.RULER -> viewModel.toggleRuler()
                                    ToolbarItemId.SNIP_BIDI_LINK -> viewModel.selectTool(ToolKind.SNIP_LINK)
                                    ToolbarItemId.SCREENSHOT -> {
                                        if (Settings.canDrawOverlays(context)) {
                                            showScreenCropOverlay = true
                                        } else {
                                            showOverlayRationale = true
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
                                    ToolbarItemId.CIRCLE_TO_ASK -> {
                                        if (state.activeTool == ToolKind.CIRCLE_ASK) {
                                            aiSheetInitialTab = 0
                                            showAiSheet = true
                                        } else {
                                            viewModel.selectTool(ToolKind.CIRCLE_ASK)
                                        }
                                    }
                                    ToolbarItemId.LASER_POINTER -> viewModel.selectTool(ToolKind.LASER)
                                    ToolbarItemId.HAND -> viewModel.selectTool(ToolKind.HAND)
                                }
                            },
                            onClickMore = {
                                showMoreMenu = false
                                showQuickAddMenu = false
                                showToolbarMoreMenu = !showToolbarMoreMenu
                            },
                        )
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
                            Row(modifier = Modifier.fillMaxSize()) {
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
                                                        val now = System.currentTimeMillis()
                                                        val fresh = TextBoxItem(
                                                            id = UUID.randomUUID().toString(),
                                                            pageId = pageId,
                                                            layerId = currentState.activeLayerId,
                                                            text = "",
                                                            x = pageX,
                                                            y = pageY,
                                                            createdAt = now,
                                                            modifiedAt = now,
                                                        )
                                                        viewModel.saveTextBox(fresh)
                                                        view.selectRichElement(SelectedRichKind.TEXT_BOX, pageId, fresh.id)
                                                    }

                                                    override fun onTextBoxTapped(item: TextBoxItem) {
                                                        if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichId == item.id) {
                                                            editingTextBox = item to true
                                                        } else {
                                                            view.selectRichElement(SelectedRichKind.TEXT_BOX, item.pageId, item.id)
                                                        }
                                                    }

                                                    override fun onTextBoxUpdated(item: TextBoxItem) {
                                                        viewModel.saveTextBox(item)
                                                    }

                                                    override fun onTableTapped(item: TableItem) {
                                                        if (selectedRichKind == SelectedRichKind.TABLE && selectedRichId == item.id) {
                                                            editingTable = item
                                                        } else {
                                                            view.selectRichElement(SelectedRichKind.TABLE, item.pageId, item.id)
                                                            showTableMoveTooltip = true
                                                        }
                                                    }

                                                    override fun onTableUpdated(item: TableItem) {
                                                        viewModel.saveTable(item)
                                                    }

                                                    override fun onRichElementSelected(
                                                        kind: SelectedRichKind?,
                                                        pageId: String?,
                                                        elementId: String?,
                                                        screenBounds: RectF?,
                                                    ) {
                                                        selectedRichKind = kind
                                                        selectedRichPageId = pageId
                                                        selectedRichId = elementId
                                                        selectedRichBounds = screenBounds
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
                                                    override fun onDeleteShape(shapeId: String) = viewModel.deleteShape(shapeId)
                                                    override fun onDeleteQuote(quoteId: String) = viewModel.deleteQuote(quoteId)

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
                                                newEraseTapeOnly = state.settings.eraseTapeOnly,
                                                newHoldToErase = state.settings.holdToErase,
                                                newHoldToEraseSensitivity = state.settings.holdToEraseSensitivity,
                                                newScribbleToErase = state.settings.scribbleToErase,
                                                newStrokeLineStyle = state.settings.strokeLineStyle,
                                                newStrokeStability = state.settings.strokeStability,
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

                                if (state.splitScreenEnabled) {
                                    VerticalDivider(thickness = 1.dp, color = colors.popoverDivider)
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
                        }
                    }
                }

                // Contextual on-canvas tool hints (Section 6 & Section 8)
                val canvasHint = when (state.activeTool) {
                    ToolKind.TEXT_BOX -> "Tap to insert text"
                    ToolKind.SHAPE -> "Long-press with one finger to select"
                    else -> null
                }
                if (canvasHint != null && !state.focusMode && !state.readingMode) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfacePopover.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp),
                    ) {
                        Text(
                            text = canvasHint,
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }

                // Floating Left-Side Collapsible Vertical Tool Dock & Popovers (Sections 2–6)
                if (!state.focusMode && !state.readingMode && !state.isLoading && state.noteMeta != null) {
                    val popoverCallbacks = remember(viewModel, canvasRef, state.currentPage) {
                        ToolPopoverCallbacks(
                            onSelectColor = viewModel::updateActivePresetColor,
                            onSelectWidth = viewModel::updateActivePresetWidth,
                            onSetStrokeLineStyle = viewModel::setStrokeLineStyle,
                            onSetFountainPressure = viewModel::setFountainPressureSensitivity,
                            onSetFountainInkFlow = viewModel::setFountainInkFlow,
                            onSetStrokeStability = viewModel::setStrokeStability,
                            onSetCalligraphyNibAngle = viewModel::setCalligraphyNibAngle,
                            onSetCalligraphyNibWidth = viewModel::setCalligraphyNibWidth,
                            onSetPencilMode = viewModel::setPencilMode,
                            onSetHighlighterTipStyle = viewModel::setHighlighterTipStyle,
                            onToggleHighlighterStraightLine = viewModel::toggleHighlighterStraightLine,
                            onToggleAutoShapeRecognition = viewModel::toggleAutoShapeRecognition,
                            onSetEraserMode = viewModel::setEraserMode,
                            onSetEraserRadius = viewModel::setEraserRadius,
                            onToggleEraseHighlighterOnly = viewModel::toggleEraseHighlighterOnly,
                            onToggleEraseTapeOnly = viewModel::toggleEraseTapeOnly,
                            onToggleHoldToErase = viewModel::toggleHoldToErase,
                            onSetHoldToEraseSensitivity = viewModel::setHoldToEraseSensitivity,
                            onToggleScribbleToErase = viewModel::toggleScribbleToErase,
                            onClearCurrentPage = {
                                val pageId = viewModel.uiState.value.currentPage?.id ?: return@ToolPopoverCallbacks
                                canvasRef?.clearPageStrokes(pageId)
                                viewModel.clearPageRichElements(pageId)
                            },
                            onSetLassoMode = viewModel::setLassoMode,
                            onToggleLassoIncludeShapes = viewModel::toggleLassoIncludeShapes,
                            onToggleLassoIncludeTextBoxes = viewModel::toggleLassoIncludeTextBoxes,
                            onToggleLassoIncludeImages = viewModel::toggleLassoIncludeImages,
                            onSelectShapeKind = viewModel::selectShapeKind,
                            onSetShapeLineStyle = viewModel::setShapeLineStyle,
                            onToggleShapeFillEnabled = viewModel::toggleShapeFillEnabled,
                            onSetShapeStrokeWidth = viewModel::setShapeStrokeWidth,
                            onToggleFavoriteTool = viewModel::toggleFavoriteTool,
                        )
                    }
                    CollapsiblePenBoxDock(
                        state = state,
                        expanded = penDockExpanded,
                        onExpandedChange = { penDockExpanded = it },
                        onSelectTool = viewModel::selectTool,
                        popoverCallbacks = popoverCallbacks,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 18.dp)
                            .navigationBarsPadding(),
                    )
                }

                // Floating Focus / Reading Mode exit pill
                if (state.focusMode || state.readingMode) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (state.readingMode) {
                                TextButton(onClick = { showWordStudyDialog = true }) {
                                    Text("Study / Translate", color = colors.accentBlue)
                                }
                                TextButton(onClick = viewModel::toggleReadingMode) {
                                    Text("Exit Reading", color = colors.textPrimary)
                                }
                            }
                            if (state.focusMode) {
                                IconButton(onClick = viewModel::toggleFocusMode) {
                                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit Focus", tint = colors.iconPrimary)
                                }
                            }
                        }
                    }
                }

                // Pending Snip & Bidi-Link Floating Action Bar
                state.pendingSnip?.let {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 8.dp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 60.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Snip ready", fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            TextButton(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = false) }) {
                                Text("Insert Bidi-Link Here", color = colors.accentBlue)
                            }
                            if (state.splitScreenEnabled) {
                                Button(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) }) {
                                    Text("Drop to Split Pane")
                                }
                            }
                            IconButton(onClick = viewModel::clearPendingSnip) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel Snip", tint = colors.iconPrimary)
                            }
                        }
                    }
                }

                // Lasso Selection Floating Bar
                if (state.selectedStrokeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 6.dp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 60.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("${state.selectedStrokeCount} selected", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                            TextButton(onClick = { canvasRef?.recolorSelection(0xFFD93829.toInt()) }) {
                                Text("Red", color = Color(0xFFFF6B6B))
                            }
                            TextButton(onClick = { canvasRef?.recolorSelection(0xFF4C6EF5.toInt()) }) {
                                Text("Blue", color = colors.accentBlue)
                            }
                            IconButton(onClick = { canvasRef?.deleteSelection() }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete selection", tint = colors.iconPrimary)
                            }
                        }
                    }
                }

                // Selected Text Box Floating Bar (Section 8)
                if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichPageId != null && selectedRichId != null) {
                    val selectedTb = state.richElementsByPage[selectedRichPageId]?.textBoxes
                        ?.firstOrNull { it.id == selectedRichId }
                    if (selectedTb != null) {
                        TextBoxFloatingBar(
                            item = selectedTb,
                            onUpdate = viewModel::saveTextBox,
                            onEditFull = { editingTextBox = selectedTb to true },
                            onCut = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Text", selectedTb.text))
                                viewModel.deleteTextBox(selectedTb.pageId, selectedTb.id)
                                canvasRef?.selectRichElement(null, null, null)
                                viewModel.showStatusMessage("Cut · Press and hold to paste")
                            },
                            onDuplicate = {
                                val copy = viewModel.duplicateTextBox(selectedTb)
                                canvasRef?.selectRichElement(SelectedRichKind.TEXT_BOX, copy.pageId, copy.id)
                            },
                            onDelete = {
                                viewModel.deleteTextBox(selectedTb.pageId, selectedTb.id)
                                canvasRef?.selectRichElement(null, null, null)
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 60.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                }

                // Selected Table Floating Bar (Section 10)
                if (selectedRichKind == SelectedRichKind.TABLE && selectedRichPageId != null && selectedRichId != null) {
                    val selectedTbl = state.richElementsByPage[selectedRichPageId]?.tables
                        ?.firstOrNull { it.id == selectedRichId }
                    if (selectedTbl != null) {
                        TableFloatingBar(
                            table = selectedTbl,
                            showMoveTooltip = showTableMoveTooltip,
                            onUpdate = viewModel::saveTable,
                            onUpdateDimensions = { r, c -> viewModel.updateTableDimensions(selectedTbl, r, c) },
                            onResizeToFitContent = { viewModel.resizeTableToFitContent(selectedTbl) },
                            onEditCells = { editingTable = selectedTbl },
                            onCut = {
                                val summary = selectedTbl.cells.joinToString("\n") { it.joinToString("\t") }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Table", summary))
                                viewModel.deleteTable(selectedTbl.pageId, selectedTbl.id)
                                canvasRef?.selectRichElement(null, null, null)
                                viewModel.showStatusMessage("Cut · Press and hold to paste")
                            },
                            onDuplicate = {
                                val copy = viewModel.duplicateTable(selectedTbl)
                                canvasRef?.selectRichElement(SelectedRichKind.TABLE, copy.pageId, copy.id)
                            },
                            onDelete = {
                                viewModel.deleteTable(selectedTbl.pageId, selectedTbl.id)
                                canvasRef?.selectRichElement(null, null, null)
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 60.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                }

                // Active Audio Recording / Playback Capsule
                if (state.isRecordingAudio || state.playingAudioId != null) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (state.isRecordingAudio) Color(0xFFC62828) else colors.surfacePopover,
                        border = if (!state.isRecordingAudio) BorderStroke(1.dp, colors.pillBorder) else null,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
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
                                Text("Playing Audio", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                                TextButton(onClick = viewModel::cyclePlaybackSpeed) {
                                    Icon(Icons.Default.Speed, null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${state.audioPlaybackSpeed}x", color = colors.accentBlue)
                                }
                                IconButton(onClick = {
                                    state.audioAttachments.firstOrNull { it.id == state.playingAudioId }?.let { viewModel.playOrStopAudio(it) }
                                }) {
                                    Icon(Icons.Default.Stop, contentDescription = "Stop playback", tint = colors.iconPrimary)
                                }
                            }
                        }
                    }
                }

                // Right-Edge Docked Floating Page Number Indicator Badge (Section 2)
                if (state.content?.unboundedNote == false &&
                    state.pages.isNotEmpty() &&
                    state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
                ) {
                    val isLeft = state.settings.pageNumberPosition == PageNumberPosition.REVERSED
                    Surface(
                        shape = if (isLeft) {
                            RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp)
                        } else {
                            RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
                        },
                        color = colors.surfaceBar.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                            .clickable {
                                overviewInitialTab = OverviewTab.PAGES
                                showOverviewSheet = true
                            },
                    ) {
                        Text(
                            text = if (showPageBadge) "${state.currentPageIndex + 1}/${state.pages.size}" else "${state.currentPageIndex + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }

                // Dismiss scrim for any floating popover menu
                if (showMoreMenu || showQuickAddMenu || showToolbarMoreMenu) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                showMoreMenu = false
                                showQuickAddMenu = false
                                showToolbarMoreMenu = false
                            },
                    )
                }

                // Exact Top-Right ⋯ Overflow Popover Menu (matches Screenshots 5 & 6)
                if (showMoreMenu) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 12.dp)
                            .width(256.dp)
                            .heightIn(max = 390.dp),
                    ) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                        ) {
                            // Top 3-column mode bar: Reading | Focus | Tabs Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PopoverModeItem(
                                    icon = NoteinIcons.BookOpen,
                                    label = "Reading",
                                    active = state.readingMode,
                                    onClick = { showMoreMenu = false; viewModel.toggleReadingMode() },
                                    modifier = Modifier.weight(1f),
                                )
                                PopoverModeItem(
                                    icon = NoteinIcons.FocusExpand,
                                    label = "Focus",
                                    active = state.focusMode,
                                    onClick = { showMoreMenu = false; viewModel.toggleFocusMode() },
                                    modifier = Modifier.weight(1f),
                                )
                                PopoverModeItem(
                                    icon = NoteinIcons.TabsBar,
                                    label = "Tabs Bar",
                                    active = state.settings.showTabsBar,
                                    onClick = { showMoreMenu = false; viewModel.toggleTabsBar() },
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            HorizontalDivider(
                                color = colors.popoverDivider,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )

                            // Page section
                            Text(
                                text = "Page",
                                fontSize = 13.sp,
                                color = colors.textMuted,
                                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.ChangeTemplate,
                                label = "Change Template",
                                onClick = { showMoreMenu = false; showTemplateDialog = true },
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.AdjustMargins,
                                label = "Adjust Margins",
                                onClick = { showMoreMenu = false; showMarginsDialog = true },
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.RotatePage,
                                label = "Rotate Page",
                                onClick = {
                                    showMoreMenu = false
                                    state.currentPage?.let { p ->
                                        viewModel.rotatePage(p.id) { canvasRef?.invalidatePageVisual(p.id) }
                                    }
                                },
                            )

                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider(
                                color = colors.popoverDivider,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )

                            // Document section
                            Text(
                                text = "Document",
                                fontSize = 13.sp,
                                color = colors.textMuted,
                                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp),
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.SettingsGear,
                                label = "Settings",
                                onClick = { showMoreMenu = false; onOpenSettings() },
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.CloudOutline,
                                label = "Cloud Sync",
                                onClick = { showMoreMenu = false; viewModel.triggerCloudSync() },
                            )
                            PopoverActionRow(
                                icon = NoteinIcons.LockOutline,
                                label = if (state.noteMeta?.isLocked == true) "Unlock Note" else "Lock Note",
                                onClick = { showMoreMenu = false; viewModel.toggleNoteLocked() },
                            )

                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                // Top-Right + Quick Add Popover
                if (showQuickAddMenu) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 64.dp)
                            .width(220.dp),
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            PopoverActionRow(NoteinIcons.Plus, "Add Page") {
                                showQuickAddMenu = false
                                viewModel.addPage { idx -> canvasRef?.jumpToPage(idx) }
                            }
                            PopoverActionRow(Icons.Default.ContentCopy, "Duplicate Page") {
                                showQuickAddMenu = false
                                state.currentPage?.let { viewModel.duplicatePage(it.id) }
                            }
                            PopoverActionRow(Icons.Default.Splitscreen, if (state.splitScreenEnabled) "Close Split Screen" else "Split Screen") {
                                showQuickAddMenu = false
                                viewModel.toggleSplitScreen()
                            }
                            PopoverActionRow(Icons.Default.Layers, "Layers") {
                                showQuickAddMenu = false
                                showLayersSheet = true
                            }
                            PopoverActionRow(Icons.Default.Edit, "Rename Note") {
                                showQuickAddMenu = false
                                showRenameDialog = true
                            }
                        }
                    }
                }

                // Toolbar (⋯) More Tools Popover
                if (showToolbarMoreMenu) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 54.dp, end = 16.dp)
                            .width(244.dp)
                            .heightIn(max = 380.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 6.dp),
                        ) {
                            PopoverActionRow(Icons.Default.Edit, "Shapes") {
                                showToolbarMoreMenu = false
                                viewModel.selectTool(ToolKind.SHAPE)
                                showShapePickerSheet = true
                            }
                            PopoverActionRow(Icons.Default.Highlight, "Study Tape") {
                                showToolbarMoreMenu = false
                                viewModel.selectTool(ToolKind.STUDY_TAPE)
                            }
                            PopoverActionRow(Icons.Default.BorderColor, "Annotation") {
                                showToolbarMoreMenu = false
                                viewModel.selectTool(ToolKind.ANNOTATION)
                                showAnnotationSheet = true
                            }
                            PopoverActionRow(Icons.Default.Screenshot, "Screen Capture") {
                                showToolbarMoreMenu = false
                                if (Settings.canDrawOverlays(context)) {
                                    showScreenCropOverlay = true
                                } else {
                                    showOverlayRationale = true
                                }
                            }
                            PopoverActionRow(Icons.Default.PanTool, "Hand / Pan") {
                                showToolbarMoreMenu = false
                                viewModel.selectTool(ToolKind.HAND)
                            }
                            HorizontalDivider(
                                color = colors.popoverDivider,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                            PopoverActionRow(
                                icon = if (state.settings.darkCanvasInversion) Icons.Default.LightMode else Icons.Default.DarkMode,
                                label = if (state.settings.darkCanvasInversion) "Disable Dark Inversion" else "Dark Canvas Inversion",
                            ) {
                                showToolbarMoreMenu = false
                                viewModel.toggleDarkInversion()
                            }
                            PopoverActionRow(Icons.Default.Translate, "Dictionary & Translate") {
                                showToolbarMoreMenu = false
                                showWordStudyDialog = true
                            }
                            PopoverActionRow(Icons.Default.AutoAwesome, "AI Document Summary") {
                                showToolbarMoreMenu = false
                                aiSheetInitialTab = 1
                                showAiSheet = true
                            }
                            HorizontalDivider(
                                color = colors.popoverDivider,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                            PopoverActionRow(NoteinIcons.SettingsGear, "Customize Toolbar") {
                                showToolbarMoreMenu = false
                                onOpenSettings()
                            }
                        }
                    }
                }
            }
        }

        // Section 12: Full-Screen Dimmed Screen Capture Crop Overlay
        if (showScreenCropOverlay) {
            ScreenCaptureCropOverlay(
                onCancel = { showScreenCropOverlay = false },
                onConfirm = { normRect ->
                    showScreenCropOverlay = false
                    pendingCropNormRect = normRect
                    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                    if (mpm != null) {
                        runCatching {
                            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                        }.onFailure {
                            val fullBmp = canvasRef?.captureCurrentViewportBitmap()
                            pendingCropNormRect = null
                            if (fullBmp != null) {
                                val l = (normRect.left * fullBmp.width).toInt().coerceIn(0, (fullBmp.width - 1).coerceAtLeast(0))
                                val t = (normRect.top * fullBmp.height).toInt().coerceIn(0, (fullBmp.height - 1).coerceAtLeast(0))
                                val w = (normRect.width * fullBmp.width).toInt().coerceIn(1, (fullBmp.width - l).coerceAtLeast(1))
                                val h = (normRect.height * fullBmp.height).toInt().coerceIn(1, (fullBmp.height - t).coerceAtLeast(1))
                                val cropped = Bitmap.createBitmap(fullBmp, l, t, w, h)
                                fullBmp.recycle()
                                viewModel.insertBitmapAsImage(cropped, "Screen Snip")
                            }
                        }
                    } else {
                        val fullBmp = canvasRef?.captureCurrentViewportBitmap()
                        pendingCropNormRect = null
                        if (fullBmp != null) {
                            val l = (normRect.left * fullBmp.width).toInt().coerceIn(0, (fullBmp.width - 1).coerceAtLeast(0))
                            val t = (normRect.top * fullBmp.height).toInt().coerceIn(0, (fullBmp.height - 1).coerceAtLeast(0))
                            val w = (normRect.width * fullBmp.width).toInt().coerceIn(1, (fullBmp.width - l).coerceAtLeast(1))
                            val h = (normRect.height * fullBmp.height).toInt().coerceIn(1, (fullBmp.height - t).coerceAtLeast(1))
                            val cropped = Bitmap.createBitmap(fullBmp, l, t, w, h)
                            fullBmp.recycle()
                            viewModel.insertBitmapAsImage(cropped, "Screen Snip")
                        }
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

    // Pen Box & Eraser Config Sheet
    if (showPenBoxSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPenBoxSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Pen Box & Eraser", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
                        Text("Erase Highlighter Only", color = colors.textPrimary)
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
        ModalBottomSheet(
            onDismissRequest = { showShapePickerSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select Shape", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
        ModalBottomSheet(
            onDismissRequest = { showAnnotationSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PDF & Page Annotation Style", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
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
        ModalBottomSheet(
            onDismissRequest = { showLayersSheet = false },
            containerColor = colors.surfacePopover,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Layers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    TextButton(onClick = { viewModel.addLayer("Layer ${state.layers.size + 1}") }) {
                        Text("+ Add Layer", color = colors.accentBlue)
                    }
                }
                state.layers.forEach { layer ->
                    val isActive = layer.id == state.activeLayerId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) colors.drawerSelectedItemBg else colors.surfaceBar,
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.setActiveLayer(layer.id) },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(layer.name, modifier = Modifier.weight(1f), color = colors.textPrimary, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
                            IconButton(onClick = { viewModel.toggleLayerVisibility(layer) }) {
                                Icon(if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = "Toggle visibility", tint = colors.iconPrimary)
                            }
                            if (state.layers.size > 1) {
                                IconButton(onClick = { viewModel.deleteLayer(layer.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete layer", tint = colors.iconPrimary)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Page Overview Panel (Pages, Outlines, Annotations, Audio, Bookmarks + Search)
    if (showOverviewSheet) {
        PageOverviewSheet(
            state = state,
            initialTab = overviewInitialTab,
            onDismiss = { showOverviewSheet = false },
            onRenameNote = { showRenameDialog = true },
            onJumpPage = { idx -> canvasRef?.jumpToPage(idx) },
            onAddPage = { viewModel.addPage { idx -> canvasRef?.jumpToPage(idx) } },
            onDuplicatePage = viewModel::duplicatePage,
            onRotatePage = { pid -> viewModel.rotatePage(pid) { canvasRef?.invalidatePageVisual(pid) } },
            onToggleBookmark = viewModel::toggleBookmark,
            onDeletePage = viewModel::deletePage,
            onBatchBookmark = viewModel::batchToggleBookmark,
            onBatchDeletePages = viewModel::batchDeletePages,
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
                    canvasRef?.selectRichElement(null, null, null)
                    editingTextBox = null
                }
            } else null,
        )
    }

    // Interactive Table Dimension Picker & Table Cell Editor (Section 10)
    if (showTableGridPicker) {
        InteractiveTableDimensionPickerDialog(
            onDismiss = { showTableGridPicker = false },
            onInsert = { rows, cols ->
                showTableGridPicker = false
                val page = state.currentPage ?: return@InteractiveTableDimensionPickerDialog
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
                canvasRef?.selectRichElement(SelectedRichKind.TABLE, page.id, tbl.id)
                showTableMoveTooltip = true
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
                canvasRef?.selectRichElement(null, null, null)
                editingTable = null
            },
        )
    }

    // Section 9: Storage access rationale + Insert Image Popover (3-col Recent Images, Photo Library, Take Photo)
    if (showStorageRationale) {
        StorageAccessRationaleDialog(
            onDismiss = {
                showStorageRationale = false
                showImageInsertSheet = true
            },
            onContinue = {
                showStorageRationale = false
                val imgPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_IMAGES
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }
                storagePermissionLauncher.launch(imgPerm)
            },
        )
    }

    if (showImageInsertSheet) {
        InsertImagePopoverSheet(
            onDismiss = { showImageInsertSheet = false },
            onPickImageUri = { uri -> viewModel.insertImageFromUri(uri) },
            onOpenPhotoLibrary = { imagePickerLauncher.launch("image/*") },
            onTakePhoto = { cameraLauncher.launch(null) },
        )
    }

    // Section 11: Recognize Page ([T]) OCR Modal
    if (state.ocrModalVisible) {
        RecognizePageModal(
            loading = state.ocrModalLoading,
            recognizedText = state.ocrModalText,
            onDismiss = viewModel::dismissOcrModal,
            onCopied = { viewModel.showStatusMessage("Recognized text copied") },
            onInsertAsTextBox = viewModel::insertRecognizedTextAsTextBox,
        )
    }

    // Section 12: Overlay permission rationale for Floating Screen Capture / Snipping Tool
    if (showOverlayRationale) {
        OverlayPermissionRationaleDialog(
            onDismiss = { showOverlayRationale = false },
            onOpenOverlaySettings = {
                showOverlayRationale = false
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                runCatching { context.startActivity(intent) }
                    .onFailure { showScreenCropOverlay = true }
            },
            onSnipInAppNow = {
                showOverlayRationale = false
                showScreenCropOverlay = true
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
                                "png" -> "image/png"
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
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
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pinned Undo / Redo
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(enabled = state.canUndo, onClick = onUndo),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteinIcons.Undo,
                        contentDescription = "Undo",
                        tint = if (state.canUndo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(enabled = state.canRedo, onClick = onRedo),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteinIcons.Redo,
                        contentDescription = "Redo",
                        tint = if (state.canRedo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(19.dp),
                    )
                }

                // Thin vertical divider
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                )

                // Scrollable icon-only tool strip
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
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
                            ToolbarItemId.PEN_BOX -> NoteinIcons.CalligraphyPen
                            ToolbarItemId.ERASER -> Icons.Default.BorderColor
                            ToolbarItemId.LASSO -> Icons.Default.SelectAll
                            ToolbarItemId.TEXT_BOX -> NoteinIcons.TextBoxA
                            ToolbarItemId.SHAPE -> Icons.Default.Edit
                            ToolbarItemId.STUDY_TAPE -> Icons.Default.Highlight
                            ToolbarItemId.INSERT_IMAGE -> NoteinIcons.ImageFrame
                            ToolbarItemId.INSERT_FILE -> Icons.Default.AttachFile
                            ToolbarItemId.INSERT_STICKER -> NoteinIcons.StickerCard
                            ToolbarItemId.INSERT_AUDIO -> NoteinIcons.Mic
                            ToolbarItemId.AUDIO_PLAYBACK -> NoteinIcons.PlayCircle
                            ToolbarItemId.TABLE -> NoteinIcons.TableGrid
                            ToolbarItemId.RULER -> NoteinIcons.Ruler
                            ToolbarItemId.SNIP_BIDI_LINK -> NoteinIcons.CropSnip
                            ToolbarItemId.SCREENSHOT -> Icons.Default.Screenshot
                            ToolbarItemId.RECOGNIZE_PAGE -> NoteinIcons.ScanPage
                            ToolbarItemId.ANNOTATION -> Icons.Default.Highlight
                            ToolbarItemId.CIRCLE_TO_ASK -> NoteinIcons.AiSparkles
                            ToolbarItemId.LASER_POINTER -> Icons.Default.Highlight
                            ToolbarItemId.HAND -> Icons.Default.PanTool
                        }
                        val tint = when {
                            item == ToolbarItemId.INSERT_AUDIO && state.isRecordingAudio -> Color(0xFFFF5C77)
                            selected -> colors.accentBlue
                            else -> colors.iconPrimary
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { onClickItem(item) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = item.displayName,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Right divider + MoreCircle button
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClickMore),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = NoteinIcons.MoreCircle,
                        contentDescription = "More Tools",
                        tint = if (toolbarMoreOpen) colors.accentBlue else colors.iconPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PopoverModeItem(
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
private fun PopoverActionRow(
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

@Composable
private fun SplitScreenSecondaryPane(
    state: EditorUiState,
    modifier: Modifier = Modifier,
    onSelectNote: (String) -> Unit,
    onChangePage: (Int) -> Unit,
    onDropSnipLink: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var pickerExpanded by remember { mutableStateOf(false) }
    val secNote = state.splitSecondaryNote
    val secPage = state.splitSecondaryPages.getOrNull(state.splitSecondaryPageIndex)
    val secRich = secPage?.let { state.splitSecondaryRichElements[it.id] }

    Column(
        modifier = modifier
            .background(colors.surfacePopover)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f)) {
                TextButton(onClick = { pickerExpanded = true }) {
                    Text(
                        secNote?.title ?: "Pick Split Note",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = colors.textPrimary,
                    )
                }
                DropdownMenu(
                    expanded = pickerExpanded,
                    onDismissRequest = { pickerExpanded = false },
                    containerColor = colors.surfaceBar,
                ) {
                    state.openTabs.forEach { tab ->
                        DropdownMenuItem(
                            text = { Text(tab.title, color = colors.textPrimary) },
                            onClick = { pickerExpanded = false; onSelectNote(tab.id) },
                        )
                    }
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close split", tint = colors.iconPrimary)
            }
        }

        if (state.pendingSnip != null) {
            Button(onClick = onDropSnipLink, modifier = Modifier.fillMaxWidth()) {
                Text("Drop Snip Here (Bidi-Link)")
            }
        }

        if (secNote != null && secPage != null) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    enabled = state.splitSecondaryPageIndex > 0,
                    onClick = { onChangePage(state.splitSecondaryPageIndex - 1) },
                ) { Text("Prev", color = colors.textPrimary) }
                Text("P${state.splitSecondaryPageIndex + 1}/${state.splitSecondaryPages.size}", color = colors.textPrimary)
                OutlinedButton(
                    enabled = state.splitSecondaryPageIndex < state.splitSecondaryPages.lastIndex,
                    onClick = { onChangePage(state.splitSecondaryPageIndex + 1) },
                ) { Text("Next", color = colors.textPrimary) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                secRich?.dualLinks?.forEach { link ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceBar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⇄ ${link.label}", fontWeight = FontWeight.Bold, color = colors.accentBlue)
                            if (link.snippetPath.isNotBlank() && File(link.snippetPath).exists()) {
                                val bmp = remember(link.snippetPath) { BitmapFactory.decodeFile(link.snippetPath)?.asImageBitmap() }
                                bmp?.let {
                                    Image(it, null, modifier = Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(8.dp)))
                                }
                            }
                        }
                    }
                }
                secRich?.textBoxes?.forEach { tb ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceBar,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tb.text, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }
                if (secRich == null || (secRich.dualLinks.isEmpty() && secRich.textBoxes.isEmpty())) {
                    Text(
                        "Use Snip & Bidi-Link in the left pane to drop linked study excerpts here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
