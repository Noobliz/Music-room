package com.example.musicroom.feature.tracks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.musicroom.core.ui.AppTextField
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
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
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(title = "Catalogue", onBackClick = onBackClick)
        AppTextField(
            value = state.query,
            onValueChange = onQueryChange,
            label = "Titre, artiste ou album",
        )
        PrimaryButton(
            text = "Rechercher",
            onClick = onSearchClick,
            loading = state.result is SearchResult.FirstLoading,
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (val result: SearchResult = state.result) {
                SearchResult.Idle,
                SearchResult.FirstLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                SearchResult.NoResult -> {
                    HintText("Aucun morceau trouvé.")
                }

                is SearchResult.Failed -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ErrorBanner(message = result.error.toMessage())
                        TextButton(onClick = onSearchClick) { Text("Réessayer") }
                    }
                }

                is SearchResult.Loaded -> {
                    TrackList(result = result, onLoadMore = onLoadMore)
                }
            }
        }
    }
}

@Composable
private fun TrackList(result: SearchResult.Loaded, onLoadMore: () -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(result.tracks, key = { track: Track -> track.id }) { track: Track ->
            TrackRow(track = track)
        }

        item {
            when (val loadMore: LoadMoreState = result.loadMore) {
                LoadMoreState.Idle -> {
                    if (result.hasMore) {
                        LaunchedEffect(result.tracks.size) { onLoadMore() }
                    }
                }

                LoadMoreState.LoadingOffset -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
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
                        TextButton(onClick = onLoadMore) { Text("Réessayer") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(track: Track, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        TrackCover(coverUrl = track.coverUrl)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle: String =
                if (track.album != null) "${track.artist} · ${track.album}" else track.artist
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Squared, music note background when no image is available
@Composable
private fun TrackCover(coverUrl: String?) {
    val shape = MaterialTheme.shapes.small
    if (coverUrl != null) {
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text("♪", style = MaterialTheme.typography.titleLarge)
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

// ── Previews (faites par l'IA)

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
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Aucun résultat")
@Composable
private fun SearchTracksEmptyPreview() {
    MusicroomTheme {
        SearchTracksScreen(
            state = SearchTracksState(query = "zzz", result = SearchResult.NoResult),
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Erreur")
@Composable
private fun SearchTracksFailedPreview() {
    MusicroomTheme {
        SearchTracksScreen(
            state = SearchTracksState(query = "", result = SearchResult.Failed(AuthError.Network)),
            onQueryChange = {}, onSearchClick = {}, onLoadMore = {}, onBackClick = {},
        )
    }
}
