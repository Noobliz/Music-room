package com.example.musicroom.core.player

import com.example.musicroom.feature.tracks.data.Track

// Playlist being played. nextIndex points into `tracks`: it stays right when the current track
// is moved, and when someone removes it from the playlist while it is playing.
internal data class PlaybackQueue(
    val sourceId: String,
    val tracks: List<Track>,
    val current: Track,
    val nextIndex: Int = tracks.indexOfId(current.id) + 1,
) {
    fun next(): PlaybackQueue? =
        tracks.getOrNull(nextIndex)?.let { copy(current = it, nextIndex = nextIndex + 1) }

    fun withTracks(newTracks: List<Track>): PlaybackQueue {
        val index: Int = newTracks.indexOfId(current.id)
        val newNext: Int =
            if (index >= 0) index + 1
            // Current track removed: go on with the first of the following ones still there
            else tracks.drop(nextIndex)
                .map { newTracks.indexOfId(it.id) }
                .firstOrNull { it >= 0 } ?: newTracks.size
        return copy(tracks = newTracks, nextIndex = newNext)
    }
}

private fun List<Track>.indexOfId(id: String): Int = indexOfFirst { it.id == id }
