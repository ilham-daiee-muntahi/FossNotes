package com.fossnotes.core.designsystem

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class NoteinColors(
    val canvasBg: Color,
    val surfaceBar: Color,
    val surfaceCard: Color,
    val surfacePopover: Color,
    val segmentTrack: Color,
    val segmentSelected: Color,
    val drawerSegmentTrack: Color,
    val drawerSegmentSelected: Color,
    val drawerSelectedItemBg: Color,
    val fabPrimary: Color,
    val fabSecondary: Color,
    val accentBlue: Color,
    val divider: Color,
    val popoverDivider: Color,
    val pillBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val iconPrimary: Color,
    val iconDisabled: Color,
    val diamondGold: Color,
    val favoriteRed: Color,
    val isDark: Boolean,
)

val DarkNoteinColors = NoteinColors(
    canvasBg = Color(0xFF1C1C1E),
    surfaceBar = Color(0xFF2C2C2E),
    surfaceCard = Color(0xFF2C2C2E),
    surfacePopover = Color(0xFF232323),
    segmentTrack = Color(0xFF323136),
    segmentSelected = Color(0xFF1C1C1E),
    drawerSegmentTrack = Color(0xFF3E3D42),
    drawerSegmentSelected = Color(0xFF1C1C1E),
    drawerSelectedItemBg = Color(0xFF233A59),
    fabPrimary = Color(0xFF81A6FF),
    fabSecondary = Color(0xFF4F5669),
    accentBlue = Color(0xFF81A6FF),
    divider = Color(0xFF2B2B2D),
    popoverDivider = Color(0xFF363638),
    pillBorder = Color(0xFF3B3B3F),
    textPrimary = Color(0xFFF2F2F4),
    textSecondary = Color(0xFF9E9EA4),
    textMuted = Color(0xFF78787E),
    iconPrimary = Color(0xFFE2E2E6),
    iconDisabled = Color(0xFF5E5E64),
    diamondGold = Color(0xFFC8A96A),
    favoriteRed = Color(0xFFFF5C77),
    isDark = true,
)

val LightNoteinColors = NoteinColors(
    canvasBg = Color(0xFFEFF1F5),
    surfaceBar = Color(0xFFFFFFFF),
    surfaceCard = Color(0xFFFFFFFF),
    surfacePopover = Color(0xFFFFFFFF),
    segmentTrack = Color(0xFFE5E6EB),
    segmentSelected = Color(0xFFFFFFFF),
    drawerSegmentTrack = Color(0xFFE5E6EB),
    drawerSegmentSelected = Color(0xFFFFFFFF),
    drawerSelectedItemBg = Color(0xFFDCE8FF),
    fabPrimary = Color(0xFF4A7CF6),
    fabSecondary = Color(0xFFE2E6F0),
    accentBlue = Color(0xFF3B6EF5),
    divider = Color(0xFFE2E4E9),
    popoverDivider = Color(0xFFE5E7EC),
    pillBorder = Color(0xFFD8DCE4),
    textPrimary = Color(0xFF18191C),
    textSecondary = Color(0xFF6E717A),
    textMuted = Color(0xFF8C9099),
    iconPrimary = Color(0xFF2A2C32),
    iconDisabled = Color(0xFFB4B7C0),
    diamondGold = Color(0xFFA68443),
    favoriteRed = Color(0xFFE53955),
    isDark = false,
)

val LocalNoteinColors = staticCompositionLocalOf { DarkNoteinColors }

object NoteinTheme {
    val colors: NoteinColors
        @Composable get() = LocalNoteinColors.current
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B6EF5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2463),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E6EB),
    onSecondaryContainer = Color(0xFF18191C),
    background = Color(0xFFEFF1F5),
    onBackground = Color(0xFF18191C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18191C),
    surfaceVariant = Color(0xFFE5E6EB),
    onSurfaceVariant = Color(0xFF6E717A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF1F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE5E6EB),
    outline = Color(0xFFD8DCE4),
    outlineVariant = Color(0xFFE2E4E9),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF81A6FF),
    onPrimary = Color(0xFF0F172A),
    primaryContainer = Color(0xFF233A59),
    onPrimaryContainer = Color(0xFFE6EEFF),
    secondary = Color(0xFF9E9EA4),
    onSecondary = Color(0xFF1C1C1E),
    secondaryContainer = Color(0xFF323136),
    onSecondaryContainer = Color(0xFFF2F2F4),
    background = Color(0xFF1C1C1E),
    onBackground = Color(0xFFF2F2F4),
    surface = Color(0xFF2C2C2E),
    onSurface = Color(0xFFF2F2F4),
    surfaceVariant = Color(0xFF323136),
    onSurfaceVariant = Color(0xFF9E9EA4),
    surfaceContainerLowest = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainer = Color(0xFF2C2C2E),
    surfaceContainerHigh = Color(0xFF232323),
    surfaceContainerHighest = Color(0xFF323136),
    outline = Color(0xFF3B3B3F),
    outlineVariant = Color(0xFF2E2E30),
)

object InkColorPalette {
    val STANDARD = listOf(
        0xFF000000.toInt(),
        0xFFFFFFFF.toInt(),
        0xFF4C6EF5.toInt(),
        0xFF1565C0.toInt(),
        0xFFD93829.toInt(),
        0xFF2E7D32.toInt(),
        0xFF8E54E9.toInt(),
        0xFFF5BE18.toInt(),
        0xFF5D4037.toInt(),
    )

    val HIGHLIGHTER = listOf(
        0xFFF5BE18.toInt(),
        0xFFFFEB3B.toInt(),
        0xFFA5D6A7.toInt(),
        0xFF90CAF9.toInt(),
        0xFFF48FB1.toInt(),
        0xFFCE93D8.toInt(),
    )

    val STUDY_TAPE = listOf(
        0xF0FFCA28.toInt(), // Classic Amber
        0xF0FFF176.toInt(), // Soft Yellow
        0xF0FF8A65.toInt(), // Coral
        0xF0F06292.toInt(), // Rose Pink
        0xF0BA68C8.toInt(), // Lavender
        0xF042A5F5.toInt(), // Sky Blue
        0xF026A69A.toInt(), // Teal
        0xF066BB6A.toInt(), // Mint Green
        0xF0546E7A.toInt(), // Slate
        0xF0000000.toInt(), // Black
    )

    val PEN_COLORS = STANDARD
    val HIGHLIGHTER_COLORS = HIGHLIGHTER
    val STUDY_TAPE_COLORS = STUDY_TAPE
}

@Composable
fun FossNotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    languageTag: String = "system",
    content: @Composable () -> Unit,
) {
    val noteinColors = if (darkTheme) DarkNoteinColors else LightNoteinColors
    val resolvedLang = resolveAppLanguage(languageTag)
    AppStrings.currentLanguage = resolvedLang
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalNoteinColors provides noteinColors,
        LocalAppLanguage provides resolvedLang,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content,
        )
    }
}

@Composable
fun ColorSwatchPicker(
    colors: List<Int>,
    selectedColorArgb: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val notein = NoteinTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (argb in colors) {
            val selected = argb == selectedColorArgb
            Box(
                modifier = Modifier
                    .size(if (selected) 30.dp else 26.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) notein.accentBlue else if (notein.isDark) Color(0x55FFFFFF) else Color(0x44000000),
                        shape = CircleShape,
                    )
                    .clickable { onSelect(argb) },
            )
        }
    }
}

@Composable
fun StrokeWidthSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$label: ${"%.1f".format(value)}",
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}

@Composable
fun ToolChipSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Box(
            modifier = Modifier.size(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
