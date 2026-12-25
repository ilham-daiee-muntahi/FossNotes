package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * "About storage access" rationale dialog shown before requesting photo/media access.
 */
@Composable
fun StorageAccessRationaleDialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    val colors = NoteinTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = { Text(tr("About storage access"), color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                text = "FossNotes uses photo library access to display your recent images for quick insertion into notes and PDFs. You can also choose individual photos using the system picker.",
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
            ) { Text(tr("Allow")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Not now"), color = colors.textSecondary) }
        },
    )
}

private data class RecentImageThumb(
    val uri: Uri,
    val bitmap: Bitmap,
)

/**
 * Insert Image Popover with a permission-gated 3-column Recent Images grid,
 * Photo Library shortcut, Take Photo camera option, and Clipboard image paste.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsertImagePopoverSheet(
    hasMediaPermission: Boolean,
    hasClipboardImage: Boolean = false,
    onDismiss: () -> Unit,
    onPickImageUri: (Uri) -> Unit,
    onOpenPhotoLibrary: () -> Unit,
    onTakePhoto: () -> Unit,
    onPasteClipboardImage: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = NoteinTheme.colors
    var recentImages by remember { mutableStateOf<List<RecentImageThumb>>(emptyList()) }
    var loading by remember { mutableStateOf(hasMediaPermission) }

    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission) {
            loading = true
            recentImages = withContext(Dispatchers.IO) { queryRecentImages(context, limit = 18) }
            loading = false
        } else {
            loading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Insert Image"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onDismiss(); onOpenPhotoLibrary() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.PhotoLibrary, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(tr("Library"), fontSize = 12.sp, maxLines = 1)
                }
                Button(
                    onClick = { onDismiss(); onTakePhoto() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.CameraAlt, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(tr("Camera"), fontSize = 12.sp, maxLines = 1)
                }
                if (hasClipboardImage) {
                    OutlinedButton(
                        onClick = { onDismiss(); onPasteClipboardImage() },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Default.ContentPaste, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tr("Paste"), fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = colors.popoverDivider)
            Text(tr("Recent Images"), fontSize = 12.sp, color = colors.textSecondary)

            if (!hasMediaPermission) {
                Box(modifier = Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.Center) {
                    Text(
                        tr("Photo access wasn't granted. Tap Library or Camera above to insert images."),
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                }
            } else if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = colors.accentBlue)
                }
            } else if (recentImages.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                    Text(
                        tr("No recent images found. Tap Library or Camera above."),
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                ) {
                    items(recentImages, key = { it.uri.toString() }) { thumb ->
                        Image(
                            bitmap = thumb.bitmap.asImageBitmap(),
                            contentDescription = "Recent image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.pillBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    onPickImageUri(thumb.uri)
                                    onDismiss()
                                },
                        )
                    }
                }
            }
        }
    }
}

private fun queryRecentImages(context: Context, limit: Int): List<RecentImageThumb> {
    val result = ArrayList<RecentImageThumb>()
    val projection = arrayOf(MediaStore.Images.Media._ID)
    val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
    runCatching {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext() && result.size < limit) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }.getOrNull()
                if (bmp != null) result.add(RecentImageThumb(uri, bmp))
            }
        }
    }
    return result
}

/**
 * Recognize Page ([T]) OCR Modal displaying **editable** extracted text with Copy, Share,
 * and Insert as Text Box actions.
 */
@Composable
fun RecognizePageModal(
    loading: Boolean,
    recognizedText: String,
    onDismiss: () -> Unit,
    onCopied: () -> Unit,
    onInsertAsTextBox: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = NoteinTheme.colors
    var editableText by remember(recognizedText) { mutableStateOf(recognizedText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = { Text(tr("Recognize Page"), color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            if (loading) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = colors.accentBlue)
                    Text(tr("Recognizing handwriting & page text…"), fontSize = 13.sp, color = colors.textSecondary)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableText,
                        onValueChange = { editableText = it },
                        placeholder = { Text(tr("No text detected — you can type or edit here"), fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Recognized Page", editableText))
                                onCopied()
                            },
                            enabled = editableText.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Copy"))
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, editableText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Share recognized text")) }
                            },
                            enabled = editableText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Share"))
                        }
                    }
                    TextButton(
                        onClick = {
                            if (editableText.isNotBlank()) onInsertAsTextBox(editableText)
                            onDismiss()
                        },
                        enabled = editableText.isNotBlank(),
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(tr("Insert as Text Box"), color = colors.accentBlue)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Done"), color = colors.textPrimary) }
        },
    )
}

