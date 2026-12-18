package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class SpaceVisibility {
    @SerialName("public") PUBLIC,
    @SerialName("private") PRIVATE,
}
