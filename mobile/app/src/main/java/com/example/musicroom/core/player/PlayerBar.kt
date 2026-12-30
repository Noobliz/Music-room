package com.example.musicroom.core.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.R
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.ui.TrackCover
import com.example.musicroom.feature.tracks.ui.formatDuration
import com.example.musicroom.ui.theme.MusicroomTheme


@Composable
fun PlayerBar(
    state: PlayerState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track: Track = when (state) {
        PlayerState.Idle -> return
        is PlayerState.Loading -> state.track
        is PlayerState.Playing -> state.track
        is PlayerState.Failed -> state.track
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrackCover(coverUrl = track.coverUrl, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (state) {
                    is PlayerState.Loading -> {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }

                    is PlayerState.Playing -> {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(
                                painter = painterResource(
                                    if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                                ),
                                contentDescription = if (state.isPlaying) "Pause" else "Lecture",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    is PlayerState.Failed -> {
                        TextButton(onClick = onRetry) { Text("Réessayer") }
                    }

                    PlayerState.Idle -> Unit
                }
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Fermer le lecteur",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state is PlayerState.Playing) {
                ProgressSlider(
                    trackId = track.id,
                    positionMs = state.position,
                    durationMs = track.durationMs,
                    onSeek = onSeek,
                )
            }

            if (state is PlayerState.Failed) {
                Text(
                    text = state.error.toMessage(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }


            val credit: String? = licenseCredit(track)
            if (credit != null) {
                Text(
                    text = credit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}



// Progress bar + time passed / duration
// we display the finger position (local state "dragPosition")
// we ask the seekTo only when the finger release (onValueChangeFinished).
@Composable
private fun ProgressSlider(
    trackId: String,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
) {

    var dragPosition: Float? by remember(trackId) { mutableStateOf(null) }
    val max: Float = durationMs.coerceAtLeast(1).toFloat()
    val shown: Float = (dragPosition ?: positionMs.toFloat()).coerceIn(0f, max)

    Column {
        Slider(
            value = shown,
            onValueChange = { dragPosition = it },
            onValueChangeFinished = {
                val target: Float? = dragPosition
                if (target != null) onSeek(target.toLong())
                dragPosition = null
            },
            valueRange = 0f..max,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = formatDuration(shown.toLong()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}


private fun licenseCredit(track: Track): String? {
    val parts: List<String> = listOfNotNull(track.attribution, track.license)
    return if (parts.isEmpty()) null else parts.joinToString(" — ")
}

private fun PlayerError.toMessage(): String =
    when (this) {
        is PlayerError.ApiError -> error.toMessage()
        PlayerError.ExoPlayerError -> "Lecture interrompue (connexion perdue ou lien expiré)."
    }

// ── Previews

private val previewTrack = Track(
    "1", "Night Owl", "Broke For Free", "Directionless EP", 197_000, null,
    "CC-BY 4.0", "Night Owl by Broke For Free",
)

@Preview(showBackground = true, name = "Lecture")
@Composable
private fun PlayerBarPlayingPreview() {
    MusicroomTheme {
        PlayerBar(
            state = PlayerState.Playing(previewTrack, position = 63_000, isPlaying = true),
            onTogglePlayPause = {}, onSeek = {}, onRetry = {}, onClose = {},
        )
    }
}

@Preview(showBackground = true, name = "Chargement")
@Composable
private fun PlayerBarLoadingPreview() {
    MusicroomTheme {
        PlayerBar(
            state = PlayerState.Loading(previewTrack),
            onTogglePlayPause = {}, onSeek = {}, onRetry = {}, onClose = {},
        )
    }
}

@Preview(showBackground = true, name = "Erreur")
@Composable
private fun PlayerBarFailedPreview() {
    MusicroomTheme {
        PlayerBar(
            state = PlayerState.Failed(previewTrack, PlayerError.ApiError(AuthError.Network)),
            onTogglePlayPause = {}, onSeek = {}, onRetry = {}, onClose = {},
        )
    }
}
