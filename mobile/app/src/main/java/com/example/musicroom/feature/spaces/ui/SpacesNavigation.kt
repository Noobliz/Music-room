package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import com.example.musicroom.core.navigation.EditSpaceRoute
import com.example.musicroom.core.navigation.PlaylistRoute
import com.example.musicroom.core.navigation.SpaceDetailRoute
import com.example.musicroom.core.navigation.SpacesRoute
import com.example.musicroom.core.navigation.navigateFrom
import com.example.musicroom.core.navigation.singleTopClick
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceRole

// A playlist opens on its tracks, its details are one tap further. Events have no own screen yet.
private fun Space.route(): Any =
    when (kind) {
        SpaceKind.PLAYLIST -> PlaylistRoute(id)
        SpaceKind.EVENT -> SpaceDetailRoute(id)
    }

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
                navController.navigateFrom(entry, it.route())
            },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<CreateSpaceRoute> { entry ->
        val vm: CreateSpaceViewModel = viewModel(factory = CreateSpaceViewModel.Factory)
        val created = vm.state.created
        LaunchedEffect(created) {
            if (created != null) entry.withResumed {
                // [.., Spaces, CreateSpace] -> [.., Spaces, new space]: back from the new space
                // goes to the list, not to the form again
                navController.navigate(created.route()) {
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
            if (vm.state.deleted) backStackEntry.withResumed {
                // Opened from the playlist: that screen has nothing left to show either
                if (!navController.popBackStack<PlaylistRoute>(inclusive = true)) navController.navigateUp()
            }
        }
        SpaceDetailScreen(
            state = vm.state,
            onRetryClick = { vm.load(route.spaceId) },
            onInviteClick = { vm.openInviteDialog() },
            onInviteFriend = { vm.invite(it) },
            onCloseInviteDialog = { vm.closeInviteDialog() },
            onRemoveInvitation = { vm.removeInvitation(it) },
            onEditClick = navController.singleTopClick(EditSpaceRoute),
            onDeleteClick = { vm.deleteSpace() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<EditSpaceRoute> { entry ->
        val detailEntry = remember(entry) { navController.getBackStackEntry<SpaceDetailRoute>() }
        val spaceId: String = detailEntry.toRoute<SpaceDetailRoute>().spaceId
        val detailVm: SpaceDetailViewModel =
            viewModel(viewModelStoreOwner = detailEntry, factory = SpaceDetailViewModel.Factory)
        val vm: EditSpaceViewModel = viewModel(factory = EditSpaceViewModel.Factory)
        LaunchedEffect(spaceId) { detailVm.loadIfNeeded(spaceId) }

        val space: LoadState<Space> = detailVm.state.space
        LaunchedEffect(space) {
            if (space is LoadState.Loaded) vm.startIfNeeded(space.data)
        }
        // Nothing left to edit: the details screen explains it. A failed reload keeps the draft.
        val mustLeave: Boolean = detailVm.state.deleted || when (space) {
            LoadState.Loading -> false
            is LoadState.Failed -> vm.state == null || space.error == AuthError.SpaceNotFound
            is LoadState.Loaded -> space.data.myRole != SpaceRole.OWNER
        }
        val saved: Space? = vm.state?.saved
        LaunchedEffect(mustLeave, saved) {
            if (saved != null) detailVm.onSpaceSaved(saved)
            if (mustLeave || saved != null) entry.withResumed { navController.navigateUp() }
        }
        EditSpaceScreen(
            state = vm.state,
            onNameChange = { vm.onNameChange(it) },
            onDescriptionChange = { vm.onDescriptionChange(it) },
            onVisibilityChange = { vm.onVisibilityChange(it) },
            onAccessModeChange = { vm.onAccessModeChange(it) },
            onSubmitClick = { vm.submit() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
}
