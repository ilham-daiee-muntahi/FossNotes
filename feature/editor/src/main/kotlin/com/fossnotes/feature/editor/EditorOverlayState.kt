package com.fossnotes.feature.editor

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.ImageItem
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.canvas.SelectedRichKind
import java.io.File

internal data class LongPressAnchor(
    val pageId: String,
    val pageX: Float,
    val pageY: Float,
    val screenX: Float,
    val screenY: Float,
)

/**
 * Holds ephemeral UI/overlay state for [EditorScreen] in a single Compose-observable holder
 * so that [EditorScreen] stays modular and avoids excessive stack-frame register pressure.
 */
@Stable
internal class EditorUiOverlayState(
    initialHasMediaPermission: Boolean,
) {
    var canvasRef by mutableStateOf<FossNotesCanvasView?>(null)
    var infinitePannedAway by mutableStateOf(false)
    var showPenBoxSheet by mutableStateOf(false)
    var showShapePickerSheet by mutableStateOf(false)
    var showAnnotationSheet by mutableStateOf(false)
    var showLayersSheet by mutableStateOf(false)
    var showOverviewSheet by mutableStateOf(false)
    var overviewInitialTab by mutableStateOf(OverviewTab.PAGES)
    var showTableGridPicker by mutableStateOf(false)
    var showStickerPicker by mutableStateOf(false)
    var showExportDialog by mutableStateOf(false)
    var exportSinglePageIndex by mutableStateOf<Int?>(null)
    var showTemplateDialog by mutableStateOf(false)
    var showAddPageMenu by mutableStateOf(false)
    var wordStudyInitialText by mutableStateOf("")
    var wordStudyAutoTranslate by mutableStateOf(false)
    var showAddPageStudioDialog by mutableStateOf(false)
    var splitTargetPageIds by mutableStateOf<List<String>?>(null)
    var showMergeNotesDialog by mutableStateOf(false)
    var showMarginsDialog by mutableStateOf(false)
    var showWordStudyDialog by mutableStateOf(false)
    var showAiSheet by mutableStateOf(false)
    var aiSheetInitialTab by mutableIntStateOf(0)
    var showMoreMenu by mutableStateOf(false)
    var showQuickAddMenu by mutableStateOf(false)
    var showSplitMenu by mutableStateOf(false)
    var showToolbarMoreMenu by mutableStateOf(false)
    var showRenameDialog by mutableStateOf(false)
    var showPageBadge by mutableStateOf(false)
    var showGoToPageDialog by mutableStateOf(false)
    var hasSeenInitialPage by mutableStateOf(false)
    var lastThumbCapturedPageId by mutableStateOf<String?>(null)

    var inlineTextBoxId by mutableStateOf<String?>(null)
    var inlineTableCell by mutableStateOf<Triple<String, Int, Int>?>(null) // tableId, row, col
    var viewportZoom by mutableFloatStateOf(1f)
    var canvasViewportTick by mutableIntStateOf(0)
    var canvasBoxSize by mutableStateOf(IntSize.Zero)
    var croppingImage by mutableStateOf<ImageItem?>(null)
    var longPressAnchor by mutableStateOf<LongPressAnchor?>(null)
    var showStorageRationale by mutableStateOf(false)
    var showImageInsertSheet by mutableStateOf(false)
    var hasMediaPermission by mutableStateOf(initialHasMediaPermission)
    var showOverlayRationale by mutableStateOf(false)
    var showScreenCropOverlay by mutableStateOf(false)
    var selectedRichKind by mutableStateOf<SelectedRichKind?>(null)
    var selectedRichPageId by mutableStateOf<String?>(null)
    var selectedRichId by mutableStateOf<String?>(null)
    var selectedRichBounds by mutableStateOf<RectF?>(null)
    var showTableMoveTooltip by mutableStateOf(false)
    var showAudioRecorderPill by mutableStateOf(false)

    fun dismissPopovers() {
        showMoreMenu = false
        showQuickAddMenu = false
        showSplitMenu = false
        showToolbarMoreMenu = false
    }
}

@Stable
internal class EditorActivityLaunchers(
    val launchImagePicker: () -> Unit,
    val launchAddPhotoAsPage: () -> Unit,
    val launchAddCameraAsPage: () -> Unit,
    val launchPickPdfPages: () -> Unit,
    val launchAddEntirePdf: () -> Unit,
    val launchFilePicker: () -> Unit,
    val launchCamera: () -> Unit,
    val launchStoragePermission: (String) -> Unit,
    val launchMediaProjection: (Intent) -> Unit,
    val launchAudioPicker: () -> Unit,
    val launchMicPermission: () -> Unit,
)

