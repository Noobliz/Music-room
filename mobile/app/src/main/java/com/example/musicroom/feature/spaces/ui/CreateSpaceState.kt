package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceVisibility

const val SPACE_NAME_MAX_LENGTH: Int = 100
const val SPACE_DESCRIPTION_MAX_LENGTH: Int = 500

data class CreateSpaceState(
    val kind: SpaceKind = SpaceKind.PLAYLIST,
    val name: String = "",
    val description: String = "",
    val visibility: SpaceVisibility = SpaceVisibility.PUBLIC,
    val accessMode: SpaceAccessMode = SpaceAccessMode.EVERYONE,
    val submitting: Boolean = false,
    val nameError: String? = null,
    val error: AuthError? = null,
    // Set when the server created the space: the screen then opens it
    val created: Space? = null,
)
