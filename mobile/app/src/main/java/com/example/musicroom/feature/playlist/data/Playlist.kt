package com.example.musicroom.feature.playlist.data

import com.example.musicroom.feature.auth.data.ErrorBody
import com.example.musicroom.feature.tracks.data.Track
import kotlinx.serialization.Serializable

@Serializable
data class Playlist(
    val version: Int,
    val items: List<PlaylistItem>,
)

@Serializable
data class PlaylistItem(
    val id: String,
    val track: Track,
    val addedBy: String?,
    val addedAt: String,
)

@Serializable
data class PlaylistItems(
    val items: List<PlaylistItem>,
)

@Serializable
data class AddTrackRequest(
    val trackId: String,
    val version: Int,
)

@Serializable
data class MoveTrackRequest(
    val afterId: String?,
    val version: Int,
)

@Serializable
data class PlaylistConflictResponse(
    val error: ErrorBody,
    val playlist: Playlist,
)
