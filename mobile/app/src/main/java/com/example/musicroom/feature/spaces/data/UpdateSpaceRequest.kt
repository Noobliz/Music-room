package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

// Only the changed fields: null = not sent, so the server keeps its value.
// An empty description clears it.
@Serializable
data class UpdateSpaceRequest(
    val name: String? = null,
    val description: String? = null,
    val visibility: SpaceVisibility? = null,
    val accessMode: SpaceAccessMode? = null,
)
