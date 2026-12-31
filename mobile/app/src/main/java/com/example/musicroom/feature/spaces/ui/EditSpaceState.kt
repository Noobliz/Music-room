package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.feature.spaces.data.UpdateSpaceRequest

data class EditSpaceState(
    // The space when the form was opened: only what differs from it is sent
    val initial: Space,
    val name: String = initial.name,
    val description: String = initial.description.orEmpty(),
    val visibility: SpaceVisibility = initial.visibility,
    val accessMode: SpaceAccessMode = initial.accessMode,
    val submitting: Boolean = false,
    val nameError: String? = null,
    val error: AuthError? = null,
    // Set when the server saved the changes: the screen then closes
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
