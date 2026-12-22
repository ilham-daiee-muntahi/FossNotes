package com.fossnotes.feature.editor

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
                            text = { Text("Edit Text & Handwriting") },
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
                    Text("Fonts", fontSize = 12.sp, color = colors.textSecondary)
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
                                label = { Text(label, fontSize = 11.sp) },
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
                    text = "Move & select all · Drag top-left handle",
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
                            text = { Text("Resize to Fit Content") },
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
                    Text("Rows & Columns", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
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
 * Fill Color Popover featuring transparent/none, preset solid & pastel swatches, and a Custom HSV Color Wheel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FillColorPopover(
    currentColorArgb: Int,
    onSelectColor: (Int) -> Unit,
) {
    val colors = NoteinTheme.colors
    var showWheel by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfacePopover,
        border = BorderStroke(1.dp, colors.pillBorder),
        shadowElevation = 10.dp,
        modifier = Modifier.width(276.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Fill Color", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text(
                    text = if (showWheel) "Presets" else "Color Wheel",
                    fontSize = 12.sp,
                    color = colors.accentBlue,
                    modifier = Modifier.clickable { showWheel = !showWheel },
                )
            }
            if (!showWheel) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FillPresetSwatches.forEach { argb ->
                        val isTransparent = AndroidColor.alpha(argb) == 0
                        val selected = currentColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isTransparent) Color(0xFF1F1F23) else Color(argb))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) colors.accentBlue else colors.pillBorder,
                                    shape = CircleShape,
                                )
                                .clickable { onSelectColor(argb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isTransparent) {
                                Canvas(modifier = Modifier.size(18.dp)) {
                                    drawLine(Color(0xFFFF6B63), Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2.4f)
                                }
                            }
                        }
                    }
                }
            } else {
                HsvColorWheel(
                    onPickColor = onSelectColor,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun HsvColorWheel(
    onPickColor: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedOffset by remember { mutableStateOf<Offset?>(null) }
    val wheelColors = remember {
        listOf(
            Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
        )
    }

    Canvas(
        modifier = modifier
            .size(152.dp)
            .pointerInput(Unit) {
                fun emitColor(pos: Offset) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val radius = min(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtMost(radius)
                    val angleDeg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                    val sat = (dist / radius).coerceIn(0f, 1f)
                    val clampedX = cx + cos(Math.toRadians(angleDeg.toDouble())).toFloat() * dist
                    val clampedY = cy + sin(Math.toRadians(angleDeg.toDouble())).toFloat() * dist
                    selectedOffset = Offset(clampedX, clampedY)
                    onPickColor(AndroidColor.HSVToColor(floatArrayOf(angleDeg, sat, 0.96f)))
                }
                detectTapGestures { pos -> emitColor(pos) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = change.position
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val radius = min(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtMost(radius)
                    val angleDeg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                    val sat = (dist / radius).coerceIn(0f, 1f)
                    selectedOffset = Offset(
                        cx + cos(Math.toRadians(angleDeg.toDouble())).toFloat() * dist,
                        cy + sin(Math.toRadians(angleDeg.toDouble())).toFloat() * dist,
                    )
                    onPickColor(AndroidColor.HSVToColor(floatArrayOf(angleDeg, sat, 0.96f)))
                }
            },
    ) {
        val radius = size.minDimension * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(brush = Brush.sweepGradient(wheelColors, center = center), radius = radius, center = center)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White, Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
        selectedOffset?.let { pt ->
            drawCircle(Color.White, radius = 9f, center = pt, style = Stroke(width = 3f))
        }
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
        Text(label, fontSize = 13.sp, color = colors.textPrimary)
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
                Text("Select rows and columns", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                Text("$selectedRows × $selectedCols", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.accentBlue)
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Drag or tap across the grid to choose dimensions", fontSize = 12.sp, color = colors.textSecondary)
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
            TextButton(onClick = onDismiss) { Text("Cancel", color = colors.textSecondary) }
        },
    )
}
