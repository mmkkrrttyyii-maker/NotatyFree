package com.notaty.free.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.notaty.free.NotatyApp
import com.notaty.free.ui.screens.*

@Composable
fun AppNavigation(
    app: NotatyApp,
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            LibraryScreen(
                app = app,
                isArabic = isArabic,
                onToggleLanguage = onToggleLanguage,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onOpenNote = { id -> navController.navigate("note/$id") },
                onStartRecording = { navController.navigate("record") },
                onOpenLibraryChat = { navController.navigate("chat") },
                onOpenModels = { navController.navigate("models") }
            )
        }
        composable("record") {
            RecorderScreen(
                app = app,
                isArabic = isArabic,
                onFinishedNote = { id ->
                    navController.popBackStack()
                    navController.navigate("note/$id")
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "note/{noteId}",
            arguments = listOf(navArgument("noteId") { type = NavType.LongType })
        ) { backStack ->
            val noteId = backStack.arguments?.getLong("noteId") ?: return@composable
            NoteDetailScreen(
                app = app,
                noteId = noteId,
                isArabic = isArabic,
                onOpenStudy = { navController.navigate("study/$noteId") },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "study/{noteId}",
            arguments = listOf(navArgument("noteId") { type = NavType.LongType })
        ) { backStack ->
            val noteId = backStack.arguments?.getLong("noteId") ?: return@composable
            StudyScreen(
                app = app,
                noteId = noteId,
                isArabic = isArabic,
                onBack = { navController.popBackStack() }
            )
        }
        composable("chat") {
            LibraryChatScreen(
                app = app,
                isArabic = isArabic,
                onJumpToCitation = { noteId, startMs ->
                    navController.navigate("note/$noteId?seekMs=$startMs")
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable("models") {
            ModelsSettingsScreen(
                app = app,
                isArabic = isArabic,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
