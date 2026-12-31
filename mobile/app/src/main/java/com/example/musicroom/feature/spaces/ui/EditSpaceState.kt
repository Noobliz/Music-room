package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.feature.spaces.data.UpdateSpaceRequest

data class EditSpaceState(
    val initial: Space,
    val name: String = initial.name,
    val description: String = initial.description.orEmpty(),
    val visibility: SpaceVisibility = initial.visibility,
    val accessMode: SpaceAccessMode = initial.accessMode,
    val submitting: Boolean = false,
    val nameError: String? = null,
    val error: AuthError? = null,
    val saved: Space? = null,
) {
    val changes: UpdateSpaceRequest = UpdateSpaceRequest(
        name = name.trim().takeIf { it != initial.name },
        description = description.trim().takeIf { it != initial.description.orEmpty() },
        visibility = visibility.takeIf { it != initial.visibility },
        accessMode = accessMode.takeIf { it != initial.accessMode },
    )
    val hasChanges: Boolean = changes != UpdateSpaceRequest()
}
