package com.example.musicroom.feature.spaces.data

import com.example.musicroom.feature.friends.data.FriendUser
import kotlinx.serialization.Serializable

@Serializable
data class SpaceInvitation(
    val user: FriendUser,
    val invitedAt: String,
)
