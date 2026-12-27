package com.fossnotes.feature.editor
import com.fossnotes.core.designsystem.tr

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fossnotes.core.designsystem.NoteinTheme
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Circular color preview drawn over a subtle checkerboard so partial transparency is unmistakably visible.
 */
@Composable
fun CheckeredColorDot(
    colorArgb: Int,
    size: Dp = 24.dp,
    borderColor: Color = Color.White.copy(alpha = 0.7f),
    borderWidth: Dp = 1.5.dp,
    modifier: Modifier = Modifier,
) {
    val alpha = AndroidColor.alpha(colorArgb)
    val isFullyTransparent = alpha == 0
    val isFullyOpaque = alpha == 255
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            if (!isFullyOpaque) {
                val cell = (this.size.width / 4f).coerceAtLeast(3f)
                var y = 0f
                var row = 0
                while (y < this.size.height) {
                    var x = 0f
                    var col = 0
                    while (x < this.size.width) {
                        val light = (row + col) % 2 == 0
                        drawRect(
                            color = if (light) Color(0xFFD0D4DC) else Color(0xFF7B808A),
                            topLeft = Offset(x, y),
                            size = Size(cell, cell),
                        )
                        x += cell
                        col++
                    }
                    y += cell
                    row++
                }
            }
            if (!isFullyTransparent) {
                drawRect(color = Color(colorArgb))
            } else {
                drawLine(
                    color = Color(0xFFFF6B63),
                    start = Offset(3f, this.size.height - 3f),
                    end = Offset(this.size.width - 3f, 3f),
                    strokeWidth = 2.6f,
                )
            }
        }
    }
}

