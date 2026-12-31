package com.example.musicroom.feature.playlist.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.musicroom.core.navigation.AddTracksRoute
import com.example.musicroom.core.navigation.PlaylistRoute
import com.example.musicroom.core.navigation.SpaceDetailRoute
import com.example.musicroom.core.navigation.singleTopClick
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.tracks.ui.SearchTracksViewModel

fun NavGraphBuilder.playlistDestinations(navController: NavController) {
    composable<PlaylistRoute> { entry ->
        val spaceId: String = entry.toRoute<PlaylistRoute>().spaceId
        val vm: PlaylistViewModel = viewModel(factory = PlaylistViewModel.Factory)
        LaunchedEffect(spaceId) { vm.loadIfNeeded(spaceId) }
        LaunchedEffect(vm.state.deleted) {
            if (vm.state.deleted) entry.withResumed { navController.navigateUp() }
        }
        PlaylistScreen(
            state = vm.state,
            playingTrackId = vm.playingTrackId,
            onRetryClick = { vm.load(spaceId) },
            onDetailsClick = navController.singleTopClick(SpaceDetailRoute(spaceId)),
            onAddClick = navController.singleTopClick(AddTracksRoute),
            onPlayClick = { vm.playAll() },
            onTrackClick = { vm.play(it) },
            onMove = { vm.moveTrack(it) },
            onRemoveClick = { vm.removeTrack(it) },
            onNoticeShown = { vm.onNoticeShown() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
    composable<AddTracksRoute> { entry ->
        val playlistEntry = remember(entry) { navController.getBackStackEntry<PlaylistRoute>() }
        val spaceId: String = playlistEntry.toRoute<PlaylistRoute>().spaceId
        val playlistVm: PlaylistViewModel =
            viewModel(viewModelStoreOwner = playlistEntry, factory = PlaylistViewModel.Factory)
        val searchVm: SearchTracksViewModel = viewModel(factory = SearchTracksViewModel.Factory)
        LaunchedEffect(spaceId) { playlistVm.loadIfNeeded(spaceId) }

        // Right to edit lost, playlist deleted or unreachable: the playlist screen explains it
        val content = playlistVm.state.content
        val mustLeave: Boolean = playlistVm.state.deleted || content is LoadState.Failed ||
            (content is LoadState.Loaded && !content.data.canEdit)
        LaunchedEffect(mustLeave) {
            if (mustLeave) entry.withResumed { navController.navigateUp() }
        }
        AddTracksScreen(
            playlistState = playlistVm.state,
            searchState = searchVm.state,
            onQueryChange = { searchVm.onQueryChange(it) },
            onSearchClick = { searchVm.search() },
            onLoadMore = { searchVm.loadMore() },
            onAddTrack = { playlistVm.addTrack(it) },
            onNoticeShown = { playlistVm.onNoticeShown() },
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
}
