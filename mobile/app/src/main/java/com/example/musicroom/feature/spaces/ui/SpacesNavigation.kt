package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.musicroom.core.navigation.CreateSpaceRoute
import com.example.musicroom.core.navigation.SpaceDetailRoute
import com.example.musicroom.core.navigation.SpacesRoute

// Unlike the other features, the ViewModels here belong to the back stack entry:
// viewModel() inside composable<...> creates one for this entry, kept while the entry
// is in the stack (even under another screen) and destroyed when it is popped.
// So no reset() on logout, and each opened space has its own SpaceDetailViewModel.
fun NavGraphBuilder.spacesDestinations(navController: NavController) {
    composable<SpacesRoute> {
        val vm: SpacesViewModel = viewModel(factory = SpacesViewModel.Factory)
        // Every time the list comes back to the top: shows a space just created or left
        LaunchedEffect(Unit) { vm.load() }
        SpacesScreen(
            state = vm.state,
            onTabSelected = { vm.onTabSelected(it) },
            onQueryChange = { vm.onQueryChange(it) },
            onSearchClick = { vm.searchPublic() },
            onLoadMorePublic = { vm.loadMorePublic() },
            onRefreshClick = { vm.load() },
            onCreateClick = { navController.navigate(CreateSpaceRoute) },
            onSpaceClick = { navController.navigate(SpaceDetailRoute(it.id)) },
            onBackClick = { navController.navigateUp() },
        )
    }
    composable<CreateSpaceRoute> {
        val vm: CreateSpaceViewModel = viewModel(factory = CreateSpaceViewModel.Factory)
        val created = vm.state.created
        LaunchedEffect(created) {
            if (created != null) {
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
            onBackClick = { navController.navigateUp() },
        )
    }
    composable<SpaceDetailRoute> { backStackEntry ->
        val route: SpaceDetailRoute = backStackEntry.toRoute()
        val vm: SpaceDetailViewModel = viewModel(factory = SpaceDetailViewModel.Factory)
        LaunchedEffect(route.spaceId) { vm.load(route.spaceId) }
        LaunchedEffect(vm.state.deleted) {
            // Back to the list, which reloads itself (its LaunchedEffect(Unit))
            if (vm.state.deleted) navController.navigateUp()
        }
        SpaceDetailScreen(
            state = vm.state,
            onRetryClick = { vm.load(route.spaceId) },
            onInviteClick = { vm.openInviteDialog() },
            onInviteFriend = { vm.invite(it) },
            onCloseInviteDialog = { vm.closeInviteDialog() },
            onRemoveInvitation = { vm.removeInvitation(it) },
            onDeleteClick = { vm.deleteSpace() },
            onBackClick = { navController.navigateUp() },
        )
    }
}
