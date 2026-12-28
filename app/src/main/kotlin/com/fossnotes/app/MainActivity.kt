package com.fossnotes.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.designsystem.FossNotesTheme
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.sync.GoogleDriveOAuthManager
import com.fossnotes.feature.editor.EditorScreen
import com.fossnotes.feature.library.BookshelfScreen
import com.fossnotes.feature.library.DashboardScreen
import com.fossnotes.feature.library.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var editorPreferences: EditorPreferences

    @Inject
    lateinit var googleDriveOAuthManager: GoogleDriveOAuthManager

    @Inject
    lateinit var sharedImportHandler: SharedImportHandler

    private val pendingOpenNoteId = MutableStateFlow<String?>(null)

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming == null) return
        val dataUri = incoming.data
        if (dataUri != null && dataUri.scheme == "com.fossnotes.app") {
            googleDriveOAuthManager.handleRedirectUri(dataUri)
            return
        }
        if (sharedImportHandler.isImportableIntent(incoming)) {
            val copy = Intent(incoming)
            incoming.action = null
            lifecycleScope.launch {
                val noteId = sharedImportHandler.importFromIntent(copy)
                if (!noteId.isNullOrBlank()) {
                    pendingOpenNoteId.value = noteId
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val chromeSettingsFlow = remember(editorPreferences) {
                editorPreferences.settingsFlow
                    .map { s -> Triple(s.displayTheme, s.appLanguageTag, s.debugOverlayEnabled) }
                    .distinctUntilChanged()
            }
            val chromeSettings by chromeSettingsFlow.collectAsState(
                initial = Triple(AppDisplayTheme.DARK, "system", false),
            )
            val (displayTheme, appLanguageTag, debugOverlayEnabled) = chromeSettings
            val pendingNoteId by pendingOpenNoteId.collectAsState()
            val darkTheme = when (displayTheme) {
                AppDisplayTheme.SYSTEM -> isSystemInDarkTheme()
                AppDisplayTheme.LIGHT -> false
                AppDisplayTheme.DARK -> true
            }
            LaunchedEffect(debugOverlayEnabled) {
                DebugTraceLogger.enabled = debugOverlayEnabled
            }
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            FossNotesTheme(darkTheme = darkTheme, languageTag = appLanguageTag) {
                val navController = rememberNavController()
                LaunchedEffect(pendingNoteId) {
                    val targetId = pendingNoteId ?: return@LaunchedEffect
                    pendingOpenNoteId.value = null
                    navController.navigate("editor/$targetId")
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(navController = navController, startDestination = "library") {
                        composable("library") {
                            BookshelfScreen(
                                onFossNotes = { noteId -> navController.navigate("editor/$noteId") },
                                onOpenSettings = { navController.navigate("settings") },
                                onOpenDashboard = { navController.navigate("dashboard") },
                            )
                        }
                        composable("settings") {
                            SettingsScreen(onBack = { navController.popBackStack() })
                        }
                        composable("dashboard") {
                            DashboardScreen(
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate("settings") },
                            )
                        }
                        composable(
                            route = "editor/{noteId}",
                            arguments = listOf(navArgument("noteId") { type = NavType.StringType }),
                        ) { backStackEntry ->
                            val noteId = backStackEntry.arguments?.getString("noteId").orEmpty()
                            EditorScreen(
                                noteId = noteId,
                                onBack = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate("settings") },
                            )
                        }
                    }

                    if (debugOverlayEnabled) {
                        DebugTraceOverlay(
                            onDisableOverlay = {
                                lifecycleScope.launch {
                                    editorPreferences.setDebugOverlayEnabled(false)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
