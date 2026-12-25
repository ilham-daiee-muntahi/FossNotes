package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private val TextQuickSwatches = listOf(
    0xFF1A1C1E.toInt(),
    0xFFD93829.toInt(),
    0xFF3E7BFA.toInt(),
    0xFF2E7D32.toInt(),
)

private val FillPresetSwatches = listOf(
    0x00000000, // Transparent / None
    0xFFFFFFFF.toInt(),
    0xFFFFF8E1.toInt(),
    0xFFE8F5E9.toInt(),
    0xFFE3F2FD.toInt(),
    0xFFFCE4EC.toInt(),
    0xFFF3E5F5.toInt(),
    0xFFFFE0B2.toInt(),
    0xFF2C2C2E.toInt(),
    0xFF3E7BFA.toInt(),
    0xFFD93829.toInt(),
    0xFF2E7D32.toInt(),
)

/**
 * Floating Action Bar above a selected Text Box (Section 8):
 * Color Swatches + Fill Color Popover (transparent, presets, custom HSV wheel),
 * Text Style (Aa: Font picker, Font Size -/+, Line Spacing -/+, B/I/U, Align),
 * Cut, Copy/Duplicate, Delete, and More (...).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextBoxFloatingBar(
    item: TextBoxItem,
    onUpdate: (TextBoxItem) -> Unit,
    onEditFull: () -> Unit,
    onCut: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var activeSubPopover by remember(item.id) { mutableStateOf<String?>(null) } // "fill" | "style" | null
    var showMoreMenu by remember(item.id) { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Main Floating Pill Toolbar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Quick text color dots
                TextQuickSwatches.forEach { argb ->
                    val selected = item.textColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) colors.accentBlue else Color.White.copy(alpha = 0.45f),
                                shape = CircleShape,
                            )
                            .clickable { onUpdate(item.copy(textColorArgb = argb, modifiedAt = System.currentTimeMillis())) },
                    )
                }

                // Fill Color swatch toggle
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (android.graphics.Color.alpha(item.backgroundColorArgb) > 0) {
                                Color(item.backgroundColorArgb)
                            } else {
                                Color(0xFF1F1F23)
                            },
                        )
                        .border(
                            width = if (activeSubPopover == "fill") 1.5.dp else 1.dp,
                            color = if (activeSubPopover == "fill") colors.accentBlue else colors.pillBorder,
                            shape = RoundedCornerShape(6.dp),
                        )
                        .clickable { activeSubPopover = if (activeSubPopover == "fill") null else "fill" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (android.graphics.Color.alpha(item.backgroundColorArgb) == 0) {
                        Canvas(modifier = Modifier.size(16.dp)) {
                            drawLine(Color(0xFFFF6B63), Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2.2f)
                        }
                    }
                }

                VerticalBarDivider()

                // Text Style (Aa) button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeSubPopover == "style") colors.drawerSelectedItemBg else Color.Transparent)
                        .clickable { activeSubPopover = if (activeSubPopover == "style") null else "style" }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Aa",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeSubPopover == "style") colors.accentBlue else colors.textPrimary,
                    )
                }

                IconButton(onClick = onEditFull, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Edit, "Edit text", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCut, "Cut", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCopy, "Copy", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF6B63), modifier = Modifier.size(17.dp))
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.MoreHoriz, "More", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (item.isLocked) "Unlock" else "Lock") },
                            leadingIcon = { Icon(if (item.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                            onClick = {
                                showMoreMenu = false
                                onUpdate(item.copy(isLocked = !item.isLocked))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(tr("Edit Text & Handwriting")) },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = {
                                showMoreMenu = false
                                onEditFull()
                            },
                        )
                    }
                }
            }
        }

        // Fill Color Popover (Transparent + Solid/Pastel Presets + Custom Color Wheel)
        if (activeSubPopover == "fill") {
            FillColorPopover(
                currentColorArgb = item.backgroundColorArgb,
                onSelectColor = { argb ->
                    onUpdate(item.copy(backgroundColorArgb = argb, modifiedAt = System.currentTimeMillis()))
                },
            )
        }

        // Text Style (Aa) Popover
        if (activeSubPopover == "style") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(292.dp),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Fonts row
                    Text(tr("Fonts"), fontSize = 12.sp, color = colors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val fonts = listOf(
                            "sans-serif" to "Default Font",
                            "serif" to "Serif",
                            "monospace" to "Mono",
                        ) + com.fossnotes.engine.canvas.BundledFontRegistry.bundledFamilies
                        fonts.forEach { (fam, label) ->
                            FilterChip(
                                selected = item.fontFamily == fam,
                                onClick = { onUpdate(item.copy(fontFamily = fam, modifiedAt = System.currentTimeMillis())) },
                                label = { Text(tr(label), fontSize = 11.sp) },
                            )
                        }
                    }

                    // Font Size (- / + stepper)
                    StepperControlRow(
                        label = "Font Size",
                        valueText = "${item.fontSizeSp.toInt()}",
                        onDecrement = {
                            onUpdate(item.copy(fontSizeSp = (item.fontSizeSp - 2f).coerceAtLeast(10f)))
                        },
                        onIncrement = {
                            onUpdate(item.copy(fontSizeSp = (item.fontSizeSp + 2f).coerceAtMost(64f)))
                        },
                    )

                    // Line Spacing (- / + stepper)
                    StepperControlRow(
                        label = "Line Spacing",
                        valueText = String.format(Locale.US, "%.1fx", item.lineSpacingMult),
                        onDecrement = {
                            onUpdate(item.copy(lineSpacingMult = (item.lineSpacingMult - 0.1f).coerceAtLeast(0.8f)))
                        },
                        onIncrement = {
                            onUpdate(item.copy(lineSpacingMult = (item.lineSpacingMult + 0.1f).coerceAtMost(2.5f)))
                        },
                    )

                    HorizontalDivider(color = colors.popoverDivider)

                    // Bold / Italic / Underline + Alignment
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StyleToggleIcon(Icons.Default.FormatBold, item.isBold) {
                                onUpdate(item.copy(isBold = !item.isBold))
                            }
                            StyleToggleIcon(Icons.Default.FormatItalic, item.isItalic) {
                                onUpdate(item.copy(isItalic = !item.isItalic))
                            }
                            StyleToggleIcon(Icons.Default.FormatUnderlined, item.isUnderline) {
                                onUpdate(item.copy(isUnderline = !item.isUnderline))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StyleToggleIcon(Icons.AutoMirrored.Filled.FormatAlignLeft, item.alignment == TextAlignment.START) {
                                onUpdate(item.copy(alignment = TextAlignment.START))
                            }
                            StyleToggleIcon(Icons.Default.FormatAlignCenter, item.alignment == TextAlignment.CENTER) {
                                onUpdate(item.copy(alignment = TextAlignment.CENTER))
                            }
                            StyleToggleIcon(Icons.AutoMirrored.Filled.FormatAlignRight, item.alignment == TextAlignment.END) {
                                onUpdate(item.copy(alignment = TextAlignment.END))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Floating Table Action Bar above a selected Table (Section 10):
 * "Move & select all" hint, Color Swatches, Text Style (Aa), Rows & Columns (-/+) editor,
 * Cut, Copy/Duplicate, Delete, and More (... -> Resize to Fit Content, Lock).
 */
