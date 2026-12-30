package com.example.musicroom.feature.tracks.ui

import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.musicroom.core.navigation.CatalogRoute
import com.example.musicroom.feature.tracks.data.Track

fun NavGraphBuilder.catalogDestination(
    navController: NavController,
    sessionOwner: ViewModelStoreOwner,
    onTrackClick: (Track) -> Unit,
) {
    composable<CatalogRoute> {
        val searchTracksViewModel: SearchTracksViewModel = viewModel(
            viewModelStoreOwner = sessionOwner,
            factory = SearchTracksViewModel.Factory,
        )
        SearchTracksScreen(
            state = searchTracksViewModel.state,
            onQueryChange = { searchTracksViewModel.onQueryChange(it) },
            onSearchClick = { searchTracksViewModel.search() },
            onLoadMore = { searchTracksViewModel.loadMore() },
            onTrackClick = onTrackClick,
            onBackClick = dropUnlessResumed { navController.navigateUp() },
        )
    }
}
