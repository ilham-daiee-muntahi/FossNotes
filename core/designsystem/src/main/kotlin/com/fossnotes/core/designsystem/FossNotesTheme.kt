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
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fossnotes.core.model.AppDisplayTheme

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

private fun buildPalette(
    canvasBg: Long,
    surfaceBar: Long,
    surfaceCard: Long,
    surfacePopover: Long,
    segmentTrack: Long,
    accent: Long,
    selectedItemBg: Long,
    divider: Long,
    border: Long,
    textPrimary: Long,
    textSecondary: Long,
    textMuted: Long,
    gold: Long,
    red: Long,
    isDark: Boolean,
): NoteinColors {
    val bg = Color(canvasBg)
    val card = Color(surfaceCard)
    val track = Color(segmentTrack)
    val primaryText = Color(textPrimary)
    val disabled = Color(textMuted).copy(alpha = if (isDark) 0.65f else 0.55f)
    return NoteinColors(
        canvasBg = bg,
        surfaceBar = Color(surfaceBar),
        surfaceCard = card,
        surfacePopover = Color(surfacePopover),
        segmentTrack = track,
        segmentSelected = if (isDark) bg else Color.White,
        drawerSegmentTrack = track,
        drawerSegmentSelected = if (isDark) bg else Color.White,
        drawerSelectedItemBg = Color(selectedItemBg),
        fabPrimary = Color(accent),
        fabSecondary = if (isDark) Color(border) else track,
        accentBlue = Color(accent),
        divider = Color(divider),
        popoverDivider = Color(divider),
        pillBorder = Color(border),
        textPrimary = primaryText,
        textSecondary = Color(textSecondary),
        textMuted = Color(textMuted),
        iconPrimary = primaryText.copy(alpha = 0.90f),
        iconDisabled = disabled,
        diamondGold = Color(gold),
        favoriteRed = Color(red),
        isDark = isDark,
    )
}

// 10 Popular Dark VS Code Themes
val OneDarkProColors = buildPalette(
    canvasBg = 0xFF282C34, surfaceBar = 0xFF21252B, surfaceCard = 0xFF2C313A, surfacePopover = 0xFF21252B,
    segmentTrack = 0xFF323842, accent = 0xFF61AFEF, selectedItemBg = 0xFF2C3E55, divider = 0xFF343A46,
    border = 0xFF3E4451, textPrimary = 0xFFABB2BF, textSecondary = 0xFF8B929E, textMuted = 0xFF5C6370,
    gold = 0xFFE5C07B, red = 0xFFE06C75, isDark = true,
)
val DraculaColors = buildPalette(
    canvasBg = 0xFF282A36, surfaceBar = 0xFF21222C, surfaceCard = 0xFF313442, surfacePopover = 0xFF21222C,
    segmentTrack = 0xFF383A4A, accent = 0xFFBD93F9, selectedItemBg = 0xFF44475A, divider = 0xFF3A3D4D,
    border = 0xFF44475A, textPrimary = 0xFFF8F8F2, textSecondary = 0xFFB9BED6, textMuted = 0xFF6272A4,
    gold = 0xFFF1FA8C, red = 0xFFFF5555, isDark = true,
)
val TokyoNightColors = buildPalette(
    canvasBg = 0xFF1A1B26, surfaceBar = 0xFF16161E, surfaceCard = 0xFF24283B, surfacePopover = 0xFF1F2335,
    segmentTrack = 0xFF292E42, accent = 0xFF7AA2F7, selectedItemBg = 0xFF283457, divider = 0xFF292E42,
    border = 0xFF3B4261, textPrimary = 0xFFC0CAF5, textSecondary = 0xFF9AA5CE, textMuted = 0xFF565F89,
    gold = 0xFFE0AF68, red = 0xFFF7768E, isDark = true,
)
val CatppuccinMochaColors = buildPalette(
    canvasBg = 0xFF1E1E2E, surfaceBar = 0xFF181825, surfaceCard = 0xFF2A2B3D, surfacePopover = 0xFF1E1E2E,
    segmentTrack = 0xFF313244, accent = 0xFF89B4FA, selectedItemBg = 0xFF313E59, divider = 0xFF313244,
    border = 0xFF45475A, textPrimary = 0xFFCDD6F4, textSecondary = 0xFFA6ADC8, textMuted = 0xFF6C7086,
    gold = 0xFFF9E2AF, red = 0xFFF38BA8, isDark = true,
)
val GitHubDarkColors = buildPalette(
    canvasBg = 0xFF0D1117, surfaceBar = 0xFF161B22, surfaceCard = 0xFF1C2128, surfacePopover = 0xFF161B22,
    segmentTrack = 0xFF21262D, accent = 0xFF58A6FF, selectedItemBg = 0xFF1F3452, divider = 0xFF21262D,
    border = 0xFF30363D, textPrimary = 0xFFE6EDF3, textSecondary = 0xFF8B949E, textMuted = 0xFF6E7681,
    gold = 0xFFD29922, red = 0xFFF85149, isDark = true,
)
val NordColors = buildPalette(
    canvasBg = 0xFF2E3440, surfaceBar = 0xFF272C36, surfaceCard = 0xFF3B4252, surfacePopover = 0xFF2E3440,
    segmentTrack = 0xFF434C5E, accent = 0xFF88C0D0, selectedItemBg = 0xFF3D5061, divider = 0xFF3E4656,
    border = 0xFF4C566A, textPrimary = 0xFFECEFF4, textSecondary = 0xFFD8DEE9, textMuted = 0xFF81A1C1,
    gold = 0xFFEBCB8B, red = 0xFFBF616A, isDark = true,
)
val GruvboxDarkColors = buildPalette(
    canvasBg = 0xFF282828, surfaceBar = 0xFF1D2021, surfaceCard = 0xFF32302F, surfacePopover = 0xFF282828,
    segmentTrack = 0xFF3C3836, accent = 0xFFFABD2F, selectedItemBg = 0xFF4A3F25, divider = 0xFF3C3836,
    border = 0xFF504945, textPrimary = 0xFFEBDBB2, textSecondary = 0xFFBDAE93, textMuted = 0xFF928374,
    gold = 0xFFD79921, red = 0xFFFB4934, isDark = true,
)
val MonokaiProColors = buildPalette(
    canvasBg = 0xFF2D2A2E, surfaceBar = 0xFF221F22, surfaceCard = 0xFF363337, surfacePopover = 0xFF272428,
    segmentTrack = 0xFF403E41, accent = 0xFFFFD866, selectedItemBg = 0xFF494230, divider = 0xFF3D3A3E,
    border = 0xFF5B595C, textPrimary = 0xFFFCFCFA, textSecondary = 0xFFC1C0C0, textMuted = 0xFF727072,
    gold = 0xFFFC9867, red = 0xFFFF6188, isDark = true,
)
val SolarizedDarkColors = buildPalette(
    canvasBg = 0xFF002B36, surfaceBar = 0xFF00212B, surfaceCard = 0xFF073642, surfacePopover = 0xFF00252F,
    segmentTrack = 0xFF0D404D, accent = 0xFF268BD2, selectedItemBg = 0xFF0C485C, divider = 0xFF0F3F4C,
    border = 0xFF1A5261, textPrimary = 0xFFEEE8D5, textSecondary = 0xFF93A1A1, textMuted = 0xFF657B83,
    gold = 0xFFB58900, red = 0xFFDC322F, isDark = true,
)
val RosePineColors = buildPalette(
    canvasBg = 0xFF191724, surfaceBar = 0xFF1F1D2E, surfaceCard = 0xFF26233A, surfacePopover = 0xFF1F1D2E,
    segmentTrack = 0xFF2D2A45, accent = 0xFFC4A7E7, selectedItemBg = 0xFF393259, divider = 0xFF2E2A42,
    border = 0xFF403D52, textPrimary = 0xFFE0DEF4, textSecondary = 0xFF908CAA, textMuted = 0xFF6E6A86,
    gold = 0xFFF6C177, red = 0xFFEB6F92, isDark = true,
)

