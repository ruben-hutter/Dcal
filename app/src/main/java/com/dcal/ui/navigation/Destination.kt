package com.dcal.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Top-level destinations. Future destinations (search, editor, account setup)
 * will be added as sealed subclasses or as separate NavArg-based routes.
 */
sealed class Destination(val route: String, val label: String, val icon: ImageVector) {
    data object Calendar : Destination("calendar", "Calendar", Icons.Filled.CalendarMonth)
    data object Settings : Destination("settings", "Settings", Icons.Filled.Settings)
}
