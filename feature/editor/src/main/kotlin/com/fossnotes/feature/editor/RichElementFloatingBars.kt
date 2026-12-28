package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.InkColorPalette
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextAlignment
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.engine.canvas.BundledFontRegistry
import java.util.Locale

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

fun resolveComposeFontFamily(
    context: android.content.Context,
    family: String,
    isBold: Boolean = false,
    isItalic: Boolean = false,
): FontFamily {
    BundledFontRegistry.init(context)
    val style = when {
        isBold && isItalic -> Typeface.BOLD_ITALIC
        isBold -> Typeface.BOLD
        isItalic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    return FontFamily(BundledFontRegistry.resolve(family, style))
}

/**
 * Consistent dropdown font selector listing system + bundled OFL fonts rendered in their own typeface.
 */
@Composable
fun FontPickerDropdown(
    selectedFamily: String,
    onSelectFamily: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = remember(selectedFamily) { BundledFontRegistry.displayName(selectedFamily) }
    val currentFont = remember(selectedFamily) { resolveComposeFontFamily(context, selectedFamily) }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surfaceBar,
            border = BorderStroke(1.dp, if (expanded) colors.accentBlue else colors.pillBorder),
            modifier = Modifier
                .height(32.dp)
                .clickable { expanded = true },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = tr(currentLabel),
                    fontFamily = currentFont,
                    fontSize = 12.sp,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 108.dp),
                )
                Icon(
                    imageVector = LucideIcons.ChevronDown,
                    contentDescription = tr("Font"),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.surfacePopover,
            modifier = Modifier
                .widthIn(min = 200.dp)
                .heightIn(max = 320.dp),
        ) {
            BundledFontRegistry.systemFamilies.forEach { (fam, label) ->
                val isSelected = selectedFamily.equals(fam, ignoreCase = true)
                val itemFont = remember(fam) { resolveComposeFontFamily(context, fam) }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = tr(label),
                            fontFamily = itemFont,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) colors.accentBlue else colors.textPrimary,
                        )
                    },
                    trailingIcon = {
                        if (isSelected) {
                            Icon(LucideIcons.Check, null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectFamily(fam)
                    },
                )
            }
            HorizontalDivider(color = colors.popoverDivider)
            BundledFontRegistry.bundledFamilies.forEach { (fam, label) ->
                val isSelected = selectedFamily.equals(fam, ignoreCase = true)
                val itemFont = remember(fam) { resolveComposeFontFamily(context, fam) }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            fontFamily = itemFont,
                            fontSize = 15.sp,
                            color = if (isSelected) colors.accentBlue else colors.textPrimary,
                        )
                    },
                    trailingIcon = {
                        if (isSelected) {
                            Icon(LucideIcons.Check, null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectFamily(fam)
                    },
                )
            }
        }
    }
}

@Composable
private fun CompactInlineStepper(
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val colors = NoteinTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.surfaceBar,
        border = BorderStroke(1.dp, colors.pillBorder),
        modifier = Modifier.height(32.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .padding(start = 3.dp, end = 2.dp)
                        .size(14.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDecrement),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Remove, "Decrease", tint = colors.iconPrimary, modifier = Modifier.size(14.dp))
            }
            Text(
                text = valueText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 3.dp),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, "Increase", tint = colors.iconPrimary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

/**
 * Unified Bottom Text Formatting Bar docked above the soft keyboard for inline on-document Text Box editing.
 * Features Font dropdown, Font Size, Line Spacing, B/I/U, Alignment, Text & Fill color pickers, and quick actions.
 */