// 4 Popular Light VS Code Themes
val CatppuccinLatteColors = buildPalette(
    canvasBg = 0xFFEFF1F5, surfaceBar = 0xFFE6E9EF, surfaceCard = 0xFFFFFFFF, surfacePopover = 0xFFEFF1F5,
    segmentTrack = 0xFFCCD0DA, accent = 0xFF1E66F5, selectedItemBg = 0xFFD9E3FA, divider = 0xFFDCE0E8,
    border = 0xFFBCC0CC, textPrimary = 0xFF4C4F69, textSecondary = 0xFF6C6F85, textMuted = 0xFF8C8FA1,
    gold = 0xFFDF8E1D, red = 0xFFD20F39, isDark = false,
)
val GitHubLightColors = buildPalette(
    canvasBg = 0xFFF6F8FA, surfaceBar = 0xFFFFFFFF, surfaceCard = 0xFFFFFFFF, surfacePopover = 0xFFFFFFFF,
    segmentTrack = 0xFFEAECEF, accent = 0xFF0969DA, selectedItemBg = 0xFFDDF4FF, divider = 0xFFD8DEE4,
    border = 0xFFD0D7DE, textPrimary = 0xFF1F2328, textSecondary = 0xFF59636E, textMuted = 0xFF818B98,
    gold = 0xFF9A6700, red = 0xFFCF222E, isDark = false,
)
val SolarizedLightColors = buildPalette(
    canvasBg = 0xFFFDF6E3, surfaceBar = 0xFFEEE8D5, surfaceCard = 0xFFFFFBF0, surfacePopover = 0xFFFDF6E3,
    segmentTrack = 0xFFE4DEC9, accent = 0xFF268BD2, selectedItemBg = 0xFFDCE9EE, divider = 0xFFDFD8C2,
    border = 0xFFD3CCB4, textPrimary = 0xFF3E5258, textSecondary = 0xFF657B83, textMuted = 0xFF839496,
    gold = 0xFFB58900, red = 0xFFDC322F, isDark = false,
)
val OneLightColors = buildPalette(
    canvasBg = 0xFFFAFAFA, surfaceBar = 0xFFEAEAEB, surfaceCard = 0xFFFFFFFF, surfacePopover = 0xFFFFFFFF,
    segmentTrack = 0xFFE2E2E5, accent = 0xFF4078F2, selectedItemBg = 0xFFDFE8FD, divider = 0xFFE0E0E4,
    border = 0xFFD0D0D5, textPrimary = 0xFF383A42, textSecondary = 0xFF696C77, textMuted = 0xFF9D9FA6,
    gold = 0xFFC18401, red = 0xFFE45649, isDark = false,
)

