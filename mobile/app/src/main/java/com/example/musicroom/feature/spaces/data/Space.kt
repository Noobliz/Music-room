package com.example.musicroom.feature.spaces.data

import com.example.musicroom.feature.friends.data.FriendUser
import kotlinx.serialization.Serializable

@Serializable
data class Space(
    val id: String,
    val kind: SpaceKind,
    val name: String,
    val description: String?,
    val visibility: SpaceVisibility,
    val accessMode: SpaceAccessMode,
    val owner: FriendUser,
    val myRole: SpaceRole,
    val canAct: Boolean,
    val voteZone: VoteZone?,
    val version: Int,
    val createdAt: String,
    val updatedAt: String,
)
