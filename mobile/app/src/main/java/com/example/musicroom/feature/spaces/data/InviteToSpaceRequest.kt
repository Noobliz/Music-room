package com.example.musicroom.feature.spaces.data

import kotlinx.serialization.Serializable

@Serializable
data class InviteToSpaceRequest(
    val userId: String,
)
