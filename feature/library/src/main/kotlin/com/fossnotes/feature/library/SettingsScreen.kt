package com.fossnotes.feature.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.TextSelectionMode
import com.fossnotes.core.model.ToolbarItemId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val colors = NoteinTheme.colors

    var aiBaseUrl by remember(settings.aiBaseUrl) { mutableStateOf(settings.aiBaseUrl) }
    var aiApiKey by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }
    var aiModel by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }
    var driveAccount by remember(settings.cloudDriveAccount) { mutableStateOf(settings.cloudDriveAccount) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> uri?.let { viewModel.exportLocalBackupToUri(it) } }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.restoreLocalBackupFromUri(it) } }

    Scaffold(
        containerColor = colors.canvasBg,
        topBar = {
            TopAppBar(
                title = { Text("Settings", color = colors.textPrimary) },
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeader("Page Settings")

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

            SettingToggleRow(
                title = "Free-Moving Page",
                subtitle = "Allow horizontal panning past page margins",
                checked = settings.freeMovingPage,
                onCheckedChange = viewModel::setFreeMovingPage,
            )

            if (settings.freeMovingPage) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Drag Resistance: ${(settings.dragResistance * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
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
                subtitle = "Show interactive navigation minimap on unbounded boards",
                checked = settings.showMiniMap,
                onCheckedChange = viewModel::setShowMiniMap,
            )

            SettingToggleRow(
                title = "Tabs Bar",
                subtitle = "Show open note tabs strip at the top of the editor",
                checked = settings.showTabsBar,
                onCheckedChange = viewModel::setShowTabsBar,
            )

            HorizontalDivider()
            SectionHeader("Sync & Backup")

            SettingToggleRow(
                title = "Cloud Sync (Google Drive)",
                subtitle = "3-way metadata sync via Google Drive AppData (BYO OAuth client)",
                checked = settings.cloudSyncEnabled,
                onCheckedChange = { viewModel.setCloudSyncConfig(it, settings.cloudBackupEnabled, driveAccount) },
            )
            SettingToggleRow(
                title = "Cloud Backup (Google Drive)",
                subtitle = "Periodic encrypted .fossnote archive snapshots to Google Drive",
                checked = settings.cloudBackupEnabled,
                onCheckedChange = { viewModel.setCloudSyncConfig(settings.cloudSyncEnabled, it, driveAccount) },
            )
            OutlinedTextField(
                value = driveAccount,
                onValueChange = { driveAccount = it },
                label = { Text("Google Drive Account / Sync Folder Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.setCloudSyncConfig(settings.cloudSyncEnabled, settings.cloudBackupEnabled, driveAccount) },
            ) {
                Text("Save Cloud Sync Settings")
            }

            Text("Local Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            val lastBackupText = if (settings.lastBackupTimestampMs > 0L) {
                "Last local backup: ${SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(settings.lastBackupTimestampMs))}"
            } else {
                "Export all active notes into a portable .zip of .fossnote archives"
            }
            Text(lastBackupText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { exportBackupLauncher.launch("fossnotes_backup.zip") }) {
                    Text("Create Local Backup")
                }
                OutlinedButton(onClick = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) }) {
                    Text("Restore Backup")
                }
            }

            HorizontalDivider()
            SectionHeader("Preferences")

            SettingChipRow(
                label = "Display Theme",
                options = AppDisplayTheme.entries,
                selected = settings.displayTheme,
                titleOf = { it.displayName },
                onSelect = viewModel::setDisplayTheme,
            )

            SettingToggleRow(
                title = "Dark Canvas Inversion",
                subtitle = "Invert paper and strokes in dark mode while preserving hues",
                checked = settings.darkCanvasInversion,
                onCheckedChange = viewModel::setDarkCanvasInversion,
            )

            val languages = listOf(
                "system" to "Follow System",
                "en" to "English",
                "es" to "Spanish",
                "fr" to "French",
                "ar" to "Arabic",
                "hi" to "Hindi",
                "ru" to "Russian",
                "vi" to "Vietnamese",
                "ur" to "Urdu",
                "ta" to "Tamil",
            )
            Text("Language", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                languages.forEach { (code, label) ->
                    FilterChip(
                        selected = settings.appLanguageTag == code,
                        onClick = { viewModel.setAppLanguageTag(code) },
                        label = { Text(label) },
                    )
                }
            }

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

            HorizontalDivider()
            SectionHeader("Gesture Settings")

            SettingToggleRow(
                title = "Stylus-Only Drawing",
                subtitle = "Ignore finger ink strokes; finger always pans/selects text",
                checked = settings.stylusOnlyMode,
                onCheckedChange = viewModel::setStylusOnly,
            )

            SettingToggleRow(
                title = "Multi-Finger Tap Undo / Redo",
                subtitle = "2-finger tap to Undo, 3-finger tap to Redo",
                checked = settings.undoGestureEnabled,
                onCheckedChange = viewModel::setUndoGestureEnabled,
            )

            HorizontalDivider()
            SectionHeader("Tool Settings (Customize Core Toolbar)")
            Text(
                "Toggle which tools appear in the editor core toolbar:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        Text(item.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            HorizontalDivider()
            SectionHeader("AI Assistant (Open-Source BYOK)")
            Text(
                "Connect any OpenAI-compatible endpoint (OpenAI, OpenRouter, Groq, local Ollama) for Circle to Ask and Document Summary.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = aiBaseUrl,
                onValueChange = { aiBaseUrl = it },
                label = { Text("API Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiApiKey,
                onValueChange = { aiApiKey = it },
                label = { Text("API Key (stored locally)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiModel,
                onValueChange = { aiModel = it },
                label = { Text("Model Name (e.g. gpt-4o-mini, llama3.2-vision)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { viewModel.setAiConfig(aiBaseUrl, aiApiKey, aiModel) }) {
                Text("Save AI Provider Config")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(titleOf(option)) },
                )
            }
        }
    }
}
