package com.example.musicroom.feature.tracks.ui

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.musicroom.core.navigation.CatalogRoute
import com.example.musicroom.feature.tracks.data.Track

fun NavGraphBuilder.catalogDestination(
    navController: NavController,
    searchTracksViewModel: SearchTracksViewModel,
    onTrackClick: (Track) -> Unit,
) {
    composable<CatalogRoute> {
        SearchTracksScreen(
            state = searchTracksViewModel.state,
            onQueryChange = { searchTracksViewModel.onQueryChange(it) },
            onSearchClick = { searchTracksViewModel.search() },
            onLoadMore = { searchTracksViewModel.loadMore() },
            onTrackClick = onTrackClick,
            onBackClick = { navController.navigateUp() },
        )
    }
}
