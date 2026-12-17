package com.example.musicroom.feature.spaces.data

import com.example.musicroom.feature.friends.data.FriendUser
import kotlinx.serialization.Serializable

// A space as seen by the logged-in user: myRole and canAct depend on who asks.
// owner has the same public fields (id, username, avatarUrl) as FriendUser.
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
