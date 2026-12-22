package com.fossnotes.feature.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.model.AudioAttachment
import com.fossnotes.core.model.ExportFormat
import com.fossnotes.core.model.ExportOptions
import com.fossnotes.core.model.ExportScope
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.WatermarkConfig
import kotlinx.coroutines.launch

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
                    label = { Text("Text content") },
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
                    Text("Handwriting Input", style = MaterialTheme.typography.labelLarge)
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
                                "Write here with stylus or finger…",
                                color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { hwStrokes.clear() }) { Text("Clear Pad") }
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
                        FilterChip(selected = fontFamily == fam, onClick = { fontFamily = fam }, label = { Text(label) })
                    }
                    com.fossnotes.engine.canvas.BundledFontRegistry.bundledFamilies.forEach { (fam, label) ->
                        FilterChip(selected = fontFamily == fam, onClick = { fontFamily = fam }, label = { Text(label) })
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
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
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
                Text("Tap a cell to choose rows and columns:", style = MaterialTheme.typography.bodySmall)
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
                    }) { Text("+ Row") }
                    OutlinedButton(onClick = {
                        cells = cells.map { it + "" }
                    }) { Text("+ Col") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rCount = cells.size
                val cCount = cells.firstOrNull()?.size ?: 1
                onSave(table.copy(rows = rCount, cols = cCount, cells = cells, height = (rCount * 76f).coerceAtLeast(180f)))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StickerPickerDialog(
    customStickers: List<com.fossnotes.core.model.CustomSticker> = emptyList(),
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onPickCustomSticker: (com.fossnotes.core.model.CustomSticker) -> Unit = {},
    onRenameCustomSticker: (com.fossnotes.core.model.CustomSticker, String) -> Unit = { _, _ -> },
    onDeleteCustomSticker: (com.fossnotes.core.model.CustomSticker) -> Unit = {},
) {
    val emojiStickers = listOf(
        "⭐", "🔥", "✅", "❗", "❓", "💡", "📌", "📎",
        "🧠", "🧬", "🫀", "🦴", "🧪", "📐", "📊", "📚",
        "➡️", "⬆️", "⬇️", "🔄", "⚠️", "🎯", "🏆", "🔖",
    )
    var selectedTab by remember { mutableIntStateOf(if (customStickers.isNotEmpty()) 0 else 1) }
    var managingSticker by remember { mutableStateOf<com.fossnotes.core.model.CustomSticker?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sticker Library") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("My Stickers (${customStickers.size})") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Emoji") })
                }
                if (selectedTab == 0) {
                    if (customStickers.isEmpty()) {
                        Text(
                            text = "No custom stickers yet. Crop an image, select ink with Lasso, or capture a region and choose \"Save as Sticker\"!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "Tap to insert · Long-press to rename or delete",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                            tonalElevation = 2.dp,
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
                                                    Text("🖼", fontSize = 22.sp)
                                                }
                                            }
                                        }
                                        Text(
                                            text = sticker.name,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    ) {
                        emojiStickers.forEach { emoji ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier.size(52.dp).clickable { onPick(emoji) },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emoji, fontSize = 26.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    managingSticker?.let { sticker ->
        var newName by remember(sticker.id) { mutableStateOf(sticker.name) }
        AlertDialog(
            onDismissRequest = { managingSticker = null },
            title = { Text("Manage Sticker") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Sticker name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameCustomSticker(sticker, newName)
                    managingSticker = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteCustomSticker(sticker)
                        managingSticker = null
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { managingSticker = null }) { Text("Cancel") }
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
    onDismiss: () -> Unit,
    onExport: (ExportOptions) -> Unit,
) {
    var scope by remember { mutableStateOf(ExportScope.ALL_PAGES) }
    var selectedPages by remember { mutableStateOf(setOf(currentPageIndex)) }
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
        title = { Text("Export & Share") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Page Scope", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportScope.entries.forEach { s ->
                        FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.displayName) })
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

                Text("File Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExportFormat.entries.forEach { f ->
                        FilterChip(selected = format == f, onClick = { format = f }, label = { Text(f.displayName) })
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
                        label = { Text("Watermark text") },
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
            }) { Text("Export") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ExportSwitchRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
        title = { Text("Change Page Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Template Style", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaperStyle.entries.forEach { st ->
                        FilterChip(selected = style == st, onClick = { style = st }, label = { Text(st.displayName) })
                    }
                }
                Text("Paper Color", style = MaterialTheme.typography.labelLarge)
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
        confirmButton = { Button(onClick = { onApply(preset.copy(style = style)) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun AdjustMarginsDialog(
    page: PageModel,
    onDismiss: () -> Unit,
    onApply: (Float, Float, Float, Float) -> Unit,
) {
    var left by remember { mutableFloatStateOf(page.marginLeftPx) }
    var top by remember { mutableFloatStateOf(page.marginTopPx) }
    var right by remember { mutableFloatStateOf(page.marginRightPx) }
    var bottom by remember { mutableFloatStateOf(page.marginBottomPx) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Extended Margins") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Left: ${left.toInt()} px")
                Slider(value = left, onValueChange = { left = it }, valueRange = 0f..400f)
                Text("Right: ${right.toInt()} px")
                Slider(value = right, onValueChange = { right = it }, valueRange = 0f..400f)
                Text("Top: ${top.toInt()} px")
                Slider(value = top, onValueChange = { top = it }, valueRange = 0f..400f)
                Text("Bottom: ${bottom.toInt()} px")
                Slider(value = bottom, onValueChange = { bottom = it }, valueRange = 0f..400f)
            }
        },
        confirmButton = { Button(onClick = { onApply(left, top, right, bottom) }) { Text("Apply") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onApply(0f, 0f, 0f, 0f) }) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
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
) {
    val context = LocalContext.current
    var selectedText by remember {
        mutableStateOf(
            pageText.split(Regex("\\s+")).firstOrNull { it.length >= 4 } ?: pageText.take(60),
        )
    }
    var targetLang by remember { mutableStateOf(defaultTargetLang) }
    var noteComment by remember { mutableStateOf("") }
    var markupColor by remember { mutableIntStateOf(0x66FFEB3B) }

    LaunchedEffect(selectedText, instantDictionaryEnabled) {
        val firstWord = selectedText.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        if (instantDictionaryEnabled && firstWord.length >= 2) {
            onLookupWord(firstWord)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Study, Dictionary & Translate") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = selectedText,
                    onValueChange = { selectedText = it },
                    label = { Text("Selected word or passage") },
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
                    label = { Text("Annotation comment (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onMarkupText(QuoteMarkupKind.HIGHLIGHT, markupColor, selectedText, noteComment) }) {
                        Text("Highlight")
                    }
                    OutlinedButton(onClick = { onMarkupText(QuoteMarkupKind.UNDERLINE, markupColor, selectedText, noteComment) }) {
                        Text("Underline")
                    }
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("FossNotes", selectedText))
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                    OutlinedButton(onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, selectedText)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Follow App")) }
                    }) {
                        Text("Follow App")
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
                Text("Built-in Translation (Auto-Detect)", style = MaterialTheme.typography.labelLarge)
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
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/**
 * AI Assistant Sheet: Circle to Ask (Extract / Explain / Solve) + Document Summary.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiAssistantSheet(
    state: EditorUiState,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onRunCircleAction: (String, String) -> Unit,
    onGenerateSummary: () -> Unit,
    onInsertAnswerAsTextBox: (String) -> Unit,
) {
    var tabIndex by remember { mutableIntStateOf(initialTab) }
    var customQuestion by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Text("AI Assistant (BYOK)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Circle to Ask") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Document Summary") })
            }

            if (tabIndex == 0) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    state.aiRegionBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Selected region",
                            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(10.dp)),
                        )
                    }
                    if (state.aiExtractedText.isNotBlank()) {
                        Text("OCR Text: ${state.aiExtractedText}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onRunCircleAction("Extract Text", "") }) { Text("Extract Text") }
                        Button(onClick = { onRunCircleAction("Explain", "") }) { Text("Explain") }
                        Button(onClick = { onRunCircleAction("Solve", "") }) { Text("Solve") }
                    }
                    OutlinedTextField(
                        value = customQuestion,
                        onValueChange = { customQuestion = it },
                        label = { Text("Ask a follow-up question…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        enabled = customQuestion.isNotBlank() && !state.aiLoading,
                        onClick = { onRunCircleAction("Answer", customQuestion) },
                    ) { Text("Ask AI") }

                    if (state.aiLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    } else if (state.aiAnswer.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.aiAnswer, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { onInsertAnswerAsTextBox(state.aiAnswer) }) {
                                    Text("Insert into Page")
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(onClick = onGenerateSummary, enabled = !state.aiLoading) {
                        Text(if (state.documentSummary == null) "Generate Document Summary" else "Regenerate Summary")
                    }
                    if (state.aiLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                    state.documentSummary?.let { sum ->
                        Text("Overview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(sum.overview, style = MaterialTheme.typography.bodyMedium)
                        if (sum.keyPoints.isNotEmpty()) {
                            Text("Key Points", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            sum.keyPoints.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (sum.highlights.isNotEmpty()) {
                            Text("Highlights", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            sum.highlights.forEach { Text("★ $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (sum.keyTerms.isNotEmpty()) {
                            Text("Key Terms", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                sum.keyTerms.forEach { term ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                        Text(term, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
                                    }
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
 * Section 7: Page Overview, Bookmarks & Search sheet:
 *  - Header: Select (batch multi-page actions), editable document title with pencil rename icon, blue Done button
 *  - 5 Icon Tabs: 3-column Thumbnail Grid (with top-left bookmark, bottom-right ⋮ menu, dashed + tile),
 *    Outline / TOC, Annotations / Comments, Audio Recordings, Bookmarks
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
    onAddPage: () -> Unit,
    onDuplicatePage: (String) -> Unit,
    onRotatePage: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onDeletePage: (String) -> Unit,
    onBatchBookmark: (Set<String>) -> Unit = {},
    onBatchDeletePages: (Set<String>) -> Unit = {},
    onAddOutline: (String) -> Unit,
    onDeleteOutline: (String) -> Unit,
    onToggleRecordAudio: () -> Unit,
    onAttachAudio: () -> Unit,
    onPlayAudio: (AudioAttachment) -> Unit,
    onDeleteAudio: (AudioAttachment) -> Unit,
    onSearchQueryChange: (String) -> Unit,
) {
    val colors = com.fossnotes.core.designsystem.NoteinTheme.colors
    var activeTab by remember { mutableStateOf(initialTab) }
    var newOutlineTitle by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    var selectedPageIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header: Select | Editable Title + Pencil | Blue Done button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = {
                        selectMode = !selectMode
                        if (!selectMode) selectedPageIds = emptySet()
                    },
                ) {
                    Text(
                        text = if (selectMode) "Cancel" else "Select",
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
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = state.noteMeta?.title ?: "Document",
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Default.Edit,
                        contentDescription = "Rename",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text("Done", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            // Batch multi-page actions bar when Select mode is active
            if (selectMode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceBar,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.pillBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${selectedPageIds.size} selected", color = colors.textPrimary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                enabled = selectedPageIds.isNotEmpty(),
                                onClick = {
                                    onBatchBookmark(selectedPageIds)
                                    selectMode = false
                                    selectedPageIds = emptySet()
                                },
                            ) { Text("Bookmark", color = colors.accentBlue) }
                            TextButton(
                                enabled = selectedPageIds.isNotEmpty() && selectedPageIds.size < state.pages.size,
                                onClick = {
                                    onBatchDeletePages(selectedPageIds)
                                    selectMode = false
                                    selectedPageIds = emptySet()
                                },
                            ) { Text("Delete", color = Color(0xFFFF6B63)) }
                        }
                    }
                }
            }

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
                    OverviewTab.PAGES to androidx.compose.material.icons.Icons.Default.GridView,
                    OverviewTab.OUTLINES to androidx.compose.material.icons.Icons.Default.FormatListBulleted,
                    OverviewTab.ANNOTATIONS to androidx.compose.material.icons.Icons.Default.ChatBubbleOutline,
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

            // Search results (when searching)
            if (state.searchQuery.isNotBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (state.searchHits.isEmpty()) {
                        Text("No matches found.", color = colors.textSecondary, fontSize = 13.sp)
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
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 420.dp)) {
                when (activeTab) {
                    OverviewTab.PAGES -> {
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(state.pages.size, key = { state.pages[it].id }) { idx ->
                                val page = state.pages[idx]
                                val isCurrent = idx == state.currentPageIndex
                                val isChecked = page.id in selectedPageIds
                                var menuOpen by remember(page.id) { mutableStateOf(false) }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(132.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(page.paperTheme.backgroundColorArgb))
                                            .border(
                                                width = if (isCurrent || isChecked) 2.dp else 1.dp,
                                                color = when {
                                                    isChecked -> Color(0xFF4CAF50)
                                                    isCurrent -> colors.accentBlue
                                                    else -> colors.pillBorder
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                            )
                                            .clickable {
                                                if (selectMode) {
                                                    selectedPageIds = if (isChecked) selectedPageIds - page.id else selectedPageIds + page.id
                                                } else {
                                                    onJumpPage(idx)
                                                    onDismiss()
                                                }
                                            },
                                    ) {
                                        // Thumbnail image if available
                                        if (page.thumbnailPath.isNotBlank()) {
                                            val bmp = remember(page.thumbnailPath) {
                                                runCatching { android.graphics.BitmapFactory.decodeFile(page.thumbnailPath) }.getOrNull()
                                            }
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "Page ${idx + 1}",
                                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                    modifier = Modifier.matchParentSize(),
                                                )
                                            }
                                        }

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

                                        // Top-right selection checkmark in Select mode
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
                                                    Icon(
                                                        androidx.compose.material.icons.Icons.Default.Check,
                                                        null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }

                                        // Bottom-right ⋮ menu per page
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
                                                    androidx.compose.material.icons.Icons.Default.MoreVert,
                                                    contentDescription = "Page menu",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                            androidx.compose.material3.DropdownMenu(
                                                expanded = menuOpen,
                                                onDismissRequest = { menuOpen = false },
                                            ) {
                                                androidx.compose.material3.DropdownMenuItem(
                                                    text = { Text("Rotate 90°") },
                                                    leadingIcon = { Icon(Icons.Default.RotateRight, null) },
                                                    onClick = { menuOpen = false; onRotatePage(page.id) },
                                                )
                                                androidx.compose.material3.DropdownMenuItem(
                                                    text = { Text("Duplicate Page") },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                                    onClick = { menuOpen = false; onDuplicatePage(page.id) },
                                                )
                                                if (state.pages.size > 1) {
                                                    androidx.compose.material3.DropdownMenuItem(
                                                        text = { Text("Delete Page", color = Color(0xFFFF6B63)) },
                                                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF6B63)) },
                                                        onClick = { menuOpen = false; onDeletePage(page.id) },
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

                            // Dashed + tile at the end of the grid to append a new page
                            item(key = "add_page_tile") {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(132.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.surfaceBar)
                                            .clickable { onAddPage() },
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
                                    Text("Add", fontSize = 12.sp, color = colors.textSecondary)
                                }
                            }
                        }
                    }

                    OverviewTab.OUTLINES -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = newOutlineTitle,
                                    onValueChange = { newOutlineTitle = it },
                                    placeholder = { Text("Add outline for Page ${state.currentPageIndex + 1}") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(onClick = {
                                    if (newOutlineTitle.isNotBlank()) {
                                        onAddOutline(newOutlineTitle)
                                        newOutlineTitle = ""
                                    }
                                }) { Text("Add") }
                            }
                            if (state.outlines.isEmpty()) {
                                Text("No outlines yet.", color = colors.textSecondary, fontSize = 13.sp)
                            } else {
                                state.outlines.forEach { o ->
                                    val pIdx = state.pages.indexOfFirst { it.id == o.pageId }.coerceAtLeast(0)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.surfaceBar,
                                        modifier = Modifier.fillMaxWidth().clickable { onJumpPage(pIdx); onDismiss() },
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(o.title, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                                Text("Page ${pIdx + 1}", fontSize = 12.sp, color = colors.textSecondary)
                                            }
                                            IconButton(onClick = { onDeleteOutline(o.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete outline", tint = colors.textSecondary)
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
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (allQuotes.isEmpty()) {
                                Text("No annotations or comments yet.", color = colors.textSecondary, fontSize = 13.sp)
                            } else {
                                allQuotes.forEach { (idx, q) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.surfaceBar,
                                        modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("Page ${idx + 1} · ${q.kind.displayName}", fontWeight = FontWeight.SemiBold, color = colors.accentBlue, fontSize = 12.sp)
                                            if (q.quotedText.isNotBlank()) Text(q.quotedText, color = colors.textPrimary, fontSize = 13.sp)
                                            if (q.noteComment.isNotBlank()) Text(q.noteComment, color = colors.textSecondary, fontSize = 12.sp)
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
                                Button(onClick = onToggleRecordAudio) {
                                    Icon(if (state.isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (state.isRecordingAudio) "Stop Recording" else "Record Audio")
                                }
                                OutlinedButton(onClick = onAttachAudio) { Text("Attach File") }
                            }
                            if (state.audioAttachments.isEmpty()) {
                                Text("No audio recordings in this note.", color = colors.textSecondary, fontSize = 13.sp)
                            } else {
                                state.audioAttachments.forEach { audio ->
                                    val playing = state.playingAudioId == audio.id
                                    Surface(shape = RoundedCornerShape(10.dp), color = colors.surfaceBar, modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { onPlayAudio(audio) }) {
                                                Icon(if (playing) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = "Play", tint = colors.accentBlue)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(audio.title, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                                Text("${audio.durationMs / 1000}s", fontSize = 12.sp, color = colors.textSecondary)
                                            }
                                            IconButton(onClick = { onDeleteAudio(audio) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete audio", tint = colors.textSecondary)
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
                                Text("No bookmarked pages yet. Tap the bookmark icon on any page.", color = colors.textSecondary, fontSize = 13.sp)
                            } else {
                                bookmarked.forEach { (idx, page) ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.surfaceBar,
                                        modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                    ) {
                                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Bookmark, null, tint = Color(0xFFFFC107))
                                            Spacer(Modifier.width(10.dp))
                                            Text("Page ${idx + 1}", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                                            IconButton(onClick = { onToggleBookmark(page.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove bookmark", tint = colors.textSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Persistent Search Bar pinned at bottom (Section 7)
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                leadingIcon = { Icon(Icons.Default.Search, null, tint = colors.textSecondary) },
                placeholder = { Text("Search document…", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
