package com.example.musicroom.feature.spaces.ui

import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.friends.data.FriendUser
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceInvitation

data class SpaceDetailState(
    val space: LoadState<Space> = LoadState.Loading,
    val invitations: LoadState<List<SpaceInvitation>>? = null,
    // Friends that can still be invited; null = the "Inviter un ami" window is closed
    val invitableFriends: LoadState<List<FriendUser>>? = null,
    val busyUserIds: Set<String> = emptySet(),
    val actionError: AuthError? = null,
    val deleting: Boolean = false,
    val deleted: Boolean = false,
)
