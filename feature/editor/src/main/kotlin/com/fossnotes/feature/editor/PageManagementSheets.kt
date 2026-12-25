package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.engine.pdf.PdfDocumentEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val STUDIO_PAPER_PRESETS: List<PaperTheme> = PaperTheme.PRESETS + listOf(
    PaperTheme("sage", "Sage", 0xFFEEF5EC.toInt(), 0xFFC5D6C1.toInt(), 0xFF6B9B76.toInt()),
    PaperTheme("ice", "Ice", 0xFFEDF4FA.toInt(), 0xFFC3D5E6.toInt(), 0xFF5D89B3.toInt()),
)

private val STUDIO_LINE_COLORS: List<Pair<String, Int>> = listOf(
    "Soft Gray" to 0xFFD0D5DD.toInt(),
    "Slate" to 0xFF8C97A8.toInt(),
    "Blue" to 0xFF8AB4F8.toInt(),
    "Rose" to 0xFFE58C8A.toInt(),
    "Sage" to 0xFF81B29A.toInt(),
    "Amber" to 0xFFD9A760.toInt(),
    "Subtle Dark" to 0xFF39424E.toInt(),
)

/**
 * Miniature Paper Template preview canvas used inside both PaperTemplateStudioDialog and AddPageMenuSheet.
 */
