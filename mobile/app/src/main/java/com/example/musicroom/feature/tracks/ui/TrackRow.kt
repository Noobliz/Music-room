package com.example.musicroom.feature.tracks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musicroom.feature.tracks.data.Track

// One track in a list. Shared by the catalog and the playlists.
@Composable
internal fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = if (track.album != null) "${track.artist} · ${track.album}" else track.artist,
    note: String? = null,
    highlighted: Boolean = false,
    trailing: @Composable () -> Unit = { TrackDuration(track) },
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        TrackCover(coverUrl = track.coverUrl)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (highlighted) MaterialTheme.colorScheme.primary else Color.Unspecified,
                // Variations of a piece often differ only by the end of the title
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            SecondaryText(subtitle)
            if (note != null) SecondaryText(note)
        }
        trailing()
    }
}

@Composable
internal fun TrackDuration(track: Track) {
    SecondaryText(formatDuration(track.durationMs))
}

@Composable
private fun SecondaryText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