/**
 * Full-screen Image Cropper supporting BOTH Rectangular (8-handle + aspect presets)
 * AND Freehand Lasso transparent PNG cutouts with Cancel / Reset / Confirm controls.
 */
@Composable
fun ImageCropModal(
    imageFilePath: String,
    onCancel: () -> Unit,
    onConfirmCropped: (Bitmap) -> Unit,
) {
    val colors = NoteinTheme.colors
    var sourceBitmap by remember(imageFilePath) { mutableStateOf<Bitmap?>(null) }
    var isLassoMode by remember { mutableStateOf(false) }

    // Normalized crop box [0..1] in image coordinate space
    var cropLeft by remember { mutableFloatStateOf(0.08f) }
    var cropTop by remember { mutableFloatStateOf(0.08f) }
    var cropRight by remember { mutableFloatStateOf(0.92f) }
    var cropBottom by remember { mutableFloatStateOf(0.92f) }
    var activeHandle by remember { mutableIntStateOf(0) }

    // Freehand lasso points in normalized image coordinates [0..1]
    val lassoNormPoints = remember { mutableStateListOf<Offset>() }

    // Measured display rect of the fitted image inside the stage Box
    var stageW by remember { mutableFloatStateOf(1f) }
    var stageH by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(imageFilePath) {
        sourceBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(imageFilePath)
                if (!f.exists()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(imageFilePath, bounds)
                var sample = 1
                val maxSide = max(bounds.outWidth, bounds.outHeight)
                while (maxSide / sample > 2048) sample *= 2
                BitmapFactory.decodeFile(imageFilePath, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }

    fun computeImageRect(bmp: Bitmap): Rect {
        val pad = 32f
        val availW = (stageW - pad * 2f).coerceAtLeast(1f)
        val availH = (stageH - pad * 2f).coerceAtLeast(1f)
        val scale = min(availW / bmp.width.coerceAtLeast(1), availH / bmp.height.coerceAtLeast(1))
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val dx = (stageW - drawW) * 0.5f
        val dy = (stageH - drawH) * 0.5f
        return Rect(dx, dy, dx + drawW, dy + drawH)
    }

    fun applyAspectRatioPreset(ratio: Float) {
        val bmp = sourceBitmap ?: return
        val imgAspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
        // Normalized width/height ratio so physical cropped aspect == ratio
        var nw = 0.84f
        var nh = nw * (imgAspect / ratio)
        if (nh > 0.84f) {
            nh = 0.84f
            nw = nh * (ratio / imgAspect)
        }
        nw = nw.coerceIn(0.15f, 0.96f)
        nh = nh.coerceIn(0.15f, 0.96f)
        cropLeft = (1f - nw) * 0.5f
        cropRight = cropLeft + nw
        cropTop = (1f - nh) * 0.5f
        cropBottom = cropTop + nh
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF5111216)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top Mode Bar: Rectangle vs Freehand Lasso + Aspect Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Crop Image"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isLassoMode,
                        onClick = { isLassoMode = false },
                        leadingIcon = { Icon(Icons.Default.Crop, null, Modifier.size(16.dp)) },
                        label = { Text(tr("Rectangle"), fontSize = 12.sp) },
                    )
                    FilterChip(
                        selected = isLassoMode,
                        onClick = { isLassoMode = true },
                        leadingIcon = { Icon(Icons.Default.Gesture, null, Modifier.size(16.dp)) },
                        label = { Text(tr("Freehand"), fontSize = 12.sp) },
                    )
                }
            }

            if (!isLassoMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Free" to null, "1:1" to 1f, "4:3" to 4f / 3f, "16:9" to 16f / 9f).forEach { (label, ratio) ->
                        Surface(
                            onClick = {
                                if (ratio == null) {
                                    cropLeft = 0.08f; cropTop = 0.08f; cropRight = 0.92f; cropBottom = 0.92f
                                } else {
                                    applyAspectRatioPreset(ratio)
                                }
                            },
                            shape = CircleShape,
                            color = Color(0xFF282A30),
                            border = BorderStroke(1.dp, Color(0xFF42454F)),
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = tr("Draw a closed loop around the subject to cut it out cleanly"),
                    fontSize = 12.sp,
                    color = Color(0xFFB0B5C0),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Image Crop Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged {
                        stageW = it.width.toFloat().coerceAtLeast(1f)
                        stageH = it.height.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(sourceBitmap, isLassoMode) {
                        val bmp = sourceBitmap ?: return@pointerInput
                        detectDragGestures(
                            onDragStart = { pos ->
                                val imgRect = computeImageRect(bmp)
                                if (isLassoMode) {
                                    lassoNormPoints.clear()
                                    val nx = ((pos.x - imgRect.left) / imgRect.width).coerceIn(0f, 1f)
                                    val ny = ((pos.y - imgRect.top) / imgRect.height).coerceIn(0f, 1f)
                                    lassoNormPoints.add(Offset(nx, ny))
                                } else {
                                    val l = imgRect.left + cropLeft * imgRect.width
                                    val t = imgRect.top + cropTop * imgRect.height
                                    val r = imgRect.left + cropRight * imgRect.width
                                    val b = imgRect.top + cropBottom * imgRect.height
                                    val cx = (l + r) * 0.5f
                                    val cy = (t + b) * 0.5f
                                    val hitR = 48f
                                    val handles = listOf(
                                        Offset(l, t), Offset(cx, t), Offset(r, t), Offset(r, cy),
                                        Offset(r, b), Offset(cx, b), Offset(l, b), Offset(l, cy),
                                    )
                                    activeHandle = 0
                                    handles.forEachIndexed { idx, h ->
                                        if (hypot((pos.x - h.x).toDouble(), (pos.y - h.y).toDouble()) <= hitR) {
                                            activeHandle = idx + 2
                                        }
                                    }
                                    if (activeHandle == 0 && pos.x in l..r && pos.y in t..b) {
                                        activeHandle = 1
                                    }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val imgRect = computeImageRect(bmp)
                                if (isLassoMode) {
                                    val nx = ((change.position.x - imgRect.left) / imgRect.width).coerceIn(0f, 1f)
                                    val ny = ((change.position.y - imgRect.top) / imgRect.height).coerceIn(0f, 1f)
                                    val prev = lassoNormPoints.lastOrNull()
                                    if (prev == null || hypot((nx - prev.x).toDouble(), (ny - prev.y).toDouble()) > 0.008) {
                                        lassoNormPoints.add(Offset(nx, ny))
                                    }
                                } else {
                                    val dx = dragAmount.x / imgRect.width.coerceAtLeast(1f)
                                    val dy = dragAmount.y / imgRect.height.coerceAtLeast(1f)
                                    val minSpan = 0.08f
                                    when (activeHandle) {
                                        1 -> {
                                            val w = cropRight - cropLeft
                                            val h = cropBottom - cropTop
                                            val nl = (cropLeft + dx).coerceIn(0f, 1f - w)
                                            val nt = (cropTop + dy).coerceIn(0f, 1f - h)
                                            cropLeft = nl; cropRight = nl + w
                                            cropTop = nt; cropBottom = nt + h
                                        }
                                        2 -> { cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan); cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan) }
                                        3 -> { cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan) }
                                        4 -> { cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f); cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan) }
                                        5 -> { cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f) }
                                        6 -> { cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f); cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f) }
                                        7 -> { cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f) }
                                        8 -> { cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan); cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f) }
                                        9 -> { cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan) }
                                    }
                                }
                            },
                            onDragEnd = { activeHandle = 0 },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val bmp = sourceBitmap
                if (bmp == null) {
                    CircularProgressIndicator(color = colors.accentBlue)
                } else {
                    val imgRect = computeImageRect(bmp)
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Image to crop",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                    )
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                    ) {
                        drawRect(Color.Black.copy(alpha = 0.58f))
                        if (!isLassoMode) {
                            val l = imgRect.left + cropLeft * imgRect.width
                            val t = imgRect.top + cropTop * imgRect.height
                            val r = imgRect.left + cropRight * imgRect.width
                            val b = imgRect.top + cropBottom * imgRect.height
                            val sz = Size(max(1f, r - l), max(1f, b - t))
                            drawRect(Color.Transparent, topLeft = Offset(l, t), size = sz, blendMode = BlendMode.Clear)
                            drawRect(Color(0xFF3E7BFA), topLeft = Offset(l, t), size = sz, style = Stroke(width = 4f))
                            // Rule-of-thirds guides
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(l + sz.width / 3f, t), Offset(l + sz.width / 3f, b), 1.5f)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(l + sz.width * 2f / 3f, t), Offset(l + sz.width * 2f / 3f, b), 1.5f)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + sz.height / 3f), Offset(r, t + sz.height / 3f), 1.5f)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(l, t + sz.height * 2f / 3f), Offset(r, t + sz.height * 2f / 3f), 1.5f)

                            val cx = (l + r) * 0.5f
                            val cy = (t + b) * 0.5f
                            listOf(
                                Offset(l, t), Offset(cx, t), Offset(r, t), Offset(r, cy),
                                Offset(r, b), Offset(cx, b), Offset(l, b), Offset(l, cy),
                            ).forEach { h ->
                                drawCircle(Color.White, radius = 11f, center = h)
                                drawCircle(Color(0xFF3E7BFA), radius = 11f, center = h, style = Stroke(width = 3.5f))
                            }
                        } else if (lassoNormPoints.size >= 3) {
                            val path = Path().apply {
                                val first = lassoNormPoints[0]
                                moveTo(imgRect.left + first.x * imgRect.width, imgRect.top + first.y * imgRect.height)
                                for (i in 1 until lassoNormPoints.size) {
                                    val p = lassoNormPoints[i]
                                    lineTo(imgRect.left + p.x * imgRect.width, imgRect.top + p.y * imgRect.height)
                                }
                                close()
                            }
                            drawPath(path, Color.Transparent, blendMode = BlendMode.Clear)
                            drawPath(
                                path,
                                color = Color(0xFF3E7BFA),
                                style = Stroke(width = 4.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f))),
                            )
                        } else {
                            // Show entire image un-dimmed until user starts drawing lasso loop
                            drawRect(
                                Color.Transparent,
                                topLeft = Offset(imgRect.left, imgRect.top),
                                size = Size(imgRect.width, imgRect.height),
                                blendMode = BlendMode.Clear,
                            )
                        }
                    }
                }
            }

            // Bottom Cancel / Reset / Confirm Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Cancel"), color = Color.White)
                }
                TextButton(
                    onClick = {
                        cropLeft = 0.08f; cropTop = 0.08f; cropRight = 0.92f; cropBottom = 0.92f
                        lassoNormPoints.clear()
                    },
                ) {
                    Icon(Icons.Default.Refresh, null, tint = Color(0xFFB0B5C0), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Reset"), color = Color(0xFFB0B5C0))
                }
                Button(
                    onClick = {
                        val bmp = sourceBitmap ?: return@Button
                        val out = if (isLassoMode && lassoNormPoints.size >= 3) {
                            cropBitmapWithLasso(bmp, lassoNormPoints.toList())
                        } else {
                            cropBitmapWithNormRect(bmp, Rect(cropLeft, cropTop, cropRight, cropBottom))
                        }
                        if (out != null) onConfirmCropped(out)
                    },
                    enabled = sourceBitmap != null && (!isLassoMode || lassoNormPoints.size >= 3),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Confirm"))
                }
            }
        }
    }
}

