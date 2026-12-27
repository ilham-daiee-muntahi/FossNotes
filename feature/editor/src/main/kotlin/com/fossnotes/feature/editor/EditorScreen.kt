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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.fossnotes.core.designsystem.ColorSwatchPicker
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.LucideIcons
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
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.MutationDelta
import com.fossnotes.engine.canvas.PaperStylePainter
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
    var wordStudyInitialText by remember { mutableStateOf("") }
    var wordStudyAutoTranslate by remember { mutableStateOf(false) }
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
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var hasSeenInitialPage by remember { mutableStateOf(false) }
    var lastThumbCapturedPageId by remember { mutableStateOf<String?>(null) }

    val keyboardController = LocalSoftwareKeyboardController.current
    var inlineTextBoxId by remember { mutableStateOf<String?>(null) }
    var inlineTableCell by remember { mutableStateOf<Triple<String, Int, Int>?>(null) } // tableId, row, col
    var viewportZoom by remember { mutableFloatStateOf(1f) }
    var canvasViewportTick by remember { mutableIntStateOf(0) }
    var canvasBoxSize by remember { mutableStateOf(IntSize.Zero) }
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

    LaunchedEffect(inlineTextBoxId, inlineTableCell, canvasRef) {
        canvasRef?.setInlineEditingTarget(inlineTextBoxId, inlineTableCell)
    }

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

    // Debounced outgoing page thumbnail capture (never stalls fast scrolling on large PDFs)
    LaunchedEffect(state.currentPageIndex, state.pages.size) {
        val curPage = state.pages.getOrNull(state.currentPageIndex)
        if (!hasSeenInitialPage) {
            hasSeenInitialPage = true
            lastThumbCapturedPageId = curPage?.id
            return@LaunchedEffect
        }
        val prevId = lastThumbCapturedPageId
        if (state.pages.size > 1 && state.settings.pageNumberPosition != PageNumberPosition.HIDDEN) {
            showPageBadge = true
        }
        delay(650L)
        if (prevId != null && curPage != null && prevId != curPage.id) {
            canvasRef?.renderPageThumbnail(prevId)?.let { bmp ->
                val isCover = state.pages.firstOrNull()?.id == prevId
                viewModel.saveThumbnailBitmap(prevId, bmp, isCoverPage = isCover)
            }
        }
        lastThumbCapturedPageId = curPage?.id
        if (showPageBadge) {
            delay(1800L)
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
                    canvasRef?.upsertAndSelectRichElement(image = img)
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
            viewModel.insertFileAttachment(uri) { img ->
                canvasRef?.upsertAndSelectRichElement(image = img)
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            viewModel.insertBitmapAsImage(bmp, "Photo") { img ->
                canvasRef?.upsertAndSelectRichElement(image = img)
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

    // Hide Android status & navigation bars cleanly in Focus Mode (swipe from edge to peek)
    FocusModeSystemBarsEffect(enabled = state.focusMode)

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
                                    imageVector = LucideIcons.ArrowLeft,
                                    contentDescription = "Back",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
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
                                    imageVector = LucideIcons.LayoutGrid,
                                    contentDescription = "Page Overview",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = viewModel::toggleStylusOnly,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = LucideIcons.PenLine,
                                    contentDescription = "Stylus-Only Mode",
                                    tint = if (state.settings.stylusOnlyMode) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(18.dp),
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
                                    .clickable(enabled = state.canRedo) { canvasRef?.redo() },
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
                                    imageVector = LucideIcons.Ellipsis,
                                    contentDescription = "More Tools",
                                    tint = if (showToolbarMoreMenu) colors.accentBlue else colors.iconPrimary,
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
                                    imageVector = LucideIcons.Plus,
                                    contentDescription = "Quick Add",
                                    tint = if (showQuickAddMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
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
                                    imageVector = LucideIcons.Share2,
                                    contentDescription = "Export",
                                    tint = colors.iconPrimary,
                                    modifier = Modifier.size(18.dp),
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
                                    imageVector = LucideIcons.Ellipsis,
                                    contentDescription = "Document Actions",
                                    tint = if (showMoreMenu) colors.accentBlue else colors.iconPrimary,
                                    modifier = Modifier.size(19.dp),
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
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        state.openTabs.forEach { tab ->
                            val active = tab.id == state.noteMeta?.id
                            val isSplitSecondary = state.splitScreenEnabled && tab.id == state.splitSecondaryNote?.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    active -> colors.surfaceBar
                                    isSplitSecondary -> colors.surfaceBar.copy(alpha = 0.65f)
                                    else -> Color.Transparent
                                },
                                border = when {
                                    active -> BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.7f))
                                    isSplitSecondary -> BorderStroke(0.75.dp, colors.pillBorder)
                                    else -> null
                                },
                                modifier = Modifier.clickable {
                                    if (!active) {
                                        openOtherNoteWithLockCheck(tab.id, tab.title) {
                                            viewModel.loadNote(tab.id)
                                        }
                                    }
                                },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = if (tab.isPdfDocument) LucideIcons.FileText else LucideIcons.NotebookPen,
                                        contentDescription = null,
                                        tint = when {
                                            active -> colors.accentBlue
                                            tab.isPdfDocument -> Color(0xFFE57373)
                                            else -> colors.textSecondary
                                        },
                                        modifier = Modifier.size(13.dp),
                                    )
                                    if (tab.isLocked) {
                                        Icon(
                                            imageVector = LucideIcons.Lock,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                    Text(
                                        text = tab.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                        color = if (active) colors.textPrimary else colors.textSecondary,
                                        modifier = Modifier.widthIn(max = 144.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                viewModel.closeTab(
                                                    tabNoteId = tab.id,
                                                    onSwitchToNote = { nextTab ->
                                                        openOtherNoteWithLockCheck(nextTab.id, nextTab.title) {
                                                            viewModel.loadNote(nextTab.id)
                                                        }
                                                    },
                                                    onNoTabsRemaining = onBack,
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.X,
                                            contentDescription = tr("Close Tab"),
                                            tint = if (active) colors.textPrimary.copy(alpha = 0.78f) else colors.textSecondary.copy(alpha = 0.72f),
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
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
                            DualPaneSplitContainer(
                                splitEnabled = state.splitScreenEnabled,
                                orientation = state.splitOrientation,
                                dividerFraction = state.splitDividerFraction,
                                onDividerFractionChanged = viewModel::setSplitDividerFraction,
                                modifier = Modifier.fillMaxSize(),
                                primaryPane = { primaryModifier ->
                                    Box(
                                        modifier = primaryModifier
                                            .onSizeChanged { canvasBoxSize = it },
                                    ) {
                                    AndroidView(
                                        modifier = Modifier.fillMaxSize(),
                                        factory = { ctx ->
                                            FossNotesCanvasView(ctx).also { view ->
                                                canvasRef = view
                                                view.pdfPageBitmapProvider = { pdfIdx -> viewModel.getPdfPageBitmap(pdfIdx) }
                                                view.pagePdfBitmapProvider = { page -> viewModel.getPdfPageBitmapForPage(page) }
                                                view.pdfZoomTileProvider = { page -> viewModel.getPdfZoomTileForPage(page) }
                                                view.callbacks = object : FossNotesCanvasView.Callbacks {
                                                    override fun onStrokesChanged(delta: MutationDelta) = viewModel.persistStrokesDelta(delta)
                                                    override fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean) = viewModel.onHistoryStateChanged(canUndo, canRedo)
                                                    override fun onCurrentPageChanged(pageIndex: Int) = viewModel.onCurrentPageChanged(pageIndex)
                                                    override fun onSelectionChanged(selectedCount: Int) = viewModel.onSelectionChanged(selectedCount)
                                                    override fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float) {
                                                        viewportZoom = zoom
                                                        canvasViewportTick++
                                                        viewModel.onViewportChanged(pageIndex, zoom, offsetX, offsetY)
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
                                                        viewModel.requestPdfZoomTile(
                                                            page = page,
                                                            normLeft = normLeft,
                                                            normTop = normTop,
                                                            normRight = normRight,
                                                            normBottom = normBottom,
                                                            tileWidthPx = tileWidthPx,
                                                            tileHeightPx = tileHeightPx,
                                                            zoom = zoom,
                                                        )
                                                    }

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
                                                            fontFamily = currentState.settings.lastUsedFontFamily,
                                                            createdAt = now,
                                                            modifiedAt = now,
                                                        )
                                                        viewModel.saveTextBox(fresh)
                                                        view.upsertAndSelectRichElement(textBox = fresh)
                                                        inlineTableCell = null
                                                        inlineTextBoxId = fresh.id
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
                                                            if (!item.isLocked) {
                                                                inlineTableCell = null
                                                                inlineTextBoxId = item.id
                                                            }
                                                        } else {
                                                            view.selectRichElement(SelectedRichKind.TEXT_BOX, item.pageId, item.id)
                                                            if (!item.isLocked && viewModel.uiState.value.activeTool == ToolKind.TEXT_BOX) {
                                                                inlineTableCell = null
                                                                inlineTextBoxId = item.id
                                                            }
                                                        }
                                                    }

                                                    override fun onTextBoxUpdated(item: TextBoxItem) {
                                                        viewModel.saveTextBox(item)
                                                    }

                                                    override fun onTableCellTapped(item: TableItem, row: Int, col: Int) {
                                                        if (!item.isLocked) {
                                                            inlineTextBoxId = null
                                                            inlineTableCell = Triple(item.id, row, col)
                                                            showTableMoveTooltip = false
                                                        }
                                                    }

                                                    override fun onTableTapped(item: TableItem) {
                                                        if (selectedRichKind != SelectedRichKind.TABLE || selectedRichId != item.id) {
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
                                                        viewportZoom = view.getViewportZoom()
                                                        canvasViewportTick++
                                                        if (inlineTextBoxId != null && (kind != SelectedRichKind.TEXT_BOX || elementId != inlineTextBoxId)) {
                                                            inlineTextBoxId = null
                                                        }
                                                        if (inlineTableCell != null && (kind != SelectedRichKind.TABLE || elementId != inlineTableCell?.first)) {
                                                            inlineTableCell = null
                                                        }
                                                        if (kind == null) {
                                                            keyboardController?.hide()
                                                        }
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

                                                    override fun onTryFollowPdfLink(pageId: String, pageX: Float, pageY: Float): Boolean {
                                                        val targetIdx = viewModel.tryFollowInternalPdfLink(pageId, pageX, pageY) ?: return false
                                                        view.jumpToPage(targetIdx)
                                                        return true
                                                    }

                                                    override fun onPageLongPressed(
                                                        pageId: String,
                                                        pageX: Float,
                                                        pageY: Float,
                                                        screenX: Float,
                                                        screenY: Float,
                                                    ) {
                                                        viewModel.trySelectPdfWordAt(pageId, pageX, pageY, isSecondaryPane = false) {
                                                            if (!viewModel.uiState.value.readingMode) {
                                                                longPressAnchor = LongPressAnchor(pageId, pageX, pageY, screenX, screenY)
                                                            }
                                                        }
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

                                    InlineOnDocumentRichOverlays(
                                        state = state,
                                        viewModel = viewModel,
                                        canvasRef = canvasRef,
                                        canvasBoxSize = canvasBoxSize,
                                        viewportZoom = viewportZoom,
                                        canvasViewportTick = canvasViewportTick,
                                        selectedRichKind = selectedRichKind,
                                        selectedRichPageId = selectedRichPageId,
                                        selectedRichId = selectedRichId,
                                        selectedRichBounds = selectedRichBounds,
                                        inlineTextBoxId = inlineTextBoxId,
                                        inlineTableCell = inlineTableCell,
                                        onInlineTableCellChanged = { inlineTableCell = it },
                                        onCropImage = { croppingImage = it },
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
                                                    canvasRef?.upsertAndSelectRichElement(image = img)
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
                                                                canvasRef?.upsertAndSelectRichElement(image = img)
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
                                                            fontFamily = state.settings.lastUsedFontFamily,
                                                            createdAt = now,
                                                            modifiedAt = now,
                                                        )
                                                        viewModel.saveTextBox(tb)
                                                        canvasRef?.upsertAndSelectRichElement(textBox = tb)
                                                        inlineTableCell = null
                                                        inlineTextBoxId = tb.id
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
                                                    fontFamily = state.settings.lastUsedFontFamily,
                                                    createdAt = now,
                                                    modifiedAt = now,
                                                )
                                                viewModel.saveTextBox(tb)
                                                canvasRef?.upsertAndSelectRichElement(textBox = tb)
                                                inlineTableCell = null
                                                inlineTextBoxId = tb.id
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

                                    // Primary Pane PDF Text Selection Overlay (Ask AI, Highlight, Underline, Copy, Translate, Dictionary)
                                    val primarySelection = state.activePdfTextSelection?.takeIf { !it.isSecondaryPane }
                                    val primarySelPage = primarySelection?.let { sel -> state.pages.firstOrNull { it.id == sel.pageId } }
                                    if (primarySelection != null && primarySelPage != null) {
                                        val pageOneBased = state.pages.indexOfFirst { it.id == primarySelPage.id }.takeIf { it >= 0 }?.plus(1)
                                        PdfTextSelectionOverlay(
                                            selection = primarySelection,
                                            page = primarySelPage,
                                            canvasView = canvasRef,
                                            canvasBoxSize = canvasBoxSize,
                                            viewportTick = canvasViewportTick,
                                            onUpdateRange = viewModel::updatePdfTextSelectionRange,
                                            onExpandLine = viewModel::expandPdfTextSelectionToLine,
                                            onExpandSentence = viewModel::expandPdfTextSelectionToSentence,
                                            onAskAi = { txt ->
                                                viewModel.attachSelectedTextToAiChat(txt, pageOneBased)
                                                aiSheetInitialTab = 0
                                                showAiSheet = true
                                            },
                                            onHighlight = { viewModel.markupActivePdfSelection(QuoteMarkupKind.HIGHLIGHT, 0x66FFEB3B) },
                                            onUnderline = { viewModel.markupActivePdfSelection(QuoteMarkupKind.UNDERLINE, 0xFF3E7BFA.toInt()) },
                                            onCopy = { txt ->
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", txt))
                                                viewModel.clearPdfTextSelection()
                                                viewModel.showStatusMessage("Copied to clipboard")
                                            },
                                            onTranslate = { txt ->
                                                wordStudyInitialText = txt
                                                wordStudyAutoTranslate = true
                                                viewModel.clearPdfTextSelection()
                                                showWordStudyDialog = true
                                            },
                                            onDictionary = { txt ->
                                                wordStudyInitialText = txt
                                                wordStudyAutoTranslate = false
                                                viewModel.clearPdfTextSelection()
                                                showWordStudyDialog = true
                                            },
                                            onDismiss = viewModel::clearPdfTextSelection,
                                        )
                                    }

                                    // Brief "← Back to p. X" pill after following an internal PDF link
                                    state.linkBackJumpPageIndex?.let { returnIdx ->
                                        InternalPdfLinkBackPill(
                                            returnPageIndex = returnIdx,
                                            onJumpBack = { idx ->
                                                canvasRef?.jumpToPage(idx)
                                                viewModel.clearLinkBackJump()
                                            },
                                            onDismiss = viewModel::clearLinkBackJump,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 22.dp),
                                        )
                                    }

                                    // Primary Pane Independent Draggable Page Scroll Handle
                                    // (Horizontal Split -> Left edge to avoid center divider; Vertical Split -> Right edge)
                                    if (state.content?.unboundedNote == false &&
                                        state.pages.isNotEmpty() &&
                                        state.settings.pageNumberPosition != PageNumberPosition.HIDDEN
                                    ) {
                                        val isLeft = when {
                                            state.splitScreenEnabled && state.splitOrientation == SplitOrientation.HORIZONTAL -> true
                                            state.splitScreenEnabled -> false
                                            else -> state.settings.pageNumberPosition == PageNumberPosition.REVERSED
                                        }
                                        DraggablePageScrollHandle(
                                            currentPageIndex = state.currentPageIndex,
                                            totalPages = state.pages.size,
                                            isLeftEdge = isLeft,
                                            isActivelyScrolling = showPageBadge,
                                            onJumpToPage = { idx -> canvasRef?.jumpToPage(idx) },
                                            onOpenOverview = {
                                                overviewInitialTab = OverviewTab.PAGES
                                                showOverviewSheet = true
                                            },
                                            onDoubleTapGoToPage = { showGoToPageDialog = true },
                                            modifier = Modifier
                                                .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                                .fillMaxHeight()
                                                .padding(
                                                    top = if (state.splitScreenEnabled) 24.dp else 64.dp,
                                                    bottom = if (state.splitScreenEnabled) 24.dp else 72.dp,
                                                ),
                                        )
                                    }
                                    }
                                },
                                secondaryPane = { secondaryModifier ->
                                    SplitScreenSecondaryCanvasPane(
                                        state = state,
                                        viewModel = viewModel,
                                        onSelectNote = { targetId, title ->
                                            openOtherNoteWithLockCheck(targetId, title) {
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
                                                if (idx >= 0) canvasRef?.jumpToPage(idx)
                                            } else {
                                                openOtherNoteWithLockCheck(link.sourceNoteId, link.label.ifBlank { "Linked Note" }) {
                                                    viewModel.loadNote(link.sourceNoteId)
                                                }
                                            }
                                        },
                                        onAskAiText = { txt, pageOneBased ->
                                            viewModel.attachSelectedTextToAiChat(txt, pageOneBased)
                                            aiSheetInitialTab = 0
                                            showAiSheet = true
                                        },
                                        onCopyText = { txt ->
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", txt))
                                            viewModel.clearPdfTextSelection()
                                            viewModel.showStatusMessage("Copied to clipboard")
                                        },
                                        onTranslateText = { txt ->
                                            wordStudyInitialText = txt
                                            wordStudyAutoTranslate = true
                                            viewModel.clearPdfTextSelection()
                                            showWordStudyDialog = true
                                        },
                                        onDictionaryText = { txt ->
                                            wordStudyInitialText = txt
                                            wordStudyAutoTranslate = false
                                            viewModel.clearPdfTextSelection()
                                            showWordStudyDialog = true
                                        },
                                        onClose = { viewModel.toggleSplitScreen() },
                                        modifier = secondaryModifier,
                                    )
                                },
                            )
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
                        freeXFraction = state.settings.penDockFreeX,
                        freeYFraction = state.settings.penDockFreeY,
                        isHorizontal = state.settings.penDockHorizontal,
                        onFreePositionChanged = { xFrac, yFrac, horiz ->
                            viewModel.setPenDockFreePosition(xFrac, yFrac, horiz)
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
                            .displayCutoutPadding()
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
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .then(if (state.focusMode) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
                            .padding(top = if (state.focusMode) 12.dp else 60.dp),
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
                            .then(if (state.focusMode) Modifier.statusBarsPadding().displayCutoutPadding() else Modifier)
                            .padding(top = if (state.focusMode) 12.dp else 60.dp, start = 12.dp, end = 12.dp),
                    )
                }

                EditorRichBottomFormattingBars(
                    state = state,
                    viewModel = viewModel,
                    canvasRef = canvasRef,
                    keyboardController = keyboardController,
                    selectedRichKind = selectedRichKind,
                    selectedRichPageId = selectedRichPageId,
                    selectedRichId = selectedRichId,
                    inlineTextBoxId = inlineTextBoxId,
                    inlineTableCell = inlineTableCell,
                    showTableMoveTooltip = showTableMoveTooltip,
                    onInlineTextBoxIdChanged = { inlineTextBoxId = it },
                    onInlineTableCellChanged = { inlineTableCell = it },
                )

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
                            if (!state.splitScreenEnabled) {
                                PopoverActionRow(LucideIcons.Columns2, tr("Horizontal Split")) {
                                    showQuickAddMenu = false
                                    viewModel.toggleSplitScreen(SplitOrientation.HORIZONTAL)
                                }
                                PopoverActionRow(LucideIcons.Rows2, tr("Vertical Split")) {
                                    showQuickAddMenu = false
                                    viewModel.toggleSplitScreen(SplitOrientation.VERTICAL)
                                }
                            } else {
                                val isHoriz = state.splitOrientation == SplitOrientation.HORIZONTAL
                                PopoverActionRow(
                                    if (isHoriz) LucideIcons.Rows2 else LucideIcons.Columns2,
                                    tr(if (isHoriz) "Switch to Vertical Split" else "Switch to Horizontal Split"),
                                ) {
                                    showQuickAddMenu = false
                                    viewModel.toggleSplitOrientation()
                                }
                                PopoverActionRow(LucideIcons.X, tr("Close Split Screen")) {
                                    showQuickAddMenu = false
                                    viewModel.toggleSplitScreen()
                                }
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

    // Interactive Table Dimension Picker (inserts directly on canvas with inline cell editing active)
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
                    fontFamily = state.settings.lastUsedFontFamily,
                    createdAt = System.currentTimeMillis(),
                )
                viewModel.saveTable(tbl)
                canvasRef?.upsertAndSelectRichElement(table = tbl)
                inlineTextBoxId = null
                inlineTableCell = Triple(tbl.id, 0, 0)
                showTableMoveTooltip = true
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
                    canvasRef?.upsertAndSelectRichElement(image = img)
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
                            canvasRef?.upsertAndSelectRichElement(image = img)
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
            onInsertAsTextBox = { text ->
                viewModel.insertRecognizedTextAsTextBox(text) { tb ->
                    canvasRef?.upsertAndSelectRichElement(textBox = tb)
                }
            },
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
            onPickCustomSticker = { sticker ->
                showStickerPicker = false
                val anchor = longPressAnchor
                longPressAnchor = null
                viewModel.insertCustomSticker(sticker, anchor?.pageX ?: 200f, anchor?.pageY ?: 220f)?.let { img ->
                    canvasRef?.upsertAndSelectRichElement(image = img)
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
                totalPageCount = state.pages.size,
                onDismiss = { showMarginsDialog = false },
                onApply = { l, t, r, b, applyAll ->
                    showMarginsDialog = false
                    val curIdx = state.currentPageIndex
                    viewModel.adjustPageMargins(
                        pageId = page.id,
                        left = l,
                        top = t,
                        right = r,
                        bottom = b,
                        applyToAllPages = applyAll,
                        shiftLiveStrokes = { pid, dx, dy ->
                            canvasRef?.shiftPageStrokesInMemory(pid, dx, dy).orEmpty()
                        },
                        onUpdated = {
                            canvasRef?.post {
                                canvasRef?.invalidateAllPages()
                                canvasRef?.refitPageAfterMarginChange(curIdx)
                            }
                        },
                    )
                },
            )
        }
    }

    if (showWordStudyDialog) {
        LaunchedEffect(state.currentPage?.id) {
            viewModel.ensureCurrentPageTextExtracted()
        }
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
            initialSelectedText = wordStudyInitialText,
            autoTranslateOnOpen = wordStudyAutoTranslate,
            onDismiss = {
                showWordStudyDialog = false
                wordStudyInitialText = ""
                wordStudyAutoTranslate = false
            },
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
                wordStudyInitialText = ""
                wordStudyAutoTranslate = false
            },
        )
    }

    if (showAiSheet) {
        AiAssistantSheet(
            state = state,
            initialTab = aiSheetInitialTab,
            onDismiss = { showAiSheet = false },
            onSendMessage = viewModel::sendAiChatMessage,
            onAttachCurrentPage = viewModel::attachCurrentPageContextToAiChat,
            onClearAttachment = viewModel::clearAiPendingAttachment,
            onClearChatHistory = viewModel::clearAiChatHistory,
            onGenerateSummary = viewModel::generateDocumentSummary,
            onCopiedMessage = { viewModel.showStatusMessage("Copied to clipboard") },
            onInsertAnswerAsTextBox = { answer ->
                val page = state.currentPage ?: return@AiAssistantSheet
                val now = System.currentTimeMillis()
                val tb = TextBoxItem(
                    id = UUID.randomUUID().toString(),
                    pageId = page.id,
                    layerId = state.activeLayerId,
                    text = answer,
                    x = 100f,
                    y = 140f,
                    width = 640f,
                    height = 280f,
                    fontFamily = state.settings.lastUsedFontFamily,
                    backgroundColorArgb = 0xEEF3E5F5.toInt(),
                    createdAt = now,
                    modifiedAt = now,
                )
                viewModel.saveTextBox(tb)
                canvasRef?.upsertAndSelectRichElement(textBox = tb)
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

    if (showGoToPageDialog && state.pages.isNotEmpty()) {
        GoToPageDialog(
            currentPage = state.currentPageIndex + 1,
            totalPages = state.pages.size,
            onDismiss = { showGoToPageDialog = false },
            onGoToPage = { oneBasedPage ->
                showGoToPageDialog = false
                canvasRef?.jumpToPage((oneBasedPage - 1).coerceIn(0, state.pages.lastIndex))
            },
        )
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
                        imageVector = LucideIcons.Undo2,
                        contentDescription = "Undo",
                        tint = if (state.canUndo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(18.dp),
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
                        imageVector = LucideIcons.Redo2,
                        contentDescription = "Redo",
                        tint = if (state.canRedo) colors.iconPrimary else colors.iconDisabled,
                        modifier = Modifier.size(18.dp),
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

                // Right divider + More button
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

@Composable
private fun ScrollableToolbarStrip(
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
                    ToolbarItemId.STUDY_TAPE -> LucideIcons.Highlighter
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

