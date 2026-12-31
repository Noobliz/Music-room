package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

@Serializable
data class UpdateSpaceRequest(
    val name: String? = null,
    val description: String? = null,
    val visibility: SpaceVisibility? = null,
    val accessMode: SpaceAccessMode? = null,
)
