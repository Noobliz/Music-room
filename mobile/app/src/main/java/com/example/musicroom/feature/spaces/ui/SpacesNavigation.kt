package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.musicroom.core.navigation.CreateSpaceRoute
import com.example.musicroom.core.navigation.SpaceDetailRoute
import com.example.musicroom.core.navigation.SpacesRoute
import com.example.musicroom.core.navigation.navigateFrom

// Each entry owns its ViewModel until it is popped or AppNavHost clears the session store.
fun NavGraphBuilder.spacesDestinations(navController: NavController) {
    composable<SpacesRoute> { entry ->
        val vm: SpacesViewModel = viewModel(factory = SpacesViewModel.Factory)
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.loadIfNeeded() }
        SpacesScreen(
            state = vm.state,
            onTabSelected = { vm.onTabSelected(it) },
            onQueryChange = { vm.onQueryChange(it) },
            onSearchClick = { vm.searchPublic() },
            onLoadMorePublic = { vm.loadMorePublic() },
            onRefreshClick = { vm.load() },
            onCreateClick = dropUnlessResumed {
                vm.refreshOnReturn()
                navController.navigate(CreateSpaceRoute) { launchSingleTop = true }
            },
            onSpaceClick = {
                vm.refreshOnReturn()
                navController.navigateFrom(entry, SpaceDetailRoute(it.id))
            },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<CreateSpaceRoute> { entry ->
        val vm: CreateSpaceViewModel = viewModel(factory = CreateSpaceViewModel.Factory)
        val created = vm.state.created
        LaunchedEffect(created) {
            if (created != null) entry.withResumed {
                // [.., Spaces, CreateSpace] -> [.., Spaces, SpaceDetail]: back from the new space
                // goes to the list, not to the form again
                navController.navigate(SpaceDetailRoute(created.id)) {
                    popUpTo<CreateSpaceRoute> { inclusive = true }
                }
            }
        }
        CreateSpaceScreen(
            state = vm.state,
            onKindChange = { vm.onKindChange(it) },
            onNameChange = { vm.onNameChange(it) },
            onDescriptionChange = { vm.onDescriptionChange(it) },
            onVisibilityChange = { vm.onVisibilityChange(it) },
            onAccessModeChange = { vm.onAccessModeChange(it) },
            onSubmitClick = { vm.submit() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<SpaceDetailRoute> { backStackEntry ->
        val route: SpaceDetailRoute = backStackEntry.toRoute()
        val vm: SpaceDetailViewModel = viewModel(factory = SpaceDetailViewModel.Factory)
        LaunchedEffect(route.spaceId) { vm.loadIfNeeded(route.spaceId) }
        LaunchedEffect(vm.state.deleted) {
            if (vm.state.deleted) backStackEntry.withResumed { navController.navigateUp() }
        }
        SpaceDetailScreen(
            state = vm.state,
            onRetryClick = { vm.load(route.spaceId) },
            onInviteClick = { vm.openInviteDialog() },
            onInviteFriend = { vm.invite(it) },
            onCloseInviteDialog = { vm.closeInviteDialog() },
            onRemoveInvitation = { vm.removeInvitation(it) },
            onDeleteClick = { vm.deleteSpace() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
}
