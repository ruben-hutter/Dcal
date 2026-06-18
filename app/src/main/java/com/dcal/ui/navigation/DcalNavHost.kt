package com.dcal.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dcal.ui.calendar.CalendarScreen
import com.dcal.ui.editor.EventEditorScreen
import com.dcal.ui.search.SearchScreen
import com.dcal.ui.settings.SettingsScreen

object Routes {
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val SEARCH = "search"
    const val EDITOR_NEW = "editor"
    const val EDITOR_EDIT = "editor/{eventId}"

    fun editorEdit(eventId: Long) = "editor/$eventId"
}

@Composable
fun DcalRoot() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.CALENDAR,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable(Routes.CALENDAR) {
            CalendarScreen(
                onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                onNavigateToEditor = { eventId ->
                    if (eventId != null) {
                        navController.navigate(Routes.editorEdit(eventId))
                    } else {
                        navController.navigate(Routes.EDITOR_NEW)
                    }
                },
                onNavigateToSearch = { navController.navigate(Routes.SEARCH) },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                onNavigateBack = { navController.popBackStack() },
                onEventClick = { eventId ->
                    navController.navigate(Routes.editorEdit(eventId))
                },
            )
        }
        composable(Routes.EDITOR_NEW) {
            EventEditorScreen(
                eventId = null,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable(
            Routes.EDITOR_EDIT,
            arguments = listOf(navArgument("eventId") { type = NavType.LongType }),
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getLong("eventId")
            EventEditorScreen(
                eventId = eventId,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
