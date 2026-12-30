package com.example.musicroom.feature.auth.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.musicroom.core.navigation.LinkedAccountsRoute

// onLinkGoogleClick comes from the Activity: the Google account picker needs an Activity
fun NavGraphBuilder.linkedAccountsDestination(
    navController: NavController,
    linkedAccountsViewModel: LinkedAccountsViewModel,
    onLinkGoogleClick: () -> Unit,
) {
    composable<LinkedAccountsRoute> {
        LaunchedEffect(Unit) { linkedAccountsViewModel.load() }
        LinkedAccountsScreen(
            state = linkedAccountsViewModel.state,
            onRetryClick = { linkedAccountsViewModel.load() },
            onLinkGoogleClick = onLinkGoogleClick,
            onUnlinkGoogleClick = { linkedAccountsViewModel.unlinkGoogle() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
}
