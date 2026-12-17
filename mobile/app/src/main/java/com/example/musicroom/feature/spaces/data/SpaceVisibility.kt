package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// PRIVATE: only the owner and the invited users can see the space
@Serializable
enum class SpaceVisibility {
    @SerialName("public") PUBLIC,
    @SerialName("private") PRIVATE,
}
