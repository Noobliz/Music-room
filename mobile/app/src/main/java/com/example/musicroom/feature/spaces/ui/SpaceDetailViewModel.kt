package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.data.AuthResult
import com.example.musicroom.feature.friends.data.FriendUser
import com.example.musicroom.feature.friends.data.FriendsRepository
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceInvitation
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.data.SpacesRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// One instance per SpaceDetailRoute entry of the back stack (see SpacesNavigation),
// so it only ever shows one space.
class SpaceDetailViewModel(
    private val spacesRepository: SpacesRepository,
    private val friendsRepository: FriendsRepository,
) : ViewModel() {
    var state: SpaceDetailState by mutableStateOf(SpaceDetailState())
        private set

    private var loadJob: Job? = null

    // Full reload from the API (also what we will do after a realtime reconnection)
    fun load(spaceId: String) {
        loadJob?.cancel()
        state = state.copy(space = LoadState.Loading, actionError = null)
        loadJob = viewModelScope.launch {
            when (val res: AuthResult<Space> = spacesRepository.getSpace(spaceId)) {
                is AuthResult.Failure -> state = state.copy(space = LoadState.Failed(res.error), invitations = null)
                is AuthResult.Success -> {
                    val space: Space = res.data
                    if (space.myRole != SpaceRole.OWNER) {
                        state = state.copy(space = LoadState.Loaded(space), invitations = null)
                    } else {
                        state = state.copy(space = LoadState.Loaded(space), invitations = LoadState.Loading)
                        val inv: AuthResult<List<SpaceInvitation>> = spacesRepository.getInvitations(spaceId)
                        state = state.copy(
                            invitations = when (inv) {
                                is AuthResult.Success -> LoadState.Loaded(inv.data)
                                is AuthResult.Failure -> LoadState.Failed(inv.error)
                            }
                        )
                    }
                }
            }
        }
    }

    fun openInviteDialog() {
        state = state.copy(invitableFriends = LoadState.Loading, actionError = null)
        viewModelScope.launch {
            val res = friendsRepository.getFriends()
            if (state.invitableFriends == null) return@launch //get out of the coroutine
            state = state.copy(
                invitableFriends = when (res) {
                    is AuthResult.Success -> {
                        val invitedIds: Set<String> = invitedUserIds()
                        LoadState.Loaded(res.data.map { it.user }.filter { it.id !in invitedIds })
                    }
                    is AuthResult.Failure -> LoadState.Failed(res.error)
                }
            )
        }
    }

    fun closeInviteDialog() {
        state = state.copy(invitableFriends = null)
    }

    fun invite(user: FriendUser) {
        val spaceId: String = currentSpaceId() ?: return
        runAction(user.id, call = { spacesRepository.invite(spaceId, user.id) }) { invitation: SpaceInvitation ->
            state = state.copy(
                // Same order as the API: by username
                invitations = state.invitations.mapLoaded { list ->
                    (list.filter { it.user.id != user.id } + invitation).sortedBy { it.user.username.lowercase() }
                },
                invitableFriends = state.invitableFriends?.mapLoaded { list -> list.filter { it.id != user.id } },
            )
        }
    }

    fun removeInvitation(userId: String) {
        val spaceId: String = currentSpaceId() ?: return
        runAction(userId, call = { spacesRepository.removeInvitation(spaceId, userId) }) {
            state = state.copy(invitations = state.invitations.mapLoaded { list -> list.filter { it.user.id != userId } })
        }
    }

    fun deleteSpace() {
        val spaceId: String = currentSpaceId() ?: return
        if (state.deleting) return
        state = state.copy(deleting = true, actionError = null)
        viewModelScope.launch {
            val res: AuthResult<Unit> = spacesRepository.deleteSpace(spaceId)
            state = when (res) {
                is AuthResult.Success -> state.copy(deleting = false, deleted = true)
                // SPACE_NOT_FOUND: already deleted (from another device), same result for us
                is AuthResult.Failure ->
                    if (res.error == AuthError.SpaceNotFound) state.copy(deleting = false, deleted = true)
                    else state.copy(deleting = false, actionError = res.error)
            }
        }
    }

    private fun <T> runAction(
        userId: String,
        call: suspend () -> AuthResult<T>,
        onSuccess: (T) -> Unit,
    ) {
        if (userId in state.busyUserIds) return
        state = state.copy(busyUserIds = state.busyUserIds + userId, actionError = null)
        viewModelScope.launch {
            val res: AuthResult<T> = call()
            state = state.copy(busyUserIds = state.busyUserIds - userId)
            when (res) {
                is AuthResult.Success -> onSuccess(res.data)
                // e.g. ALREADY_INVITED, SPACE_INVITATION_NOT_FOUND: someone else changed it, reload to see the truth
                is AuthResult.Failure -> state = state.copy(actionError = res.error)
            }
        }
    }

    private fun currentSpaceId(): String? = (state.space as? LoadState.Loaded)?.data?.id

    private fun invitedUserIds(): Set<String> =
        (state.invitations as? LoadState.Loaded)?.data?.map { it.user.id }?.toSet().orEmpty()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                SpaceDetailViewModel(app.spacesRepository, app.friendsRepository)
            }
        }
    }
}

private fun <T> LoadState<T>?.mapLoaded(transform: (T) -> T): LoadState<T>? =
    when (this) {
        is LoadState.Loaded -> LoadState.Loaded(transform(data))
        else -> this
    }