@Composable
fun TableFloatingBar(
    table: TableItem,
    showMoveTooltip: Boolean,
    onUpdate: (TableItem) -> Unit,
    onUpdateDimensions: (rows: Int, cols: Int) -> Unit,
    onResizeToFitContent: () -> Unit,
    onEditCells: () -> Unit,
    onCut: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var activeSubPopover by remember(table.id) { mutableStateOf<String?>(null) } // "color" | "style" | "dims" | null
    var showMoreMenu by remember(table.id) { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showMoveTooltip) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.accentBlue,
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = tr("Move & select all · Drag top-left handle"),
                    fontSize = 11.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Header Fill Color Swatch
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(table.headerColorArgb))
                        .border(
                            width = if (activeSubPopover == "color") 2.dp else 1.dp,
                            color = if (activeSubPopover == "color") colors.accentBlue else Color.White.copy(alpha = 0.5f),
                            shape = CircleShape,
                        )
                        .clickable { activeSubPopover = if (activeSubPopover == "color") null else "color" },
                )

                // Text Style (Aa)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeSubPopover == "style") colors.drawerSelectedItemBg else Color.Transparent)
                        .clickable { activeSubPopover = if (activeSubPopover == "style") null else "style" }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(
                        "Aa",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeSubPopover == "style") colors.accentBlue else colors.textPrimary,
                    )
                }

                // Rows & Columns Editor toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (activeSubPopover == "dims") colors.drawerSelectedItemBg else Color.Transparent)
                        .clickable { activeSubPopover = if (activeSubPopover == "dims") null else "dims" }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(
                            Icons.Default.GridOn,
                            "Rows & Columns",
                            tint = if (activeSubPopover == "dims") colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("${table.rows}×${table.cols}", fontSize = 11.sp, color = colors.textPrimary)
                    }
                }

                VerticalBarDivider()

                IconButton(onClick = onEditCells, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Edit, "Edit cells", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCut, "Cut", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCopy, "Copy", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF6B63), modifier = Modifier.size(17.dp))
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.MoreHoriz, "More", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(tr("Resize to Fit Content")) },
                            onClick = {
                                showMoreMenu = false
                                onResizeToFitContent()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (table.isLocked) "Unlock" else "Lock") },
                            leadingIcon = { Icon(if (table.isLocked) Icons.Default.LockOpen else Icons.Default.Lock, null) },
                            onClick = {
                                showMoreMenu = false
                                onUpdate(table.copy(isLocked = !table.isLocked))
                            },
                        )
                    }
                }
            }
        }

        if (activeSubPopover == "color") {
            FillColorPopover(
                currentColorArgb = table.headerColorArgb,
                onSelectColor = { argb -> onUpdate(table.copy(headerColorArgb = argb)) },
            )
        }

        if (activeSubPopover == "style") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(240.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StepperControlRow(
                        label = "Font Size",
                        valueText = "${table.fontSizeSp.toInt()}",
                        onDecrement = { onUpdate(table.copy(fontSizeSp = (table.fontSizeSp - 2f).coerceAtLeast(10f))) },
                        onIncrement = { onUpdate(table.copy(fontSizeSp = (table.fontSizeSp + 2f).coerceAtMost(36f))) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextQuickSwatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        if (table.textColorArgb == argb) 2.dp else 1.dp,
                                        if (table.textColorArgb == argb) colors.accentBlue else Color.Gray,
                                        CircleShape,
                                    )
                                    .clickable { onUpdate(table.copy(textColorArgb = argb)) },
                            )
                        }
                    }
                }
            }
        }

        if (activeSubPopover == "dims") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(240.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Rows & Columns"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    StepperControlRow(
                        label = "Rows",
                        valueText = "${table.rows}",
                        onDecrement = { if (table.rows > 1) onUpdateDimensions(table.rows - 1, table.cols) },
                        onIncrement = { if (table.rows < 16) onUpdateDimensions(table.rows + 1, table.cols) },
                    )
                    StepperControlRow(
                        label = "Columns",
                        valueText = "${table.cols}",
                        onDecrement = { if (table.cols > 1) onUpdateDimensions(table.rows, table.cols - 1) },
                        onIncrement = { if (table.cols < 12) onUpdateDimensions(table.rows, table.cols + 1) },
                    )
                }
            }
        }
    }
}

