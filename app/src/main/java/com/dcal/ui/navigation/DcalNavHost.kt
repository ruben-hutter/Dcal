package com.dcal.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dcal.ui.calendar.CalendarScreen
import com.dcal.ui.settings.SettingsScreen

/**
 * Root composable for the app navigation graph.
 */
@Composable
fun DcalRoot() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Destination.Calendar.route,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable(Destination.Calendar.route) {
            CalendarScreen(
                onNavigateToSettings = { navController.navigate(Destination.Settings.route) },
            )
        }
        composable(Destination.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
