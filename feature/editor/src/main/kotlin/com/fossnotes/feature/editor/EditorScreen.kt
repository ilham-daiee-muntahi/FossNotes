package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.AppStrings
import com.fossnotes.core.designsystem.tr

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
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
import androidx.compose.material.icons.filled.CenterFocusStrong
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import com.fossnotes.core.designsystem.ColorSwatchPicker
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.NoteinIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.StrokeWidthSlider
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.CanvasClipboardPayload
import com.fossnotes.core.model.CanvasClipboardStore
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PaperTheme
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
import kotlin.math.roundToInt

private data class LongPressAnchor(
    val pageId: String,
    val pageX: Float,
    val pageY: Float,
    val screenX: Float,
    val screenY: Float,
)

private fun readSystemClipboardImageUri(context: Context): Uri? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    for (i in 0 until clip.itemCount) {
        val uri = clip.getItemAt(i).uri ?: continue
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.startsWith("image/")) return uri
    }
    return null
}

private fun readSystemClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

private fun checkMediaImagesPermission(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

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
        snackbarHostState.showSnackbar(AppStrings.translate(msg))
        viewModel.clearStatusMessage()
    }

    var canvasRef by remember { mutableStateOf<FossNotesCanvasView?>(null) }
    var infinitePannedAway by remember { mutableStateOf(false) }
    val penDockExpanded = state.settings.penDockExpanded
    val setPenDockExpanded: (Boolean) -> Unit = { viewModel.setPenDockExpanded(it) }
    var showPenBoxSheet by remember { mutableStateOf(false) }
    var showShapePickerSheet by remember { mutableStateOf(false) }
    var showAnnotationSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showOverviewSheet by remember { mutableStateOf(false) }
    var overviewInitialTab by remember { mutableStateOf(OverviewTab.PAGES) }
    var showTableGridPicker by remember { mutableStateOf(false) }
    var showStickerPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportSinglePageIndex by remember { mutableStateOf<Int?>(null) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var showAddPageMenu by remember { mutableStateOf(false) }
    var showAddPageStudioDialog by remember { mutableStateOf(false) }
    var splitTargetPageIds by remember { mutableStateOf<List<String>?>(null) }
    var showMergeNotesDialog by remember { mutableStateOf(false) }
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
    var lastThumbCapturedPageId by remember { mutableStateOf<String?>(null) }

    var editingTextBox by remember { mutableStateOf<Pair<TextBoxItem, Boolean>?>(null) }
    var editingTable by remember { mutableStateOf<TableItem?>(null) }
    var croppingImage by remember { mutableStateOf<ImageItem?>(null) }
    var longPressAnchor by remember { mutableStateOf<LongPressAnchor?>(null) }
    var showStorageRationale by remember { mutableStateOf(false) }
    var showImageInsertSheet by remember { mutableStateOf(false) }
    var hasMediaPermission by remember { mutableStateOf(checkMediaImagesPermission(context)) }
    var showOverlayRationale by remember { mutableStateOf(false) }
    var showScreenCropOverlay by remember { mutableStateOf(false) }
    var selectedRichKind by remember { mutableStateOf<com.fossnotes.engine.canvas.SelectedRichKind?>(null) }
    var selectedRichPageId by remember { mutableStateOf<String?>(null) }
    var selectedRichId by remember { mutableStateOf<String?>(null) }
    var selectedRichBounds by remember { mutableStateOf<android.graphics.RectF?>(null) }
    var showTableMoveTooltip by remember { mutableStateOf(false) }

    fun shareAudioFile(audio: AudioAttachment) {
        val file = File(audio.filePath)
        if (!file.exists()) {
            viewModel.showStatusMessage("Audio file not found")
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, audio.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Audio"))
        }.onFailure {
            viewModel.showStatusMessage("Unable to share audio")
        }
    }

    fun openOtherNoteWithLockCheck(targetNoteId: String, title: String, onAllowed: () -> Unit) {
        if (!viewModel.isNoteLocked(targetNoteId)) {
            onAllowed()
            return
        }
        val activity = context as? FragmentActivity
        if (activity == null) {
            viewModel.showStatusMessage("Unlock this note from Library first")
            return
        }
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val canAuth = BiometricManager.from(activity).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            viewModel.showStatusMessage("Set up a device screen lock to open locked notes")
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAllowed()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock \"$title\"")
            .setSubtitle("Authenticate to open locked note")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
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
        canvasRef?.setAudioReplayState(activeSync, state.audioPositionMs)
    }

    // Capture outgoing page thumbnail on page switch & auto-fade page indicator pill
    LaunchedEffect(state.currentPageIndex, state.pages.size) {
        val prevId = lastThumbCapturedPageId
        val curPage = state.pages.getOrNull(state.currentPageIndex)
        if (prevId != null && curPage != null && prevId != curPage.id) {
            canvasRef?.renderPageThumbnail(prevId)?.let { bmp ->
                val isCover = state.pages.firstOrNull()?.id == prevId
                viewModel.saveThumbnailBitmap(prevId, bmp, isCoverPage = isCover)
            }
        }
        lastThumbCapturedPageId = curPage?.id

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
        uri?.let {
            val anchor = longPressAnchor
            longPressAnchor = null
            viewModel.insertImageFromUri(
                uri = it,
                pageIdOverride = anchor?.pageId,
                pageX = anchor?.pageX,
                pageY = anchor?.pageY,
                onInserted = { img ->
                    canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                },
            )
        }
    }
    val addPhotoAsPageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            viewModel.addImageUriAsPage(it) { idx -> canvasRef?.jumpToPage(idx) }
        }
    }
    val addCameraAsPageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            viewModel.addBitmapAsPage(bmp) { idx -> canvasRef?.jumpToPage(idx) }
        }
    }
    val pickPdfPagesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) viewModel.showStatusMessage("PDF not selected")
        else viewModel.preparePdfForPageRangePicker(uri)
    }
    val addEntirePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) viewModel.showStatusMessage("PDF not selected")
        else viewModel.importEntirePdfUri(uri) { idx -> canvasRef?.jumpToPage(idx) }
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
            viewModel.insertBitmapAsImage(bmp, "Photo") { img ->
                canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
            }
        }
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMediaPermission = granted || checkMediaImagesPermission(context)
        showImageInsertSheet = true
    }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            showScreenCropOverlay = true
        } else {
            viewModel.showStatusMessage("Screen capture cancelled")
        }
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.attachAudioFromUri(it) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggleAudioRecording()
    }

    // Save current + cover thumbnails when leaving editor (uses non-cancelling persistScope in ViewModel)
    DisposableEffect(Unit) {
        onDispose {
            val view = canvasRef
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
            canvasRef?.invalidateDryView()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvasBg),
    ) {
        val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val handleToolbarItemClick: (ToolbarItemId) -> Unit = { item ->
            showMoreMenu = false
            showQuickAddMenu = false
            showToolbarMoreMenu = false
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
                    viewModel.selectTool(ToolKind.SHAPE)
                    showShapePickerSheet = true
                }
                ToolbarItemId.STUDY_TAPE -> viewModel.selectTool(ToolKind.STUDY_TAPE)
                ToolbarItemId.INSERT_IMAGE -> {
                    hasMediaPermission = checkMediaImagesPermission(context)
                    if (hasMediaPermission) {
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
                    if (state.audioAttachments.size == 1 && state.playingAudioId == null) {
                        viewModel.playOrStopAudio(state.audioAttachments.first())
                    } else {
                        overviewInitialTab = OverviewTab.AUDIO
                        showOverviewSheet = true
                    }
                }
                ToolbarItemId.TABLE -> showTableGridPicker = true
                ToolbarItemId.RULER -> viewModel.toggleRuler()
                ToolbarItemId.SNIP_BIDI_LINK -> viewModel.selectTool(ToolKind.SNIP_LINK)
                ToolbarItemId.SCREENSHOT -> {
                    showScreenCropOverlay = true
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
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header Bar (Portrait: 2-row header + floating pill; Landscape: unified single row!)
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
                            .padding(horizontal = if (isLandscape) 8.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left group: BackArrow, PageGrid (Overview), StylusSquiggle (Pen mode)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.BackArrow,
                                    contentDescription = "Back",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    overviewInitialTab = OverviewTab.PAGES
                                    showOverviewSheet = true
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.PageGrid,
                                    contentDescription = "Page Overview",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = viewModel::toggleStylusOnly,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.StylusSquiggle,
                                    contentDescription = "Stylus-Only Mode",
                                    tint = if (state.settings.stylusOnlyMode) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        if (isLandscape && !state.readingMode) {
                            // Unified landscape order: [Back, Overview, Pen Mode] | [Undo, Redo] | [Scrollable Tools + More] | [Add, Share, More]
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
                                    .clickable(enabled = state.canUndo) { canvasRef?.undo() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.Undo,
                                    contentDescription = "Undo",
                                    tint = if (state.canUndo) colors.iconPrimary else colors.iconDisabled,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = state.canRedo) { canvasRef?.redo() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.Redo,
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
                            ScrollableToolbarStrip(
                                items = state.settings.toolbarItems,
                                state = state,
                                penDockExpanded = penDockExpanded,
                                onClickItem = handleToolbarItemClick,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        showMoreMenu = false
                                        showQuickAddMenu = false
                                        showToolbarMoreMenu = !showToolbarMoreMenu
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.MoreCircle,
                                    contentDescription = "More Tools",
                                    tint = if (showToolbarMoreMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(1.dp)
                                    .height(20.dp)
                                    .background(if (colors.isDark) Color(0xFF444448) else colors.divider),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        // Right group: Plus (Add), ShareExport, MoreHorizontal
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 2.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    showMoreMenu = false
                                    showToolbarMoreMenu = false
                                    showQuickAddMenu = !showQuickAddMenu
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.Plus,
                                    contentDescription = "Quick Add",
                                    tint = if (showQuickAddMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    exportSinglePageIndex = null
                                    showExportDialog = true
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.ShareExport,
                                    contentDescription = "Export",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    showQuickAddMenu = false
                                    showToolbarMoreMenu = false
                                    showMoreMenu = !showMoreMenu
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = NoteinIcons.MoreHorizontal,
                                    contentDescription = "Document Actions",
                                    tint = if (showMoreMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(20.dp),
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
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.openTabs.forEach { tab ->
                            val active = tab.id == state.noteMeta?.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) colors.surfaceBar else Color.Transparent,
                                border = if (active) BorderStroke(0.5.dp, colors.pillBorder) else null,
                                modifier = Modifier.clickable {
                                    if (!active) {
                                        openOtherNoteWithLockCheck(tab.id, tab.title) {
                                            viewModel.loadNote(tab.id)
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    text = if (tab.isLocked) "🔒 ${tab.title}" else tab.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                    color = if (active) colors.textPrimary else colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Workspace Box hosting Floating Pill Toolbar (Portrait only), Canvas, Movable Pen Box Dock, and Popovers
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.canvasBg),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Floating Rounded-Pill Core Toolbar (Portrait mode only; unified into Top Bar in Landscape!)
                    if (!state.focusMode && !state.readingMode) {
                        if (!isLandscape) {
                            FloatingPillCoreToolbar(
                                items = state.settings.toolbarItems,
                                state = state,
                                penDockExpanded = penDockExpanded,
                                toolbarMoreOpen = showToolbarMoreMenu,
                                onUndo = { canvasRef?.undo() },
                                onRedo = { canvasRef?.redo() },
                                onClickItem = handleToolbarItemClick,
                                onClickMore = {
                                    showMoreMenu = false
                                    showQuickAddMenu = false
                                    showToolbarMoreMenu = !showToolbarMoreMenu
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
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    AndroidView(
                                        modifier = Modifier.fillMaxSize(),
                                        factory = { ctx ->
                                            FossNotesCanvasView(ctx).also { view ->
                                                canvasRef = view
                                                view.pdfPageBitmapProvider = { pdfIdx -> viewModel.getPdfPageBitmap(pdfIdx) }
                                                view.pagePdfBitmapProvider = { page -> viewModel.getPdfPageBitmapForPage(page) }
                                                view.callbacks = object : FossNotesCanvasView.Callbacks {
                                                    override fun onStrokesChanged(delta: MutationDelta) = viewModel.persistStrokesDelta(delta)
                                                    override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = viewModel.onHistoryStateChanged(canUndo, canRedo)
                                                    override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onCurrentPageChanged(pageIndex)
                                                    override fun onSelectionChanged(selectedCount: Int) = viewModel.onSelectionChanged(selectedCount)
                                                    override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) =
                                                        viewModel.onViewportChanged(pageIndex, zoom, offsetX, offsetY)

                                                    override fun onInfinitePannedAwayChanged(pannedAway: Boolean) {
                                                        infinitePannedAway = pannedAway
                                                    }

                                                    override fun onSwipeUpAddPage() {
                                                        viewModel.addPage { idx -> view.jumpToPage(idx) }
                                                    }

                                                    override fun onShapeCreated(shape: ShapeItem) = viewModel.saveShape(shape)
                                                    override fun onShapeUpdated(shape: ShapeItem) = viewModel.saveShape(shape)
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
                                                        if (item.attachmentFilePath.isNotBlank()) {
                                                            val f = File(item.attachmentFilePath)
                                                            if (f.exists()) {
                                                                runCatching {
                                                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                                                    val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                                                        setDataAndType(uri, item.attachmentMimeType.ifBlank { "*/*" })
                                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                    }
                                                                    context.startActivity(Intent.createChooser(openIntent, "Open Attached File"))
                                                                }.onFailure {
                                                                    viewModel.showStatusMessage("No app available to open this file")
                                                                }
                                                                return
                                                            }
                                                        }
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

                                                    override fun onImageTapped(item: ImageItem) {
                                                        view.selectRichElement(SelectedRichKind.IMAGE, item.pageId, item.id)
                                                    }

                                                    override fun onImageUpdated(item: ImageItem) {
                                                        viewModel.saveImage(item)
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

                                                    override fun onRichElementsBatchUpdated(
                                                        pageId: String,
                                                        shapes: List<ShapeItem>,
                                                        textBoxes: List<TextBoxItem>,
                                                        images: List<ImageItem>,
                                                    ) {
                                                        viewModel.saveRichElementsBatch(pageId, shapes, textBoxes, images)
                                                    }

                                                    override fun onRichElementsBatchCreated(
                                                        pageId: String,
                                                        shapes: List<ShapeItem>,
                                                        textBoxes: List<TextBoxItem>,
                                                        images: List<ImageItem>,
                                                    ) {
                                                        viewModel.saveRichElementsBatch(pageId, shapes, textBoxes, images)
                                                    }

                                                    override fun onRichElementsBatchDeleted(
                                                        pageId: String,
                                                        shapeIds: Set<String>,
                                                        textBoxIds: Set<String>,
                                                        imageIds: Set<String>,
                                                    ) {
                                                        viewModel.deleteRichElementsBatch(pageId, shapeIds, textBoxIds, imageIds)
                                                    }

                                                    override fun onRichElementCreatedFromPaste(
                                                        pageId: String,
                                                        textBox: TextBoxItem?,
                                                        table: TableItem?,
                                                        image: ImageItem?,
                                                    ) {
                                                        textBox?.let { viewModel.saveTextBox(it) }
                                                        table?.let { viewModel.saveTable(it) }
                                                        image?.let { viewModel.saveImage(it) }
                                                    }

                                                    override fun onPageLongPressed(
                                                        pageId: String,
                                                        pageX: Float,
                                                        pageY: Float,
                                                        screenX: Float,
                                                        screenY: Float,
                                                    ) {
                                                        longPressAnchor = LongPressAnchor(pageId, pageX, pageY, screenX, screenY)
                                                    }

                                                    override fun onSyncedStrokeTapped(offsetMs: Long) {
                                                        if (viewModel.uiState.value.playingAudioId != null) {
                                                            viewModel.seekAudio(offsetMs)
                                                        }
                                                    }

                                                    override fun onDualLinkTapped(item: DualLinkItem) {
                                                        val currentState = viewModel.uiState.value
                                                        if (item.sourceNoteId == currentState.noteMeta?.id) {
                                                            val idx = currentState.pages.indexOfFirst { it.id == item.sourcePageId }
                                                            if (idx >= 0) view.jumpToPage(idx)
                                                        } else {
                                                            openOtherNoteWithLockCheck(item.sourceNoteId, item.label.ifBlank { "Linked Note" }) {
                                                                viewModel.loadNote(item.sourceNoteId)
                                                            }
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
                                                showMiniMap = state.settings.showMiniMap,
                                            )
                                            view.setRulerVisible(state.rulerVisible)
                                        },
                                    )

                                    // In-Canvas Region Screenshot/Capture Overlay (1:1 aligned with canvas viewport!)
                                    if (showScreenCropOverlay) {
                                        InCanvasRegionCaptureOverlay(
                                            onCaptureRect = { norm ->
                                                val full = canvasRef?.captureCurrentViewportBitmap() ?: return@InCanvasRegionCaptureOverlay null
                                                val cropped = cropBitmapWithNormRect(full, norm)
                                                full.recycle()
                                                cropped
                                            },
                                            onCaptureLasso = { pts ->
                                                val full = canvasRef?.captureCurrentViewportBitmap() ?: return@InCanvasRegionCaptureOverlay null
                                                val cropped = cropBitmapWithLasso(full, pts)
                                                full.recycle()
                                                cropped
                                            },
                                            onInsertOntoPage = { bmp ->
                                                viewModel.insertBitmapAsImage(bmp, "Region Capture") { img ->
                                                    canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                                                }
                                            },
                                            onCopyToClipboard = { bmp -> viewModel.copyBitmapToSystemClipboard(bmp) },
                                            onSaveAsSticker = { bmp -> viewModel.saveBitmapAsCustomSticker(bmp, "Capture") },
                                            onSaveToAlbum = { bmp -> viewModel.saveBitmapToAlbum(bmp, "FossNotes_Capture") },
                                            onRequestOverOtherApps = {
                                                showScreenCropOverlay = false
                                                showOverlayRationale = true
                                            },
                                            onCancel = { showScreenCropOverlay = false },
                                        )
                                    }

                                    // Long-Press Paste & Quick-Insert Popup anchored at exact press point
                                    longPressAnchor?.let { anchor ->
                                        val inAppClip = CanvasClipboardStore.current
                                        val sysImgUri = remember(anchor) { readSystemClipboardImageUri(context) }
                                        val sysText = remember(anchor) { readSystemClipboardText(context) }
                                        val pasteLabel = when {
                                            inAppClip is CanvasClipboardPayload.LassoGroupPayload -> "Paste Selection"
                                            inAppClip is CanvasClipboardPayload.TextBoxPayload -> "Paste Text Box"
                                            inAppClip is CanvasClipboardPayload.TablePayload -> "Paste Table"
                                            inAppClip is CanvasClipboardPayload.ImagePayload -> "Paste Image"
                                            sysImgUri != null -> "Paste Image"
                                            sysText != null -> "Paste Text"
                                            else -> null
                                        }
                                        // Dismiss scrim inside canvas box
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) { longPressAnchor = null },
                                        )
                                        val pxX = (anchor.screenX - 180f).roundToInt().coerceAtLeast(16)
                                        val pxY = (anchor.screenY - 96f).roundToInt().coerceAtLeast(16)
                                        LongPressPastePopup(
                                            pasteLabel = pasteLabel,
                                            onPaste = {
                                                when {
                                                    inAppClip != null -> {
                                                        canvasRef?.pasteClipboardAt(anchor.pageId, anchor.pageX, anchor.pageY)
                                                        viewModel.showStatusMessage("Pasted onto page")
                                                    }
                                                    sysImgUri != null -> {
                                                        viewModel.insertImageFromUri(
                                                            uri = sysImgUri,
                                                            pageIdOverride = anchor.pageId,
                                                            pageX = anchor.pageX,
                                                            pageY = anchor.pageY,
                                                            onInserted = { img ->
                                                                canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                                                            },
                                                        )
                                                    }
                                                    sysText != null -> {
                                                        val now = System.currentTimeMillis()
                                                        val isInfinite2D = state.pages.firstOrNull()?.paperSpec?.isUnbounded == true
                                                        val tb = TextBoxItem(
                                                            id = UUID.randomUUID().toString(),
                                                            pageId = anchor.pageId,
                                                            layerId = state.activeLayerId,
                                                            text = sysText,
                                                            x = if (isInfinite2D) anchor.pageX - 160f else (anchor.pageX - 160f).coerceAtLeast(20f),
                                                            y = if (isInfinite2D) anchor.pageY - 50f else (anchor.pageY - 50f).coerceAtLeast(20f),
                                                            width = 420f,
                                                            height = 140f,
                                                            createdAt = now,
                                                            modifiedAt = now,
                                                        )
                                                        viewModel.saveTextBox(tb)
                                                        canvasRef?.selectRichElement(SelectedRichKind.TEXT_BOX, anchor.pageId, tb.id)
                                                    }
                                                }
                                            },
                                            onInsertTextBox = {
                                                val now = System.currentTimeMillis()
                                                val tb = TextBoxItem(
                                                    id = UUID.randomUUID().toString(),
                                                    pageId = anchor.pageId,
                                                    layerId = state.activeLayerId,
                                                    text = "",
                                                    x = anchor.pageX,
                                                    y = anchor.pageY,
                                                    createdAt = now,
                                                    modifiedAt = now,
                                                )
                                                viewModel.saveTextBox(tb)
                                                canvasRef?.selectRichElement(SelectedRichKind.TEXT_BOX, anchor.pageId, tb.id)
                                                editingTextBox = tb to true
                                            },
                                            onInsertImage = {
                                                hasMediaPermission = checkMediaImagesPermission(context)
                                                showImageInsertSheet = true
                                            },
                                            onInsertSticker = { showStickerPicker = true },
                                            onDismiss = { longPressAnchor = null },
                                            modifier = Modifier.offset { IntOffset(pxX, pxY) },
                                        )
                                    }
                                }

                                if (state.splitScreenEnabled) {
                                    VerticalDivider(thickness = 1.dp, color = colors.popoverDivider)
                                    SplitScreenSecondaryPane(
                                        state = state,
                                        modifier = Modifier.weight(0.85f).fillMaxHeight(),
                                        onSelectNote = { targetId ->
                                            val title = state.openTabs.firstOrNull { it.id == targetId }?.title ?: "Note"
                                            openOtherNoteWithLockCheck(targetId, title) {
                                                viewModel.loadSplitSecondaryNote(targetId)
                                            }
                                        },
                                        onChangePage = viewModel::setSplitSecondaryPage,
                                        onDropSnipLink = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) },
                                        onClose = viewModel::toggleSplitScreen,
                                    )
                                }
                            }
                        }
                    }
                }

                // Contextual on-canvas tool hints
                val canvasHint = when (state.activeTool) {
                    ToolKind.TEXT_BOX -> "Tap to insert text · Long-press page to paste"
                    ToolKind.SHAPE -> "Long-press with one finger to select shape"
                    ToolKind.LASER -> "Laser Pointer (${state.settings.laserMode.displayName})"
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

                // Floating Left-Side Collapsible Vertical Tool Dock & Popovers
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
                            onPinFavoriteBrushPreset = viewModel::pinCurrentBrushAsFavorite,
                            onSaveCustomColor = viewModel::addCustomPaletteColor,
                            onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                            onSetLaserMode = viewModel::setLaserMode,
                            onSetLaserColor = viewModel::setLaserColor,
                            onSetLaserFadeSeconds = viewModel::setLaserFadeSeconds,
                        )
                    }
                    CollapsiblePenBoxDock(
                        state = state,
                        expanded = penDockExpanded,
                        onExpandedChange = { setPenDockExpanded(it) },
                        onSelectTool = viewModel::selectTool,
                        popoverCallbacks = popoverCallbacks,
                        dockEdge = PenDockEdge.fromName(state.settings.penDockEdge),
                        dockOffsetFraction = state.settings.penDockOffsetFraction,
                        onDockPositionChanged = { edge, fraction ->
                            viewModel.setPenDockPosition(edge.name, fraction)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Floating Recenter / Fit Content pill for 2D Infinite & Vertical Scroll notes
                val firstPageSpec = state.pages.firstOrNull()?.paperSpec
                if (infinitePannedAway && firstPageSpec?.isInfinite == true && !state.isLoading) {
                    val recenterBottomPad = if (firstPageSpec.isUnbounded && state.settings.showMiniMap) 168.dp else 24.dp
                    Surface(
                        onClick = { canvasRef?.recenterInfiniteCanvas() },
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfacePopover.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.65f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = recenterBottomPad)
                            .navigationBarsPadding(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.CenterFocusStrong,
                                contentDescription = "Recenter",
                                tint = colors.accentBlue,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tr(if (firstPageSpec.isVerticalScroll) "Back to Top" else "Fit Content"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                        }
                    }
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
                                    Text(tr("Study / Translate"), color = colors.accentBlue)
                                }
                                TextButton(onClick = viewModel::toggleReadingMode) {
                                    Text(tr("Exit Reading"), color = colors.textPrimary)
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
                            Text(tr("Snip ready"), fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            TextButton(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = false) }) {
                                Text(tr("Insert Bidi-Link Here"), color = colors.accentBlue)
                            }
                            if (state.splitScreenEnabled) {
                                Button(onClick = { viewModel.dropPendingSnipAsBidiLink(intoSecondarySplit = true) }) {
                                    Text(tr("Drop to Split Pane"))
                                }
                            }
                            IconButton(onClick = viewModel::clearPendingSnip) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel Snip", tint = colors.iconPrimary)
                            }
                        }
                    }
                }

                // Upgraded Lasso Selection Floating Bar (Recolor+Opacity %, Duplicate, Copy, Cut, Save as Sticker, Delete)
                if (state.selectedStrokeCount > 0) {
                    LassoFloatingBar(
                        selectedCount = state.selectedStrokeCount,
                        customColors = state.settings.customPaletteColors,
                        onRecolor = { c -> canvasRef?.recolorSelection(c) },
                        onSaveCustomColor = viewModel::addCustomPaletteColor,
                        onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                        onDuplicate = { canvasRef?.duplicateSelection() },
                        onCopy = {
                            if (canvasRef?.copySelectionToClipboard() == true) {
                                viewModel.showStatusMessage("Copied · Long-press page to paste")
                            }
                        },
                        onCut = {
                            if (canvasRef?.cutSelectionToClipboard() == true) {
                                viewModel.showStatusMessage("Cut · Long-press page to paste")
                            }
                        },
                        onSaveAsSticker = {
                            val bmp = canvasRef?.renderSelectionAsTransparentBitmap()
                            if (bmp != null) {
                                viewModel.saveBitmapAsCustomSticker(bmp, "Ink Sticker")
                            } else {
                                viewModel.showStatusMessage("Could not render selection as sticker")
                            }
                        },
                        onDelete = { canvasRef?.deleteSelection() },
                        onClear = { canvasRef?.clearSelection() },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 60.dp, start = 12.dp, end = 12.dp),
                    )
                }

                // Selected Image Floating Bar (Crop, Duplicate, Cut, Copy, Lock, Delete, More)
                if (selectedRichKind == SelectedRichKind.IMAGE && selectedRichPageId != null && selectedRichId != null) {
                    val selectedImg = state.richElementsByPage[selectedRichPageId]?.images
                        ?.firstOrNull { it.id == selectedRichId }
                    if (selectedImg != null) {
                        ImageFloatingBar(
                            image = selectedImg,
                            onCrop = {
                                if (selectedImg.filePath.isNotBlank()) {
                                    croppingImage = selectedImg
                                }
                            },
                            onDuplicate = {
                                val copy = viewModel.duplicateImage(selectedImg)
                                canvasRef?.selectRichElement(SelectedRichKind.IMAGE, copy.pageId, copy.id)
                            },
                            onCut = {
                                CanvasClipboardStore.set(CanvasClipboardPayload.ImagePayload(selectedImg))
                                viewModel.deleteImage(selectedImg.pageId, selectedImg.id)
                                canvasRef?.selectRichElement(null, null, null)
                                viewModel.showStatusMessage("Cut · Long-press page to paste")
                            },
                            onCopy = {
                                CanvasClipboardStore.set(CanvasClipboardPayload.ImagePayload(selectedImg))
                                viewModel.showStatusMessage("Copied · Long-press page to paste")
                            },
                            onToggleLock = {
                                viewModel.saveImage(selectedImg.copy(isLocked = !selectedImg.isLocked))
                            },
                            onDelete = {
                                viewModel.deleteImage(selectedImg.pageId, selectedImg.id)
                                canvasRef?.selectRichElement(null, null, null)
                            },
                            onResetAspectRatio = { viewModel.resetImageAspectRatio(selectedImg) },
                            onFlipHorizontal = { viewModel.flipImageHorizontal(selectedImg) },
                            onFlipVertical = { viewModel.flipImageVertical(selectedImg) },
                            onSaveAsSticker = { viewModel.saveImageAsSticker(selectedImg) },
                            onSaveToAlbum = { viewModel.saveImageToAlbum(selectedImg) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 60.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                }

                // Selected Text Box Floating Bar
                if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichPageId != null && selectedRichId != null) {
                    val selectedTb = state.richElementsByPage[selectedRichPageId]?.textBoxes
                        ?.firstOrNull { it.id == selectedRichId }
                    if (selectedTb != null) {
                        TextBoxFloatingBar(
                            item = selectedTb,
                            onUpdate = viewModel::saveTextBox,
                            onEditFull = { editingTextBox = selectedTb to true },
                            onCut = {
                                CanvasClipboardStore.set(CanvasClipboardPayload.TextBoxPayload(selectedTb))
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Text", selectedTb.text))
                                viewModel.deleteTextBox(selectedTb.pageId, selectedTb.id)
                                canvasRef?.selectRichElement(null, null, null)
                                viewModel.showStatusMessage("Cut · Long-press page to paste")
                            },
                            onDuplicate = {
                                CanvasClipboardStore.set(CanvasClipboardPayload.TextBoxPayload(selectedTb))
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

                // Selected Table Floating Bar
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
                                CanvasClipboardStore.set(CanvasClipboardPayload.TablePayload(selectedTbl))
                                val summary = selectedTbl.cells.joinToString("\n") { it.joinToString("\t") }
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Table", summary))
                                viewModel.deleteTable(selectedTbl.pageId, selectedTbl.id)
                                canvasRef?.selectRichElement(null, null, null)
                                viewModel.showStatusMessage("Cut · Long-press page to paste")
                            },
                            onDuplicate = {
                                CanvasClipboardStore.set(CanvasClipboardPayload.TablePayload(selectedTbl))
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

                // Draggable Floating Audio Recording / Playback Bar (with speed, scrubber, ink-sync & options)
                if (state.isRecordingAudio) {
                    FloatingAudioRecordingBar(
                        elapsedMs = state.recordingElapsedMs,
                        onStop = viewModel::toggleAudioRecording,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 18.dp),
                    )
                } else {
                    state.playingAudio?.let { activeAudio ->
                        FloatingAudioPlayerBar(
                            audio = activeAudio,
                            positionMs = state.audioPositionMs,
                            durationMs = state.audioDurationMs,
                            isPaused = state.audioPaused,
                            speed = state.audioPlaybackSpeed,
                            inkSyncEnabled = state.settings.audioInkSyncEnabled,
                            hasSyncedStrokes = state.activeAudioSyncMap.isNotEmpty(),
                            onTogglePlayPause = viewModel::togglePauseResumeAudio,
                            onSeekTo = viewModel::seekAudio,
                            onSkipBy = viewModel::skipAudioBy,
                            onSelectSpeed = viewModel::setAudioSpeed,
                            onToggleInkSync = viewModel::toggleAudioInkSync,
                            onRename = { newName -> viewModel.renameAudio(activeAudio, newName) },
                            onJumpToPage = {
                                val idx = state.pages.indexOfFirst { it.id == activeAudio.pageId }
                                if (idx >= 0) canvasRef?.jumpToPage(idx)
                            },
                            onShare = { shareAudioFile(activeAudio) },
                            onDelete = { viewModel.deleteAudio(activeAudio) },
                            onClose = viewModel::stopAudioPlayback,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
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
                                text = tr("Page"),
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
                                text = tr("Document"),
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
                            PopoverActionRow(NoteinIcons.Plus, "Add Page…") {
                                showQuickAddMenu = false
                                showAddPageMenu = true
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
                            PopoverActionRow(Icons.Default.Screenshot, "Region Capture") {
                                showToolbarMoreMenu = false
                                showScreenCropOverlay = true
                            }
                            PopoverActionRow(Icons.Default.Highlight, "Laser Pointer") {
                                showToolbarMoreMenu = false
                                viewModel.selectTool(ToolKind.LASER)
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

        // Full-Screen Image Cropping Modal (Rectangle + Freehand Lasso PNG cutout)
        croppingImage?.let { img ->
            ImageCropModal(
                imageFilePath = img.filePath,
                onCancel = { croppingImage = null },
                onConfirmCropped = { croppedBmp ->
                    croppingImage = null
                    viewModel.cropImageWithBitmap(img, croppedBmp) { updated ->
                        canvasRef?.invalidatePageVisual(updated.pageId)
                        canvasRef?.selectRichElement(SelectedRichKind.IMAGE, updated.pageId, updated.id)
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
                Text(tr("Pen Box & Eraser"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ToolKind.FOUNTAIN, ToolKind.BALLPOINT, ToolKind.PENCIL, ToolKind.HIGHLIGHTER, ToolKind.DASHED, ToolKind.ERASER, ToolKind.LASER).forEach { tk ->
                        FilterChip(
                            selected = state.activeTool == tk,
                            onClick = { viewModel.selectTool(tk) },
                            label = { Text(tr(tk.displayName)) },
                        )
                    }
                }
                if (state.activeTool == ToolKind.ERASER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EraserMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.eraserMode == mode,
                                onClick = { viewModel.setEraserMode(mode) },
                                label = { Text(tr(mode.displayName)) },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr("Erase Highlighter Only"), color = colors.textPrimary)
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
                    UnifiedColorOpacityPicker(
                        presetColors = palette,
                        selectedColorArgb = preset?.activeColorArgb ?: palette.first(),
                        customColors = state.settings.customPaletteColors,
                        onSelectColor = viewModel::updateActivePresetColor,
                        onSaveCustomColor = viewModel::addCustomPaletteColor,
                        onRemoveCustomColor = viewModel::removeCustomPaletteColor,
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
                Text(tr("Select Shape"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShapeKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.activeShapeKind == kind,
                            onClick = { viewModel.selectShapeKind(kind); showShapePickerSheet = false },
                            label = { Text(tr(kind.displayName)) },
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
                Text(tr("PDF & Page Annotation Style"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuoteMarkupKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.activeAnnotationKind == kind,
                            onClick = { viewModel.selectAnnotationStyle(kind, state.activeAnnotationColorArgb) },
                            label = { Text(tr(kind.displayName)) },
                        )
                    }
                }
                UnifiedColorOpacityPicker(
                    presetColors = InkColorPalette.HIGHLIGHTER_COLORS,
                    selectedColorArgb = state.activeAnnotationColorArgb,
                    customColors = state.settings.customPaletteColors,
                    onSelectColor = { c -> viewModel.selectAnnotationStyle(state.activeAnnotationKind, c) },
                    onSaveCustomColor = viewModel::addCustomPaletteColor,
                    onRemoveCustomColor = viewModel::removeCustomPaletteColor,
                )
                Button(onClick = { showAnnotationSheet = false; showWordStudyDialog = true }) {
                    Text(tr("Open Word Lookup & Translate"))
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
                    Text(tr("Layers"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    TextButton(onClick = { viewModel.addLayer("Layer ${state.layers.size + 1}") }) {
                        Text(tr("+ Add Layer"), color = colors.accentBlue)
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

    // Page Overview Panel (Pages w/ Drag-to-Reorder & Hold-and-Slide Multi-Select, Outlines + AI, Annotations, Audio Library, Bookmarks, Page Trash + Search)
    if (showOverviewSheet) {
        PageOverviewSheet(
            state = state,
            initialTab = overviewInitialTab,
            onDismiss = { showOverviewSheet = false },
            onRenameNote = { showRenameDialog = true },
            onJumpPage = { idx -> canvasRef?.jumpToPage(idx) },
            onOpenAddPageMenu = { showAddPageMenu = true },
            onReorderPages = viewModel::reorderPages,
            onDuplicatePage = viewModel::duplicatePage,
            onBatchDuplicatePages = viewModel::batchDuplicatePages,
            onRotatePage = { pid -> viewModel.rotatePage(pid) { canvasRef?.invalidatePageVisual(pid) } },
            onToggleBookmark = viewModel::toggleBookmark,
            onMovePagesToTrash = viewModel::movePagesToTrash,
            onRestoreTrashedPage = viewModel::restorePageFromTrash,
            onDeleteTrashedPageForever = viewModel::deleteTrashedPagePermanently,
            onEmptyTrashedPages = viewModel::emptyTrashedPages,
            onCopyPages = viewModel::copyPagesToClipboard,
            onPasteCopiedPages = {
                viewModel.pasteCopiedPages { idx -> canvasRef?.jumpToPage(idx) }
            },
            onOpenSplitPages = { ids -> splitTargetPageIds = ids },
            onOpenMergeNotes = { showMergeNotesDialog = true },
            onExportSinglePage = { idx ->
                exportSinglePageIndex = idx
                showExportDialog = true
            },
            onBatchBookmark = viewModel::batchToggleBookmark,
            onAddOutlineForPage = viewModel::addOutlineForPage,
            onGenerateAiOutline = viewModel::generateAiOutline,
            onDeleteOutline = viewModel::deleteOutline,
            onAddAnnotationForPage = viewModel::addQuickAnnotationForPage,
            onDeleteQuote = viewModel::deleteQuote,
            onDeleteTextBox = viewModel::deleteTextBox,
            onToggleRecordAudio = {
                if (state.isRecordingAudio) viewModel.toggleAudioRecording()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onAttachAudio = { audioPickerLauncher.launch("audio/*") },
            onPlayAudio = viewModel::playOrStopAudio,
            onRenameAudio = viewModel::renameAudio,
            onShareAudio = ::shareAudioFile,
            onDeleteAudio = viewModel::deleteAudio,
            onSearchQueryChange = viewModel::searchInDocument,
        )
    }

    // Add Page Menu Sheet (Paper Templates, Studio, Photo Library, Camera, Add Page from PDF, Add Entire PDF)
    if (showAddPageMenu) {
        AddPageMenuSheet(
            currentTheme = state.currentPage?.paperTheme ?: PaperTheme.WHITE,
            onDismiss = { showAddPageMenu = false },
            onAddTemplatePage = { theme ->
                viewModel.addPageWithTheme(theme) { idx -> canvasRef?.jumpToPage(idx) }
            },
            onOpenTemplateStudio = { showAddPageStudioDialog = true },
            onAddFromPhotoLibrary = { addPhotoAsPageLauncher.launch("image/*") },
            onAddFromCamera = { addCameraAsPageLauncher.launch(null) },
            onAddPagesFromPdf = { pickPdfPagesLauncher.launch(arrayOf("application/pdf")) },
            onAddEntirePdf = { addEntirePdfLauncher.launch(arrayOf("application/pdf")) },
        )
    }

    // Paper Template Studio Dialog for Adding a Customized New Page
    if (showAddPageStudioDialog) {
        PaperTemplateStudioDialog(
            title = "Add Custom Paper Page",
            confirmLabel = "Add Page",
            initialTheme = state.currentPage?.paperTheme ?: PaperTheme.WHITE,
            onDismiss = { showAddPageStudioDialog = false },
            onConfirm = { theme ->
                showAddPageStudioDialog = false
                viewModel.addPageWithTheme(theme) { idx -> canvasRef?.jumpToPage(idx) }
            },
        )
    }

    // Visual PDF Page Range Picker Dialog (from "Add Page from PDF")
    state.pendingPdfPagePicker?.let { pdf ->
        PdfPageRangePickerDialog(
            pdfFile = pdf.localFile,
            displayName = pdf.displayName,
            pageCount = pdf.pdfPageCount,
            onDismiss = viewModel::dismissPdfPageRangePicker,
            onConfirm = { selectedIndices ->
                viewModel.dismissPdfPageRangePicker()
                viewModel.importPdfFilePagesIntoCurrentNote(
                    pdfFile = pdf.localFile,
                    selectedZeroBasedIndices = selectedIndices,
                    onImported = { idx -> canvasRef?.jumpToPage(idx) },
                )
            },
        )
    }

    // Split Selected Pages Dialog
    splitTargetPageIds?.let { ids ->
        SplitPagesDialog(
            currentNoteTitle = state.noteMeta?.title ?: "Note",
            selectedCount = ids.size,
            totalPageCount = state.pages.size,
            onDismiss = { splitTargetPageIds = null },
            onConfirm = { newTitle, removeOriginals ->
                splitTargetPageIds = null
                viewModel.splitPagesToNewNote(ids, newTitle, removeOriginals)
            },
        )
    }

    // Merge Notes Dialog
    if (showMergeNotesDialog) {
        val currentId = state.noteMeta?.id
        val candidates = remember(state.allActiveNotes, currentId) {
            state.allActiveNotes.filter { it.id != currentId && !it.isLocked }
        }
        MergeNotesDialog(
            currentNoteTitle = state.noteMeta?.title ?: "Note",
            candidateNotes = candidates,
            onDismiss = { showMergeNotesDialog = false },
            onAppendIntoCurrent = { sourceIds ->
                showMergeNotesDialog = false
                viewModel.mergeNotesIntoCurrent(sourceIds)
            },
            onCombineIntoNewNote = { sourceIds, newTitle ->
                showMergeNotesDialog = false
                viewModel.mergeNotesIntoNewNote(sourceIds, newTitle)
            },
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

    // Interactive Table Dimension Picker & Table Cell Editor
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

    // Storage access rationale + Insert Image Popover (permission-gated Recent Images, Library, Camera, Clipboard Paste)
    if (showStorageRationale) {
        StorageAccessRationaleDialog(
            onDismiss = {
                showStorageRationale = false
                // Tapping "Not now" opens the system photo picker directly (requires no storage permission)
                imagePickerLauncher.launch("image/*")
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
        val sysClipUri = remember(showImageInsertSheet) { readSystemClipboardImageUri(context) }
        val inAppImg = remember(showImageInsertSheet) { CanvasClipboardStore.current as? CanvasClipboardPayload.ImagePayload }
        InsertImagePopoverSheet(
            hasMediaPermission = hasMediaPermission,
            hasClipboardImage = sysClipUri != null || inAppImg != null,
            onDismiss = { showImageInsertSheet = false },
            onPickImageUri = { uri ->
                viewModel.insertImageFromUri(uri) { img ->
                    canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                }
            },
            onOpenPhotoLibrary = { imagePickerLauncher.launch("image/*") },
            onTakePhoto = { cameraLauncher.launch(null) },
            onPasteClipboardImage = {
                when {
                    inAppImg != null -> {
                        val page = state.currentPage
                        if (page != null) canvasRef?.pasteClipboardAt(page.id, 300f, 340f)
                    }
                    sysClipUri != null -> {
                        viewModel.insertImageFromUri(sysClipUri) { img ->
                            canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                        }
                    }
                }
            },
        )
    }

    // 3-Way File Import Choice Dialog
    state.pendingImportedFile?.let { pending ->
        FileImportChoiceDialog(
            fileName = pending.displayName,
            isPdf = pending.isPdf,
            pdfPageCount = pending.pdfPageCount,
            onDismiss = viewModel::dismissPendingFileImport,
            onImportPdfPages = {
                viewModel.importPreparedPdfIntoCurrentNote { firstIdx ->
                    canvasRef?.jumpToPage(firstIdx)
                }
            },
            onInsertFileCard = viewModel::insertPreparedFileCard,
            onOpenAsNewNote = viewModel::openPreparedPdfAsNewNote,
        )
    }

    // Recognize Page ([T]) Editable OCR Modal
    if (state.ocrModalVisible) {
        RecognizePageModal(
            loading = state.ocrModalLoading,
            recognizedText = state.ocrModalText,
            onDismiss = viewModel::dismissOcrModal,
            onCopied = { viewModel.showStatusMessage("Recognized text copied") },
            onInsertAsTextBox = viewModel::insertRecognizedTextAsTextBox,
        )
    }

    // Optional Overlay Permission Rationale (only when user taps "Other Apps" during capture)
    if (showOverlayRationale) {
        OverlayPermissionRationaleDialog(
            onDismiss = { showOverlayRationale = false },
            onOpenOverlaySettings = {
                showOverlayRationale = false
                if (Settings.canDrawOverlays(context)) {
                    val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                    if (mpm != null) {
                        runCatching { mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent()) }
                            .onFailure { showScreenCropOverlay = true }
                    } else {
                        showScreenCropOverlay = true
                    }
                } else {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                    runCatching { context.startActivity(intent) }
                        .onFailure { showScreenCropOverlay = true }
                }
            },
            onSnipInAppNow = {
                showOverlayRationale = false
                showScreenCropOverlay = true
            },
        )
    }

    if (showStickerPicker) {
        StickerPickerDialog(
            customStickers = state.customStickers,
            onDismiss = { showStickerPicker = false },
            onPick = { emoji ->
                showStickerPicker = false
                val anchor = longPressAnchor
                longPressAnchor = null
                viewModel.insertSticker(emoji, anchor?.pageX ?: 220f, anchor?.pageY ?: 260f)?.let { img ->
                    canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                }
            },
            onPickCustomSticker = { sticker ->
                showStickerPicker = false
                val anchor = longPressAnchor
                longPressAnchor = null
                viewModel.insertCustomSticker(sticker, anchor?.pageX ?: 200f, anchor?.pageY ?: 220f)?.let { img ->
                    canvasRef?.selectRichElement(SelectedRichKind.IMAGE, img.pageId, img.id)
                }
            },
            onRenameCustomSticker = viewModel::renameCustomSticker,
            onDeleteCustomSticker = viewModel::deleteCustomSticker,
        )
    }

    if (showExportDialog) {
        val singleIdx = exportSinglePageIndex
        ExportDialog(
            pageCount = state.pages.size,
            currentPageIndex = state.currentPageIndex,
            initialScope = if (singleIdx != null) ExportScope.SELECTED_PAGES else ExportScope.ALL_PAGES,
            initialSelectedPages = if (singleIdx != null) setOf(singleIdx) else setOf(state.currentPageIndex),
            onDismiss = {
                showExportDialog = false
                exportSinglePageIndex = null
            },
            onExport = { options ->
                showExportDialog = false
                exportSinglePageIndex = null
                val snapshot = canvasRef?.getAllStrokesSnapshot() ?: state.initialStrokesByPage
                viewModel.exportDocument(
                    options = options,
                    strokesSnapshot = snapshot,
                    bitmapRenderer = { page, withBg, withEl, incMargins ->
                        // Synchronously ensure PDF page bitmap is decoded before rendering on Dispatchers.IO
                        if (page.pdfPageIndex >= 0) viewModel.getPdfPageBitmapSync(page)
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
            PaperTemplateStudioDialog(
                title = "Paper Template Studio",
                confirmLabel = "Apply Template",
                initialTheme = page.paperTheme,
                onDismiss = { showTemplateDialog = false },
                onConfirm = { theme ->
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
            title = { Text(tr("Rename Note")) },
            text = { OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { viewModel.renameNote(title); showRenameDialog = false }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text(tr("Cancel")) } },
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
                ScrollableToolbarStrip(
                    items = items,
                    state = state,
                    penDockExpanded = penDockExpanded,
                    onClickItem = onClickItem,
                    modifier = Modifier.weight(1f),
                )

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
private fun ScrollableToolbarStrip(
    items: List<ToolbarItemId>,
    state: EditorUiState,
    penDockExpanded: Boolean,
    onClickItem: (ToolbarItemId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onClickItem(item) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = item.displayName,
                    tint = tint,
                    modifier = Modifier.size(19.dp),
                )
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
                Text(tr("Drop Snip Here (Bidi-Link)"))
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
                ) { Text(tr("Prev"), color = colors.textPrimary) }
                Text("P${state.splitSecondaryPageIndex + 1}/${state.splitSecondaryPages.size}", color = colors.textPrimary)
                OutlinedButton(
                    enabled = state.splitSecondaryPageIndex < state.splitSecondaryPages.lastIndex,
                    onClick = { onChangePage(state.splitSecondaryPageIndex + 1) },
                ) { Text(tr("Next"), color = colors.textPrimary) }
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
                        tr("Use Snip & Bidi-Link in the left pane to drop linked study excerpts here."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