/**
 * Floating Action Bar above a selected Image (Crop, Duplicate, Cut, Copy, Lock, Delete, More:
 * Reset Aspect Ratio, Flip Horizontal, Flip Vertical, Save as Sticker, Save to Album).
 */
@Composable
fun ImageFloatingBar(
    image: com.fossnotes.core.model.ImageItem,
    onCrop: () -> Unit,
    onDuplicate: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
    onResetAspectRatio: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onSaveAsSticker: () -> Unit,
    onSaveToAlbum: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var showMoreMenu by remember(image.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfacePopover,
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 10.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!image.isSticker || image.filePath.isNotBlank()) {
                TextButton(
                    onClick = onCrop,
                    modifier = Modifier.height(32.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(tr("Crop"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accentBlue)
                }
                VerticalBarDivider()
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Add, "Duplicate", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.ContentCut, "Cut", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.ContentCopy, "Copy", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onToggleLock, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = if (image.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = if (image.isLocked) "Unlock" else "Lock",
                    tint = if (image.isLocked) colors.accentBlue else colors.iconPrimary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF6B63), modifier = Modifier.size(17.dp))
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.MoreHoriz, "More", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = colors.surfacePopover,
                ) {
                    DropdownMenuItem(
                        text = { Text(tr("Reset Aspect Ratio"), color = colors.textPrimary) },
                        onClick = { showMoreMenu = false; onResetAspectRatio() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Flip Horizontal"), color = colors.textPrimary) },
                        onClick = { showMoreMenu = false; onFlipHorizontal() },
                    )
                    DropdownMenuItem(
                        text = { Text(tr("Flip Vertical"), color = colors.textPrimary) },
                        onClick = { showMoreMenu = false; onFlipVertical() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
                    DropdownMenuItem(
                        text = { Text(tr("Save as Sticker"), color = colors.accentBlue) },
                        onClick = { showMoreMenu = false; onSaveAsSticker() },
                    )
                    if (image.filePath.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text(tr("Save to Album"), color = colors.textPrimary) },
                            onClick = { showMoreMenu = false; onSaveToAlbum() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-featured Lasso Selection Floating Action Bar with Color + Opacity % popover,
 * Duplicate, Copy, Cut, Save as Sticker, Delete, and Clear.
 */
@Composable
fun LassoFloatingBar(
    selectedCount: Int,
    customColors: List<Int>,
    onRecolor: (Int) -> Unit,
    onSaveCustomColor: (Int) -> Unit,
    onRemoveCustomColor: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onSaveAsSticker: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var showColorPopover by remember { mutableStateOf(false) }
    var lastPickedColor by remember { mutableIntStateOf(0xFF3E7BFA.toInt()) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 10.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "$selectedCount",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accentBlue,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                CheckeredColorDot(
                    colorArgb = lastPickedColor,
                    size = 22.dp,
                    borderColor = if (showColorPopover) colors.accentBlue else colors.pillBorder,
                    borderWidth = if (showColorPopover) 2.dp else 1.dp,
                    modifier = Modifier.clickable { showColorPopover = !showColorPopover },
                )
                VerticalBarDivider()
                IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Add, "Duplicate", tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCopy, "Copy", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ContentCut, "Cut", tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                TextButton(
                    onClick = onSaveAsSticker,
                    modifier = Modifier.height(30.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(tr("Sticker"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.accentBlue)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Delete, "Delete", tint = Color(0xFFFF6B63), modifier = Modifier.size(17.dp))
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.height(30.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(tr("Done"), fontSize = 11.sp, color = colors.textSecondary)
                }
            }
        }

        if (showColorPopover) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(292.dp),
            ) {
                UnifiedColorOpacityPicker(
                    presetColors = com.fossnotes.core.designsystem.InkColorPalette.PEN_COLORS,
                    selectedColorArgb = lastPickedColor,
                    customColors = customColors,
                    onSelectColor = { c ->
                        lastPickedColor = c
                        onRecolor(c)
                    },
                    onSaveCustomColor = onSaveCustomColor,
                    onRemoveCustomColor = onRemoveCustomColor,
                    title = "Recolor Selection",
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

/**
 * Floating Long-Press Paste & Quick-Insert Popup shown at the exact press location on the canvas.
 */
@Composable
fun LongPressPastePopup(
    pasteLabel: String?,
    onPaste: () -> Unit,
    onInsertTextBox: () -> Unit,
    onInsertImage: () -> Unit,
    onInsertSticker: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfacePopover,
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (pasteLabel != null) {
                Button(
                    onClick = { onPaste(); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text(pasteLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                VerticalBarDivider()
            }
            TextButton(
                onClick = { onInsertTextBox(); onDismiss() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp),
            ) { Text(tr("Text"), fontSize = 12.sp, color = colors.textPrimary) }
            TextButton(
                onClick = { onInsertImage(); onDismiss() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp),
            ) { Text(tr("Image"), fontSize = 12.sp, color = colors.textPrimary) }
            TextButton(
                onClick = { onInsertSticker(); onDismiss() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(32.dp),
            ) { Text(tr("Sticker"), fontSize = 12.sp, color = colors.textPrimary) }
        }
    }
}

/**
 * Fill Color Popover featuring transparent/none, preset solid & pastel swatches, HSV Color Wheel,
 * hex code input, and 0–100% Opacity slider.
 */
@Composable
private fun FillColorPopover(
    currentColorArgb: Int,
    onSelectColor: (Int) -> Unit,
) {
    val colors = NoteinTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfacePopover,
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 10.dp,
        modifier = Modifier.width(292.dp),
    ) {
        UnifiedColorOpacityPicker(
            presetColors = FillPresetSwatches,
            selectedColorArgb = currentColorArgb,
            onSelectColor = onSelectColor,
            allowZeroOpacity = true,
            title = "Fill Color & Opacity",
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun StepperControlRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(tr(label), fontSize = 13.sp, color = colors.textPrimary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF323238))
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Remove, "Decrease", tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
            }
            Text(valueText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF323238))
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, "Increase", tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun StyleToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = NoteinTheme.colors
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) colors.drawerSelectedItemBg else Color(0xFF1F1F23))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) colors.accentBlue else colors.iconPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun VerticalBarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(18.dp)
            .background(Color(0xFF44444A)),
    )
}

/**
 * Interactive drag-or-tap "Select rows and columns" visual grid picker (up to 8 × 8, e.g. 6 × 7).
 */
@Composable
fun InteractiveTableDimensionPickerDialog(
    onDismiss: () -> Unit,
    onInsert: (rows: Int, cols: Int) -> Unit,
) {
    val colors = NoteinTheme.colors
    val maxGrid = 8
    var selectedRows by remember { mutableIntStateOf(6) }
    var selectedCols by remember { mutableIntStateOf(7) }
    var gridSizePx by remember { mutableFloatStateOf(1f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfacePopover,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Select rows and columns"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text("$selectedRows × $selectedCols", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.accentBlue)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(tr("Drag or tap across the grid to choose dimensions"), fontSize = 12.sp, color = colors.textSecondary)
                Box(
                    modifier = Modifier
                        .size(252.dp)
                        .pointerInput(Unit) {
                            gridSizePx = size.width.toFloat().coerceAtLeast(1f)
                            detectDragGestures { change, _ ->
                                change.consume()
                                val cell = gridSizePx / maxGrid
                                selectedCols = ((change.position.x / cell).toInt() + 1).coerceIn(1, maxGrid)
                                selectedRows = ((change.position.y / cell).toInt() + 1).coerceIn(1, maxGrid)
                            }
                        },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 1..maxGrid) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 1..maxGrid) {
                                    val active = r <= selectedRows && c <= selectedCols
                                    Box(
                                        modifier = Modifier
                                            .size(27.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (active) colors.accentBlue.copy(alpha = 0.35f) else Color(0xFF1F1F23))
                                            .border(
                                                1.dp,
                                                if (active) colors.accentBlue else colors.pillBorder,
                                                RoundedCornerShape(5.dp),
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onInsert(selectedRows, selectedCols) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
            ) {
                Text("Insert $selectedRows × $selectedCols")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel"), color = colors.textSecondary) }
        },
    )
}
