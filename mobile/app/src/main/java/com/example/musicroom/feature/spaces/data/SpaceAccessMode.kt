package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Who can act in the space (vote, propose, edit).
// LOCATION_TIME needs a voteZone: not offered in the create form yet (Track Vote ticket).
@Serializable
enum class SpaceAccessMode {
    @SerialName("everyone") EVERYONE,
    @SerialName("invited_only") INVITED_ONLY,
    @SerialName("location_time") LOCATION_TIME,
}