/**
 * Unified Color + Transparency % Picker used across ALL brushes, highlighter, shapes,
 * text boxes, tables, and Lasso recolor.
 * Features preset swatches, custom saved swatches, HSV color wheel + brightness slider,
 * hex code input, and a live 0–100% Opacity slider with numeric percentage badge.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun UnifiedColorOpacityPicker(
    presetColors: List<Int>,
    selectedColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    customColors: List<Int> = emptyList(),
    onSaveCustomColor: ((Int) -> Unit)? = null,
    onRemoveCustomColor: ((Int) -> Unit)? = null,
    allowZeroOpacity: Boolean = false,
    title: String = "Color & Opacity",
    modifier: Modifier = Modifier,
) {
    val colors = NoteinTheme.colors
    var showWheelTab by remember { mutableStateOf(false) }

    val initialAlpha = AndroidColor.alpha(selectedColorArgb)
    val initialOpacityPct = ((initialAlpha / 255f) * 100f).roundToInt().coerceIn(if (allowZeroOpacity) 0 else 5, 100)
    val initialHsv = remember(selectedColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColorArgb or 0xFF000000.toInt(), it) }
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(selectedColorArgb) {
        mutableStateOf(String.format("#%06X", selectedColorArgb and 0x00FFFFFF))
    }

    LaunchedEffect(selectedColorArgb) {
        if (AndroidColor.alpha(selectedColorArgb) > 0) {
            val arr = FloatArray(3)
            AndroidColor.colorToHSV(selectedColorArgb or 0xFF000000.toInt(), arr)
            hue = arr[0]
            sat = arr[1]
            brightness = arr[2]
        }
    }

    fun combineRgbAndOpacity(rgbColor: Int, opacityPct: Int): Int {
        val alpha = ((opacityPct.coerceIn(0, 100) / 100f) * 255f).roundToInt().coerceIn(0, 255)
        return (rgbColor and 0x00FFFFFF) or (alpha shl 24)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row: title + live preview dot + opacity % + Wheel/Presets toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CheckeredColorDot(colorArgb = selectedColorArgb, size = 22.dp)
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary,
                )
            }
            Text(
                text = if (showWheelTab) "Swatches" else "Wheel & Hex",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentBlue,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showWheelTab = !showWheelTab }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        if (!showWheelTab) {
            // Preset Swatches Grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (allowZeroOpacity) {
                    val isNone = AndroidColor.alpha(selectedColorArgb) == 0
                    CheckeredColorDot(
                        colorArgb = 0x00000000,
                        size = 28.dp,
                        borderColor = if (isNone) colors.accentBlue else colors.pillBorder,
                        borderWidth = if (isNone) 2.5.dp else 1.dp,
                        modifier = Modifier.clickable { onSelectColor(0x00000000) },
                    )
                }
                presetColors.forEach { swatchArgb ->
                    val swatchTransparent = AndroidColor.alpha(swatchArgb) == 0
                    if (swatchTransparent) return@forEach
                    val rgbMatch = (swatchArgb and 0x00FFFFFF) == (selectedColorArgb and 0x00FFFFFF) &&
                        AndroidColor.alpha(selectedColorArgb) > 0
                    val swatchOpacity = if (AndroidColor.alpha(swatchArgb) < 250 && initialAlpha >= 250) {
                        // Highlighter-style translucent preset on initial tap
                        ((AndroidColor.alpha(swatchArgb) / 255f) * 100f).roundToInt()
                    } else if (initialAlpha == 0) {
                        100
                    } else {
                        initialOpacityPct
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(swatchArgb or 0xFF000000.toInt()))
                            .border(
                                width = if (rgbMatch) 2.5.dp else 1.dp,
                                color = if (rgbMatch) colors.accentBlue else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape,
                            )
                            .clickable {
                                onSelectColor(combineRgbAndOpacity(swatchArgb, swatchOpacity))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (rgbMatch) {
                            val lum = AndroidColor.luminance(swatchArgb or 0xFF000000.toInt())
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (lum > 0.5f) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            // Saved Custom Swatches Row (with + save current button, long-press to delete)
            if (onSaveCustomColor != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(tr("Custom"), fontSize = 11.sp, color = colors.textMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        customColors.forEach { saved ->
                            val isSel = saved == selectedColorArgb
                            CheckeredColorDot(
                                colorArgb = saved,
                                size = 24.dp,
                                borderColor = if (isSel) colors.accentBlue else colors.pillBorder,
                                borderWidth = if (isSel) 2.dp else 1.dp,
                                modifier = Modifier.combinedClickable(
                                    onClick = { onSelectColor(saved) },
                                    onLongClick = { onRemoveCustomColor?.invoke(saved) },
                                ),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xFF333338) else Color(0xFFE5E8EE))
                                .border(1.dp, colors.pillBorder, CircleShape)
                                .clickable { onSaveCustomColor(selectedColorArgb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Add, "Save color", tint = colors.iconPrimary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        } else {
            // Interactive HSV Color Wheel + Brightness Slider + Hex Entry
            HsvColorWheelPicker(
                hue = hue,
                saturation = sat,
                value = brightness,
                onPickHsv = { h, s ->
                    hue = h
                    sat = s
                    val rgb = AndroidColor.HSVToColor(floatArrayOf(h, s, brightness))
                    val pct = if (initialOpacityPct == 0) 100 else initialOpacityPct
                    onSelectColor(combineRgbAndOpacity(rgb, pct))
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            // Brightness (Value) Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(tr("Shade"), fontSize = 11.sp, color = colors.textSecondary, modifier = Modifier.width(44.dp))
                Slider(
                    value = brightness,
                    onValueChange = { v ->
                        brightness = v
                        val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, v))
                        val pct = if (initialOpacityPct == 0) 100 else initialOpacityPct
                        onSelectColor(combineRgbAndOpacity(rgb, pct))
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = colors.accentBlue,
                    ),
                    modifier = Modifier.weight(1f).height(26.dp),
                )
            }
            // Hex code row + Save to Custom button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                        hexInput = cleaned
                        if (cleaned.length == 7 && cleaned.startsWith("#")) {
                            runCatching { AndroidColor.parseColor(cleaned) }.getOrNull()?.let { parsed ->
                                val pct = if (initialOpacityPct == 0) 100 else initialOpacityPct
                                onSelectColor(combineRgbAndOpacity(parsed, pct))
                            }
                        }
                    },
                    singleLine = true,
                    label = { Text(tr("Hex"), fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                )
                if (onSaveCustomColor != null) {
                    Surface(
                        onClick = { onSaveCustomColor(selectedColorArgb) },
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentBlue.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = tr("+ Save"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // Opacity / Transparency % Slider (Always visible for one-gesture control!)
        val minPct = if (allowZeroOpacity) 0f else 5f
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Opacity"), fontSize = 12.sp, color = colors.textSecondary)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (colors.isDark) Color(0xFF202024) else Color(0xFFE9ECF2),
                ) {
                    Text(
                        text = "${initialOpacityPct}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                // Gradient transparency bar behind the slider track
                val baseRgb = Color(selectedColorArgb or 0xFF000000.toInt())
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(baseRgb.copy(alpha = 0.05f), baseRgb.copy(alpha = 1f)),
                            ),
                        )
                        .border(0.5.dp, colors.pillBorder, CircleShape),
                )
                Slider(
                    value = initialOpacityPct.toFloat().coerceIn(minPct, 100f),
                    onValueChange = { pct ->
                        val rounded = pct.roundToInt().coerceIn(minPct.toInt(), 100)
                        val rgb = if ((selectedColorArgb and 0x00FFFFFF) == 0 && initialAlpha == 0) {
                            0xFF3E7BFA.toInt()
                        } else {
                            selectedColorArgb
                        }
                        onSelectColor(combineRgbAndOpacity(rgb, rounded))
                    },
                    valueRange = minPct..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Quick opacity preset chips (25%, 50%, 75%, 100%)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val quickPcts = if (allowZeroOpacity) listOf(0, 25, 50, 75, 100) else listOf(25, 50, 75, 100)
                quickPcts.forEach { pct ->
                    val isAct = kotlin.math.abs(initialOpacityPct - pct) <= 2
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isAct) colors.drawerSelectedItemBg else Color.Transparent)
                            .border(
                                1.dp,
                                if (isAct) colors.accentBlue else colors.pillBorder,
                                RoundedCornerShape(7.dp),
                            )
                            .clickable {
                                val rgb = if ((selectedColorArgb and 0x00FFFFFF) == 0 && initialAlpha == 0) {
                                    0xFF3E7BFA.toInt()
                                } else {
                                    selectedColorArgb
                                }
                                onSelectColor(combineRgbAndOpacity(rgb, pct))
                            }
                            .padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (pct == 0) "None" else "$pct%",
                            fontSize = 10.sp,
                            fontWeight = if (isAct) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isAct) colors.accentBlue else colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HsvColorWheelPicker(
    hue: Float,
    saturation: Float,
    value: Float,
    onPickHsv: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wheelColors = remember {
        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
    }

    Canvas(
        modifier = modifier
            .size(144.dp)
            .pointerInput(Unit) {
                fun emit(pos: Offset) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val radius = min(cx, cy).coerceAtLeast(1f)
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtMost(radius)
                    val angleDeg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
                    val rawSat = (dist / radius).coerceIn(0f, 1f)
                    val sat = if (rawSat < 0.08f) 0f else rawSat
                    onPickHsv(angleDeg, sat)
                }
                detectTapGestures { pos -> emit(pos) }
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
                    val rawSat = (dist / radius).coerceIn(0f, 1f)
                    val sat = if (rawSat < 0.08f) 0f else rawSat
                    onPickHsv(angleDeg, sat)
                }
            },
    ) {
        val radius = size.minDimension * 0.5f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawCircle(brush = Brush.sweepGradient(wheelColors, center = center), radius = radius, center = center)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White, Color.Transparent), center = center, radius = radius),
            radius = radius,
            center = center,
        )
        if (value < 0.99f) {
            drawCircle(color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 0.9f)), radius = radius, center = center)
        }
        val rad = Math.toRadians(hue.toDouble())
        val indX = center.x + cos(rad).toFloat() * saturation * radius
        val indY = center.y + sin(rad).toFloat() * saturation * radius
        drawCircle(Color.White, radius = 9f, center = Offset(indX, indY), style = Stroke(width = 3f))
        drawCircle(Color.Black.copy(alpha = 0.45f), radius = 11f, center = Offset(indX, indY), style = Stroke(width = 1.5f))
    }
}
