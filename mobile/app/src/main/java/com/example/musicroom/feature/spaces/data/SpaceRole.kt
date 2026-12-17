package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
enum class SpaceRole {
    @SerialName("owner") OWNER,
    @SerialName("invited") INVITED,
    @SerialName("none") NONE,
}
