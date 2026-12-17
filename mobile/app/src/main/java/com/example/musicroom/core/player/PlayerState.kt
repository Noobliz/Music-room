package com.example.musicroom.core.player

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.tracks.data.Track


sealed interface PlayerState {
    data object Idle : PlayerState
    data class Loading(val track: Track) : PlayerState

    data class Playing(
        val track: Track,
        val position: Long,
        val isPlaying: Boolean,
    ) : PlayerState

    data class Failed(val track: Track, val error: PlayerError) : PlayerState
}

sealed interface PlayerError {
    data class ApiError(val error: AuthError) : PlayerError
    data object ExoPlayerError : PlayerError
}
