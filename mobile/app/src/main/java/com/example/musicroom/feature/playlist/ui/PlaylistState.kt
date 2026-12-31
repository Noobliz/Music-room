package com.example.musicroom.feature.playlist.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.playlist.data.Playlist
import com.example.musicroom.feature.playlist.data.PlaylistItem
import com.example.musicroom.feature.playlist.data.PlaylistMove
import com.example.musicroom.feature.spaces.data.Space

data class PlaylistState(
    val content: LoadState<PlaylistContent> = LoadState.Loading,
    val currentUserId: String? = null,
    // userId -> username, for "Ajouté par ..."
    val usernames: Map<String, String> = emptyMap(),
    // Dropped by the user, not confirmed by the server yet
    val pendingMove: PlaylistMove? = null,
    val addingTrackIds: Set<String> = emptySet(),
    val removingEntryIds: Set<String> = emptySet(),
    // Shown once in a snackbar
    val notice: AuthError? = null,
    val deleted: Boolean = false,
)

// The space and its tracks share one version counter on the server, but reach us separately:
// each part keeps the version it was read at.
data class PlaylistContent(
    val space: Space,
    val playlist: Playlist,
) {
    val version: Int get() = maxOf(space.version, playlist.version)
    val items: List<PlaylistItem> get() = playlist.items
    val canEdit: Boolean get() = space.canAct

    fun withNewer(other: Playlist): PlaylistContent =
        if (other.version >= playlist.version) copy(playlist = other) else this

    fun withNewer(other: Space): PlaylistContent =
        if (other.version >= space.version) copy(space = other) else this
}
