package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

// The server rejects unknown fields (strict body), so only what it expects.
// No default on kind/visibility/accessMode: kotlinx.serialization does not send
// a property whose value equals its default, and we want them always in the body.
// description = null is left out of the body, which the server accepts.
@Serializable
data class CreateSpaceRequest(
    val kind: SpaceKind,
    val name: String,
    val visibility: SpaceVisibility,
    val accessMode: SpaceAccessMode,
    val description: String? = null,
)
