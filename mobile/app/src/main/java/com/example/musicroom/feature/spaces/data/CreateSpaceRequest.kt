package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

@Serializable
data class CreateSpaceRequest(
    val kind: SpaceKind,
    val name: String,
    val visibility: SpaceVisibility,
    val accessMode: SpaceAccessMode,
    val description: String? = null,
)