/**
 * In-Canvas Region Screenshot/Capture Overlay (mounted directly over the canvas Box so coordinates
 * match captureCurrentViewportBitmap() 1:1 with zero vertical offset).
 * Supports both Rectangle (8 handles) and Freehand Lasso transparent cutout, plus instant actions:
 * Insert onto Page, Copy, Save as Sticker, Save to Album, or switch to Over Other Apps capture.
 */
@Composable
fun InCanvasRegionCaptureOverlay(
    onCaptureRect: (Rect) -> Bitmap?,
    onCaptureLasso: (List<Offset>) -> Bitmap?,
    onInsertOntoPage: (Bitmap) -> Unit,
    onCopyToClipboard: (Bitmap) -> Unit,
    onSaveAsSticker: (Bitmap) -> Unit,
    onSaveToAlbum: (Bitmap) -> Unit,
    onRequestOverOtherApps: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var isLassoMode by remember { mutableStateOf(false) }
    var capturedPreview by remember { mutableStateOf<Bitmap?>(null) }

    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    var left by remember { mutableFloatStateOf(0.12f) }
    var top by remember { mutableFloatStateOf(0.18f) }
    var right by remember { mutableFloatStateOf(0.88f) }
    var bottom by remember { mutableFloatStateOf(0.68f) }
    var activeHandle by remember { mutableIntStateOf(0) }
    val lassoNormPoints = remember { mutableStateListOf<Offset>() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(isLassoMode, capturedPreview) {
                if (capturedPreview != null) return@pointerInput
                detectDragGestures(
                    onDragStart = { pos ->
                        if (isLassoMode) {
                            lassoNormPoints.clear()
                            lassoNormPoints.add(Offset((pos.x / containerW).coerceIn(0f, 1f), (pos.y / containerH).coerceIn(0f, 1f)))
                        } else {
                            val l = left * containerW
                            val t = top * containerH
                            val r = right * containerW
                            val b = bottom * containerH
                            val cx = (l + r) * 0.5f
                            val cy = (t + b) * 0.5f
                            val hitR = 48f
                            val handles = listOf(
                                Offset(l, t), Offset(cx, t), Offset(r, t), Offset(r, cy),
                                Offset(r, b), Offset(cx, b), Offset(l, b), Offset(l, cy),
                            )
                            activeHandle = 0
                            handles.forEachIndexed { idx, h ->
                                if (hypot((pos.x - h.x).toDouble(), (pos.y - h.y).toDouble()) <= hitR) {
                                    activeHandle = idx + 2
                                }
                            }
                            if (activeHandle == 0 && pos.x in l..r && pos.y in t..b) {
                                activeHandle = 1
                            }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (isLassoMode) {
                            val nx = (change.position.x / containerW).coerceIn(0f, 1f)
                            val ny = (change.position.y / containerH).coerceIn(0f, 1f)
                            val prev = lassoNormPoints.lastOrNull()
                            if (prev == null || hypot((nx - prev.x).toDouble(), (ny - prev.y).toDouble()) > 0.008) {
                                lassoNormPoints.add(Offset(nx, ny))
                            }
                        } else {
                            val dx = dragAmount.x / containerW
                            val dy = dragAmount.y / containerH
                            val minSpan = 0.08f
                            when (activeHandle) {
                                1 -> {
                                    val w = right - left
                                    val h = bottom - top
                                    val nl = (left + dx).coerceIn(0.01f, 0.99f - w)
                                    val nt = (top + dy).coerceIn(0.01f, 0.99f - h)
                                    left = nl; right = nl + w
                                    top = nt; bottom = nt + h
                                }
                                2 -> { left = (left + dx).coerceIn(0.01f, right - minSpan); top = (top + dy).coerceIn(0.01f, bottom - minSpan) }
                                3 -> { top = (top + dy).coerceIn(0.01f, bottom - minSpan) }
                                4 -> { right = (right + dx).coerceIn(left + minSpan, 0.99f); top = (top + dy).coerceIn(0.01f, bottom - minSpan) }
                                5 -> { right = (right + dx).coerceIn(left + minSpan, 0.99f) }
                                6 -> { right = (right + dx).coerceIn(left + minSpan, 0.99f); bottom = (bottom + dy).coerceIn(top + minSpan, 0.99f) }
                                7 -> { bottom = (bottom + dy).coerceIn(top + minSpan, 0.99f) }
                                8 -> { left = (left + dx).coerceIn(0.01f, right - minSpan); bottom = (bottom + dy).coerceIn(top + minSpan, 0.99f) }
                                9 -> { left = (left + dx).coerceIn(0.01f, right - minSpan) }
                            }
                        }
                    },
                    onDragEnd = { activeHandle = 0 },
                )
            },
    ) {
        val preview = capturedPreview
        if (preview == null) {
            // Selection cutout canvas
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            ) {
                drawRect(Color.Black.copy(alpha = 0.56f))
                if (!isLassoMode) {
                    val l = left * size.width
                    val t = top * size.height
                    val r = right * size.width
                    val b = bottom * size.height
                    val sz = Size(max(1f, r - l), max(1f, b - t))
                    drawRect(Color.Transparent, topLeft = Offset(l, t), size = sz, blendMode = BlendMode.Clear)
                    drawRect(Color(0xFF3E7BFA), topLeft = Offset(l, t), size = sz, style = Stroke(width = 4f))
                    val cx = (l + r) * 0.5f
                    val cy = (t + b) * 0.5f
                    listOf(
                        Offset(l, t), Offset(cx, t), Offset(r, t), Offset(r, cy),
                        Offset(r, b), Offset(cx, b), Offset(l, b), Offset(l, cy),
                    ).forEach { h ->
                        drawCircle(Color.White, radius = 11f, center = h)
                        drawCircle(Color(0xFF3E7BFA), radius = 11f, center = h, style = Stroke(width = 3.5f))
                    }
                } else if (lassoNormPoints.size >= 3) {
                    val path = Path().apply {
                        moveTo(lassoNormPoints[0].x * size.width, lassoNormPoints[0].y * size.height)
                        for (i in 1 until lassoNormPoints.size) {
                            lineTo(lassoNormPoints[i].x * size.width, lassoNormPoints[i].y * size.height)
                        }
                        close()
                    }
                    drawPath(path, Color.Transparent, blendMode = BlendMode.Clear)
                    drawPath(
                        path,
                        color = Color(0xFF3E7BFA),
                        style = Stroke(width = 4.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f))),
                    )
                }
            }

            // Top Mode Switcher: Rect | Lasso | Over Other Apps
            Surface(
                shape = CircleShape,
                color = colors.surfacePopover.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { isLassoMode = false }) {
                        Text(
                            tr("Rect"),
                            fontSize = 12.sp,
                            fontWeight = if (!isLassoMode) FontWeight.Bold else FontWeight.Normal,
                            color = if (!isLassoMode) colors.accentBlue else colors.textSecondary,
                        )
                    }
                    TextButton(onClick = { isLassoMode = true }) {
                        Text(
                            tr("Freehand"),
                            fontSize = 12.sp,
                            fontWeight = if (isLassoMode) FontWeight.Bold else FontWeight.Normal,
                            color = if (isLassoMode) colors.accentBlue else colors.textSecondary,
                        )
                    }
                    TextButton(onClick = onRequestOverOtherApps) {
                        Text(tr("Other Apps"), fontSize = 11.sp, color = colors.textMuted)
                    }
                }
            }

            // Bottom Cancel / Confirm Bar
            Surface(
                shape = CircleShape,
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Default.Close, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Cancel"), color = colors.textPrimary)
                    }
                    Button(
                        onClick = {
                            val bmp = if (isLassoMode && lassoNormPoints.size >= 3) {
                                onCaptureLasso(lassoNormPoints.toList())
                            } else {
                                onCaptureRect(Rect(left, top, right, bottom))
                            }
                            if (bmp != null) capturedPreview = bmp else onCancel()
                        },
                        enabled = !isLassoMode || lassoNormPoints.size >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Capture"))
                    }
                }
            }
        } else {
            // Captured Preview + Destination Action Bar
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1E2026),
                        border = BorderStroke(1.5.dp, colors.accentBlue),
                        shadowElevation = 12.dp,
                    ) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Captured region",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .padding(8.dp)
                                .heightIn(max = 320.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surfacePopover,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        shadowElevation = 10.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onInsertOntoPage(preview); onCancel() },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                                ) { Text(tr("Insert onto Page"), fontSize = 12.sp) }
                                OutlinedButton(onClick = { onCopyToClipboard(preview); onCancel() }) {
                                    Text(tr("Copy"), fontSize = 12.sp, color = colors.textPrimary)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onSaveAsSticker(preview); onCancel() }) {
                                    Text(tr("Save as Sticker"), fontSize = 12.sp, color = colors.accentBlue)
                                }
                                OutlinedButton(onClick = { onSaveToAlbum(preview); onCancel() }) {
                                    Text(tr("Save to Album"), fontSize = 12.sp, color = colors.textPrimary)
                                }
                                TextButton(onClick = {
                                    if (!preview.isRecycled) preview.recycle()
                                    capturedPreview = null
                                    onCancel()
                                }) {
                                    Text(tr("Cancel"), fontSize = 12.sp, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Overlay Permission rationale dialog (optional, only if user taps "Other Apps" during capture).
 */
@Composable
fun OverlayPermissionRationaleDialog(
    onDismiss: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onSnipInAppNow: () -> Unit,
) {
    val colors = NoteinTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = { Text(tr("Capture over other apps"), color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                text = tr("Allow FossNotes to display over other apps to snip from outside the document, or continue snipping right on this page."),
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onOpenOverlaySettings,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
            ) { Text(tr("Open Settings")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSnipInAppNow) { Text(tr("Snip In-App"), color = colors.accentBlue) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel"), color = colors.textSecondary) }
            }
        },
    )
}

/**
 * 3-Way File Import Choice Dialog after picking a file inside an open note.
 */
@Composable
fun FileImportChoiceDialog(
    fileName: String,
    isPdf: Boolean,
    pdfPageCount: Int,
    onDismiss: () -> Unit,
    onImportPdfPages: () -> Unit,
    onInsertFileCard: () -> Unit,
    onOpenAsNewNote: () -> Unit,
) {
    val colors = NoteinTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = { Text("Import \"$fileName\"", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPdf && pdfPageCount > 0) {
                        "PDF with $pdfPageCount pages detected. Choose how to bring it in:"
                    } else {
                        "Choose how to add this file:"
                    },
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                )
                if (isPdf) {
                    Button(
                        onClick = onImportPdfPages,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Import PDF Pages into This Note"))
                    }
                    OutlinedButton(
                        onClick = onOpenAsNewNote,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("Open as a New Note"), color = colors.textPrimary)
                    }
                }
                OutlinedButton(
                    onClick = onInsertFileCard,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(tr("Insert as Clickable File Card"), color = colors.textPrimary)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel"), color = colors.textSecondary) }
        },
    )
}