@Composable
fun InlineTextFormattingBottomBar(
    item: TextBoxItem,
    isInlineEditing: Boolean,
    onUpdate: (TextBoxItem) -> Unit,
    onFontChanged: (String) -> Unit,
    onToggleInlineEdit: () -> Unit,
    onCut: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    onBringToFront: () -> Unit = {},
    onSendToBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var activeColorPopover by remember(item.id) { mutableStateOf<String?>(null) } // "text" | "fill" | null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (activeColorPopover == "fill") {
            FillColorPopover(
                currentColorArgb = item.backgroundColorArgb,
                onSelectColor = { argb ->
                    onUpdate(item.copy(backgroundColorArgb = argb, modifiedAt = System.currentTimeMillis()))
                },
            )
        } else if (activeColorPopover == "text") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(292.dp),
            ) {
                UnifiedColorOpacityPicker(
                    presetColors = InkColorPalette.PEN_COLORS,
                    selectedColorArgb = item.textColorArgb,
                    onSelectColor = { argb ->
                        onUpdate(item.copy(textColorArgb = argb, modifiedAt = System.currentTimeMillis()))
                    },
                    title = "Text Color",
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FontPickerDropdown(
                        selectedFamily = item.fontFamily,
                        onSelectFamily = { fam ->
                            onFontChanged(fam)
                            onUpdate(item.copy(fontFamily = fam, modifiedAt = System.currentTimeMillis()))
                        },
                    )

                    CompactInlineStepper(
                        valueText = "${item.fontSizeSp.toInt()}",
                        onDecrement = {
                            onUpdate(item.copy(fontSizeSp = (item.fontSizeSp - 2f).coerceAtLeast(10f), modifiedAt = System.currentTimeMillis()))
                        },
                        onIncrement = {
                            onUpdate(item.copy(fontSizeSp = (item.fontSizeSp + 2f).coerceAtMost(64f), modifiedAt = System.currentTimeMillis()))
                        },
                    )

                    CompactInlineStepper(
                        valueText = String.format(Locale.US, "%.1fx", item.lineSpacingMult),
                        onDecrement = {
                            onUpdate(item.copy(lineSpacingMult = (item.lineSpacingMult - 0.1f).coerceAtLeast(0.8f), modifiedAt = System.currentTimeMillis()))
                        },
                        onIncrement = {
                            onUpdate(item.copy(lineSpacingMult = (item.lineSpacingMult + 0.1f).coerceAtMost(2.5f), modifiedAt = System.currentTimeMillis()))
                        },
                    )

                    VerticalBarDivider()

                    StyleToggleIcon(Icons.Default.FormatBold, item.isBold) {
                        onUpdate(item.copy(isBold = !item.isBold, modifiedAt = System.currentTimeMillis()))
                    }
                    StyleToggleIcon(LucideIcons.Italic, item.isItalic) {
                        onUpdate(item.copy(isItalic = !item.isItalic, modifiedAt = System.currentTimeMillis()))
                    }
                    StyleToggleIcon(LucideIcons.Underline, item.isUnderline) {
                        onUpdate(item.copy(isUnderline = !item.isUnderline, modifiedAt = System.currentTimeMillis()))
                    }

                    VerticalBarDivider()

                    StyleToggleIcon(LucideIcons.AlignLeft, item.alignment == TextAlignment.START) {
                        onUpdate(item.copy(alignment = TextAlignment.START, modifiedAt = System.currentTimeMillis()))
                    }
                    StyleToggleIcon(LucideIcons.AlignCenter, item.alignment == TextAlignment.CENTER) {
                        onUpdate(item.copy(alignment = TextAlignment.CENTER, modifiedAt = System.currentTimeMillis()))
                    }
                    StyleToggleIcon(LucideIcons.AlignRight, item.alignment == TextAlignment.END) {
                        onUpdate(item.copy(alignment = TextAlignment.END, modifiedAt = System.currentTimeMillis()))
                    }

                    VerticalBarDivider()

                    TextQuickSwatches.forEach { argb ->
                        val selected = item.textColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) colors.accentBlue else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    onUpdate(item.copy(textColorArgb = argb, modifiedAt = System.currentTimeMillis()))
                                },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (activeColorPopover == "text") colors.drawerSelectedItemBg else colors.surfaceBar)
                            .border(
                                1.dp,
                                if (activeColorPopover == "text") colors.accentBlue else colors.pillBorder,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { activeColorPopover = if (activeColorPopover == "text") null else "text" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            LucideIcons.Palette,
                            tr("Text Color"),
                            tint = if (activeColorPopover == "text") colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (AndroidColor.alpha(item.backgroundColorArgb) > 0) {
                                    Color(item.backgroundColorArgb)
                                } else {
                                    colors.surfaceBar
                                },
                            )
                            .border(
                                width = if (activeColorPopover == "fill") 1.5.dp else 1.dp,
                                color = if (activeColorPopover == "fill") colors.accentBlue else colors.pillBorder,
                                shape = RoundedCornerShape(7.dp),
                            )
                            .clickable { activeColorPopover = if (activeColorPopover == "fill") null else "fill" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (AndroidColor.alpha(item.backgroundColorArgb) == 0) {
                            Canvas(modifier = Modifier.size(16.dp)) {
                                drawLine(Color(0xFFFF6B63), Offset(0f, size.height), Offset(size.width, 0f), strokeWidth = 2.2f)
                            }
                        }
                    }

                    VerticalBarDivider()

                    StyleToggleIcon(LucideIcons.Type, isInlineEditing, onClick = onToggleInlineEdit)

                    IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Scissors, tr("Cut"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Copy, tr("Duplicate"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onUpdate(item.copy(isLocked = !item.isLocked)) },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (item.isLocked) LucideIcons.Lock else LucideIcons.Unlock,
                            contentDescription = if (item.isLocked) tr("Unlock") else tr("Lock"),
                            tint = if (item.isLocked) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onBringToFront, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.FlipToFront, tr("Bring to Front"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onSendToBack, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.FlipToBack, tr("Send to Back"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Trash2, tr("Delete"), tint = Color(0xFFFF6B63), modifier = Modifier.size(16.dp))
                    }
                }

                VerticalBarDivider()

                Button(
                    onClick = onDone,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(LucideIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(tr("Done"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

/**
 * Unified Single-Row Bottom Table Formatting & Structure Bar docked above the soft keyboard for inline Table editing.
 * Features Font dropdown, Font Size, dynamic Row/Column steppers, Header/Text colors, Next Cell navigation, Fit, and actions.
 */
@Composable
fun InlineTableFormattingBottomBar(
    table: TableItem,
    activeCell: Pair<Int, Int>?,
    showMoveTooltip: Boolean,
    onUpdate: (TableItem) -> Unit,
    onFontChanged: (String) -> Unit,
    onUpdateDimensions: (rows: Int, cols: Int) -> Unit,
    onResizeToFitContent: () -> Unit,
    onNextCell: () -> Unit,
    onCut: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    onBringToFront: () -> Unit = {},
    onSendToBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var activeColorPopover by remember(table.id) { mutableStateOf<String?>(null) } // "header" | "text" | null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showMoveTooltip && activeCell == null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.accentBlue,
                shadowElevation = 4.dp,
            ) {
                Text(
                    text = tr("Tap any cell to edit · Drag top-left handle to move"),
                    fontSize = 11.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (activeColorPopover == "header") {
            FillColorPopover(
                currentColorArgb = table.headerColorArgb,
                onSelectColor = { argb -> onUpdate(table.copy(headerColorArgb = argb)) },
            )
        } else if (activeColorPopover == "text") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfacePopover,
                border = BorderStroke(1.dp, colors.pillBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.width(292.dp),
            ) {
                UnifiedColorOpacityPicker(
                    presetColors = InkColorPalette.PEN_COLORS,
                    selectedColorArgb = table.textColorArgb,
                    onSelectColor = { argb -> onUpdate(table.copy(textColorArgb = argb)) },
                    title = "Text Color",
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = colors.surfacePopover,
            border = BorderStroke(1.dp, colors.pillBorder),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (activeCell != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.drawerSelectedItemBg,
                            modifier = Modifier.height(30.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            ) {
                                Text(
                                    text = "R${activeCell.first + 1}·C${activeCell.second + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentBlue,
                                )
                            }
                        }
                    }

                    FontPickerDropdown(
                        selectedFamily = table.fontFamily,
                        onSelectFamily = { fam ->
                            onFontChanged(fam)
                            onUpdate(table.copy(fontFamily = fam))
                        },
                    )

                    CompactInlineStepper(
                        valueText = "${table.fontSizeSp.toInt()}",
                        onDecrement = { onUpdate(table.copy(fontSizeSp = (table.fontSizeSp - 2f).coerceAtLeast(10f))) },
                        onIncrement = { onUpdate(table.copy(fontSizeSp = (table.fontSizeSp + 2f).coerceAtMost(36f))) },
                    )

                    CompactInlineStepper(
                        valueText = "${table.rows}",
                        leadingIcon = LucideIcons.Rows2,
                        onDecrement = { if (table.rows > 1) onUpdateDimensions(table.rows - 1, table.cols) },
                        onIncrement = { if (table.rows < 16) onUpdateDimensions(table.rows + 1, table.cols) },
                    )

                    CompactInlineStepper(
                        valueText = "${table.cols}",
                        leadingIcon = LucideIcons.Columns2,
                        onDecrement = { if (table.cols > 1) onUpdateDimensions(table.rows, table.cols - 1) },
                        onIncrement = { if (table.cols < 12) onUpdateDimensions(table.rows, table.cols + 1) },
                    )

                    VerticalBarDivider()

                    // Header Fill Color Swatch
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(table.headerColorArgb))
                            .border(
                                width = if (activeColorPopover == "header") 2.dp else 1.dp,
                                color = if (activeColorPopover == "header") colors.accentBlue else colors.pillBorder,
                                shape = RoundedCornerShape(7.dp),
                            )
                            .clickable { activeColorPopover = if (activeColorPopover == "header") null else "header" },
                    )

                    // Text Color Swatch
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(table.textColorArgb))
                            .border(
                                width = if (activeColorPopover == "text") 2.dp else 1.dp,
                                color = if (activeColorPopover == "text") colors.accentBlue else Color.White.copy(alpha = 0.45f),
                                shape = CircleShape,
                            )
                            .clickable { activeColorPopover = if (activeColorPopover == "text") null else "text" },
                    )

                    VerticalBarDivider()

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = colors.surfaceBar,
                        border = BorderStroke(1.dp, colors.pillBorder),
                        modifier = Modifier
                            .height(30.dp)
                            .clickable(onClick = onNextCell),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
                            Text(tr("Next Cell"), fontSize = 11.sp, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                            Icon(LucideIcons.ChevronRight, null, tint = colors.accentBlue, modifier = Modifier.size(14.dp))
                        }
                    }

                    IconButton(onClick = onResizeToFitContent, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Maximize2, tr("Resize to Fit Content"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Scissors, tr("Cut"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Copy, tr("Duplicate"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onUpdate(table.copy(isLocked = !table.isLocked)) },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = if (table.isLocked) LucideIcons.Lock else LucideIcons.Unlock,
                            contentDescription = if (table.isLocked) tr("Unlock") else tr("Lock"),
                            tint = if (table.isLocked) colors.accentBlue else colors.iconPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onBringToFront, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.FlipToFront, tr("Bring to Front"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onSendToBack, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.FlipToBack, tr("Send to Back"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(LucideIcons.Trash2, tr("Delete"), tint = Color(0xFFFF6B63), modifier = Modifier.size(16.dp))
                    }
                }

                VerticalBarDivider()

                Button(
                    onClick = onDone,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(LucideIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(tr("Done"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }
    }
}

/**
 * Floating Action Bar anchored near a selected Image (Crop, Duplicate, Cut, Copy, Lock, Delete, More:
 * Bring to Front, Send to Back, Reset Aspect Ratio, Flip Horizontal, Flip Vertical, Save as Sticker, Save to Album).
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
    onBringToFront: () -> Unit = {},
    onSendToBack: () -> Unit = {},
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
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Icon(LucideIcons.Crop, null, tint = colors.accentBlue, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("Crop"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accentBlue)
                }
                VerticalBarDivider()
            }
            IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.Plus, tr("Duplicate"), tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.Scissors, tr("Cut"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.Copy, tr("Copy"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onToggleLock, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = if (image.isLocked) LucideIcons.Lock else LucideIcons.Unlock,
                    contentDescription = if (image.isLocked) tr("Unlock") else tr("Lock"),
                    tint = if (image.isLocked) colors.accentBlue else colors.iconPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.Trash2, tr("Delete"), tint = Color(0xFFFF6B63), modifier = Modifier.size(16.dp))
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(30.dp)) {
                    Icon(LucideIcons.Ellipsis, tr("More"), tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = colors.surfacePopover,
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.FlipToFront, null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp)) },
                        text = { Text(tr("Bring to Front"), color = colors.textPrimary) },
                        onClick = { showMoreMenu = false; onBringToFront() },
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Default.FlipToBack, null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp)) },
                        text = { Text(tr("Send to Back"), color = colors.textPrimary) },
                        onClick = { showMoreMenu = false; onSendToBack() },
                    )
                    HorizontalDivider(color = colors.popoverDivider)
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
 * Bring to Front, Send to Back, Duplicate, Copy, Cut, Save as Sticker, Delete, and Clear.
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
    onBringToFront: () -> Unit = {},
    onSendToBack: () -> Unit = {},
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
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 5.dp),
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
                IconButton(onClick = onBringToFront, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.FlipToFront, tr("Bring to Front"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onSendToBack, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.FlipToBack, tr("Send to Back"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                }
                VerticalBarDivider()
                IconButton(onClick = onDuplicate, modifier = Modifier.size(30.dp)) {
                    Icon(LucideIcons.Plus, tr("Duplicate"), tint = colors.iconPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                    Icon(LucideIcons.Copy, tr("Copy"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onCut, modifier = Modifier.size(30.dp)) {
                    Icon(LucideIcons.Scissors, tr("Cut"), tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                }
                TextButton(
                    onClick = onSaveAsSticker,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(tr("Sticker"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.accentBlue)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    Icon(LucideIcons.Trash2, tr("Delete"), tint = Color(0xFFFF6B63), modifier = Modifier.size(16.dp))
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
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
                    presetColors = InkColorPalette.PEN_COLORS,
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
