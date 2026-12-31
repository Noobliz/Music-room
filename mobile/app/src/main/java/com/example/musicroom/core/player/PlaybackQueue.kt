package com.example.musicroom.core.player

import com.example.musicroom.feature.tracks.data.Track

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
            else tracks.drop(nextIndex)
                .map { newTracks.indexOfId(it.id) }
                .firstOrNull { it >= 0 } ?: newTracks.size
        return copy(tracks = newTracks, nextIndex = newNext)
    }
}

private fun List<Track>.indexOfId(id: String): Int = indexOfFirst { it.id == id }
