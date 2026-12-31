package com.example.musicroom.feature.tracks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.AppTextField
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ResultsList
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.core.ui.guardedSearchClick
import com.example.musicroom.core.ui.rememberResultClicks
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.ui.SearchTracksState.LoadMoreState
import com.example.musicroom.feature.tracks.ui.SearchTracksState.SearchResult
import com.example.musicroom.ui.theme.MusicroomTheme

@Composable
fun SearchTracksScreen(
    state: SearchTracksState,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onLoadMore: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Catalogue",
    trackTrailing: @Composable (track: Track, onClick: () -> Unit) -> Unit = { track, _ -> TrackDuration(track) },
) {
    val clicks = rememberResultClicks()
    val search = guardedSearchClick(state.query, onSearchClick)
    ResultsList(modifier, controls = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ScreenHeader(title = title, onBackClick = onBackClick)
            AppTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = "Titre, artiste ou album",
            )
            PrimaryButton(
                text = "Rechercher",
                onClick = search,
                loading = state.result is SearchResult.FirstLoading,
            )
        }
    }) {
        when (val result = state.result) {
            SearchResult.Idle, SearchResult.FirstLoading -> item {
                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            SearchResult.NoResult -> item { HintText("Aucun morceau trouvé.") }
            is SearchResult.Failed -> item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ErrorBanner(message = result.error.toMessage())
                    TextButton(onClick = { clicks.run(action = onSearchClick) }) { Text("Réessayer") }
                }
            }
            is SearchResult.Loaded -> trackList(
                result, onLoadMore,
                onRetry = { clicks.run(action = onLoadMore) },
                onTrackClick = { track -> clicks.run(track.id) { onTrackClick(track) } },
                trackTrailing = trackTrailing,
            )
        }
    }
}

private fun LazyListScope.trackList(
    result: SearchResult.Loaded,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track) -> Unit,
    trackTrailing: @Composable (Track, () -> Unit) -> Unit,
) {
    items(result.tracks, key = { it.id }) { track ->
        val onClick: () -> Unit = { onTrackClick(track) }
        TrackRow(track = track, onClick = onClick) { trackTrailing(track, onClick) }
    }
    item {
        when (val loadMore = result.loadMore) {
            LoadMoreState.Idle -> {
                if (result.hasMore) LaunchedEffect(result.nextOffset) { onLoadMore() }
            }
            LoadMoreState.LoadingOffset -> {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            is LoadMoreState.OffsetFailed -> {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ErrorBanner(message = loadMore.error.toMessage())
                    TextButton(onClick = onRetry) { Text("Réessayer") }
                }
            }
        }
    }
}

@Composable
private fun HintText(text: String) {
    Column {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ── Previews

private val previewTracks: List<Track> = listOf(
    Track("1", "Night Owl", "Broke For Free", "Directionless EP", 197_000, null, "CC-BY 4.0", "Broke For Free"),
    Track("2", "Enthusiast", "Tours", null, 215_000, null, "CC-BY 4.0", "Tours"),
    Track("3", "Something Elated", "Broke For Free", "Something EP", 236_000, null, null, null),
)

@Preview(showBackground = true, name = "Résultats, page suivante en cours")
@Composable
private fun SearchTracksLoadedPreview() {
    MusicroomTheme {
        SearchTracksScreen(
            state = SearchTracksState(
                query = "broke",
                result = SearchResult.Loaded(
                    query = "broke",
                    tracks = previewTracks,
                    total = 10,
                    loadMore = LoadMoreState.LoadingOffset,
                ),
            ),
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onTrackClick = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Aucun résultat")
@Composable
private fun SearchTracksEmptyPreview() {
    MusicroomTheme {
        SearchTracksScreen(
            state = SearchTracksState(query = "zzz", result = SearchResult.NoResult),
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onTrackClick = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Erreur")
@Composable
private fun SearchTracksFailedPreview() {
    MusicroomTheme {
        SearchTracksScreen(
            state = SearchTracksState(query = "", result = SearchResult.Failed(AuthError.Network)),
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onTrackClick = {}, onBackClick = {},
        )
    }
}
