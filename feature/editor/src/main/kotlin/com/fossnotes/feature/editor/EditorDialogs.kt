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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatAlignRight
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Mic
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
    var text by remember { mutableStateOf(initial.text) }
    var fontFamily by remember { mutableStateOf(initial.fontFamily) }
    var fontSize by remember { mutableFloatStateOf(initial.fontSizeSp) }
    var lineSpacing by remember { mutableFloatStateOf(initial.lineSpacingMult) }
    var isBold by remember { mutableStateOf(initial.isBold) }
    var isItalic by remember { mutableStateOf(initial.isItalic) }
    var isUnderline by remember { mutableStateOf(initial.isUnderline) }
    var alignment by remember { mutableStateOf(initial.alignment) }
    var textColor by remember { mutableIntStateOf(initial.textColorArgb) }
    var showHandwritingPad by remember { mutableStateOf(false) }
    val hwStrokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var recognizing by remember { mutableStateOf(false) }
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
    var cells by remember {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickerPickerDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val stickers = listOf(
        "⭐", "🔥", "✅", "❗", "❓", "💡", "📌", "📎",
        "🧠", "🧬", "🫀", "🦴", "🧪", "📐", "📊", "📚",
        "➡️", "⬆️", "⬇️", "🔄", "⚠️", "🎯", "🏆", "🔖",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Sticker") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                stickers.forEach { emoji ->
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
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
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
 * Slide-out Page Overview Panel with Search + 4 switchable tabs: Pages, Outlines, Audio, Bookmarks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOverviewSheet(
    state: EditorUiState,
    initialTab: OverviewTab = OverviewTab.PAGES,
    onDismiss: () -> Unit,
    onJumpPage: (Int) -> Unit,
    onAddPage: () -> Unit,
    onDuplicatePage: (String) -> Unit,
    onRotatePage: (String) -> Unit,
    onToggleBookmark: (String) -> Unit,
    onDeletePage: (String) -> Unit,
    onAddOutline: (String) -> Unit,
    onDeleteOutline: (String) -> Unit,
    onToggleRecordAudio: () -> Unit,
    onAttachAudio: () -> Unit,
    onPlayAudio: (AudioAttachment) -> Unit,
    onDeleteAudio: (AudioAttachment) -> Unit,
    onSearchQueryChange: (String) -> Unit,
) {
    var activeTab by remember { mutableStateOf(initialTab) }
    var newOutlineTitle by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                placeholder = { Text("Search inside document (PDF, text, outlines)…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.searchQuery.isNotBlank()) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (state.searchHits.isEmpty()) {
                        Text("No matches found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        state.searchHits.forEach { hit ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onJumpPage(hit.pageIndex)
                                    onDismiss()
                                },
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Page ${hit.pageIndex + 1} · ${hit.source}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(hit.snippet, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = activeTab.ordinal) {
                OverviewTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = { Text(tab.label, maxLines = 1) },
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    OverviewTab.PAGES -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = onAddPage) {
                                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Page")
                            }
                        }
                        state.pages.forEachIndexed { idx, page ->
                            val isCurrent = idx == state.currentPageIndex
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Page ${idx + 1}", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${page.paperSpec.displayName} · ${page.paperTheme.style.displayName} · ${page.rotation.degrees}°",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    IconButton(onClick = { onToggleBookmark(page.id) }) {
                                        Icon(
                                            if (page.bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = "Bookmark",
                                        )
                                    }
                                    IconButton(onClick = { onRotatePage(page.id) }) {
                                        Icon(Icons.Default.RotateRight, contentDescription = "Rotate")
                                    }
                                    IconButton(onClick = { onDuplicatePage(page.id) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate")
                                    }
                                    if (state.pages.size > 1) {
                                        IconButton(onClick = { onDeletePage(page.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OverviewTab.OUTLINES -> {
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
                            Text("No outlines yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            state.outlines.forEach { o ->
                                val pIdx = state.pages.indexOfFirst { it.id == o.pageId }.coerceAtLeast(0)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth().clickable { onJumpPage(pIdx); onDismiss() },
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(o.title, fontWeight = FontWeight.Medium)
                                            Text("Page ${pIdx + 1}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        IconButton(onClick = { onDeleteOutline(o.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete outline")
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
                        if (allQuotes.isEmpty()) {
                            Text("No annotations or comments yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            allQuotes.forEach { (idx, q) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Page ${idx + 1} · ${q.kind.displayName}", fontWeight = FontWeight.Medium)
                                        if (q.quotedText.isNotBlank()) Text(q.quotedText, style = MaterialTheme.typography.bodySmall)
                                        if (q.noteComment.isNotBlank()) Text(q.noteComment, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }

                    OverviewTab.AUDIO -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onToggleRecordAudio) {
                                Icon(if (state.isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.isRecordingAudio) "Stop Recording" else "Record Audio")
                            }
                            OutlinedButton(onClick = onAttachAudio) { Text("Attach File") }
                        }
                        if (state.audioAttachments.isEmpty()) {
                            Text("No audio recordings in this note.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            state.audioAttachments.forEach { audio ->
                                val playing = state.playingAudioId == audio.id
                                Surface(shape = RoundedCornerShape(10.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onPlayAudio(audio) }) {
                                            Icon(if (playing) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = "Play")
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(audio.title, fontWeight = FontWeight.Medium)
                                            Text("${audio.durationMs / 1000}s", style = MaterialTheme.typography.bodySmall)
                                        }
                                        IconButton(onClick = { onDeleteAudio(audio) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete audio")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OverviewTab.BOOKMARKS -> {
                        val bookmarked = state.pages.mapIndexedNotNull { idx, p -> if (p.bookmarked) idx to p else null }
                        if (bookmarked.isEmpty()) {
                            Text("No bookmarked pages yet. Tap the bookmark icon on any page.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            bookmarked.forEach { (idx, page) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth().clickable { onJumpPage(idx); onDismiss() },
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Text("Page ${idx + 1}", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                        IconButton(onClick = { onToggleBookmark(page.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove bookmark")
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
}
