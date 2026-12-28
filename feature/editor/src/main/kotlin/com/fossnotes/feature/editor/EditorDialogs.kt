package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.AiChatMessage
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.ExportFormat
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.PageClipboardStore
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Rich Text Box Editor with formatting controls (font, size, line spacing, B/I/U, align, color)
 * AND built-in Handwriting-to-Text input pad powered by on-device ML Kit OCR.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextBoxEditorDialog(
    initial: TextBoxItem,
    isExisting: Boolean,
    onDismiss: () -> Unit,
    onSave: (TextBoxItem) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var text by remember(initial.id) { mutableStateOf(initial.text) }
    var fontFamily by remember(initial.id) { mutableStateOf(initial.fontFamily) }
    var fontSize by remember(initial.id) { mutableFloatStateOf(initial.fontSizeSp) }
    var lineSpacing by remember(initial.id) { mutableFloatStateOf(initial.lineSpacingMult) }
    var isBold by remember(initial.id) { mutableStateOf(initial.isBold) }
    var isItalic by remember(initial.id) { mutableStateOf(initial.isItalic) }
    var isUnderline by remember(initial.id) { mutableStateOf(initial.isUnderline) }
    var alignment by remember(initial.id) { mutableStateOf(initial.alignment) }
    var textColor by remember(initial.id) { mutableIntStateOf(initial.textColorArgb) }
    var showHandwritingPad by remember(initial.id) { mutableStateOf(false) }
    val hwStrokes = remember(initial.id) { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember(initial.id) { mutableStateOf<List<Offset>>(emptyList()) }
    var recognizing by remember(initial.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isExisting) "Edit Text Box" else "Insert Text Box") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(tr("Text content")) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Toggle Handwriting-to-Text Pad
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Handwriting Input"), style = MaterialTheme.typography.labelLarge)
                    Switch(checked = showHandwritingPad, onCheckedChange = { showHandwritingPad = it })
                }

                if (showHandwritingPad) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF7F9FC))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset -> currentStroke = listOf(offset) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentStroke = currentStroke + change.position
                                    },
                                    onDragEnd = {
                                        if (currentStroke.size > 1) hwStrokes.add(currentStroke)
                                        currentStroke = emptyList()
                                    },
                                    onDragCancel = {
                                        currentStroke = emptyList()
                                    },
                                )
                            },
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val all = hwStrokes + listOf(currentStroke)
                            for (pts in all) {
                                if (pts.size < 2) continue
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                                }
                                drawPath(path, color = Color(0xFF1A1C1E), style = Stroke(width = 6f, cap = StrokeCap.Round))
                            }
                        }
                        if (hwStrokes.isEmpty() && currentStroke.isEmpty()) {
                            Text(
                                tr("Write here with stylus or finger…"),
                                color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { hwStrokes.clear() }) { Text(tr("Clear Pad")) }
                        Button(
                            enabled = !recognizing && hwStrokes.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    recognizing = true
                                    val bmp = renderHandwritingStrokesToBitmap(hwStrokes.toList(), 900, 300)
                                    val recognized = PageOcrService.recognizeBitmap(bmp)
                                    bmp.recycle()
                                    if (recognized.isNotBlank()) {
                                        text = if (text.isBlank()) recognized else "$text $recognized"
                                        hwStrokes.clear()
                                    }
                                    recognizing = false
                                }
                            },
                        ) {
                            Text(if (recognizing) "Recognizing…" else "Convert to Text")
                        }
                    }
                }

                // Font family
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("sans-serif" to "Sans", "serif" to "Serif", "monospace" to "Mono").forEach { (fam, label) ->
                        FilterChip(selected = fontFamily == fam, onClick = { fontFamily = fam }, label = { Text(tr(label)) })
                    }
                    com.fossnotes.engine.canvas.BundledFontRegistry.bundledFamilies.forEach { (fam, label) ->
                        FilterChip(selected = fontFamily == fam, onClick = { fontFamily = fam }, label = { Text(tr(label)) })
                    }
                }

                // Style & Alignment icons
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = isBold, onClick = { isBold = !isBold }, label = { Icon(Icons.Default.FormatBold, "Bold", Modifier.size(18.dp)) })
                    FilterChip(selected = isItalic, onClick = { isItalic = !isItalic }, label = { Icon(Icons.Default.FormatItalic, "Italic", Modifier.size(18.dp)) })
                    FilterChip(selected = isUnderline, onClick = { isUnderline = !isUnderline }, label = { Icon(Icons.Default.FormatUnderlined, "Underline", Modifier.size(18.dp)) })
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = { alignment = TextAlignment.START }) {
                        Icon(Icons.Default.FormatAlignLeft, "Left", tint = if (alignment == TextAlignment.START) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { alignment = TextAlignment.CENTER }) {
                        Icon(Icons.Default.FormatAlignCenter, "Center", tint = if (alignment == TextAlignment.CENTER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { alignment = TextAlignment.END }) {
                        Icon(Icons.Default.FormatAlignRight, "Right", tint = if (alignment == TextAlignment.END) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Text("Font Size: ${fontSize.toInt()} sp", style = MaterialTheme.typography.labelMedium)
                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 12f..42f)

                Text("Line Spacing: ${String.format("%.2f", lineSpacing)}×", style = MaterialTheme.typography.labelMedium)
                Slider(value = lineSpacing, onValueChange = { lineSpacing = it }, valueRange = 1.0f..2.2f)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InkColorPalette.PEN_COLORS.take(7).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(if (c == textColor) 2.5.dp else 1.dp, if (c == textColor) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { textColor = c },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    initial.copy(
                        text = text.ifBlank { "Text" },
                        fontFamily = fontFamily,
                        fontSizeSp = fontSize,
                        lineSpacingMult = lineSpacing,
                        isBold = isBold,
                        isItalic = isItalic,
                        isUnderline = isUnderline,
                        alignment = alignment,
                        textColorArgb = textColor,
                        modifiedAt = System.currentTimeMillis(),
                    ),
                )
            }) { Text(tr("Save")) }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        },
    )
}

private fun renderHandwritingStrokesToBitmap(strokes: List<List<Offset>>, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.drawColor(AndroidColor.WHITE)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        strokeWidth = 7f
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
    }
    val maxX = strokes.flatten().maxOfOrNull { it.x }?.coerceAtLeast(1f) ?: 1f
    val maxY = strokes.flatten().maxOfOrNull { it.y }?.coerceAtLeast(1f) ?: 1f
    val sx = (w * 0.85f) / maxX
    val sy = (h * 0.80f) / maxY
    val scale = minOf(sx, sy).coerceIn(0.4f, 3.0f)
    for (pts in strokes) {
        for (i in 0 until pts.size - 1) {
            c.drawLine(
                pts[i].x * scale + 24f,
                pts[i].y * scale + 24f,
                pts[i + 1].x * scale + 24f,
                pts[i + 1].y * scale + 24f,
                paint,
            )
        }
    }
    return bmp
}

/**
 * Interactive visual row × column grid selector for inserting customizable tables.
 */
