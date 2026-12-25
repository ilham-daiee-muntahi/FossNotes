package com.fossnotes.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.EditorSettings
import com.fossnotes.core.designsystem.FossNotesTheme
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.sync.GoogleDriveOAuthManager
import com.fossnotes.feature.editor.EditorScreen
import com.fossnotes.feature.library.BookshelfScreen
import com.fossnotes.feature.library.DashboardScreen
import com.fossnotes.feature.library.SettingsScreen
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var editorPreferences: EditorPreferences

    @Inject
    lateinit var googleDriveOAuthManager: GoogleDriveOAuthManager

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { uri ->
            googleDriveOAuthManager.handleRedirectUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let { uri ->
            googleDriveOAuthManager.handleRedirectUri(uri)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val settings by editorPreferences.settingsFlow.collectAsState(initial = EditorSettings())
            val darkTheme = when (settings.displayTheme) {
                AppDisplayTheme.SYSTEM -> isSystemInDarkTheme()
                AppDisplayTheme.LIGHT -> false
                AppDisplayTheme.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            FossNotesTheme(darkTheme = darkTheme, languageTag = settings.appLanguageTag) {
                val navController = rememberNavController()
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
            }
        }
    }
}
