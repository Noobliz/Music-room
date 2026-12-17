package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// EVENT = Track Vote, PLAYLIST = Playlist Editor
@Serializable
enum class SpaceKind {
    @SerialName("event") EVENT,
    @SerialName("playlist") PLAYLIST,
}