@Composable
fun TableGridPickerDialog(
    onDismiss: () -> Unit,
    onInsert: (rows: Int, cols: Int) -> Unit,
) {
    var selectedRows by remember { mutableIntStateOf(3) }
    var selectedCols by remember { mutableIntStateOf(3) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Table ($selectedRows × $selectedCols)") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Tap a cell to choose rows and columns:"), style = MaterialTheme.typography.bodySmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 1..6) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 1..6) {
                                val active = r <= selectedRows && c <= selectedCols
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            1.dp,
                                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(6.dp),
                                        )
                                        .clickable {
                                            selectedRows = r
                                            selectedCols = c
                                        },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onInsert(selectedRows, selectedCols) }) { Text("Insert $selectedRows×$selectedCols Table") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
fun TableCellEditorDialog(
    table: TableItem,
    onDismiss: () -> Unit,
    onSave: (TableItem) -> Unit,
    onDelete: () -> Unit,
) {
    var cells by remember(table.id) {
        mutableStateOf(
            List(table.rows) { r ->
                List(table.cols) { c -> table.cells.getOrNull(r)?.getOrNull(c).orEmpty() }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Table (${cells.size}×${cells.firstOrNull()?.size ?: 0})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                cells.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEachIndexed { c, value ->
                            OutlinedTextField(
                                value = value,
                                onValueChange = { next ->
                                    cells = cells.mapIndexed { ri, rList ->
                                        if (ri != r) rList else rList.mapIndexed { ci, old -> if (ci == c) next else old }
                                    }
                                },
                                singleLine = true,
                                placeholder = { Text(if (r == 0) "H${c + 1}" else "R${r}C${c + 1}") },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cols = cells.firstOrNull()?.size ?: 2
                        cells = cells + listOf(List(cols) { "" })
                    }) { Text(tr("+ Row")) }
                    OutlinedButton(onClick = {
                        cells = cells.map { it + "" }
                    }) { Text(tr("+ Col")) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rCount = cells.size
                val cCount = cells.firstOrNull()?.size ?: 1
                onSave(table.copy(rows = rCount, cols = cCount, cells = cells, height = (rCount * 76f).coerceAtLeast(180f)))
            }) { Text(tr("Save")) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StickerPickerDialog(
    customStickers: List<com.fossnotes.core.model.CustomSticker> = emptyList(),
    onDismiss: () -> Unit,
    onPick: (String) -> Unit = {},
    onPickCustomSticker: (com.fossnotes.core.model.CustomSticker) -> Unit = {},
    onRenameCustomSticker: (com.fossnotes.core.model.CustomSticker, String) -> Unit = { _, _ -> },
    onDeleteCustomSticker: (com.fossnotes.core.model.CustomSticker) -> Unit = {},
) {
    val colors = NoteinTheme.colors
    var managingSticker by remember { mutableStateOf<com.fossnotes.core.model.CustomSticker?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = { Text(tr("My Stickers") + " (${customStickers.size})", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (customStickers.isEmpty()) {
                    Text(
                        text = tr("No custom stickers yet. Crop an image, select ink with Lasso, or capture a region and choose \"Save as Sticker\"."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            tr("Tap to insert · Long-press to rename or delete"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            customStickers.forEach { sticker ->
                                var bmp by remember(sticker.filePath) { mutableStateOf<Bitmap?>(null) }
                                LaunchedEffect(sticker.filePath) {
                                    bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching {
                                            val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                                            android.graphics.BitmapFactory.decodeFile(sticker.filePath, opts)
                                        }.getOrNull()
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(68.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.surfaceBar,
                                        border = BorderStroke(1.dp, colors.pillBorder),
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .combinedClickable(
                                                onClick = { onPickCustomSticker(sticker) },
                                                onLongClick = { managingSticker = sticker },
                                            ),
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                                            val img = bmp
                                            if (img != null) {
                                                Image(
                                                    bitmap = img.asImageBitmap(),
                                                    contentDescription = sticker.name,
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                                    modifier = Modifier.size(56.dp),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = com.fossnotes.core.designsystem.LucideIcons.Sticker,
                                                    contentDescription = sticker.name,
                                                    tint = colors.textSecondary,
                                                    modifier = Modifier.size(24.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = sticker.name,
                                        fontSize = 10.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )

    managingSticker?.let { sticker ->
        var newName by remember(sticker.id) { mutableStateOf(sticker.name) }
        AlertDialog(
            onDismissRequest = { managingSticker = null },
            title = { Text(tr("Manage Sticker")) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(tr("Sticker name")) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameCustomSticker(sticker, newName)
                    managingSticker = null
                }) { Text(tr("Save")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteCustomSticker(sticker)
                        managingSticker = null
                    }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { managingSticker = null }) { Text(tr("Cancel")) }
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportDialog(
    pageCount: Int,
    currentPageIndex: Int,
    initialScope: ExportScope = ExportScope.ALL_PAGES,
    initialSelectedPages: Set<Int> = setOf(currentPageIndex),
    onDismiss: () -> Unit,
    onExport: (ExportOptions) -> Unit,
) {
    var scope by remember(initialScope, initialSelectedPages) { mutableStateOf(initialScope) }
    var selectedPages by remember(initialScope, initialSelectedPages) { mutableStateOf(initialSelectedPages) }
    var format by remember { mutableStateOf(ExportFormat.STANDARD_PDF) }
    var withBackground by remember { mutableStateOf(true) }
    var withOutline by remember { mutableStateOf(true) }
    var withElements by remember { mutableStateOf(true) }
    var includeMargins by remember { mutableStateOf(true) }
    var watermarkEnabled by remember { mutableStateOf(false) }
    var watermarkText by remember { mutableStateOf("FossNotes") }
    var watermarkTiled by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Export & Share")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("Page Scope"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportScope.entries.forEach { s ->
                        FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(tr(s.displayName)) })
                    }
                }
                if (scope == ExportScope.SELECTED_PAGES) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (i in 0 until pageCount) {
                            val chosen = i in selectedPages
                            FilterChip(
                                selected = chosen,
                                onClick = {
                                    selectedPages = if (chosen) selectedPages - i else selectedPages + i
                                },
                                label = { Text("P${i + 1}") },
                            )
                        }
                    }
                }

                Text(tr("File Format"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportFormat.entries.forEach { f ->
                        FilterChip(selected = format == f, onClick = { format = f }, label = { Text(tr(f.displayName)) })
                    }
                }

                HorizontalDivider()
                ExportSwitchRow("With background", withBackground) { withBackground = it }
                ExportSwitchRow("With outline (TOC)", withOutline) { withOutline = it }
                ExportSwitchRow("With strokes, images & text box", withElements) { withElements = it }
                ExportSwitchRow("Include extended page margins", includeMargins) { includeMargins = it }
                ExportSwitchRow("Watermark", watermarkEnabled) { watermarkEnabled = it }

                if (watermarkEnabled) {
                    OutlinedTextField(
                        value = watermarkText,
                        onValueChange = { watermarkText = it },
                        label = { Text(tr("Watermark text")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ExportSwitchRow("Tiled watermark pattern", watermarkTiled) { watermarkTiled = it }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onExport(
                    ExportOptions(
                        scope = scope,
                        selectedPageIndices = selectedPages,
                        format = format,
                        withBackground = withBackground,
                        withOutline = withOutline,
                        withElements = withElements,
                        includeExtendedMargins = includeMargins,
                        watermark = WatermarkConfig(enabled = watermarkEnabled, text = watermarkText, tiled = watermarkTiled),
                    ),
                )
            }) { Text(tr("Export")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun ExportSwitchRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChangeTemplateDialog(
    currentTheme: PaperTheme,
    onDismiss: () -> Unit,
    onApply: (PaperTheme) -> Unit,
) {
    var style by remember { mutableStateOf(currentTheme.style) }
    var preset by remember { mutableStateOf(PaperTheme.PRESETS.firstOrNull { it.id == currentTheme.id } ?: PaperTheme.WHITE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Change Page Template")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Template Style"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperStyle.entries.forEach { st ->
                        FilterChip(selected = style == st, onClick = { style = st }, label = { Text(tr(st.displayName)) })
                    }
                }
                Text(tr("Paper Color"), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaperTheme.PRESETS.forEach { p ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(p.backgroundColorArgb))
                                .border(if (p.id == preset.id) 2.5.dp else 1.dp, if (p.id == preset.id) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { preset = p },
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onApply(preset.copy(style = style)) }) { Text(tr("Apply")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
fun AdjustMarginsDialog(
    page: PageModel,
    totalPageCount: Int = 1,
    onDismiss: () -> Unit,
    onApply: (Float, Float, Float, Float, Boolean) -> Unit,
) {
    val colors = NoteinTheme.colors
    val maxMargin = 600f
    var left by remember { mutableFloatStateOf(page.marginLeftPx.coerceIn(0f, maxMargin)) }
    var top by remember { mutableFloatStateOf(page.marginTopPx.coerceIn(0f, maxMargin)) }
    var right by remember { mutableFloatStateOf(page.marginRightPx.coerceIn(0f, maxMargin)) }
    var bottom by remember { mutableFloatStateOf(page.marginBottomPx.coerceIn(0f, maxMargin)) }
    var applyToAllPages by remember { mutableStateOf(false) }
    var activeDragEdge by remember { mutableIntStateOf(0) } // 0=none, 1=L, 2=T, 3=R, 4=B

    val (baseW, baseH) = remember(page.id, page.orientation, page.rotation) { page.resolvedSize() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Adjust Extended Margins"), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                TextButton(
                    onClick = {
                        left = 0f
                        top = 0f
                        right = 0f
                        bottom = 0f
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(tr("Reset"), color = colors.accentBlue, fontSize = 13.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Scope toggle: This Page vs All Pages
                if (totalPageCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.canvasBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val scopeOptions = listOf(tr("This Page") to false, tr("All Pages") to true)
                        scopeOptions.forEach { (label, all) ->
                            val selected = applyToAllPages == all
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) colors.accentBlue else Color.Transparent)
                                    .clickable { applyToAllPages = all }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) Color.White else colors.textSecondary,
                                )
                            }
                        }
                    }
                }

                // Interactive Visual Page Margin Preview (drag any of the 4 edge handles!)
                Text(
                    text = tr("Drag edges or adjust sliders to extend note margins"),
                    fontSize = 11.5.sp,
                    color = colors.textSecondary,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.canvasBg)
                        .border(1.dp, colors.pillBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                            .pointerInput(baseW, baseH) {
                                val maxTotalW = baseW + maxMargin * 2f
                                val maxTotalH = baseH + maxMargin * 2f
                                val scaleRef = minOf(size.width / maxTotalW, size.height / maxTotalH).coerceAtLeast(0.01f)
                                val cx = size.width * 0.5f
                                val cy = size.height * 0.5f

                                fun currentOuterRect(): androidx.compose.ui.geometry.Rect {
                                    val totW = (baseW + left + right) * scaleRef
                                    val totH = (baseH + top + bottom) * scaleRef
                                    return androidx.compose.ui.geometry.Rect(
                                        cx - totW * 0.5f,
                                        cy - totH * 0.5f,
                                        cx + totW * 0.5f,
                                        cy + totH * 0.5f,
                                    )
                                }

                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val r = currentOuterRect()
                                        val candidates = listOf(
                                            1 to kotlin.math.hypot((offset.x - r.left).toDouble(), (offset.y - r.center.y).toDouble()),
                                            2 to kotlin.math.hypot((offset.x - r.center.x).toDouble(), (offset.y - r.top).toDouble()),
                                            3 to kotlin.math.hypot((offset.x - r.right).toDouble(), (offset.y - r.center.y).toDouble()),
                                            4 to kotlin.math.hypot((offset.x - r.center.x).toDouble(), (offset.y - r.bottom).toDouble()),
                                        )
                                        val best = candidates.minByOrNull { it.second }
                                        activeDragEdge = if (best != null && best.second <= 72.0) best.first else 0
                                    },
                                    onDragEnd = { activeDragEdge = 0 },
                                    onDragCancel = { activeDragEdge = 0 },
                                    onDrag = { change, dragAmount ->
                                        if (activeDragEdge != 0) {
                                            change.consume()
                                            val pxScale = (1f / scaleRef) * 1.4f
                                            when (activeDragEdge) {
                                                1 -> left = (left - dragAmount.x * pxScale).coerceIn(0f, maxMargin)
                                                2 -> top = (top - dragAmount.y * pxScale).coerceIn(0f, maxMargin)
                                                3 -> right = (right + dragAmount.x * pxScale).coerceIn(0f, maxMargin)
                                                4 -> bottom = (bottom + dragAmount.y * pxScale).coerceIn(0f, maxMargin)
                                            }
                                        }
                                    },
                                )
                            },
                    ) {
                        val maxTotalW = baseW + maxMargin * 2f
                        val maxTotalH = baseH + maxMargin * 2f
                        val scale = minOf(size.width / maxTotalW, size.height / maxTotalH).coerceAtLeast(0.01f)
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f

                        val totW = (baseW + left + right) * scale
                        val totH = (baseH + top + bottom) * scale
                        val outerL = cx - totW * 0.5f
                        val outerT = cy - totH * 0.5f

                        val innerL = outerL + left * scale
                        val innerT = outerT + top * scale
                        val innerW = baseW * scale
                        val innerH = baseH * scale

                        // Extended margin outer canvas fill
                        drawRoundRect(
                            color = Color(0xFF3E7BFA).copy(alpha = 0.22f),
                            topLeft = Offset(outerL, outerT),
                            size = Size(totW, totH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                        )
                        drawRoundRect(
                            color = Color(0xFF3E7BFA).copy(alpha = 0.85f),
                            topLeft = Offset(outerL, outerT),
                            size = Size(totW, totH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f),
                        )

                        // Original inner page card
                        drawRect(
                            color = Color(0xFFFDFDFD),
                            topLeft = Offset(innerL, innerT),
                            size = Size(innerW, innerH),
                        )
                        // Subtle simulated document lines inside inner page
                        val lineCount = 5
                        val linePadX = innerW * 0.16f
                        for (i in 1..lineCount) {
                            val ly = innerT + innerH * (i / (lineCount + 1f))
                            val endFrac = if (i == lineCount) 0.65f else 0.84f
                            drawLine(
                                color = Color(0xFFCBD5E1),
                                start = Offset(innerL + linePadX, ly),
                                end = Offset(innerL + innerW * endFrac, ly),
                                strokeWidth = 2.2f,
                            )
                        }
                        // Dashed inner page boundary
                        drawRect(
                            color = Color(0xFF64748B),
                            topLeft = Offset(innerL, innerT),
                            size = Size(innerW, innerH),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 1.6f,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                            ),
                        )

                        // 4 Draggable Edge Pill Handles
                        fun drawEdgeHandle(hx: Float, hy: Float, horizontal: Boolean, edgeId: Int) {
                            val isActive = activeDragEdge == edgeId
                            val hw = if (horizontal) 26f else 11f
                            val hh = if (horizontal) 11f else 26f
                            drawRoundRect(
                                color = if (isActive) Color(0xFF60A5FA) else Color(0xFF3E7BFA),
                                topLeft = Offset(hx - hw * 0.5f, hy - hh * 0.5f),
                                size = Size(hw, hh),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                            )
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset(hx - hw * 0.5f, hy - hh * 0.5f),
                                size = Size(hw, hh),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8f),
                            )
                        }
                        drawEdgeHandle(outerL, outerT + totH * 0.5f, horizontal = false, edgeId = 1)
                        drawEdgeHandle(outerL + totW * 0.5f, outerT, horizontal = true, edgeId = 2)
                        drawEdgeHandle(outerL + totW, outerT + totH * 0.5f, horizontal = false, edgeId = 3)
                        drawEdgeHandle(outerL + totW * 0.5f, outerT + totH, horizontal = true, edgeId = 4)
                    }

                    // Live numeric edge badges pinned cleanly at the 4 box sides
                    Text(
                        text = "T: ${top.toInt()}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (top > 0f) colors.accentBlue else colors.textMuted,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp),
                    )
                    Text(
                        text = "B: ${bottom.toInt()}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (bottom > 0f) colors.accentBlue else colors.textMuted,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
                    )
                    Text(
                        text = "L: ${left.toInt()}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (left > 0f) colors.accentBlue else colors.textMuted,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp),
                    )
                    Text(
                        text = "R: ${right.toInt()}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (right > 0f) colors.accentBlue else colors.textMuted,
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
                    )
                }

                // Quick margin presets
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val presets = listOf(
                        tr("Right +240") to floatArrayOf(0f, 0f, 240f, 0f),
                        tr("Bottom +240") to floatArrayOf(0f, 0f, 0f, 240f),
                        tr("Sides +160") to floatArrayOf(160f, 0f, 160f, 0f),
                        tr("All +160") to floatArrayOf(160f, 160f, 160f, 160f),
                    )
                    presets.forEach { (label, vals) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.surfaceBar,
                            border = BorderStroke(1.dp, colors.pillBorder),
                            modifier = Modifier.clickable {
                                left = vals[0]
                                top = vals[1]
                                right = vals[2]
                                bottom = vals[3]
                            },
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                // Precision Sliders (2-way synced with visual preview)
                MarginSliderRow(label = tr("Left"), value = left, maxMargin = maxMargin, onValueChange = { left = it })
                MarginSliderRow(label = tr("Right"), value = right, maxMargin = maxMargin, onValueChange = { right = it })
                MarginSliderRow(label = tr("Top"), value = top, maxMargin = maxMargin, onValueChange = { top = it })
                MarginSliderRow(label = tr("Bottom"), value = bottom, maxMargin = maxMargin, onValueChange = { bottom = it })
            }
        },
        confirmButton = {
            Button(onClick = { onApply(left, top, right, bottom, applyToAllPages) }) {
                Text(tr("Apply"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
        },
    )
}

@Composable
private fun MarginSliderRow(
    label: String,
    value: Float,
    maxMargin: Float,
    onValueChange: (Float) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 12.5.sp, color = colors.textSecondary)
            Text("${value.toInt()} px", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..maxMargin,
            modifier = Modifier.height(30.dp),
        )
    }
}

/**
 * PDF Reading & Study Tools Popup:
 * - Select word/passage from extracted PDF/page text
 * - Quick Word Actions: Highlight, Underline, Annotate, Copy, Follow App (Android PROCESS_TEXT)
 * - Toggleable Instant Dictionary lookup
 * - Built-in Translation (Auto-detect -> French, Spanish, Arabic, Russian, Hindi, Vietnamese, Urdu, Tamil, etc.)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordStudyPopupDialog(
    pageText: String,
    instantDictionaryEnabled: Boolean,
    dictionaryResult: DictionaryResult?,
    translatedText: String,
    isTranslating: Boolean,
    defaultTargetLang: String,
    onDismiss: () -> Unit,
    onLookupWord: (String) -> Unit,
    onTranslate: (String, String) -> Unit,
    onMarkupText: (QuoteMarkupKind, Int, String, String) -> Unit,
    initialSelectedText: String = "",
    autoTranslateOnOpen: Boolean = false,
) {
    val context = LocalContext.current
    var selectedText by remember(initialSelectedText) {
        mutableStateOf(
            initialSelectedText.ifBlank {
                pageText.split(Regex("\\s+")).firstOrNull { it.length >= 4 } ?: pageText.take(60)
            },
        )
    }
    var targetLang by remember { mutableStateOf(defaultTargetLang) }
    var noteComment by remember { mutableStateOf("") }
    var markupColor by remember { mutableIntStateOf(0x66FFEB3B) }

    LaunchedEffect(initialSelectedText, autoTranslateOnOpen) {
        if (autoTranslateOnOpen && initialSelectedText.isNotBlank()) {
            onTranslate(initialSelectedText, targetLang)
        }
    }

    LaunchedEffect(selectedText, instantDictionaryEnabled) {
        val firstWord = selectedText.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        if (instantDictionaryEnabled && firstWord.length >= 2) {
            onLookupWord(firstWord)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Study, Dictionary & Translate")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = selectedText,
                    onValueChange = { selectedText = it },
                    label = { Text(tr("Selected word or passage")) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Word chips from current page text for 1-tap selection
                if (pageText.isNotBlank()) {
                    val words = remember(pageText) {
                        pageText.split(Regex("\\s+")).filter { it.length >= 3 }.distinct().take(16)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        words.forEach { w ->
                            FilterChip(selected = selectedText == w, onClick = { selectedText = w }, label = { Text(w) })
                        }
                    }
                }

                // Quick Word Actions + Markup colors
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(0x66FFEB3B, 0x66A5D6A7, 0x6690CAF9, 0x66F48FB1, 0x66FFCC80).forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(c or 0xFF000000.toInt()))
                                .border(if (c == markupColor) 2.dp else 1.dp, if (c == markupColor) Color.Black else Color.Gray, CircleShape)
                                .clickable { markupColor = c },
                        )
                    }
                }
                OutlinedTextField(
                    value = noteComment,
                    onValueChange = { noteComment = it },
                    label = { Text(tr("Annotation comment (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onMarkupText(QuoteMarkupKind.HIGHLIGHT, markupColor, selectedText, noteComment) }) {
                        Text(tr("Highlight"))
                    }
                    OutlinedButton(onClick = { onMarkupText(QuoteMarkupKind.UNDERLINE, markupColor, selectedText, noteComment) }) {
                        Text(tr("Underline"))
                    }
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", selectedText))
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Copy"))
                    }
                    OutlinedButton(onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, selectedText)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Follow App")) }
                    }) {
                        Text(tr("Follow App"))
                    }
                }

                // Instant Dictionary card
                if (instantDictionaryEnabled && dictionaryResult != null) {
                    Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Dictionary: ${dictionaryResult.word} ${dictionaryResult.phonetic} (${dictionaryResult.partOfSpeech})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            dictionaryResult.definitions.forEach { def ->
                                Text("• $def", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(tr("Built-in Translation (Auto-Detect)"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SupportedTranslationLanguages.ALL.forEach { lang ->
                        FilterChip(
                            selected = targetLang == lang.code,
                            onClick = { targetLang = lang.code },
                            label = { Text(lang.name) },
                        )
                    }
                }
                Button(
                    onClick = { onTranslate(selectedText, targetLang) },
                    enabled = !isTranslating && selectedText.isNotBlank(),
                ) {
                    Icon(Icons.Default.Translate, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isTranslating) "Translating…" else "Translate")
                }
                if (translatedText.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Text(translatedText, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Done")) } },
    )
}

/**
 * Multi-Turn AI Assistant Sheet with persisted per-note chat history, full Markdown rendering,
 * Circle-to-Ask / Current-Page context attachments, quick prompt chips, and Document Summary tab.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiAssistantSheet(
    state: EditorUiState,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onSendMessage: (String) -> Unit,
    onAttachCurrentPage: () -> Unit,
    onClearAttachment: () -> Unit,
    onClearChatHistory: () -> Unit,
    onGenerateSummary: () -> Unit,
    onSaveAiConfig: (baseUrl: String, apiKey: String, model: String) -> Unit = { _, _, _ -> },
    onCopiedMessage: () -> Unit = {},
    onInsertAnswerAsTextBox: (String) -> Unit,
) {
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIndex by remember { mutableIntStateOf(initialTab) }
    var draftPrompt by remember { mutableStateOf("") }
    var showInlineSetup by remember(state.settings.isAiConfigured) { mutableStateOf(!state.settings.isAiConfigured) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.aiChatMessages.size, state.aiChatSending, tabIndex) {
        if (tabIndex == 0) {
            val totalItems = state.aiChatMessages.size + (if (state.aiChatSending) 1 else 0)
            if (totalItems > 0) {
                listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
            }
        }
    }

    fun submitDraft() {
        val text = draftPrompt.trim()
        if (text.isEmpty() || state.aiChatSending) return
        draftPrompt = ""
        onSendMessage(text)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfacePopover,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 440.dp, max = 660.dp)
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header Row: Bot icon + Title + Chat/Summary switcher + Setup + Clear + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.drawerSelectedItemBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(LucideIcons.Bot, null, tint = colors.accentBlue, modifier = Modifier.size(17.dp))
                    }
                    Text(
                        text = tr("AI Chat"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                }

                // Compact Chat / Summary segmented toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(1.dp, colors.pillBorder),
                    ) {
                        Row(modifier = Modifier.padding(2.dp)) {
                            listOf(0 to tr("AI Chat"), 1 to tr("Summary")).forEach { (idx, label) ->
                                val active = tabIndex == idx
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) colors.accentBlue else Color.Transparent)
                                        .clickable { tabIndex = idx }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (active) Color.White else colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { showInlineSetup = !showInlineSetup },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = LucideIcons.Settings,
                            contentDescription = tr("AI Provider Setup"),
                            tint = if (showInlineSetup || !state.settings.isAiConfigured) colors.accentBlue else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    if (tabIndex == 0 && state.aiChatMessages.isNotEmpty()) {
                        IconButton(onClick = onClearChatHistory, modifier = Modifier.size(32.dp)) {
                            Icon(
                                LucideIcons.Trash2,
                                contentDescription = tr("Clear Chat"),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            LucideIcons.X,
                            contentDescription = tr("Close"),
                            tint = colors.iconPrimary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.popoverDivider)

            // Inline 3-field AI Setup Card (auto-shown whenever AI is unconfigured, or toggled via Settings icon)
            if (showInlineSetup) {
                InlineAiSetupCard(
                    initialBaseUrl = state.settings.aiBaseUrl,
                    initialApiKey = state.settings.aiApiKey,
                    initialModel = state.settings.aiModel,
                    isConfigured = state.settings.isAiConfigured,
                    onSave = { url, key, model ->
                        onSaveAiConfig(url, key, model)
                        showInlineSetup = false
                    },
                    onDismiss = if (state.settings.isAiConfigured) {
                        { showInlineSetup = false }
                    } else {
                        null
                    },
                )
            }

            if (tabIndex == 0) {
                // Multi-turn Chat Transcript
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (state.aiChatMessages.isEmpty() && !state.aiChatSending) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(colors.drawerSelectedItemBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(LucideIcons.Sparkles, null, tint = colors.accentBlue, modifier = Modifier.size(24.dp))
                            }
                            Text(
                                text = tr("Ask anything about your notes"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = tr("Responses support Markdown formatting, tables, and code blocks. History is saved per note."),
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(state.aiChatMessages, key = { it.id }) { msg ->
                                AiChatMessageBubble(
                                    message = msg,
                                    onCopy = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("AI Response", msg.content))
                                        onCopiedMessage()
                                    },
                                    onInsertToPage = { onInsertAnswerAsTextBox(msg.content) },
                                )
                            }
                            if (state.aiChatSending) {
                                item(key = "typing_indicator") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Start,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = colors.surfaceBar,
                                            border = BorderStroke(1.dp, colors.pillBorder),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    strokeWidth = 2.dp,
                                                    color = colors.accentBlue,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(tr("Thinking…"), fontSize = 12.sp, color = colors.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Pending Context / Circle-to-Ask Snip Attachment Preview
                val hasAttachment = state.aiRegionBitmap != null || state.aiPendingContextLabel.isNotBlank()
                if (hasAttachment) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.aiRegionBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Selected region",
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = state.aiPendingContextLabel.ifBlank { tr("Attached Context") },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val snippet = state.aiPendingContextText.ifBlank { state.aiExtractedText }
                                if (state.aiLoading) {
                                    Text(tr("Scanning region text…"), fontSize = 11.sp, color = colors.textSecondary)
                                } else if (snippet.isNotBlank()) {
                                    Text(
                                        text = snippet.replace('\n', ' '),
                                        fontSize = 11.sp,
                                        color = colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = onClearAttachment, modifier = Modifier.size(26.dp)) {
                                Icon(LucideIcons.X, tr("Remove"), tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Quick Prompt & Attach Page Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.drawerSelectedItemBg,
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.4f)),
                        modifier = Modifier.clickable(enabled = !state.aiChatSending) { onAttachCurrentPage() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(LucideIcons.Paperclip, null, tint = colors.accentBlue, modifier = Modifier.size(13.dp))
                            Text(tr("Attach Page"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.accentBlue)
                        }
                    }

                    val quickPrompts = buildList {
                        if (state.aiRegionBitmap != null) add(tr("Extract Text") to "Extract Text")
                        add(tr("Explain") to "Explain this clearly step by step.")
                        add(tr("Summarize") to "Summarize the key points in concise bullet points.")
                        add(tr("Solve") to "Solve this step by step and show the final answer.")
                        add(tr("Quiz me") to "Create 3 short study quiz questions with answers from this.")
                        add(tr("Translate") to "Translate this clearly into English (or Bangla if already English).")
                    }
                    quickPrompts.forEach { (label, prompt) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.surfaceBar,
                            border = BorderStroke(1.dp, colors.pillBorder),
                            modifier = Modifier.clickable(enabled = !state.aiChatSending) { onSendMessage(prompt) },
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                // Bottom Chat Composer Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draftPrompt,
                        onValueChange = { draftPrompt = it },
                        placeholder = {
                            Text(
                                tr("Ask anything about your notes…"),
                                fontSize = 13.sp,
                                color = colors.textSecondary,
                            )
                        },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                        modifier = Modifier.weight(1f),
                    )
                    val canSend = draftPrompt.isNotBlank() && !state.aiChatSending
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.accentBlue else colors.surfaceBar)
                            .clickable(enabled = canSend) { submitDraft() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LucideIcons.Send,
                            contentDescription = tr("Send"),
                            tint = if (canSend) Color.White else colors.iconDisabled,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                // Document Summary Tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onGenerateSummary,
                        enabled = !state.aiLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    ) {
                        Text(
                            text = if (state.documentSummary == null) tr("Generate Document Summary") else tr("Regenerate Summary"),
                            color = Color.White,
                        )
                    }
                    if (state.aiLoading) {
                        CircularProgressIndicator(
                            color = colors.accentBlue,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    state.documentSummary?.let { sum ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceBar,
                            border = BorderStroke(1.dp, colors.pillBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(tr("Overview"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                MarkdownText(markdown = sum.overview, textColor = colors.textPrimary)
                                if (sum.keyPoints.isNotEmpty()) {
                                    Text(tr("Key Points"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    sum.keyPoints.forEach {
                                        Text("• $it", fontSize = 13.sp, color = colors.textPrimary)
                                    }
                                }
                                if (sum.highlights.isNotEmpty()) {
                                    Text(tr("Highlights"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    sum.highlights.forEach {
                                        Text("★ $it", fontSize = 13.sp, color = colors.textSecondary)
                                    }
                                }
                                if (sum.keyTerms.isNotEmpty()) {
                                    Text(tr("Key Terms"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        sum.keyTerms.forEach { term ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = colors.drawerSelectedItemBg,
                                            ) {
                                                Text(
                                                    term,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    fontSize = 12.sp,
                                                    color = colors.accentBlue,
                                                )
                                            }
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val formatted = buildString {
                                            append(sum.overview)
                                            if (sum.keyPoints.isNotEmpty()) {
                                                append("\n\nKey Points:\n")
                                                sum.keyPoints.forEach { append("• $it\n") }
                                            }
                                        }
                                        onInsertAnswerAsTextBox(formatted)
                                    },
                                ) {
                                    Icon(LucideIcons.FilePlus, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("Insert to Page"), color = colors.accentBlue)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAiSetupCard(
    initialBaseUrl: String,
    initialApiKey: String,
    initialModel: String,
    isConfigured: Boolean,
    onSave: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = NoteinTheme.colors
    var aiBaseUrl by remember(initialBaseUrl) { mutableStateOf(initialBaseUrl) }
    var aiApiKey by remember(initialApiKey) { mutableStateOf(initialApiKey) }
    var aiModel by remember(initialModel) { mutableStateOf(initialModel) }
    var showApiKey by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceBar,
        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(if (isConfigured) "AI Provider Settings" else "Set Up AI Assistant"),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = tr("Enter any OpenAI-compatible endpoint (OpenAI, OpenRouter, Groq, or Ollama)."),
                        fontSize = 11.sp,
                        color = colors.textSecondary,
                    )
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                        Icon(LucideIcons.X, contentDescription = tr("Close"), tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }

            OutlinedTextField(
                value = aiBaseUrl,
                onValueChange = { aiBaseUrl = it },
                label = { Text(tr("API Base URL"), fontSize = 12.sp) },
                placeholder = { Text("https://api.openai.com/v1", fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiApiKey,
                onValueChange = { aiApiKey = it },
                label = { Text(tr("API Key (stored locally)"), fontSize = 12.sp) },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = LucideIcons.Eye,
                            contentDescription = tr(if (showApiKey) "Hide Key" else "Show Key"),
                            tint = if (showApiKey) colors.accentBlue else colors.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiModel,
                onValueChange = { aiModel = it },
                label = { Text(tr("Model Name (e.g. gpt-4o-mini, llama3.2-vision)"), fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("Stored privately on-device."),
                    fontSize = 10.5.sp,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { onSave(aiBaseUrl, aiApiKey, aiModel) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                ) {
                    Text(tr("Save & Continue"), fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AiChatMessageBubble(
    message: AiChatMessage,
    onCopy: () -> Unit,
    onInsertToPage: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val isUser = message.role == "user"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        if (isUser) {
            Surface(
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                color = colors.accentBlue,
                modifier = Modifier.widthIn(max = 290.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (message.contextLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.18f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(LucideIcons.Paperclip, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                Text(message.contextLabel, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Text(
                        text = message.content,
                        fontSize = 14.sp,
                        color = Color.White,
                        lineHeight = 20.sp,
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
                color = colors.surfaceBar,
                border = BorderStroke(1.dp, colors.pillBorder),
                modifier = Modifier.fillMaxWidth(0.95f),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarkdownText(
                        markdown = message.content,
                        textColor = colors.textPrimary,
                        fontSize = 14.sp,
                    )
                    HorizontalDivider(color = colors.popoverDivider.copy(alpha = 0.6f))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onCopy)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Icon(LucideIcons.Copy, tr("Copy"), tint = colors.textSecondary, modifier = Modifier.size(13.dp))
                            Text(tr("Copy"), fontSize = 11.sp, color = colors.textSecondary)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onInsertToPage)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Icon(LucideIcons.FilePlus, tr("Insert to Page"), tint = colors.accentBlue, modifier = Modifier.size(13.dp))
                            Text(tr("Insert to Page"), fontSize = 11.sp, color = colors.accentBlue, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Upgraded Page Overview, Bookmarks, Audio Library, Page Trash & Search Sheet:
 *  - Header: Select toggle, editable note title + pencil, Trash Bin badge button, blue Done button
 *  - 5 Icon Tabs: Pages (3-col async thumbnail grid + drag-to-reorder handle + hold-and-slide multi-select + dashed + tile),
 *    Outline / TOC (manual + AI Outline), Annotations (quotes + text boxes), Audio Library (timestamps, Play in Floating Bar, Add Audio), Bookmarks
 *  - Per-page ⋮ menu: Add to Outline, Add Annotation, Duplicate, Rotate 90°, Export | Share, Move to Trash
 *  - Multi-Select Bottom Bar: Select All/None, Copy, Paste (cross-note), Duplicate, Bookmark, Split, Merge, Move to Trash
 *  - Recoverable Page Trash View (Restore, Delete Forever, Empty Trash)
 *  - Persistent Search bar pinned at bottom
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOverviewSheet(
    state: EditorUiState,
    initialTab: OverviewTab = OverviewTab.PAGES,
    onDismiss: () -> Unit,
    onRenameNote: () -> Unit = {},
    onJumpPage: (Int) -> Unit,
    onOpenAddPageMenu: () -> Unit,
    onReorderPages: (List<String>) -> Unit = {},
    onDuplicatePage: (String) -> Unit,
    onBatchDuplicatePages: (List<String>) -> Unit = {},
    onRotatePage: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onMovePagesToTrash: (Set<String>) -> Unit,
    onRestoreTrashedPage: (String) -> Unit = {},
    onDeleteTrashedPageForever: (String) -> Unit = {},
    onEmptyTrashedPages: () -> Unit = {},
    onCopyPages: (List<String>) -> Unit = {},
    onPasteCopiedPages: () -> Unit = {},
    onOpenSplitPages: (List<String>) -> Unit = {},
    onOpenMergeNotes: () -> Unit = {},
    onExportSinglePage: (Int) -> Unit = {},
    onBatchBookmark: (Set<String>) -> Unit = {},
    onAddOutlineForPage: (pageId: String, title: String) -> Unit = { _, _ -> },
    onGenerateAiOutline: () -> Unit = {},
    onDeleteOutline: (String) -> Unit,
    onAddAnnotationForPage: (pageId: String, text: String) -> Unit = { _, _ -> },
    onDeleteQuote: (String) -> Unit = {},
    onDeleteTextBox: (pageId: String, textBoxId: String) -> Unit = { _, _ -> },
    onToggleRecordAudio: () -> Unit,
    onAttachAudio: () -> Unit,
    onPlayAudio: (AudioAttachment) -> Unit,
    onRenameAudio: (AudioAttachment, String) -> Unit = { _, _ -> },
    onShareAudio: (AudioAttachment) -> Unit = {},
    onDeleteAudio: (AudioAttachment) -> Unit,
    onSearchQueryChange: (String) -> Unit,
) {
    val colors = com.fossnotes.core.designsystem.NoteinTheme.colors
    var activeTab by remember { mutableStateOf(initialTab) }
    var newOutlineTitle by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    var selectedPageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showPageTrash by remember { mutableStateOf(false) }
    var annotationFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = Highlights, 2 = Text Boxes

    // Local working order for buttery drag-to-reorder
    var workingPages by remember { mutableStateOf(state.pages) }
    LaunchedEffect(state.pages) {
        workingPages = state.pages
    }

    // Track root-space rects of every visible page card for BOTH drag-to-reorder AND hold-and-slide multi-select
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingPageId by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var clipboardRevision by remember { mutableIntStateOf(0) }

    // Inline quick dialogs triggered from per-page ⋮ menu & audio rename
    var outlineTargetPage by remember { mutableStateOf<Pair<PageModel, Int>?>(null) }
    var annotationTargetPage by remember { mutableStateOf<Pair<PageModel, Int>?>(null) }
    var renamingAudio by remember { mutableStateOf<AudioAttachment?>(null) }

    val hasCopiedPages = remember(clipboardRevision, PageClipboardStore.copiedPageIds.size) {
        PageClipboardStore.hasPages()
    }
    val copiedCount = PageClipboardStore.copiedPageIds.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header: Select | Editable Title + Pencil | Trash Bin badge | Blue Done button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TextButton(
                    onClick = {
                        if (showPageTrash) {
                            showPageTrash = false
                        } else {
                            selectMode = !selectMode
                            if (!selectMode) selectedPageIds = emptySet()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        text = when {
                            showPageTrash -> "Back"
                            selectMode -> "Cancel"
                            else -> "Select"
                        },
                        color = colors.accentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onRenameNote() }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (showPageTrash) "Deleted Pages" else (state.noteMeta?.title ?: "Document"),
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!showPageTrash) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Rename",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                // Recoverable Page Trash toggle button with badge
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showPageTrash) colors.drawerSelectedItemBg else Color.Transparent)
                        .clickable {
                            showPageTrash = !showPageTrash
                            selectMode = false
                            selectedPageIds = emptySet()
                        }
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Page Trash",
                            tint = if (showPageTrash || state.trashedPages.isNotEmpty()) Color(0xFFFF6B63) else colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        if (state.trashedPages.isNotEmpty()) {
                            Text(
                                text = "${state.trashedPages.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF6B63),
                            )
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(tr("Done"), fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            if (showPageTrash) {
                // Recoverable Page Trash Bin view for the current note
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${state.trashedPages.size} deleted page(s) in this note",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                    if (state.trashedPages.isNotEmpty()) {
                        TextButton(onClick = onEmptyTrashedPages) {
                            Text(tr("Empty Trash"), color = Color(0xFFFF6B63), fontSize = 12.sp)
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 420.dp)) {
                    if (state.trashedPages.isEmpty()) {
                        Text(
                            tr("No deleted pages in Trash."),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.trashedPages.forEach { trashedPage ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.surfaceBar,
                                    border = BorderStroke(0.75.dp, colors.pillBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        AsyncPageThumbnail(
                                            page = trashedPage,
                                            pageNumber = (trashedPage.deletedFromIndex + 1).coerceAtLeast(1),
                                            modifier = Modifier.width(46.dp).height(62.dp).clip(RoundedCornerShape(6.dp)),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            val origIdx = if (trashedPage.deletedFromIndex >= 0) "Page ${trashedPage.deletedFromIndex + 1}" else "Deleted Page"
                                            Text(origIdx, color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                                            val whenText = remember(trashedPage.trashedAt) {
                                                if (trashedPage.trashedAt > 0L) {
                                                    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(trashedPage.trashedAt))
                                                } else ""
                                            }
                                            if (whenText.isNotBlank()) {
                                                Text("Moved to trash $whenText", color = colors.textSecondary, fontSize = 11.sp)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onRestoreTrashedPage(trashedPage.id) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Icon(Icons.Default.RestoreFromTrash, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr("Restore"), fontSize = 12.sp)
                                        }
                                        IconButton(onClick = { onDeleteTrashedPageForever(trashedPage.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Forever", tint = Color(0xFFFF6B63), modifier = Modifier.size(19.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // 5 Icon Navigation Tabs: Thumbnails | Outline | Annotations | Audio | Bookmarks
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceBar)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tabIcons = listOf(
                        OverviewTab.PAGES to Icons.Default.GridView,
                        OverviewTab.OUTLINES to Icons.Default.FormatListBulleted,
                        OverviewTab.ANNOTATIONS to Icons.Default.ChatBubbleOutline,
                        OverviewTab.AUDIO to Icons.Default.Mic,
                        OverviewTab.BOOKMARKS to Icons.Default.BookmarkBorder,
                    )
                    tabIcons.forEach { (tab, icon) ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) colors.segmentSelected else Color.Transparent)
                                .clickable { activeTab = tab },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (selected) colors.accentBlue else colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Cross-note quick paste banner when clipboard has copied pages and not in selectMode
                if (activeTab == OverviewTab.PAGES && !selectMode && hasCopiedPages) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentBlue.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, colors.accentBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "$copiedCount copied page(s) in clipboard",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            TextButton(
                                onClick = {
                                    onPasteCopiedPages()
                                    clipboardRevision++
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.Default.ContentPaste, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("Paste Here"), color = colors.accentBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Search results (when searching)
                if (state.searchQuery.isNotBlank()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.searchHits.isEmpty()) {
                            Text(tr("No matches found."), color = colors.textSecondary, fontSize = 13.sp)
                        } else {
                            state.searchHits.forEach { hit ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.surfaceBar,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        onJumpPage(hit.pageIndex)
                                        onDismiss()
                                    },
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Page ${hit.pageIndex + 1} · ${hit.source}", fontSize = 12.sp, color = colors.accentBlue, fontWeight = FontWeight.SemiBold)
                                        Text(hit.snippet, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = colors.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Tab Content
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 400.dp)) {
                    when (activeTab) {
                        OverviewTab.PAGES -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!selectMode && workingPages.size > 1) {
                                    Text(
                                        tr("Drag ≡ handle to reorder · Hold & slide across pages to multi-select"),
                                        fontSize = 11.sp,
                                        color = colors.textMuted,
                                    )
                                }
                                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                                ) {
                                    items(workingPages.size, key = { workingPages[it].id }) { idx ->
                                        val page = workingPages[idx]
                                        val isCurrent = idx == state.currentPageIndex && draggingPageId == null
                                        val isChecked = page.id in selectedPageIds
                                        val isDraggingThis = draggingPageId == page.id
                                        var menuOpen by remember(page.id) { mutableStateOf(false) }

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .zIndex(if (isDraggingThis) 10f else 0f)
                                                .graphicsLayer {
                                                    if (isDraggingThis) {
                                                        translationX = dragDelta.x
                                                        translationY = dragDelta.y
                                                        scaleX = 1.06f
                                                        scaleY = 1.06f
                                                        shadowElevation = 16f
                                                    }
                                                }
                                                .onGloballyPositioned { coords ->
                                                    cardBounds[page.id] = coords.boundsInRoot()
                                                },
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(132.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(page.paperTheme.backgroundColorArgb))
                                                    .border(
                                                        width = if (isCurrent || isChecked || isDraggingThis) 2.dp else 1.dp,
                                                        color = when {
                                                            isDraggingThis -> colors.accentBlue
                                                            isChecked -> Color(0xFF4CAF50)
                                                            isCurrent -> colors.accentBlue
                                                            else -> colors.pillBorder
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                    )
                                                    // Hold-and-Slide Multi-Select across page tiles!
                                                    .pointerInput(page.id) {
                                                        var sweepRootPos = Offset.Zero
                                                        var sweepTargetSelected = true
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { localOffset ->
                                                                val rect = cardBounds[page.id]
                                                                sweepRootPos = if (rect != null) {
                                                                    Offset(rect.left + localOffset.x, rect.top + localOffset.y)
                                                                } else Offset.Zero
                                                                sweepTargetSelected = if (selectMode) page.id !in selectedPageIds else true
                                                                selectMode = true
                                                                selectedPageIds = if (sweepTargetSelected) {
                                                                    selectedPageIds + page.id
                                                                } else {
                                                                    selectedPageIds - page.id
                                                                }
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                sweepRootPos += dragAmount
                                                                val hitId = cardBounds.entries.firstOrNull { (_, r) ->
                                                                    r.contains(sweepRootPos)
                                                                }?.key
                                                                if (hitId != null) {
                                                                    selectedPageIds = if (sweepTargetSelected) {
                                                                        selectedPageIds + hitId
                                                                    } else {
                                                                        selectedPageIds - hitId
                                                                    }
                                                                }
                                                            },
                                                        )
                                                    }
                                                    .clickable {
                                                        if (selectMode) {
                                                            selectedPageIds = if (isChecked) selectedPageIds - page.id else selectedPageIds + page.id
                                                        } else {
                                                            onJumpPage(idx)
                                                            onDismiss()
                                                        }
                                                    },
                                            ) {
                                                // Async non-blocking thumbnail or paper template preview (Bug #12 fix)
                                                AsyncPageThumbnail(
                                                    page = page,
                                                    pageNumber = idx + 1,
                                                    modifier = Modifier.matchParentSize(),
                                                )

                                                // Top-left Bookmark toggle icon
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .padding(4.dp)
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.50f))
                                                        .clickable { onToggleBookmark(page.id) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = if (page.bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                        contentDescription = "Bookmark page",
                                                        tint = if (page.bookmarked) Color(0xFFFFC107) else Color.White,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }

                                                // Top-right: Selection checkbox (in Select mode) OR Drag-to-Reorder handle anytime!
                                                if (selectMode) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(4.dp)
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(if (isChecked) colors.accentBlue else Color.Black.copy(alpha = 0.45f))
                                                            .border(1.dp, Color.White, CircleShape),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (isChecked) {
                                                            Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                        }
                                                    }
                                                } else if (workingPages.size > 1) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .padding(4.dp)
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.52f))
                                                            .pointerInput(page.id) {
                                                                detectDragGestures(
                                                                    onDragStart = { localOffset ->
                                                                        draggingPageId = page.id
                                                                        dragDelta = Offset.Zero
                                                                        val rect = cardBounds[page.id]
                                                                        dragPointerRoot = if (rect != null) {
                                                                            Offset(rect.right - 28f + localOffset.x, rect.top + localOffset.y)
                                                                        } else Offset.Zero
                                                                    },
                                                                    onDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        dragDelta += dragAmount
                                                                        dragPointerRoot += dragAmount
                                                                        val targetId = cardBounds.entries.firstOrNull { (k, r) ->
                                                                            k != page.id && r.contains(dragPointerRoot)
                                                                        }?.key
                                                                        if (targetId != null) {
                                                                            val fromIdx = workingPages.indexOfFirst { it.id == page.id }
                                                                            val toIdx = workingPages.indexOfFirst { it.id == targetId }
                                                                            if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                                                val mutable = workingPages.toMutableList()
                                                                                val moved = mutable.removeAt(fromIdx)
                                                                                mutable.add(toIdx, moved)
                                                                                workingPages = mutable
                                                                                dragDelta = Offset.Zero
                                                                            }
                                                                        }
                                                                    },
                                                                    onDragEnd = {
                                                                        val committedOrder = workingPages.map { it.id }
                                                                        draggingPageId = null
                                                                        dragDelta = Offset.Zero
                                                                        onReorderPages(committedOrder)
                                                                    },
                                                                    onDragCancel = {
                                                                        draggingPageId = null
                                                                        dragDelta = Offset.Zero
                                                                        workingPages = state.pages
                                                                    },
                                                                )
                                                            },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.DragHandle,
                                                            contentDescription = "Drag to reorder page",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                }

                                                // Bottom-right ⋮ menu per page (Add to Outline, Add Annotation, Duplicate, Rotate, Export | Share, Move to Trash)
                                                Box(modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.50f))
                                                            .clickable { menuOpen = true },
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        Icon(
                                                            Icons.Default.MoreVert,
                                                            contentDescription = "Page menu",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                    androidx.compose.material3.DropdownMenu(
                                                        expanded = menuOpen,
                                                        onDismissRequest = { menuOpen = false },
                                                        containerColor = colors.surfacePopover,
                                                    ) {
                                                        androidx.compose.material3.DropdownMenuItem(
                                                            text = { Text(tr("Add to Outline"), color = colors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Default.FormatListBulleted, null, tint = colors.iconPrimary) },
                                                            onClick = { menuOpen = false; outlineTargetPage = page to idx },
                                                        )
                                                        androidx.compose.material3.DropdownMenuItem(
                                                            text = { Text(tr("Add Annotation"), color = colors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Default.ChatBubbleOutline, null, tint = colors.iconPrimary) },
                                                            onClick = { menuOpen = false; annotationTargetPage = page to idx },
                                                        )
                                                        androidx.compose.material3.DropdownMenuItem(
                                                            text = { Text(tr("Duplicate"), color = colors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Default.ContentCopy, null, tint = colors.iconPrimary) },
                                                            onClick = { menuOpen = false; onDuplicatePage(page.id) },
                                                        )
                                                        androidx.compose.material3.DropdownMenuItem(
                                                            text = { Text(tr("Rotate 90°"), color = colors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Default.RotateRight, null, tint = colors.iconPrimary) },
                                                            onClick = { menuOpen = false; onRotatePage(page.id) },
                                                        )
                                                        androidx.compose.material3.DropdownMenuItem(
                                                            text = { Text(tr("Export | Share"), color = colors.textPrimary) },
                                                            leadingIcon = { Icon(Icons.Default.Share, null, tint = colors.iconPrimary) },
                                                            onClick = {
                                                                menuOpen = false
                                                                onDismiss()
                                                                onExportSinglePage(idx)
                                                            },
                                                        )
                                                        if (workingPages.size > 1) {
                                                            androidx.compose.material3.DropdownMenuItem(
                                                                text = { Text(tr("Move to Trash"), color = Color(0xFFFF6B63)) },
                                                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF6B63)) },
                                                                onClick = { menuOpen = false; onMovePagesToTrash(setOf(page.id)) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "${idx + 1}",
                                                fontSize = 12.sp,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isCurrent) colors.accentBlue else colors.textSecondary,
                                            )
                                        }
                                    }

                                    // Dashed + tile at the end of the grid -> opens Add Page Menu Sheet (hidden for infinite notes)
                                    if (state.content?.unboundedNote != true) {
                                        item(key = "add_page_tile") {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(132.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(colors.surfaceBar)
                                                        .clickable { onOpenAddPageMenu() },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Canvas(modifier = Modifier.matchParentSize()) {
                                                        drawRoundRect(
                                                            color = Color(0xFF6A6A72),
                                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f),
                                                            style = Stroke(
                                                                width = 3f,
                                                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                                                            ),
                                                        )
                                                    }
                                                    Icon(
                                                        Icons.Default.Add,
                                                        contentDescription = "Add Page",
                                                        tint = colors.accentBlue,
                                                        modifier = Modifier.size(30.dp),
                                                    )
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(tr("Add"), fontSize = 12.sp, color = colors.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OverviewTab.OUTLINES -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // AI Outline Generator Banner
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.accentBlue.copy(alpha = 0.14f),
                                    border = BorderStroke(0.75.dp, colors.accentBlue.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tr("Smart / AI Outline"), color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                tr("Auto-extract headings & TOC from PDF or notes"),
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                            )
                                        }
                                        Button(
                                            enabled = !state.outlineGenerating,
                                            onClick = onGenerateAiOutline,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            if (state.outlineGenerating) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                                            } else {
                                                Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp))
                                            }
                                            Spacer(Modifier.width(5.dp))
                                            Text(if (state.outlineGenerating) "Scanning…" else "AI Outline", fontSize = 12.sp)
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = newOutlineTitle,
                                        onValueChange = { newOutlineTitle = it },
                                        placeholder = { Text("Add outline for Page ${state.currentPageIndex + 1}", fontSize = 13.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(onClick = {
                                        val page = state.currentPage
                                        if (page != null && newOutlineTitle.isNotBlank()) {
                                            onAddOutlineForPage(page.id, newOutlineTitle.trim())
                                            newOutlineTitle = ""
                                        }
                                    }) { Text(tr("Add")) }
                                }
                                if (state.outlines.isEmpty()) {
                                    Text(tr("No outlines yet. Add one manually or tap AI Outline."), color = colors.textSecondary, fontSize = 13.sp)
                                } else {
                                    state.outlines.forEach { o ->
                                        val pIdx = state.pages.indexOfFirst { it.id == o.pageId }.coerceAtLeast(0)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.surfaceBar,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = (o.level * 16).dp)
                                                .clickable { onJumpPage(pIdx); onDismiss() },
                                        ) {
                                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        if (o.isAiGenerated) {
                                                            Icon(Icons.Default.AutoAwesome, null, tint = colors.accentBlue, modifier = Modifier.size(14.dp))
                                                        }
                                                        Text(o.title, fontWeight = FontWeight.Medium, color = colors.textPrimary, fontSize = 13.sp)
                                                    }
                                                    Text("Page ${pIdx + 1}", fontSize = 11.sp, color = colors.textSecondary)
                                                }
                                                IconButton(onClick = { onDeleteOutline(o.id) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete outline", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OverviewTab.ANNOTATIONS -> {
                            val allQuotes = state.pages.flatMapIndexed { idx, p ->
                                state.richElementsByPage[p.id]?.quotes.orEmpty().map { idx to it }
                            }
                            val allTextBoxes = state.pages.flatMapIndexed { idx, p ->
                                state.richElementsByPage[p.id]?.textBoxes.orEmpty()
                                    .filter { it.text.isNotBlank() && it.attachmentFilePath.isBlank() }
                                    .map { idx to it }
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = annotationFilter == 0,
                                        onClick = { annotationFilter = 0 },
                                        label = { Text("All (${allQuotes.size + allTextBoxes.size})", fontSize = 11.sp) },
                                    )
                                    FilterChip(
                                        selected = annotationFilter == 1,
                                        onClick = { annotationFilter = 1 },
                                        label = { Text("Highlights (${allQuotes.size})", fontSize = 11.sp) },
                                    )
                                    FilterChip(
                                        selected = annotationFilter == 2,
                                        onClick = { annotationFilter = 2 },
                                        label = { Text("Text (${allTextBoxes.size})", fontSize = 11.sp) },
                                    )
                                }
                                val showQuotes = annotationFilter == 0 || annotationFilter == 1
                                val showTexts = annotationFilter == 0 || annotationFilter == 2
                                if ((!showQuotes || allQuotes.isEmpty()) && (!showTexts || allTextBoxes.isEmpty())) {
                                    Text(tr("No annotations, highlights, or text notes yet."), color = colors.textSecondary, fontSize = 13.sp)
                                } else {
                                    if (showQuotes) {
                                        allQuotes.forEach { (idx, q) ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.surfaceBar,
                                                modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                            ) {
                                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(4.dp)
                                                            .height(34.dp)
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(Color(q.colorArgb or 0xFF000000.toInt())),
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text("Page ${idx + 1} · ${q.kind.displayName}", fontWeight = FontWeight.SemiBold, color = colors.accentBlue, fontSize = 12.sp)
                                                        if (q.quotedText.isNotBlank()) Text(q.quotedText, color = colors.textPrimary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                                        if (q.noteComment.isNotBlank()) Text(q.noteComment, color = colors.textSecondary, fontSize = 12.sp, maxLines = 2)
                                                    }
                                                    IconButton(onClick = { onDeleteQuote(q.id) }) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Delete annotation", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (showTexts) {
                                        allTextBoxes.forEach { (idx, tb) ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.surfaceBar,
                                                modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                            ) {
                                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                        Text("Page ${idx + 1} · Text Box", fontWeight = FontWeight.SemiBold, color = colors.accentBlue, fontSize = 12.sp)
                                                        Text(tb.text, color = colors.textPrimary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    IconButton(onClick = { onDeleteTextBox(tb.pageId, tb.id) }) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Delete text box", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OverviewTab.AUDIO -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        onToggleRecordAudio()
                                        if (!state.isRecordingAudio) onDismiss()
                                    }) {
                                        Icon(if (state.isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic, null, Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (state.isRecordingAudio) "Stop Recording" else "Record Audio", fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = onAttachAudio) {
                                        Icon(Icons.Default.AudioFile, null, Modifier.size(17.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(tr("Add Audio"), fontSize = 12.sp)
                                    }
                                }
                                if (state.audioAttachments.isEmpty()) {
                                    Text(
                                        tr("No audio clips in this note yet. Record voice notes while writing to sync strokes automatically, or tap Add Audio."),
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                    )
                                } else {
                                    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                                    state.audioAttachments.forEach { audio ->
                                        val isPlaying = state.playingAudioId == audio.id
                                        val pageNum = (state.pages.indexOfFirst { it.id == audio.pageId } + 1).coerceAtLeast(1)
                                        val tsLabel = remember(audio.createdAt) {
                                            if (audio.createdAt > 0L) dateFmt.format(Date(audio.createdAt)) else ""
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isPlaying) colors.accentBlue.copy(alpha = 0.14f) else colors.surfaceBar,
                                            border = if (isPlaying) BorderStroke(1.dp, colors.accentBlue) else null,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                IconButton(onClick = {
                                                    onPlayAudio(audio)
                                                    if (!isPlaying) onDismiss()
                                                }) {
                                                    Icon(
                                                        if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                        contentDescription = if (isPlaying) "Stop" else "Play",
                                                        tint = colors.accentBlue,
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        audio.title,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val metaLine = buildString {
                                                        append(formatAudioTime(audio.durationMs))
                                                        append(" · Page $pageNum")
                                                        if (tsLabel.isNotBlank()) append(" · $tsLabel")
                                                    }
                                                    Text(metaLine, fontSize = 11.sp, color = colors.textSecondary)
                                                }
                                                IconButton(onClick = { renamingAudio = audio }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Rename audio", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(onClick = { onShareAudio(audio) }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Default.Share, contentDescription = "Share audio", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(onClick = { onDeleteAudio(audio) }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete audio", tint = Color(0xFFFF6B63), modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OverviewTab.BOOKMARKS -> {
                            val bookmarked = state.pages.mapIndexedNotNull { idx, p -> if (p.bookmarked) idx to p else null }
                            Column(
                                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (bookmarked.isEmpty()) {
                                    Text(tr("No bookmarked pages yet. Tap the bookmark icon on any page."), color = colors.textSecondary, fontSize = 13.sp)
                                } else {
                                    bookmarked.forEach { (idx, page) ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.surfaceBar,
                                            modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                        ) {
                                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                AsyncPageThumbnail(
                                                    page = page,
                                                    pageNumber = idx + 1,
                                                    modifier = Modifier.width(38.dp).height(52.dp).clip(RoundedCornerShape(5.dp)),
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Icon(Icons.Default.Bookmark, null, tint = Color(0xFFFFC107), modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Page ${idx + 1}", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                                IconButton(onClick = { onToggleBookmark(page.id) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove bookmark", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-Select Bottom Action Bar (Select All, Copy, Paste, Duplicate, Bookmark, Split, Merge, Move to Trash)
                if (selectMode && activeTab == OverviewTab.PAGES) {
                    val orderedSelectedIds = workingPages.filter { it.id in selectedPageIds }.map { it.id }
                    val allSelected = selectedPageIds.size == workingPages.size && workingPages.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${selectedPageIds.size} of ${workingPages.size} selected",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                TextButton(
                                    onClick = {
                                        selectedPageIds = if (allSelected) emptySet() else workingPages.map { it.id }.toSet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp),
                                ) {
                                    Icon(Icons.Default.SelectAll, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (allSelected) "Deselect All" else "Select All", color = colors.accentBlue, fontSize = 12.sp)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OverviewBatchActionChip(
                                    icon = Icons.Default.ContentCopy,
                                    label = "Copy",
                                    enabled = orderedSelectedIds.isNotEmpty(),
                                    onClick = {
                                        onCopyPages(orderedSelectedIds)
                                        clipboardRevision++
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.ContentPaste,
                                    label = if (copiedCount > 0) "Paste ($copiedCount)" else "Paste",
                                    enabled = hasCopiedPages,
                                    onClick = {
                                        onPasteCopiedPages()
                                        clipboardRevision++
                                        selectMode = false
                                        selectedPageIds = emptySet()
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.Add,
                                    label = "Duplicate",
                                    enabled = orderedSelectedIds.isNotEmpty(),
                                    onClick = {
                                        onBatchDuplicatePages(orderedSelectedIds)
                                        selectMode = false
                                        selectedPageIds = emptySet()
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.BookmarkBorder,
                                    label = "Bookmark",
                                    enabled = selectedPageIds.isNotEmpty(),
                                    onClick = {
                                        onBatchBookmark(selectedPageIds)
                                        selectMode = false
                                        selectedPageIds = emptySet()
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.CallSplit,
                                    label = "Split",
                                    enabled = orderedSelectedIds.isNotEmpty(),
                                    onClick = {
                                        onOpenSplitPages(orderedSelectedIds)
                                        selectMode = false
                                        selectedPageIds = emptySet()
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.MergeType,
                                    label = "Merge",
                                    enabled = true,
                                    onClick = {
                                        onOpenMergeNotes()
                                    },
                                )
                                OverviewBatchActionChip(
                                    icon = Icons.Default.Delete,
                                    label = "Trash",
                                    tint = Color(0xFFFF6B63),
                                    enabled = selectedPageIds.isNotEmpty() && selectedPageIds.size < workingPages.size,
                                    onClick = {
                                        onMovePagesToTrash(selectedPageIds)
                                        selectMode = false
                                        selectedPageIds = emptySet()
                                    },
                                )
                            }
                        }
                    }
                }

                // Persistent Search Bar pinned at bottom
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = colors.textSecondary) },
                    placeholder = { Text(tr("Search document…"), fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // Inline Dialog: Add Specific Page to Outline
    outlineTargetPage?.let { (page, idx) ->
        var heading by remember(page.id) { mutableStateOf("Section — Page ${idx + 1}") }
        AlertDialog(
            onDismissRequest = { outlineTargetPage = null },
            title = { Text("Add Page ${idx + 1} to Outline") },
            text = {
                OutlinedTextField(
                    value = heading,
                    onValueChange = { heading = it },
                    label = { Text(tr("Outline heading")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (heading.isNotBlank()) onAddOutlineForPage(page.id, heading.trim())
                    outlineTargetPage = null
                }) { Text(tr("Add")) }
            },
            dismissButton = { TextButton(onClick = { outlineTargetPage = null }) { Text(tr("Cancel")) } },
        )
    }

    // Inline Dialog: Add Quick Annotation to Specific Page
    annotationTargetPage?.let { (page, idx) ->
        var noteText by remember(page.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { annotationTargetPage = null },
            title = { Text("Add Annotation — Page ${idx + 1}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text(tr("Annotation comment or quote")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = noteText.isNotBlank(),
                    onClick = {
                        onAddAnnotationForPage(page.id, noteText.trim())
                        annotationTargetPage = null
                    },
                ) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { annotationTargetPage = null }) { Text(tr("Cancel")) } },
        )
    }

    // Inline Dialog: Rename Audio Clip
    renamingAudio?.let { audio ->
        var newName by remember(audio.id) { mutableStateOf(audio.title) }
        AlertDialog(
            onDismissRequest = { renamingAudio = null },
            title = { Text(tr("Rename Audio Clip")) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(tr("Clip title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameAudio(audio, newName)
                    renamingAudio = null
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { renamingAudio = null }) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
private fun OverviewBatchActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color? = null,
    onClick: () -> Unit,
) {
    val colors = com.fossnotes.core.designsystem.NoteinTheme.colors
    val contentTint = when {
        !enabled -> colors.textMuted.copy(alpha = 0.45f)
        tint != null -> tint
        else -> colors.textPrimary
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surfacePopover,
        border = BorderStroke(0.75.dp, if (enabled) colors.pillBorder else colors.pillBorder.copy(alpha = 0.4f)),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(icon, contentDescription = label, tint = contentTint, modifier = Modifier.size(16.dp))
            Text(tr(label), fontSize = 10.sp, color = contentTint, maxLines = 1)
        }
    }
}

@Composable
private fun AsyncPageThumbnail(
    page: PageModel,
    pageNumber: Int,
    modifier: Modifier = Modifier,
) {
    var bmp by remember(page.thumbnailPath, page.modifiedAt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(page.thumbnailPath, page.modifiedAt) {
        bmp = if (page.thumbnailPath.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = java.io.File(page.thumbnailPath)
                    if (!file.exists()) return@runCatching null
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
                    android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
                }.getOrNull()
            }
        } else {
            null
        }
    }
    val img = bmp
    if (img != null && !img.isRecycled) {
        Image(
            bitmap = img.asImageBitmap(),
            contentDescription = "Page $pageNumber",
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        PaperTemplatePreviewCanvas(
            theme = page.paperTheme,
            modifier = modifier,
        )
    }
}

