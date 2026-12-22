package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Section 9: "About storage access" rationale dialog shown before requesting photo/media access.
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
        title = { Text("About storage access", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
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
            ) { Text("Allow") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not now", color = colors.textSecondary) }
        },
    )
}

private data class RecentImageThumb(
    val uri: Uri,
    val bitmap: Bitmap,
)

/**
 * Section 9: Insert Image Popover with a 3-column Recent Images grid, Photo Library shortcut,
 * and Take Photo camera option.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsertImagePopoverSheet(
    onDismiss: () -> Unit,
    onPickImageUri: (Uri) -> Unit,
    onOpenPhotoLibrary: () -> Unit,
    onTakePhoto: () -> Unit,
) {
    val context = LocalContext.current
    val colors = NoteinTheme.colors
    var recentImages by remember { mutableStateOf<List<RecentImageThumb>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        recentImages = withContext(Dispatchers.IO) { queryRecentImages(context, limit = 18) }
        loading = false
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Insert Image", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onDismiss(); onOpenPhotoLibrary() }) {
                        Icon(Icons.Default.PhotoLibrary, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo Library", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onDismiss(); onTakePhoto() },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    ) {
                        Icon(Icons.Default.CameraAlt, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Take Photo", fontSize = 12.sp)
                    }
                }
            }

            HorizontalDivider(color = colors.popoverDivider)
            Text("Recent Images", fontSize = 12.sp, color = colors.textSecondary)

            if (loading) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = colors.accentBlue)
                }
            } else if (recentImages.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "No recent images found. Tap Photo Library or Take Photo above.",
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
 * Section 11: Recognize Page ([T]) OCR Modal displaying extracted text with one-tap Copy, Share,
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = { Text("Recognize Page", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            if (loading) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = colors.accentBlue)
                    Text("Recognizing text on current page…", fontSize = 13.sp, color = colors.textSecondary)
                }
            } else if (recognizedText.isBlank()) {
                Text("No readable text was detected on the current page.", color = colors.textSecondary, fontSize = 13.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1A1A1E),
                        border = BorderStroke(1.dp, colors.pillBorder),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 300.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = recognizedText,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Recognized Page", recognizedText))
                                onCopied()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, recognizedText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(intent, "Share recognized text")) }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                    TextButton(
                        onClick = {
                            onInsertAsTextBox(recognizedText)
                            onDismiss()
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Insert as Text Box", color = colors.accentBlue)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = colors.textPrimary) }
        },
    )
}

/**
 * Section 12: Overlay Permission rationale dialog for Floating Screen Capture / Snipping Tool.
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
        title = { Text("Display over other apps", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                text = "Allow FossNotes to display over other apps to snip from anywhere on your screen, or snip the current document directly.",
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onOpenOverlaySettings,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
            ) { Text("Open Settings") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onSnipInAppNow) { Text("Snip Now", color = colors.accentBlue) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = colors.textSecondary) }
            }
        },
    )
}

/**
 * Section 12: Full-screen dimmed Screen Capture Crop Overlay with a bright cutout window,
 * 8 corner/edge resize handles, and Cancel / Confirm buttons.
 */
@Composable
fun ScreenCaptureCropOverlay(
    onCancel: () -> Unit,
    onConfirm: (normalizedRect: Rect) -> Unit,
) {
    val colors = NoteinTheme.colors
    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    // Normalized crop box [0..1]
    var left by remember { mutableFloatStateOf(0.12f) }
    var top by remember { mutableFloatStateOf(0.22f) }
    var right by remember { mutableFloatStateOf(0.88f) }
    var bottom by remember { mutableFloatStateOf(0.68f) }
    var activeHandle by remember { mutableIntStateOf(0) } // 0=none, 1=move, 2..9=8 handles

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val l = left * containerW
                        val t = top * containerH
                        val r = right * containerW
                        val b = bottom * containerH
                        val cx = (l + r) * 0.5f
                        val cy = (t + b) * 0.5f
                        val hitR = 46f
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
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val dx = dragAmount.x / containerW
                        val dy = dragAmount.y / containerH
                        val minSpan = 0.10f
                        when (activeHandle) {
                            1 -> {
                                val w = right - left
                                val h = bottom - top
                                val nl = (left + dx).coerceIn(0.02f, 0.98f - w)
                                val nt = (top + dy).coerceIn(0.04f, 0.94f - h)
                                left = nl; right = nl + w
                                top = nt; bottom = nt + h
                            }
                            2 -> { left = (left + dx).coerceIn(0.02f, right - minSpan); top = (top + dy).coerceIn(0.04f, bottom - minSpan) }
                            3 -> { top = (top + dy).coerceIn(0.04f, bottom - minSpan) }
                            4 -> { right = (right + dx).coerceIn(left + minSpan, 0.98f); top = (top + dy).coerceIn(0.04f, bottom - minSpan) }
                            5 -> { right = (right + dx).coerceIn(left + minSpan, 0.98f) }
                            6 -> { right = (right + dx).coerceIn(left + minSpan, 0.98f); bottom = (bottom + dy).coerceIn(top + minSpan, 0.94f) }
                            7 -> { bottom = (bottom + dy).coerceIn(top + minSpan, 0.94f) }
                            8 -> { left = (left + dx).coerceIn(0.02f, right - minSpan); bottom = (bottom + dy).coerceIn(top + minSpan, 0.94f) }
                            9 -> { left = (left + dx).coerceIn(0.02f, right - minSpan) }
                        }
                    },
                    onDragEnd = { activeHandle = 0 },
                )
            },
    ) {
        // Dimmed backdrop with bright cutout window & 8 handles
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            drawRect(Color.Black.copy(alpha = 0.62f))
            val l = left * size.width
            val t = top * size.height
            val r = right * size.width
            val b = bottom * size.height
            val rectSize = Size(max(1f, r - l), max(1f, b - t))
            // Punch bright transparent window
            drawRect(
                color = Color.Transparent,
                topLeft = Offset(l, t),
                size = rectSize,
                blendMode = BlendMode.Clear,
            )
            // Crisp white/blue crop border
            drawRect(
                color = Color(0xFF3E7BFA),
                topLeft = Offset(l, t),
                size = rectSize,
                style = Stroke(width = 4f),
            )
            // 8 circular handles
            val cx = (l + r) * 0.5f
            val cy = (t + b) * 0.5f
            val handles = listOf(
                Offset(l, t), Offset(cx, t), Offset(r, t), Offset(r, cy),
                Offset(r, b), Offset(cx, b), Offset(l, b), Offset(l, cy),
            )
            handles.forEach { h ->
                drawCircle(Color.White, radius = 11f, center = h)
                drawCircle(Color(0xFF3E7BFA), radius = 11f, center = h, style = Stroke(width = 3.5f))
            }
        }

        // Bottom Cancel / Confirm floating bar
        Surface(
            shape = CircleShape,
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel", color = colors.textPrimary)
                }
                Button(
                    onClick = { onConfirm(Rect(left, top, right, bottom)) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm")
                }
            }
        }
    }
}