fun cropBitmapWithNormRect(source: Bitmap, norm: Rect): Bitmap? {
    if (source.isRecycled) return null
    val l = (norm.left * source.width).toInt().coerceIn(0, (source.width - 1).coerceAtLeast(0))
    val t = (norm.top * source.height).toInt().coerceIn(0, (source.height - 1).coerceAtLeast(0))
    val w = (norm.width * source.width).toInt().coerceIn(1, (source.width - l).coerceAtLeast(1))
    val h = (norm.height * source.height).toInt().coerceIn(1, (source.height - t).coerceAtLeast(1))
    return runCatching { Bitmap.createBitmap(source, l, t, w, h) }.getOrNull()
}

fun cropBitmapWithLasso(source: Bitmap, normPoints: List<Offset>): Bitmap? {
    if (source.isRecycled || normPoints.size < 3) return null
    var minX = source.width.toFloat()
    var minY = source.height.toFloat()
    var maxX = 0f
    var maxY = 0f
    val pxPts = normPoints.map { p ->
        val x = (p.x * source.width).coerceIn(0f, source.width.toFloat())
        val y = (p.y * source.height).coerceIn(0f, source.height.toFloat())
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        Offset(x, y)
    }
    val outW = (maxX - minX).toInt().coerceAtLeast(2)
    val outH = (maxY - minY).toInt().coerceAtLeast(2)
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    val path = AndroidPath().apply {
        moveTo(pxPts[0].x - minX, pxPts[0].y - minY)
        for (i in 1 until pxPts.size) {
            lineTo(pxPts[i].x - minX, pxPts[i].y - minY)
        }
        close()
    }
    val maskPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = AndroidPaint.Style.FILL
    }
    canvas.drawPath(path, maskPaint)
    val srcPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    }
    canvas.drawBitmap(source, -minX, -minY, srcPaint)
    return out
}
