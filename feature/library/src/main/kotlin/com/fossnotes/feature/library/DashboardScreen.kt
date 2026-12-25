package com.fossnotes.feature.library
import com.fossnotes.core.designsystem.tr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fossnotes.core.designsystem.NoteinTheme
import kotlin.math.max

/**
 * Open-source Usage & Storage Dashboard (zero subscriptions, zero paywalls).
 * Displays open-source license badge, real local usage metrics (Days used, Notes count,
 * Storage used), quick access to Sync/Settings, What's New, Help, Feedback, and About.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = NoteinTheme.colors

    var showWhatsNew by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val daysUsed = remember(state.settings.firstLaunchMs) {
        if (state.settings.firstLaunchMs <= 0L) 1L
        else max(1L, ((System.currentTimeMillis() - state.settings.firstLaunchMs) / 86_400_000L) + 1L)
    }
    val storageMb = String.format("%.1f MB", state.storageUsedBytes / (1024.0 * 1024.0))

    Scaffold(
        containerColor = colors.canvasBg,
        topBar = {
            TopAppBar(
                title = { Text(tr("Dashboard"), color = colors.textPrimary) },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Open-source status banner (replaces proprietary Pro subscription)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "FossNotes Open Source",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        tr("All Features Unlocked · Free Forever (Apache-2.0)"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    val syncStatus = when {
                        state.settings.cloudSyncEnabled && state.settings.cloudDriveAccount.isNotBlank() ->
                            "Sync configured: ${state.settings.cloudDriveAccount}"
                        state.settings.cloudSyncEnabled -> "Cloud Sync enabled (configure Google Drive in Settings)"
                        else -> "Local-first storage · Zero telemetry"
                    }
                    Text(
                        syncStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            // Live usage statistics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCard(label = "Days Used", value = daysUsed.toString(), modifier = Modifier.weight(1f))
                StatCard(label = "Notes", value = state.totalActiveNotes.toString(), modifier = Modifier.weight(1f))
                StatCard(label = "Storage", value = storageMb, modifier = Modifier.weight(1f))
            }

            HorizontalDivider()

            DashboardRow(
                icon = Icons.Default.Settings,
                title = "App & Page Settings",
                subtitle = "Toolbar, gestures, margins, display, language",
                onClick = onOpenSettings,
            )
            DashboardRow(
                icon = Icons.Default.CloudDone,
                title = "Cloud Sync & Local Backup",
                subtitle = if (state.settings.cloudSyncEnabled) "Enabled" else "Local .fossnote backup ready",
                onClick = onOpenSettings,
            )
            DashboardRow(
                icon = Icons.Default.AccountCircle,
                title = "Account Settings",
                subtitle = if (state.settings.cloudDriveAccount.isNotBlank())
                    "Cloud account: ${state.settings.cloudDriveAccount}"
                else "No cloud account configured",
                onClick = onOpenSettings,
            )
            DashboardRow(
                icon = Icons.AutoMirrored.Filled.Logout,
                title = "Log Out",
                subtitle = "Sign out of cloud sync & backup account",
                onClick = { showSignOutDialog = true },
            )
            DashboardRow(
                icon = Icons.Default.AutoAwesome,
                title = "AI Assistant (BYOK)",
                subtitle = if (state.settings.aiApiKey.isNotBlank()) "Connected (${state.settings.aiModel})" else "Configure OpenAI / Ollama key",
                onClick = onOpenSettings,
            )
            DashboardRow(
                icon = Icons.Default.NewReleases,
                title = "What's New",
                subtitle = "Phase 2: PDF engine, Ruler, Tables, Audio, AI, Split-Screen",
                onClick = { showWhatsNew = true },
            )
            DashboardRow(
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                title = "Help & Shortcuts",
                subtitle = "Stylus gestures, study tape, bidi-link, export formats",
                onClick = { showHelp = true },
            )
            DashboardRow(
                icon = Icons.Default.Feedback,
                title = "Feedback",
                subtitle = "Report issues or request features on GitHub",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ilham-daiee-muntahi/fossnotes/issues")),
                        )
                    }
                },
            )
            DashboardRow(
                icon = Icons.Default.Info,
                title = "About FossNotes",
                subtitle = "v0.2.0 · Apache-2.0 Open Source",
                onClick = { showAbout = true },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showWhatsNew) {
        AlertDialog(
            onDismissRequest = { showWhatsNew = false },
            title = { Text("What's New in FossNotes 0.2.0") },
            text = {
                Text(
                    "• PDF import, rendering, text markup, Instant Dictionary & Built-in Translation\n" +
                        "• Customizable Core Toolbar, Rich Text Box + Handwriting input, Interactive Tables\n" +
                        "• Ruler & Protractor with angle snapping, Study Tape & Infinite Canvas Mini Map\n" +
                        "• Split-Screen dual-pane view with Snip & Bidirectional Links\n" +
                        "• Audio Recording & Stroke Sync, AI Circle to Ask & Document Summary (BYOK)\n" +
                        "• Standard PDF, Flattened PDF, JPEG & Native .fossnote Export with Watermarks",
                )
            },
            confirmButton = { TextButton(onClick = { showWhatsNew = false }) { Text(tr("Close")) } },
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(tr("Gestures & Tips")) },
            text = {
                Text(
                    "• 2-finger tap: Undo · 3-finger tap: Redo\n" +
                        "• Stylus side button: Instant Eraser\n" +
                        "• Swipe up at bottom of last page: Auto-add new page\n" +
                        "• Tap Study Tape: Reveal or conceal covered answers\n" +
                        "• Drag Ruler body to move, drag ↻ handle to rotate (snaps to 0°/45°/90°)\n" +
                        "• Snip & Bidi-Link: Drag box to copy or link across Split-Screen panes",
                )
            },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text(tr("Got it")) } },
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(tr("About FossNotes")) },
            text = {
                Text(
                    "FossNotes is a clean-room, local-first open-source note-taking and PDF annotation app built with Jetpack Ink, Compose Material 3, Room, and Apache PDFBox.\n\nLicense: Apache License 2.0",
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text(tr("Close")) } },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(tr("Log Out")) },
            text = {
                Text(
                    tr("Sign out of cloud sync & backup? This clears the configured cloud account on this device. Local notes are kept."),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.signOutCloudAccount()
                    showSignOutDialog = false
                }) { Text(tr("Log Out")) }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text(tr("Cancel")) }
            },
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(tr(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DashboardRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null) },
        headlineContent = { Text(tr(title), fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