fun resolveThemeIsDark(theme: AppDisplayTheme, systemDark: Boolean): Boolean =
    theme.isDarkVariant ?: systemDark

fun themeColorsFor(theme: AppDisplayTheme, systemDark: Boolean = true): NoteinColors = when (theme) {
    AppDisplayTheme.SYSTEM -> if (systemDark) DarkNoteinColors else LightNoteinColors
    AppDisplayTheme.DARK -> DarkNoteinColors
    AppDisplayTheme.LIGHT -> LightNoteinColors
    AppDisplayTheme.ONE_DARK_PRO -> OneDarkProColors
    AppDisplayTheme.DRACULA -> DraculaColors
    AppDisplayTheme.TOKYO_NIGHT -> TokyoNightColors
    AppDisplayTheme.CATPPUCCIN_MOCHA -> CatppuccinMochaColors
    AppDisplayTheme.GITHUB_DARK -> GitHubDarkColors
    AppDisplayTheme.NORD -> NordColors
    AppDisplayTheme.GRUVBOX_DARK -> GruvboxDarkColors
    AppDisplayTheme.MONOKAI_PRO -> MonokaiProColors
    AppDisplayTheme.SOLARIZED_DARK -> SolarizedDarkColors
    AppDisplayTheme.ROSE_PINE -> RosePineColors
    AppDisplayTheme.CATPPUCCIN_LATTE -> CatppuccinLatteColors
    AppDisplayTheme.GITHUB_LIGHT -> GitHubLightColors
    AppDisplayTheme.SOLARIZED_LIGHT -> SolarizedLightColors
    AppDisplayTheme.ONE_LIGHT -> OneLightColors
}

private fun buildMaterialColorScheme(palette: NoteinColors): ColorScheme {
    val onAccent = if (palette.accentBlue.luminance() > 0.45f) Color(0xFF14151A) else Color.White
    return if (palette.isDark) {
        darkColorScheme(
            primary = palette.accentBlue,
            onPrimary = onAccent,
            primaryContainer = palette.drawerSelectedItemBg,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.textSecondary,
            onSecondary = palette.canvasBg,
            secondaryContainer = palette.segmentTrack,
            onSecondaryContainer = palette.textPrimary,
            background = palette.canvasBg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.segmentTrack,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.canvasBg,
            surfaceContainerLow = palette.canvasBg,
            surfaceContainer = palette.surfaceCard,
            surfaceContainerHigh = palette.surfacePopover,
            surfaceContainerHighest = palette.segmentTrack,
            outline = palette.pillBorder,
            outlineVariant = palette.divider,
        )
    } else {
        lightColorScheme(
            primary = palette.accentBlue,
            onPrimary = onAccent,
            primaryContainer = palette.drawerSelectedItemBg,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.textSecondary,
            onSecondary = Color.White,
            secondaryContainer = palette.segmentTrack,
            onSecondaryContainer = palette.textPrimary,
            background = palette.canvasBg,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.segmentTrack,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.surfaceCard,
            surfaceContainerLow = palette.canvasBg,
            surfaceContainer = palette.surfaceCard,
            surfaceContainerHigh = palette.surfacePopover,
            surfaceContainerHighest = palette.segmentTrack,
            outline = palette.pillBorder,
            outlineVariant = palette.divider,
        )
    }
}

val LocalNoteinColors = staticCompositionLocalOf { DarkNoteinColors }

object NoteinTheme {
    val colors: NoteinColors
        @Composable get() = LocalNoteinColors.current
}

private val LightColors = buildMaterialColorScheme(LightNoteinColors)
private val DarkColors = buildMaterialColorScheme(DarkNoteinColors)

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
    displayTheme: AppDisplayTheme? = null,
    dynamicColor: Boolean = false,
    languageTag: String = "system",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveTheme = displayTheme ?: if (darkTheme) AppDisplayTheme.DARK else AppDisplayTheme.LIGHT
    val noteinColors = themeColorsFor(effectiveTheme, systemDark = systemDark)
    val resolvedDark = noteinColors.isDark
    val resolvedLang = resolveAppLanguage(languageTag)
    AppStrings.currentLanguage = resolvedLang
    val colorScheme = when {
        dynamicColor && displayTheme == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (resolvedDark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        effectiveTheme == AppDisplayTheme.DARK || (effectiveTheme == AppDisplayTheme.SYSTEM && resolvedDark) -> DarkColors
        effectiveTheme == AppDisplayTheme.LIGHT || (effectiveTheme == AppDisplayTheme.SYSTEM && !resolvedDark) -> LightColors
        else -> buildMaterialColorScheme(noteinColors)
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
