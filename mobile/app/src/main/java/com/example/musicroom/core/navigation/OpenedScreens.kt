package com.example.musicroom.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavController

@Composable
internal fun ReportOpenedScreens(navController: NavController, onScreenOpened: (String) -> Unit) {
    var reportedEntry: String by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.collect { entry ->
            val route: String = entry.destination.route ?: return@collect
            if (entry.id == reportedEntry) return@collect
            reportedEntry = entry.id
            onScreenOpened(
                route.substringBefore('/').substringBefore('?').substringAfterLast('.').removeSuffix("Route")
            )
        }
    }
}
