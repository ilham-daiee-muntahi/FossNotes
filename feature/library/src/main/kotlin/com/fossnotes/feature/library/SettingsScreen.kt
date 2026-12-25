package com.fossnotes.feature.library
import com.fossnotes.core.designsystem.AppStrings
import com.fossnotes.core.designsystem.tr

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.NoteinTheme
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.TextSelectionMode
import com.fossnotes.core.model.ToolbarItemId
import com.fossnotes.core.sync.GoogleDriveOAuthManager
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
    val syncState = state.syncState
    val oauthState = state.oauthState
    val autoBackupInfo = state.autoBackupInfo
    val colors = NoteinTheme.colors
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var aiBaseUrl by remember(settings.aiBaseUrl) { mutableStateOf(settings.aiBaseUrl) }
    var aiApiKey by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }
    var aiModel by remember(settings.aiModel) { mutableStateOf(settings.aiModel) }

    var googleClientId by remember(settings.googleOAuthClientId) { mutableStateOf(settings.googleOAuthClientId) }
    var googleClientSecret by remember(settings.googleOAuthClientSecret) { mutableStateOf(settings.googleOAuthClientSecret) }
    var googleRedirectMode by remember(settings.googleOAuthRedirectMode) { mutableStateOf(settings.googleOAuthRedirectMode) }
    var showOAuthGuide by remember { mutableStateOf(false) }
    var showDirectTokenPanel by remember { mutableStateOf(false) }
    var showOAuthConfigWhileConnected by remember { mutableStateOf(false) }
    var directAccessToken by remember { mutableStateOf("") }
    var directRefreshToken by remember { mutableStateOf("") }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionHeader("Google Drive & Cloud Sync")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceBar,
                border = BorderStroke(1.dp, colors.pillBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Connection status header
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

                    // Sync method selector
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
                                onClick = { syncFolderPickerLauncher.launch(null) },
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
                        // Google Drive REST API v3 OAuth 2.0 PKCE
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
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (googleRedirectMode == GoogleDriveOAuthManager.REDIRECT_MODE_LOOPBACK) {
                                OutlinedTextField(
                                    value = googleClientSecret,
                                    onValueChange = { googleClientSecret = it },
                                    label = { Text(tr("Google OAuth Client Secret (Desktop Client)")) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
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

                            // Expandable 2-minute setup guide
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
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = directRefreshToken,
                                    onValueChange = { directRefreshToken = it },
                                    label = { Text(tr("Refresh Token (optional)")) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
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

            // Periodic & Manual Local Backup Card
            SectionHeader("Local Backup")

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceBar,
                border = BorderStroke(1.dp, colors.pillBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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

                    // Rolling auto-backup file status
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
                        OutlinedButton(onClick = { autoBackupFolderPickerLauncher.launch(null) }) {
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
                        "Export all active notes into a portable .zip of .fossnote archives"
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
                        OutlinedButton(onClick = { exportBackupLauncher.launch("fossnotes_backup.zip") }) {
                            Text(tr("Export Backup .zip"))
                        }
                        OutlinedButton(onClick = { restoreBackupLauncher.launch(arrayOf("application/zip", "*/*")) }) {
                            Text(tr("Restore From File"))
                        }
                    }
                }
            }

            HorizontalDivider()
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
                "system" to tr("System Default"),
                "en" to "English",
                "bn" to "বাংলা (Bangla)",
            )
            Text(tr("Language"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                languages.forEach { (code, label) ->
                    FilterChip(
                        selected = settings.appLanguageTag == code || (code == "system" && settings.appLanguageTag !in setOf("en", "bn")),
                        onClick = { viewModel.setAppLanguageTag(code) },
                        label = { Text(tr(label)) },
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
                tr("Toggle which tools appear in the editor core toolbar:"),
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
                        Text(tr(item.displayName), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            HorizontalDivider()
            SectionHeader("AI Assistant (Open-Source BYOK)")
            Text(
                tr("Connect any OpenAI-compatible endpoint (OpenAI, OpenRouter, Groq, local Ollama) for Circle to Ask and Document Summary."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = aiBaseUrl,
                onValueChange = { aiBaseUrl = it },
                label = { Text(tr("API Base URL")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiApiKey,
                onValueChange = { aiApiKey = it },
                label = { Text(tr("API Key (stored locally)")) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aiModel,
                onValueChange = { aiModel = it },
                label = { Text(tr("Model Name (e.g. gpt-4o-mini, llama3.2-vision)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { viewModel.setAiConfig(aiBaseUrl, aiApiKey, aiModel) }) {
                Text(tr("Save AI Provider Config"))
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun formatSettingsByteSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = tr(title),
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
            Text(tr(title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(tr(subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Text(tr(label), style = MaterialTheme.typography.labelLarge)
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