@Composable
fun PaperTemplatePreviewCanvas(
    theme: PaperTheme,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(theme.backgroundColorArgb))
            .border(1.dp, Color(0x44888894), RoundedCornerShape(8.dp)),
    ) {
        val w = size.width
        val h = size.height
        val lineColor = Color(theme.lineColorArgb)
        val accentColor = Color(theme.accentColorArgb)
        // Scale spacing proportionally from ~1240px page width down to miniature preview width
        val scale = (w / 1240f).coerceAtLeast(0.05f)
        val step = (theme.spacingPx * scale).coerceIn(5f, 26f)
        val strokeW = 1f

        when (theme.style) {
            PaperStyle.BLANK -> Unit
            PaperStyle.RULED -> {
                var y = step * 1.8f
                while (y < h - 4f) {
                    drawLine(lineColor, Offset(4f, y), Offset(w - 4f, y), strokeWidth = strokeW)
                    y += step
                }
                drawLine(accentColor.copy(alpha = 0.65f), Offset(w * 0.16f, 0f), Offset(w * 0.16f, h), strokeWidth = 1.2f)
            }
            PaperStyle.SQUARE_GRID -> {
                var x = step
                while (x < w) {
                    drawLine(lineColor, Offset(x, 0f), Offset(x, h), strokeWidth = strokeW)
                    x += step
                }
                var y = step
                while (y < h) {
                    drawLine(lineColor, Offset(0f, y), Offset(w, y), strokeWidth = strokeW)
                    y += step
                }
            }
            PaperStyle.DOT_GRID -> {
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        drawCircle(lineColor, radius = 1.2f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
            PaperStyle.CORNELL -> {
                val topH = h * 0.14f
                val botY = h * 0.80f
                val cueX = w * 0.30f
                drawLine(accentColor, Offset(0f, topH), Offset(w, topH), strokeWidth = 1.4f)
                drawLine(accentColor, Offset(0f, botY), Offset(w, botY), strokeWidth = 1.4f)
                drawLine(accentColor, Offset(cueX, topH), Offset(cueX, botY), strokeWidth = 1.4f)
                var y = topH + step
                while (y < botY - 2f) {
                    drawLine(lineColor, Offset(cueX + 3f, y), Offset(w - 4f, y), strokeWidth = strokeW)
                    y += step
                }
            }
            PaperStyle.TWO_COLUMN -> {
                drawLine(accentColor, Offset(w * 0.5f, 4f), Offset(w * 0.5f, h - 4f), strokeWidth = 1.4f)
                var y = step * 1.5f
                while (y < h - 4f) {
                    drawLine(lineColor, Offset(4f, y), Offset(w * 0.47f, y), strokeWidth = strokeW)
                    drawLine(lineColor, Offset(w * 0.53f, y), Offset(w - 4f, y), strokeWidth = strokeW)
                    y += step
                }
            }
            PaperStyle.MUSIC_STAFF -> {
                val staffGap = (step * 0.45f).coerceIn(2.5f, 6f)
                var groupTop = step * 1.4f
                while (groupTop + staffGap * 4 < h - 4f) {
                    for (line in 0 until 5) {
                        val y = groupTop + line * staffGap
                        drawLine(lineColor, Offset(6f, y), Offset(w - 6f, y), strokeWidth = strokeW)
                    }
                    groupTop += staffGap * 4 + step * 1.4f
                }
            }
            PaperStyle.PLANNER -> {
                val headerY = h * 0.14f
                drawLine(accentColor, Offset(4f, headerY), Offset(w - 4f, headerY), strokeWidth = 1.4f)
                drawLine(accentColor.copy(alpha = 0.7f), Offset(w * 0.60f, headerY), Offset(w * 0.60f, h - 4f), strokeWidth = 1.2f)
                var y = headerY + step
                while (y < h - 4f) {
                    drawLine(lineColor, Offset(6f, y), Offset(w - 6f, y), strokeWidth = strokeW)
                    y += step
                }
            }
        }
    }
}

/**
 * Paper Template Studio Dialog — live preview + style + spacing + line color + paper tint.
 * Reused for BOTH "Change Page Template" and "Add Page with Custom Template".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperTemplateStudioDialog(
    title: String = "Paper Template Studio",
    confirmLabel: String = "Apply Template",
    initialTheme: PaperTheme,
    onDismiss: () -> Unit,
    onConfirm: (PaperTheme) -> Unit,
) {
    var style by remember(initialTheme) { mutableStateOf(initialTheme.style) }
    var bgColor by remember(initialTheme) { mutableIntStateOf(initialTheme.backgroundColorArgb) }
    var lineColor by remember(initialTheme) { mutableIntStateOf(initialTheme.lineColorArgb) }
    var accentColor by remember(initialTheme) { mutableIntStateOf(initialTheme.accentColorArgb) }
    var spacingPx by remember(initialTheme) { mutableFloatStateOf(initialTheme.spacingPx.coerceIn(32f, 96f)) }
    var presetId by remember(initialTheme) { mutableStateOf(initialTheme.id) }
    var presetName by remember(initialTheme) { mutableStateOf(initialTheme.displayName) }

    val previewTheme = PaperTheme(
        id = presetId,
        displayName = presetName,
        backgroundColorArgb = bgColor,
        lineColorArgb = lineColor,
        accentColorArgb = accentColor,
        spacingPx = spacingPx,
        style = style,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live Miniature Preview
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    PaperTemplatePreviewCanvas(
                        theme = previewTheme,
                        modifier = Modifier
                            .width(120.dp)
                            .aspectRatio(0.72f),
                    )
                }

                // Style Selector
                Text(tr("Paper Layout"), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PaperStyle.entries.forEach { st ->
                        FilterChip(
                            selected = style == st,
                            onClick = { style = st },
                            label = { Text(tr(st.displayName), fontSize = 12.sp) },
                        )
                    }
                }

                // Paper Tint Swatches
                Text(tr("Paper Tint"), style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    STUDIO_PAPER_PRESETS.forEach { p ->
                        val selected = bgColor == p.backgroundColorArgb
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(p.backgroundColorArgb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        presetId = p.id
                                        presetName = p.displayName
                                        bgColor = p.backgroundColorArgb
                                        lineColor = p.lineColorArgb
                                        accentColor = p.accentColorArgb
                                    },
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(tr(p.displayName), fontSize = 10.sp)
                        }
                    }
                }

                // Line Spacing & Line Color (for non-Blank layouts)
                if (style != PaperStyle.BLANK) {
                    Text("Line / Grid Spacing: ${spacingPx.toInt()} px", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = spacingPx,
                        onValueChange = { spacingPx = it },
                        valueRange = 32f..96f,
                    )

                    Text(tr("Line Color"), style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        STUDIO_LINE_COLORS.forEach { (_, argb) ->
                            val selected = lineColor == argb
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape,
                                    )
                                    .clickable { lineColor = argb },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(previewTheme) }) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
        },
    )
}

/**
 * Add Page Menu Sheet:
 * - Quick Paper Template tiles (Line/Ruled, Blank, Square/Grid, Dot, Cornell, 2-Column, Music, Planner)
 * - Paper Template Studio (custom spacing, colors, tints)
 * - Photo Library (insert photo as page)
 * - Camera (take photo as page)
 * - Add Page(s) from PDF (opens visual PDF page range selector)
 * - Add Entire PDF
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPageMenuSheet(
    currentTheme: PaperTheme,
    onDismiss: () -> Unit,
    onAddTemplatePage: (PaperTheme) -> Unit,
    onOpenTemplateStudio: () -> Unit,
    onAddFromPhotoLibrary: () -> Unit,
    onAddFromCamera: () -> Unit,
    onAddPagesFromPdf: () -> Unit,
    onAddEntirePdf: () -> Unit,
) {
    val colors = NoteinTheme.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = tr("Add Page"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )

            // Quick visual paper template strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val quickStyles = listOf(
                    PaperStyle.RULED to "Line",
                    PaperStyle.BLANK to "Blank",
                    PaperStyle.SQUARE_GRID to "Square",
                    PaperStyle.DOT_GRID to "Dot",
                    PaperStyle.CORNELL to "Cornell",
                    PaperStyle.TWO_COLUMN to "2-Col",
                    PaperStyle.MUSIC_STAFF to "Music",
                    PaperStyle.PLANNER to "Planner",
                )
                quickStyles.forEach { (st, label) ->
                    val theme = currentTheme.copy(style = st)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onDismiss()
                                onAddTemplatePage(theme)
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        PaperTemplatePreviewCanvas(
                            theme = theme,
                            modifier = Modifier
                                .width(56.dp)
                                .height(74.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(tr(label), fontSize = 11.sp, color = colors.textPrimary, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(horizontal = 16.dp))

            ListItem(
                leadingContent = { Icon(Icons.Default.Palette, null, tint = colors.accentBlue) },
                headlineContent = { Text(tr("Paper Template Studio…"), color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                supportingContent = { Text(tr("Customize layout, line spacing, tint & line color"), color = colors.textSecondary, fontSize = 12.sp) },
                modifier = Modifier.clickable { onDismiss(); onOpenTemplateStudio() },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.AddPhotoAlternate, null, tint = colors.accentBlue) },
                headlineContent = { Text(tr("Photo Library"), color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                supportingContent = { Text(tr("Insert a photo from your device as a new page"), color = colors.textSecondary, fontSize = 12.sp) },
                modifier = Modifier.clickable { onDismiss(); onAddFromPhotoLibrary() },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.CameraAlt, null, tint = colors.accentBlue) },
                headlineContent = { Text(tr("Camera"), color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                supportingContent = { Text(tr("Take a photo and add it as a new page"), color = colors.textSecondary, fontSize = 12.sp) },
                modifier = Modifier.clickable { onDismiss(); onAddFromCamera() },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.Description, null, tint = colors.accentBlue) },
                headlineContent = { Text(tr("Add Page from PDF"), color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                supportingContent = { Text(tr("Pick specific pages or ranges from a PDF"), color = colors.textSecondary, fontSize = 12.sp) },
                modifier = Modifier.clickable { onDismiss(); onAddPagesFromPdf() },
            )
            ListItem(
                leadingContent = { Icon(Icons.Default.PictureAsPdf, null, tint = colors.accentBlue) },
                headlineContent = { Text(tr("Add the Entire PDF"), color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                supportingContent = { Text(tr("Append every page of a PDF into this note"), color = colors.textSecondary, fontSize = 12.sp) },
                modifier = Modifier.clickable { onDismiss(); onAddEntirePdf() },
            )
        }
    }
}

/**
 * Visual PDF Page Selector Dialog with thumbnail grid + quick range parser (e.g. "1, 3-5, 8").
 */
@Composable
fun PdfPageRangePickerDialog(
    pdfFile: File,
    displayName: String,
    pageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
) {
    val colors = NoteinTheme.colors
    var selectedIndices by remember(pdfFile.absolutePath) { mutableStateOf<Set<Int>>(setOf(0)) }
    var rangeText by remember(pdfFile.absolutePath) { mutableStateOf("1") }
    val thumbnails = remember(pdfFile.absolutePath) { mutableStateMapOf<Int, Bitmap>() }
    var loadingThumbs by remember(pdfFile.absolutePath) { mutableStateOf(true) }

    LaunchedEffect(pdfFile.absolutePath, pageCount) {
        loadingThumbs = true
        val maxPreview = minOf(pageCount, 60)
        val batchSize = 12
        var start = 0
        while (start < maxPreview) {
            val end = minOf(start + batchSize, maxPreview)
            val batch = withContext(Dispatchers.IO) {
                PdfDocumentEngine.renderPdfThumbnailsBatch(pdfFile, (start until end).toList(), targetWidthPx = 220)
            }
            thumbnails.putAll(batch)
            loadingThumbs = false
            start = end
        }
        loadingThumbs = false
    }

    DisposableEffect(pdfFile.absolutePath) {
        onDispose {
            thumbnails.values.forEach { if (!it.isRecycled) it.recycle() }
            thumbnails.clear()
        }
    }

    fun applyRangeExpression(expr: String) {
        val parsed = LinkedHashSet<Int>()
        expr.split(',', ';', ' ').forEach { token ->
            val t = token.trim()
            if (t.isEmpty()) return@forEach
            if ('-' in t) {
                val parts = t.split('-')
                val a = parts.getOrNull(0)?.trim()?.toIntOrNull()
                val b = parts.getOrNull(1)?.trim()?.toIntOrNull()
                if (a != null && b != null) {
                    val lo = minOf(a, b).coerceIn(1, pageCount)
                    val hi = maxOf(a, b).coerceIn(1, pageCount)
                    for (p in lo..hi) parsed.add(p - 1)
                }
            } else {
                val p = t.toIntOrNull()
                if (p != null && p in 1..pageCount) parsed.add(p - 1)
            }
        }
        if (parsed.isNotEmpty()) selectedIndices = parsed
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(tr("Select PDF Pages"), fontWeight = FontWeight.Bold)
                Text(
                    "$displayName ($pageCount pages)",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        label = { Text(tr("Range (e.g. 1, 3-5)"), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { applyRangeExpression(rangeText) }) {
                        Text(tr("Apply"), fontSize = 12.sp)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selectedIndices.size} selected", fontSize = 12.sp, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { selectedIndices = (0 until pageCount).toSet() }) { Text(tr("Select All"), fontSize = 12.sp) }
                        TextButton(onClick = { selectedIndices = emptySet() }) { Text(tr("Clear"), fontSize = 12.sp) }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 320.dp),
                ) {
                    if (loadingThumbs && thumbnails.isEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(pageCount) { idx ->
                                val chosen = idx in selectedIndices
                                val bmp = thumbnails[idx]
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.74f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White)
                                            .border(
                                                width = if (chosen) 2.5.dp else 1.dp,
                                                color = if (chosen) colors.accentBlue else colors.pillBorder,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                            .clickable {
                                                selectedIndices = if (chosen) selectedIndices - idx else selectedIndices + idx
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (bmp != null && !bmp.isRecycled) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "PDF page ${idx + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text("P${idx + 1}", color = Color.DarkGray, fontSize = 12.sp)
                                        }
                                        if (chosen) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.accentBlue),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                    }
                                    Text("${idx + 1}", fontSize = 11.sp, color = if (chosen) colors.accentBlue else colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedIndices.isNotEmpty(),
                onClick = { onConfirm(selectedIndices.sorted()) },
            ) {
                Text("Insert ${selectedIndices.size} Page(s)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
        },
    )
}

/**
 * Split Selected Pages Dialog: extracts chosen pages into a brand-new note,
 * with optional toggle to move originals into the recoverable Page Trash.
 */
@Composable
fun SplitPagesDialog(
    currentNoteTitle: String,
    selectedCount: Int,
    totalPageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (newTitle: String, removeOriginals: Boolean) -> Unit,
) {
    var title by remember(currentNoteTitle) { mutableStateOf("$currentNoteTitle (Split)") }
    val canRemoveOriginals = selectedCount < totalPageCount
    var removeOriginals by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split $selectedCount Page(s)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("Extract the selected page(s) with all ink, images, text boxes, and shapes into a new note."),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(tr("New note title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("Remove from current note"), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (canRemoveOriginals) "Moved to Page Trash (recoverable)" else "Keep at least 1 page in original note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = removeOriginals && canRemoveOriginals,
                        enabled = canRemoveOriginals,
                        onCheckedChange = { removeOriginals = it },
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title.trim().ifEmpty { "$currentNoteTitle (Split)" }, removeOriginals && canRemoveOriginals) }) {
                Text(tr("Create Note"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/**
 * Merge Notes Dialog: either append selected notes' pages into the current note,
 * or combine the current note + selected notes into a brand-new merged note.
 */
@Composable
fun MergeNotesDialog(
    currentNoteTitle: String,
    candidateNotes: List<NoteMeta>,
    onDismiss: () -> Unit,
    onAppendIntoCurrent: (List<String>) -> Unit,
    onCombineIntoNewNote: (List<String>, String) -> Unit,
) {
    var createNewMerged by remember { mutableStateOf(false) }
    var mergedTitle by remember(currentNoteTitle) { mutableStateOf("$currentNoteTitle (Merged)") }
    var chosenIds by remember { mutableStateOf<List<String>>(emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Merge Notes")) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !createNewMerged,
                        onClick = { createNewMerged = false },
                        label = { Text(tr("Append Here")) },
                    )
                    FilterChip(
                        selected = createNewMerged,
                        onClick = { createNewMerged = true },
                        label = { Text(tr("New Merged Note")) },
                    )
                }
                if (createNewMerged) {
                    OutlinedTextField(
                        value = mergedTitle,
                        onValueChange = { mergedTitle = it },
                        label = { Text(tr("Merged note title")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (candidateNotes.isEmpty()) {
                    Text(
                        tr("No other unlocked notes available to merge."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        candidateNotes.forEach { note ->
                            val selected = note.id in chosenIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        chosenIds = if (selected) chosenIds - note.id else chosenIds + note.id
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = {
                                        chosenIds = if (selected) chosenIds - note.id else chosenIds + note.id
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(note.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text("${note.totalPagesCount} page(s)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = chosenIds.isNotEmpty(),
                onClick = {
                    if (createNewMerged) {
                        onCombineIntoNewNote(chosenIds, mergedTitle.trim().ifEmpty { "Merged Note" })
                    } else {
                        onAppendIntoCurrent(chosenIds)
                    }
                },
            ) {
                Text(if (createNewMerged) "Combine (${chosenIds.size + 1})" else "Append (${chosenIds.size})")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
