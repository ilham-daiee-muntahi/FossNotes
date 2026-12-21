package com.fossnotes.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by editorPreferences.settingsFlow.collectAsState(initial = EditorSettings())
            val darkTheme = when (settings.displayTheme) {
                AppDisplayTheme.SYSTEM -> isSystemInDarkTheme()
                AppDisplayTheme.LIGHT -> false
                AppDisplayTheme.DARK -> true
            }
            FossNotesTheme(darkTheme = darkTheme) {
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
