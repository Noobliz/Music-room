package com.example.musicroom.feature.playlist.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.ui.SearchTracksScreen
import com.example.musicroom.feature.tracks.ui.SearchTracksState

// Catalog search, with the state of each track in the playlist instead of its duration.
@Composable
fun AddTracksScreen(
    playlistState: PlaylistState,
    searchState: SearchTracksState,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onLoadMore: () -> Unit,
    onAddTrack: (Track) -> Unit,
    onNoticeShown: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val addedTrackIds: Set<String> =
        (playlistState.content as? LoadState.Loaded)?.data?.items.orEmpty().map { it.track.id }.toSet()

    Box(modifier = modifier.fillMaxSize()) {
        SearchTracksScreen(
            state = searchState,
            onQueryChange = onQueryChange,
            onSearchClick = onSearchClick,
            onLoadMore = onLoadMore,
            onTrackClick = onAddTrack,
            onBackClick = onBackClick,
            title = "Ajouter",
            trackTrailing = { track, onClick ->
                when (track.id) {
                    in addedTrackIds -> Text(
                        text = "Ajouté",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    in playlistState.addingTrackIds ->
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    else -> TextButton(onClick = onClick) { Text("Ajouter") }
                }
            },
        )
        NoticeSnackbar(playlistState.notice, onNoticeShown, Modifier.align(Alignment.BottomCenter))
    }
}
