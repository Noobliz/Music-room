package com.example.musicroom.feature.playlist.data

import com.example.musicroom.feature.auth.data.ErrorBody
import com.example.musicroom.feature.tracks.data.Track
import kotlinx.serialization.Serializable

// The items are always in the order decided by the server.
@Serializable
data class Playlist(
    val version: Int,
    val items: List<PlaylistItem>,
)

// `id` is the entry of the playlist (used to move and remove it), not the catalog track.
@Serializable
data class PlaylistItem(
    val id: String,
    val track: Track,
    // null once the account of the contributor is deleted
    val addedBy: String?,
    val addedAt: String,
)

// Data of the realtime message playlist.updated: the version is in the envelope
@Serializable
data class PlaylistItems(
    val items: List<PlaylistItem>,
)

@Serializable
data class AddTrackRequest(
    val trackId: String,
    val version: Int,
)

// No default value on afterId: the API needs an explicit null for the top of the playlist.
@Serializable
data class MoveTrackRequest(
    val afterId: String?,
    val version: Int,
)

// Every 409 carries the current state next to the error
@Serializable
data class PlaylistConflictResponse(
    val error: ErrorBody,
    val playlist: Playlist,
)
