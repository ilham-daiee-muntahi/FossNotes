package com.fossnotes.feature.library

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.designsystem.AppStrings
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.designsystem.themeColorsFor
import com.fossnotes.core.designsystem.tr
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TextSelectionMode
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.core.sync.AutoBackupStatusInfo
import com.fossnotes.core.sync.CloudSyncUiState
import com.fossnotes.core.sync.GoogleDriveOAuthManager
import com.fossnotes.core.sync.GoogleOAuthFlowState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsCategory(
    val label: String,
    val icon: ImageVector,
) {
    ALL("All", Icons.Default.Tune),
    APPEARANCE("Appearance", Icons.Default.Palette),
    CANVAS("Canvas & Pages", Icons.Default.Description),
    STYLUS("Stylus & Gestures", Icons.Default.TouchApp),
    TOOLBAR("Toolbar", Icons.Default.Build),
    AI("AI Assistant", Icons.Default.AutoAwesome),
    SYNC("Sync & Backup", Icons.Default.Sync),
    DEVELOPER("Developer", Icons.Default.BugReport),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val syncState = state.syncState
    val oauthState = state.oauthState
    val autoBackupInfo = state.autoBackupInfo
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedCategory by remember { mutableStateOf(SettingsCategory.ALL) }

    LaunchedEffect(Unit) {
        viewModel.refreshAutoBackupInfo()
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(AppStrings.translate(msg))
        viewModel.clearStatusMessage()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> uri?.let { viewModel.exportLocalBackupToUri(it) } }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.restoreLocalBackupFromUri(it) } }

    val syncFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.connectCloudSyncFolder(it) } }

    val autoBackupFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { viewModel.setAutoLocalBackupFolder(it) } }

    Scaffold(
        containerColor = colors.canvasBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings"), color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.iconPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surfaceBar,
                    titleContentColor = colors.textPrimary,
                    navigationIconContentColor = colors.iconPrimary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            // Horizontal category filter bar for quick navigation
            Surface(
                color = colors.surfaceBar,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            leadingIcon = {
                                Icon(
                                    imageVector = cat.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(tr(cat.label), fontSize = 12.sp) },
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.divider)

            val showAll = selectedCategory == SettingsCategory.ALL
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (showAll || selectedCategory == SettingsCategory.APPEARANCE) {
                    AppearanceSettingsCard(
                        settings = settings,
                        viewModel = viewModel,
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.CANVAS) {
                    CanvasAndPagesSettingsCard(
                        settings = settings,
                        viewModel = viewModel,
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.STYLUS) {
                    StylusAndGesturesSettingsCard(
                        settings = settings,
                        viewModel = viewModel,
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.TOOLBAR) {
                    ToolbarSettingsCard(
                        settings = settings,
                        viewModel = viewModel,
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.AI) {
                    AiAssistantSettingsCard(
                        settings = settings,
                        viewModel = viewModel,
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.SYNC) {
                    CloudSyncSettingsCard(
                        settings = settings,
                        syncState = syncState,
                        oauthState = oauthState,
                        context = context,
                        viewModel = viewModel,
                        onPickSyncFolder = { syncFolderPickerLauncher.launch(null) },
                    )
                    LocalBackupSettingsCard(
                        settings = settings,
                        autoBackupInfo = autoBackupInfo,
                        viewModel = viewModel,
                        onPickAutoBackupFolder = { autoBackupFolderPickerLauncher.launch(null) },
                        onExportBackup = { exportBackupLauncher.launch("fossnotes_backup.zip") },
                        onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) },
                    )
                }

                if (showAll || selectedCategory == SettingsCategory.DEVELOPER) {
                    DeveloperSettingsCard(
                        settings = settings,
                        context = context,
                        viewModel = viewModel,
                    )
                }

                Spacer(Modifier.height(36.dp))
            }
        }
    }

    val existingBackupPrompt by viewModel.pendingExistingBackup.collectAsStateWithLifecycle()
    existingBackupPrompt?.let { prompt ->
        ExistingBackupDetectedDialog(
            prompt = prompt,
            onRestore = viewModel::confirmRestoreExistingBackup,
            onKeepWithoutRestore = viewModel::keepFolderWithoutRestoring,
            onCancel = viewModel::dismissExistingBackupPrompt,
        )
    }
}

@Composable
internal fun ExistingBackupDetectedDialog(
    prompt: PendingExistingBackupPrompt,
    onRestore: () -> Unit,
    onKeepWithoutRestore: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = NoteinTheme.colors
    val sizeText = formatSettingsByteSize(prompt.info.sizeBytes)
    val countLine = buildString {
        if (prompt.info.noteCount != null) {
            append("${prompt.info.noteCount} note(s)")
            if ((prompt.info.pdfCount ?: 0) > 0) {
                append(", ${prompt.info.pdfCount} PDF(s)")
            }
            append(" · ")
        }
        append(sizeText)
    }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = colors.surfacePopover,
        title = {
            Text(
                text = tr("Existing Backup Found"),
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = "Found \"${prompt.info.fileName}\" ($countLine) inside \"${prompt.label}\".\n\nWould you like to restore all backed-up notes, strokes, images, and PDFs before linking this folder? Nothing will be overwritten until you back up again.",
                color = colors.textSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
        },
        confirmButton = {
            Button(onClick = onRestore) {
                Text(tr("Restore Backup"))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel) {
                    Text(tr("Cancel"), color = colors.textSecondary)
                }
                TextButton(onClick = onKeepWithoutRestore) {
                    Text(tr("Skip Restore"), color = colors.accentBlue)
                }
            }
        },
    )
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = NoteinTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceBar,
        border = BorderStroke(1.dp, colors.pillBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tr(title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = tr(subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.popoverDivider)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSettingsCard(
    settings: EditorSettings,
    viewModel: LibraryViewModel,
) {
    val colors = NoteinTheme.colors
    SettingsCategoryCard(
        icon = Icons.Default.Palette,
        title = "Appearance",
        subtitle = "Theme, canvas & PDF dark inversion, and language",
    ) {
        DisplayThemeDropdownRow(
            selected = settings.displayTheme,
            onSelect = viewModel::setDisplayTheme,
        )

        HorizontalDivider(color = colors.popoverDivider)

        SettingChipRow(
            label = "Canvas Inversion",
            options = CanvasInversionMode.entries,
            selected = settings.effectiveCanvasInversionMode(),
            titleOf = { it.displayName },
            onSelect = viewModel::setCanvasInversionMode,
        )
        Text(
            text = tr("Background Only inverts paper while keeping your pen colors exact. Full mode also adapts older light-canvas ink."),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        SettingChipRow(
            label = "PDF Inversion",
            options = PdfInversionMode.entries,
            selected = settings.pdfInversionMode,
            titleOf = { it.displayName },
            onSelect = viewModel::setPdfInversionMode,
        )
        Text(
            text = tr("Controls PDF page darkening independently from notebook paper."),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        HorizontalDivider(color = colors.popoverDivider)

        val languages = listOf(
            "system" to tr("System Default"),
            "en" to "English",
            "bn" to "বাংলা (Bangla)",
        )
        Text(tr("Language"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            languages.forEach { (code, label) ->
                FilterChip(
                    selected = settings.appLanguageTag == code || (code == "system" && settings.appLanguageTag !in setOf("en", "bn")),
                    onClick = { viewModel.setAppLanguageTag(code) },
                    label = { Text(label) },
                )
            }
        }
    }
}

@Composable
private fun DisplayThemeDropdownRow(
    selected: AppDisplayTheme,
    onSelect: (AppDisplayTheme) -> Unit,
) {
    val colors = NoteinTheme.colors
    val systemDark = isSystemInDarkTheme()
    var expanded by remember { mutableStateOf(false) }
    val selectedPreview = remember(selected, systemDark) { themeColorsFor(selected, systemDark = systemDark) }
    val classics = remember { listOf(AppDisplayTheme.SYSTEM, AppDisplayTheme.DARK, AppDisplayTheme.LIGHT) }
    val darkVsCode = remember { AppDisplayTheme.entries.filter { it.isDarkOnly && it != AppDisplayTheme.DARK } }
    val lightVsCode = remember { AppDisplayTheme.entries.filter { it.isLightOnly && it != AppDisplayTheme.LIGHT } }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Display Theme"), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { expanded = true },
                shape = RoundedCornerShape(12.dp),
                color = colors.canvasBg,
                border = BorderStroke(1.dp, if (expanded) colors.accentBlue else colors.pillBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ThemePreviewDots(palette = selectedPreview)
                    Text(
                        text = tr(selected.displayName),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = tr("Choose Theme"),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (expanded) {
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { expanded = false },
                    containerColor = colors.surfacePopover,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(264.dp),
                ) {
                    ThemeDropdownGroupHeader("Classic")
                    classics.forEach { theme ->
                        ThemeDropdownItem(
                            theme = theme,
                            isSelected = theme == selected,
                            systemDark = systemDark,
                            onSelect = {
                                expanded = false
                                onSelect(theme)
                            },
                        )
                    }
                    HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(vertical = 4.dp))
                    ThemeDropdownGroupHeader("VS Code Dark Themes")
                    darkVsCode.forEach { theme ->
                        ThemeDropdownItem(
                            theme = theme,
                            isSelected = theme == selected,
                            systemDark = systemDark,
                            onSelect = {
                                expanded = false
                                onSelect(theme)
                            },
                        )
                    }
                    HorizontalDivider(color = colors.popoverDivider, modifier = Modifier.padding(vertical = 4.dp))
                    ThemeDropdownGroupHeader("VS Code Light Themes")
                    lightVsCode.forEach { theme ->
                        ThemeDropdownItem(
                            theme = theme,
                            isSelected = theme == selected,
                            systemDark = systemDark,
                            onSelect = {
                                expanded = false
                                onSelect(theme)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeDropdownGroupHeader(title: String) {
    val colors = NoteinTheme.colors
    Text(
        text = tr(title),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = colors.textMuted,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
    )
}

@Composable
private fun ThemeDropdownItem(
    theme: AppDisplayTheme,
    isSelected: Boolean,
    systemDark: Boolean,
    onSelect: () -> Unit,
) {
    val uiColors = NoteinTheme.colors
    val preview = remember(theme, systemDark) { themeColorsFor(theme, systemDark = systemDark) }
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ThemePreviewDots(palette = preview)
                Text(
                    text = tr(theme.displayName),
                    fontSize = 13.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) uiColors.accentBlue else uiColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = uiColors.accentBlue,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        },
        onClick = onSelect,
    )
}

@Composable
private fun ThemePreviewDots(palette: com.fossnotes.core.designsystem.NoteinColors) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(palette.canvasBg)
                .border(0.75.dp, palette.pillBorder, CircleShape),
        )
        Box(Modifier.size(10.dp).clip(CircleShape).background(palette.accentBlue))
        Box(Modifier.size(10.dp).clip(CircleShape).background(palette.favoriteRed))
    }
}

@Composable
private fun CanvasAndPagesSettingsCard(
    settings: EditorSettings,
    viewModel: LibraryViewModel,
) {
    val colors = NoteinTheme.colors
    SettingsCategoryCard(
        icon = Icons.Default.Description,
        title = "Canvas & Pages",
        subtitle = "Page navigation, infinite canvas minimap, and layout",
    ) {
        SettingChipRow(
            label = "Add Page Mode",
            options = AddPageMode.entries,
            selected = settings.addPageMode,
            titleOf = { it.displayName },
            onSelect = viewModel::setAddPageMode,
        )

        SettingChipRow(
            label = "Page Number Position",
            options = PageNumberPosition.entries,
            selected = settings.pageNumberPosition,
            titleOf = { it.displayName },
            onSelect = viewModel::setPageNumberPosition,
        )

        SettingChipRow(
            label = "Text Selection & Editing",
            options = TextSelectionMode.entries,
            selected = settings.textSelectionMode,
            titleOf = { it.displayName },
            onSelect = viewModel::setTextSelectionMode,
        )

        HorizontalDivider(color = colors.popoverDivider)

        SettingToggleRow(
            title = "Free-Moving Page",
            subtitle = "Allow horizontal panning past page margins",
            checked = settings.freeMovingPage,
            onCheckedChange = viewModel::setFreeMovingPage,
        )

        if (settings.freeMovingPage) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${tr("Drag Resistance")}: ${(settings.dragResistance * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
                Slider(
                    value = settings.dragResistance,
                    onValueChange = viewModel::setDragResistance,
                    valueRange = 0f..1f,
                )
            }
        }

        SettingToggleRow(
            title = "Adaptive Stroke Width",
            subtitle = "Keep visual ink weight consistent across zoom levels",
            checked = settings.adaptiveStrokeWidth,
            onCheckedChange = viewModel::setAdaptiveStrokeWidth,
        )

        SettingToggleRow(
            title = "Mini Map (Infinite Canvas)",
            subtitle = "Show interactive navigation minimap on unbounded boards (drag its top handle to reposition)",
            checked = settings.showMiniMap,
            onCheckedChange = viewModel::setShowMiniMap,
        )

        if (settings.showMiniMap) {
            SettingChipRow(
                label = "Mini Map Position",
                options = MiniMapPosition.entries,
                selected = settings.miniMapPosition,
                titleOf = { it.displayName },
                onSelect = viewModel::setMiniMapPosition,
            )
        }

        SettingToggleRow(
            title = "Tabs Bar",
            subtitle = "Show persistent open note tabs strip below the header toolbar",
            checked = settings.showTabsBar,
            onCheckedChange = viewModel::setShowTabsBar,
        )
    }
}

@Composable
private fun StylusAndGesturesSettingsCard(
    settings: EditorSettings,
    viewModel: LibraryViewModel,
) {
    SettingsCategoryCard(
        icon = Icons.Default.TouchApp,
        title = "Stylus & Gestures",
        subtitle = "Pen input, eraser behavior, guides, and quick gestures",
    ) {
        SettingToggleRow(
            title = "Stylus-Only Drawing",
            subtitle = "Ignore finger ink strokes; finger always pans/selects text",
            checked = settings.stylusOnlyMode,
            onCheckedChange = viewModel::setStylusOnly,
        )

        StylusButtonActionSelectorRow(
            title = "Stylus Side Button",
            subtitle = settings.stylusButtonAction.description,
            selectedAction = settings.stylusButtonAction,
            onSelectAction = viewModel::setStylusButtonAction,
        )

        StylusButtonActionSelectorRow(
            title = "Secondary Stylus Button",
            subtitle = settings.stylusSecondaryButtonAction.description,
            selectedAction = settings.stylusSecondaryButtonAction,
            onSelectAction = viewModel::setStylusSecondaryButtonAction,
        )

        SettingToggleRow(
            title = "Auto-Return to Last Tool",
            subtitle = "Automatically switch back to the previous pen after lifting the eraser",
            checked = settings.eraserAutoReturn,
            onCheckedChange = viewModel::setEraserAutoReturn,
        )

        SettingToggleRow(
            title = "Multi-Finger Tap Undo / Redo",
            subtitle = "2-finger tap to Undo, 3-finger tap to Redo",
            checked = settings.undoGestureEnabled,
            onCheckedChange = viewModel::setUndoGestureEnabled,
        )

        SettingToggleRow(
            title = "Auto-Shape Snap (Guides & Shapes)",
            subtitle = "Snap lines, arrows, and ruler edges to cardinal angles",
            checked = settings.autoShapeSnap,
            onCheckedChange = viewModel::setAutoShapeSnap,
        )

        SettingToggleRow(
            title = "Alignment Guides",
            subtitle = "Show visual alignment lines when moving elements",
            checked = settings.showAlignmentGuides,
            onCheckedChange = viewModel::setShowAlignmentGuides,
        )

        SettingToggleRow(
            title = "Instant Dictionary",
            subtitle = "Show inline definition card when selecting words",
            checked = settings.instantDictionaryEnabled,
            onCheckedChange = viewModel::setInstantDictionaryEnabled,
        )
    }
}

@Composable
private fun StylusButtonActionSelectorRow(
    title: String,
    subtitle: String,
    selectedAction: StylusButtonAction,
    onSelectAction: (StylusButtonAction) -> Unit,
) {
    val colors = NoteinTheme.colors
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(tr(title), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Box {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceBar,
                border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.55f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = tr(selectedAction.displayName),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentBlue,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = colors.surfacePopover,
            ) {
                StylusButtonAction.entries.forEach { action ->
                    val isSelected = action == selectedAction
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = tr(action.displayName),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) colors.accentBlue else colors.textPrimary,
                                )
                                Text(
                                    text = tr(action.description),
                                    fontSize = 11.sp,
                                    color = colors.textSecondary,
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelectAction(action)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarSettingsCard(
    settings: EditorSettings,
    viewModel: LibraryViewModel,
) {
    val colors = NoteinTheme.colors
    SettingsCategoryCard(
        icon = Icons.Default.Build,
        title = "Toolbar",
        subtitle = "Choose which tools appear in the editor core toolbar",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ToolbarItemId.entries.forEach { item ->
                val enabled = item in settings.toolbarItems
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = enabled,
                        onCheckedChange = { checked ->
                            val next = if (checked) {
                                (settings.toolbarItems + item).distinct()
                            } else {
                                settings.toolbarItems.filter { it != item }.ifEmpty { listOf(ToolbarItemId.PEN_BOX) }
                            }
                            viewModel.setToolbarItems(next)
                        },
                    )
                    Text(tr(item.displayName), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun AiAssistantSettingsCard(
    settings: EditorSettings,
    viewModel: LibraryViewModel,
) {
    val colors = NoteinTheme.colors
    var aiBaseUrl by remember(settings.aiBaseUrl) { mutableStateOf(settings.aiBaseUrl) }
    var aiApiKey by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }
    var aiModel by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }

    SettingsCategoryCard(
        icon = Icons.Default.AutoAwesome,
        title = "AI Assistant (Open-Source BYOK)",
        subtitle = "Connect any OpenAI-compatible endpoint (OpenAI, OpenRouter, Groq, Ollama)",
    ) {
        OutlinedTextField(
            value = aiBaseUrl,
            onValueChange = { aiBaseUrl = it },
            label = { Text(tr("API Base URL")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = aiApiKey,
            onValueChange = { aiApiKey = it },
            label = { Text(tr("API Key (stored locally)")) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = aiModel,
            onValueChange = { aiModel = it },
            label = { Text(tr("Model Name (e.g. gpt-4o-mini, llama3.2-vision)")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { viewModel.setAiConfig(aiBaseUrl, aiApiKey, aiModel) }) {
            Text(tr("Save AI Provider Config"))
        }
        Text(
            text = tr("Credentials are saved privately on-device and never shared."),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudSyncSettingsCard(
    settings: EditorSettings,
    syncState: CloudSyncUiState,
    oauthState: GoogleOAuthFlowState,
    context: Context,
    viewModel: LibraryViewModel,
    onPickSyncFolder: () -> Unit,
) {
    val colors = NoteinTheme.colors
    var googleClientId by remember(settings.googleOAuthClientId) { mutableStateOf(settings.googleOAuthClientId) }
    var googleClientSecret by remember(settings.googleOAuthClientSecret) { mutableStateOf(settings.googleOAuthClientSecret) }
    var googleRedirectMode by remember(settings.googleOAuthRedirectMode) { mutableStateOf(settings.googleOAuthRedirectMode) }
    var showOAuthGuide by remember { mutableStateOf(false) }
    var showDirectTokenPanel by remember { mutableStateOf(false) }
    var showOAuthConfigWhileConnected by remember { mutableStateOf(false) }
    var directAccessToken by remember { mutableStateOf("") }
    var directRefreshToken by remember { mutableStateOf("") }

    SettingsCategoryCard(
        icon = Icons.Default.Sync,
        title = "Google Drive & Cloud Sync",
        subtitle = "Sync .fossnote notebooks via Google Drive or a local sync folder",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (settings.isCloudSyncReady) Icons.Default.CloudDone else Icons.Default.CloudOff,
                contentDescription = null,
                tint = if (settings.isCloudSyncReady) Color(0xFF4CAF50) else colors.textSecondary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                val titleText = when {
                    settings.cloudSyncProvider == "SYNC_FOLDER" && settings.isSyncFolderConnected ->
                        "Sync Folder: ${settings.cloudSyncFolderLabel.ifBlank { "Connected" }}"
                    settings.isGoogleDriveConnected ->
                        settings.cloudDriveAccount.ifBlank { "Google Drive Connected" }
                    else -> "Not connected"
                }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                val subText = when {
                    syncState.isSyncing -> syncState.progressMessage.ifBlank { "Syncing..." }
                    settings.lastCloudSyncTimestampMs > 0L -> {
                        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                            .format(Date(settings.lastCloudSyncTimestampMs))
                        "${settings.lastCloudSyncSummary.ifBlank { "Synced" }} · $fmt"
                    }
                    else -> "Sign in to Google Drive or pick a cloud-synced folder"
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (syncState.isSyncing) {
                CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    color = colors.accentBlue,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = settings.cloudSyncProvider != "SYNC_FOLDER",
                onClick = { viewModel.setCloudSyncProvider("GOOGLE_DRIVE") },
                label = { Text(tr("Google Drive API")) },
            )
            FilterChip(
                selected = settings.cloudSyncProvider == "SYNC_FOLDER",
                onClick = { viewModel.setCloudSyncProvider("SYNC_FOLDER") },
                label = { Text(tr("Sync Folder (Zero-Key)")) },
            )
        }

        if (settings.cloudSyncProvider == "SYNC_FOLDER") {
            Text(
                text = "Syncs .fossnote files bidirectionally with any folder on your device (works with DriveSync, FolderSync, Nextcloud, Syncthing, or SD card without OAuth keys).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onPickSyncFolder,
                    enabled = !syncState.isSyncing,
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(if (settings.isSyncFolderConnected) "Change Folder" else "Pick Sync Folder")
                }
                if (settings.isSyncFolderConnected) {
                    OutlinedButton(
                        onClick = viewModel::triggerCloudSync,
                        enabled = !syncState.isSyncing,
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(tr("Sync Now"))
                    }
                    TextButton(onClick = viewModel::disconnectCloudSyncFolder) {
                        Text(tr("Disconnect"), color = Color(0xFFEF5350))
                    }
                }
            }
        } else {
            if (settings.isGoogleDriveConnected) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = viewModel::triggerCloudSync,
                        enabled = !syncState.isSyncing,
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (syncState.isSyncing) "Syncing..." else "Sync Now")
                    }
                    OutlinedButton(onClick = viewModel::signOutCloudAccount) {
                        Text(tr("Sign Out"))
                    }
                    TextButton(onClick = { showOAuthConfigWhileConnected = !showOAuthConfigWhileConnected }) {
                        Text(if (showOAuthConfigWhileConnected) "Hide OAuth" else "OAuth Config")
                    }
                }
            }

            if (!settings.isGoogleDriveConnected || showOAuthConfigWhileConnected) {
                Text(
                    text = tr("OAuth Client Type"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = googleRedirectMode == GoogleDriveOAuthManager.REDIRECT_MODE_LOOPBACK,
                        onClick = { googleRedirectMode = GoogleDriveOAuthManager.REDIRECT_MODE_LOOPBACK },
                        label = { Text(tr("Desktop OAuth (Recommended)")) },
                    )
                    FilterChip(
                        selected = googleRedirectMode == GoogleDriveOAuthManager.REDIRECT_MODE_ANDROID_URI,
                        onClick = { googleRedirectMode = GoogleDriveOAuthManager.REDIRECT_MODE_ANDROID_URI },
                        label = { Text(tr("Android OAuth")) },
                    )
                }

                OutlinedTextField(
                    value = googleClientId,
                    onValueChange = { googleClientId = it },
                    label = { Text(tr("Google OAuth Client ID")) },
                    placeholder = { Text("xxxx.apps.googleusercontent.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (googleRedirectMode == GoogleDriveOAuthManager.REDIRECT_MODE_LOOPBACK) {
                    OutlinedTextField(
                        value = googleClientSecret,
                        onValueChange = { googleClientSecret = it },
                        label = { Text(tr("Google OAuth Client Secret (Desktop Client)")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (oauthState.inProgress) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = oauthState.statusText.ifBlank { "Waiting for Google sign-in..." },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accentBlue,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::cancelGoogleDriveSignIn) {
                            Text(tr("Cancel"))
                        }
                    }
                } else {
                    oauthState.errorText?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFEF5350),
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            onClick = {
                                viewModel.startGoogleDriveSignIn(
                                    clientId = googleClientId,
                                    clientSecret = googleClientSecret,
                                    redirectMode = googleRedirectMode,
                                    onLaunchBrowser = { authUri ->
                                        runCatching {
                                            val browserIntent = Intent(Intent.ACTION_VIEW, authUri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(browserIntent)
                                        }.onFailure {
                                            viewModel.showMessage("No browser found to complete Google sign-in")
                                        }
                                    },
                                )
                            },
                        ) {
                            Text(tr("Sign in with Google"))
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.saveGoogleOAuthClientConfig(
                                    googleClientId,
                                    googleClientSecret,
                                    googleRedirectMode,
                                )
                            },
                        ) {
                            Text(tr("Save Client"))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showOAuthGuide = !showOAuthGuide }) {
                        Text(tr("Setup Guide (Free OAuth ID)"), fontSize = 12.sp)
                        Icon(
                            imageVector = if (showOAuthGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    TextButton(onClick = { showDirectTokenPanel = !showDirectTokenPanel }) {
                        Text(tr("Paste Token"), fontSize = 12.sp)
                    }
                }

                if (showOAuthGuide) {
                    Text(
                        text = "1. Open console.cloud.google.com and create a free project.\n" +
                            "2. APIs & Services → Library → Enable 'Google Drive API'.\n" +
                            "3. OAuth Consent Screen → External → Add your Gmail under Test Users.\n" +
                            "4. Credentials → Create OAuth Client ID → choose 'Desktop app' (no SHA-1 needed) and paste Client ID & Secret above, then tap 'Sign in with Google'.\n" +
                            "For Android OAuth clients, enable Custom URI scheme (redirect: com.fossnotes.app:/oauth2redirect).",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }

                if (showDirectTokenPanel) {
                    OutlinedTextField(
                        value = directAccessToken,
                        onValueChange = { directAccessToken = it },
                        label = { Text(tr("Google Drive Access Token")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = directRefreshToken,
                        onValueChange = { directRefreshToken = it },
                        label = { Text(tr("Refresh Token (optional)")) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            viewModel.connectGoogleDriveWithToken(directAccessToken, directRefreshToken)
                            directAccessToken = ""
                            directRefreshToken = ""
                        },
                    ) {
                        Text(tr("Verify & Connect Token"))
                    }
                }
            }
        }

        if (settings.isCloudSyncReady) {
            HorizontalDivider(color = colors.popoverDivider)
            SettingToggleRow(
                title = "Background Cloud Sync",
                subtitle = "Automatically sync notes in the background when online",
                checked = settings.cloudSyncEnabled,
                onCheckedChange = viewModel::setCloudSyncEnabled,
            )
            SettingToggleRow(
                title = "Cloud Backup Snapshot",
                subtitle = "Also maintain a rolling fossnotes_cloud_backup.zip snapshot in Drive",
                checked = settings.cloudBackupEnabled,
                onCheckedChange = viewModel::setCloudBackupEnabled,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocalBackupSettingsCard(
    settings: EditorSettings,
    autoBackupInfo: AutoBackupStatusInfo,
    viewModel: LibraryViewModel,
    onPickAutoBackupFolder: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    val colors = NoteinTheme.colors
    SettingsCategoryCard(
        icon = Icons.Default.Backup,
        title = "Local Backup",
        subtitle = "Automatic rolling snapshots and manual .zip export/restore",
    ) {
        SettingToggleRow(
            title = "Automatic Local Backup",
            subtitle = "Runs every ${settings.autoLocalBackupIntervalDays} day(s) and overwrites the previous backup to save space",
            checked = settings.autoLocalBackupEnabled,
            onCheckedChange = viewModel::setAutoLocalBackupEnabled,
        )

        if (settings.autoLocalBackupEnabled) {
            SettingChipRow(
                label = "Backup Frequency (Overwrites Previous)",
                options = listOf(1, 3, 7, 14),
                selected = settings.autoLocalBackupIntervalDays,
                titleOf = { d -> if (d == 1) "Daily" else "Every $d days" },
                onSelect = viewModel::setAutoLocalBackupIntervalDays,
            )
        }

        val autoBackupSummary = buildString {
            val ts = maxOf(settings.lastAutoBackupTimestampMs, autoBackupInfo.lastModifiedMs)
            if (ts > 0L) {
                val formattedDate = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(ts))
                append("Last auto-backup: $formattedDate")
                val size = if (settings.lastAutoBackupSizeBytes > 0L) settings.lastAutoBackupSizeBytes else autoBackupInfo.sizeBytes
                if (settings.lastAutoBackupNoteCount > 0) {
                    append(" · ${settings.lastAutoBackupNoteCount} note(s)")
                }
                if (size > 0L) {
                    append(" (${formatSettingsByteSize(size)})")
                }
            } else {
                append("No automatic backup written yet · First backup runs automatically")
            }
            if (settings.autoLocalBackupTreeLabel.isNotBlank()) {
                append("\nAlso mirrors to folder: ${settings.autoLocalBackupTreeLabel}/fossnotes_auto_backup.zip")
            } else {
                append("\nRolling file: App Backups/fossnotes_auto_backup.zip (1 file max)")
            }
        }
        Text(
            text = autoBackupSummary,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(onClick = viewModel::runAutoLocalBackupNow) {
                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text(tr("Back Up Now"))
            }
            if (autoBackupInfo.exists || settings.lastAutoBackupTimestampMs > 0L) {
                OutlinedButton(onClick = viewModel::restoreLatestAutoBackup) {
                    Text(tr("Restore Auto-Backup"))
                }
            }
            OutlinedButton(onClick = onPickAutoBackupFolder) {
                Text(if (settings.autoLocalBackupTreeUri.isBlank()) "Mirror to Folder" else "Change Folder")
            }
            if (settings.autoLocalBackupTreeUri.isNotBlank()) {
                TextButton(onClick = viewModel::clearAutoLocalBackupFolder) {
                    Text(tr("Use Default Only"))
                }
            }
        }

        HorizontalDivider(color = colors.popoverDivider)

        Text(
            text = tr("Manual Export & Restore"),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        val lastManualText = if (settings.lastBackupTimestampMs > 0L) {
            "Last backup: ${SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(settings.lastBackupTimestampMs))}"
        } else {
            "Export all notes (including locked), strokes, images, and deduplicated PDFs into a portable .zip"
        }
        Text(
            text = lastManualText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = onExportBackup) {
                Text(tr("Export Backup .zip"))
            }
            OutlinedButton(onClick = onRestoreBackup) {
                Text(tr("Restore From File"))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperSettingsCard(
    settings: EditorSettings,
    context: Context,
    viewModel: LibraryViewModel,
) {
    val colors = NoteinTheme.colors
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
        }.getOrDefault("unknown")
    }
    val deviceSummary = remember {
        "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
    }

    SettingsCategoryCard(
        icon = Icons.Default.BugReport,
        title = "Developer & Bug Reporting",
        subtitle = "Floating live function-call tracer for GitHub issue reports",
    ) {
        SettingToggleRow(
            title = "Debug Trace Overlay",
            subtitle = "Display a movable trace console to capture actions and file GitHub issues with logs",
            checked = settings.debugOverlayEnabled,
            onCheckedChange = viewModel::setDebugOverlayEnabled,
        )

        val traceCount = DebugTraceLogger.snapshot().size
        Text(
            text = "${tr("Captured trace events")}: $traceCount",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val report = DebugTraceLogger.formatGitHubBugReport(
                        appVersion = appVersion,
                        deviceSummary = deviceSummary,
                    )
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Debug Trace", report))
                    viewModel.showMessage("Trace log copied to clipboard")
                },
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(6.dp))
                Text(tr("Copy Trace Log"))
            }
            Button(
                onClick = {
                    val full = DebugTraceLogger.formatGitHubBugReport(
                        appVersion = appVersion,
                        deviceSummary = deviceSummary,
                    )
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("FossNotes Debug Trace", full))
                    val brief = DebugTraceLogger.formatGitHubBugReport(
                        appVersion = appVersion,
                        deviceSummary = deviceSummary,
                        maxEvents = 35,
                    )
                    val uri = Uri.parse(DebugTraceLogger.GITHUB_NEW_ISSUE_URL).buildUpon()
                        .appendQueryParameter("title", "[Bug] ")
                        .appendQueryParameter("body", brief)
                        .build()
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        viewModel.showMessage("Trace copied · Opening GitHub Issue")
                    }.onFailure {
                        viewModel.showMessage("Trace copied (no browser available)")
                    }
                },
            ) {
                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(6.dp))
                Text(tr("Report Bug on GitHub"))
            }
        }
    }
}

private fun formatSettingsByteSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = NoteinTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(tr(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = colors.textPrimary)
            Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SettingChipRow(
    label: String,
    options: List<T>,
    selected: T,
    titleOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = NoteinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr(label), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(tr(titleOf(option))) },
                )
            }
        }
    }
}