@Composable
internal fun rememberEditorActivityLaunchers(
    context: Context,
    ui: EditorUiOverlayState,
    viewModel: EditorViewModel,
): EditorActivityLaunchers {
    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val anchor = ui.longPressAnchor
            ui.longPressAnchor = null
            val viewCenter = if (anchor == null) ui.canvasRef?.getViewportCenterPagePoint() else null
            viewModel.insertImageFromUri(
                uri = it,
                pageIdOverride = anchor?.pageId ?: viewCenter?.first,
                pageX = anchor?.pageX ?: viewCenter?.second?.x,
                pageY = anchor?.pageY ?: viewCenter?.second?.y,
                onInserted = { img ->
                    ui.canvasRef?.upsertAndSelectRichElement(image = img)
                },
            )
        }
    }
    val addPhotoAsPageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            viewModel.addImageUriAsPage(it) { idx -> ui.canvasRef?.jumpToPage(idx) }
        }
    }
    val addCameraAsPageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            viewModel.addBitmapAsPage(bmp) { idx -> ui.canvasRef?.jumpToPage(idx) }
        }
    }
    val pickPdfPagesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) viewModel.showStatusMessage("PDF not selected")
        else viewModel.preparePdfForPageRangePicker(uri)
    }
    val addEntirePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) viewModel.showStatusMessage("PDF not selected")
        else viewModel.importEntirePdfUri(uri) { idx -> ui.canvasRef?.jumpToPage(idx) }
    }
    val filePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) {
            viewModel.showStatusMessage("File not selected")
        } else {
            val viewCenter = ui.canvasRef?.getViewportCenterPagePoint()
            viewModel.insertFileAttachment(
                uri = uri,
                pageIdOverride = viewCenter?.first,
                pageX = viewCenter?.second?.x,
                pageY = viewCenter?.second?.y,
            ) { img ->
                ui.canvasRef?.upsertAndSelectRichElement(image = img)
            }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) {
            val anchor = ui.longPressAnchor
            ui.longPressAnchor = null
            val viewCenter = if (anchor == null) ui.canvasRef?.getViewportCenterPagePoint() else null
            viewModel.insertBitmapAsImage(
                bitmap = bmp,
                label = "Photo",
                pageIdOverride = anchor?.pageId ?: viewCenter?.first,
                pageX = anchor?.pageX ?: viewCenter?.second?.x,
                pageY = anchor?.pageY ?: viewCenter?.second?.y,
            ) { img ->
                ui.canvasRef?.upsertAndSelectRichElement(image = img)
            }
        }
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val hasPerm = granted || checkMediaImagesPermission(context)
        ui.hasMediaPermission = hasPerm
        if (hasPerm) {
            ui.showImageInsertSheet = true
        } else {
            ui.longPressAnchor = null
            viewModel.showStatusMessage("Storage permission is required to access photos")
        }
    }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            ui.showScreenCropOverlay = true
        } else {
            viewModel.showStatusMessage("Screen capture cancelled")
        }
    }
    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { viewModel.attachAudioFromUri(it) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.startAudioRecording()
        } else {
            viewModel.showStatusMessage("Microphone permission required to record audio")
        }
    }

    return EditorActivityLaunchers(
        launchImagePicker = { imagePickerLauncher.launch("image/*") },
        launchAddPhotoAsPage = { addPhotoAsPageLauncher.launch("image/*") },
        launchAddCameraAsPage = { addCameraAsPageLauncher.launch(null) },
        launchPickPdfPages = { pickPdfPagesLauncher.launch(arrayOf("application/pdf")) },
        launchAddEntirePdf = { addEntirePdfLauncher.launch(arrayOf("application/pdf")) },
        launchFilePicker = { filePickerLauncher.launch(arrayOf("*/*")) },
        launchCamera = { cameraLauncher.launch(null) },
        launchStoragePermission = { perm -> storagePermissionLauncher.launch(perm) },
        launchMediaProjection = { intent -> mediaProjectionLauncher.launch(intent) },
        launchAudioPicker = { audioPickerLauncher.launch("audio/*") },
        launchMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
    )
}

internal fun readSystemClipboardImageUri(context: Context): Uri? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    for (i in 0 until clip.itemCount) {
        val uri = clip.getItemAt(i).uri ?: continue
        val mime = context.contentResolver.getType(uri).orEmpty()
        if (mime.startsWith("image/")) return uri
    }
    return null
}

internal fun readSystemClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

internal fun checkMediaImagesPermission(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

internal fun shareAudioFile(
    context: Context,
    viewModel: EditorViewModel,
    audio: AudioAttachment,
) {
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

internal fun openOtherNoteWithLockCheck(
    context: Context,
    viewModel: EditorViewModel,
    targetNoteId: String,
    title: String,
    onAllowed: () -> Unit,
) {
    if (!viewModel.isNoteLocked(targetNoteId)) {
        onAllowed()
        return
    }
    val activity = context as? FragmentActivity
    if (activity == null) {
        viewModel.showStatusMessage("Unlock this note from Library first")
        return
    }
    runCatching {
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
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
        val infoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock \"$title\"")
            .setSubtitle("Authenticate to open locked note")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            infoBuilder.setAllowedAuthenticators(authenticators)
        } else {
            @Suppress("DEPRECATION")
            infoBuilder.setDeviceCredentialAllowed(true)
        }
        prompt.authenticate(infoBuilder.build())
    }.onFailure {
        viewModel.showStatusMessage("Unlock this note from Library first")
    }
}
