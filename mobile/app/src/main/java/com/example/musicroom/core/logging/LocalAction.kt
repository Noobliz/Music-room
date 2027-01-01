package com.example.musicroom.core.logging

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class LocalActionType {
    @SerialName("navigation.open") OPEN_SCREEN,
    @SerialName("playback.pause") PAUSE,
    @SerialName("playback.resume") RESUME,
    @SerialName("playback.seek") SEEK,
    @SerialName("playback.stop") STOP,
}

@Serializable
data class LocalAction(
    val type: LocalActionType,
    val screen: String? = null,
    val trackId: String? = null,
)
