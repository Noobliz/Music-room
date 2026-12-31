package com.example.musicroom.feature.spaces.ui

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.BuildConfig
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.core.realtime.RealtimeClient
import com.example.musicroom.core.realtime.RealtimeEvent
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
    private val realtimeClient: RealtimeClient,
) : ViewModel() {
    var state: SpaceDetailState by mutableStateOf(SpaceDetailState())
        private set

    private var loadJob: Job? = null
    private var friendsJob: Job? = null
    private var subscribedSpaceId: String? = null
    private var versionDuringLoad: Int? = null

    init {
        viewModelScope.launch {
            realtimeClient.events.collect { event: RealtimeEvent -> onRealtimeEvent(event) }
        }
    }

    override fun onCleared() {
        unsubscribe()
    }

    private fun unsubscribe() {
        subscribedSpaceId?.let { realtimeClient.unsubscribe(it) }
        subscribedSpaceId = null
    }

    // The subscription also identifies the space while a reconnect GET is in flight.
    private fun onRealtimeEvent(event: RealtimeEvent) {
        val id = subscribedSpaceId ?: return
        val known = (state.space as? LoadState.Loaded)?.data?.version
        when (event) {
            is RealtimeEvent.Subscribed -> {
                if (event.spaceId != id) return
                // A reconnect starts a GET and a subscription together. Compare once both arrive.
                if (state.space == LoadState.Loading) versionDuringLoad = event.version
                else if (known == null || event.version > known) load(id)
            }
            is RealtimeEvent.SpaceUpdated -> {
                if (event.space.id != id) return
                when {
                    known == null || event.version > known + 1 -> load(id)
                    event.version < known -> Unit
                    else -> state = state.copy(space = LoadState.Loaded(event.space))
                }
            }
            // The tracks are not shown here (see PlaylistViewModel)
            is RealtimeEvent.PlaylistUpdated -> Unit
            is RealtimeEvent.SpaceDeleted -> {
                if (event.spaceId != id) return
                loadJob?.cancel()
                unsubscribe()
                state = state.copy(deleted = true)
            }
            is RealtimeEvent.SpaceAccessRevoked -> {
                if (event.spaceId == id) showAccessLost()
            }
            is RealtimeEvent.ServerError -> {
                if (event.spaceId != id) return
                // SPACE_NOT_FOUND on our subscribe: access lost between the GET and the subscribe.
                if (event.serverError.code == "SPACE_NOT_FOUND") showAccessLost()
                else if (BuildConfig.DEBUG) Log.w(TAG, "Realtime error ${event.serverError.code}")
            }
            RealtimeEvent.Reconnected -> load(id)
        }
    }

    private fun showAccessLost() {
        loadJob?.cancel()
        friendsJob?.cancel()
        unsubscribe()
        state = SpaceDetailState(space = LoadState.Failed(AuthError.SpaceNotFound))
    }

    fun loadIfNeeded(spaceId: String) {
        if (loadJob == null) load(spaceId)
    }

    fun load(spaceId: String) {
        loadJob?.cancel()
        versionDuringLoad = null
        closeInviteDialog()
        state = state.copy(space = LoadState.Loading, invitations = null, actionError = null)
        loadJob = viewModelScope.launch {
            when (val res: AuthResult<Space> = spacesRepository.getSpace(spaceId)) {
                is AuthResult.Failure -> {
                    if (res.error == AuthError.SpaceNotFound) showAccessLost()
                    else state = state.copy(space = LoadState.Failed(res.error))
                }
                is AuthResult.Success -> {
                    if (res.data.version < (versionDuringLoad ?: 0)) {
                        load(spaceId)
                        return@launch
                    }
                    if (subscribedSpaceId == null) {
                        subscribedSpaceId = spaceId
                        realtimeClient.subscribe(spaceId)
                    }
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

    // Saved from the edit screen: shown at once, even if the realtime message is late or lost
    fun onSpaceSaved(space: Space) {
        val known: Space = (state.space as? LoadState.Loaded)?.data ?: return
        if (space.version >= known.version) state = state.copy(space = LoadState.Loaded(space))
    }

    fun openInviteDialog() {
        if (state.invitations !is LoadState.Loaded || state.invitableFriends != null) return
        state = state.copy(invitableFriends = LoadState.Loading, actionError = null)
        friendsJob = viewModelScope.launch {
            val res = friendsRepository.getFriends()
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
        friendsJob?.cancel()
        state = state.copy(invitableFriends = null)
    }

    fun invite(user: FriendUser) {
        val spaceId: String = currentSpaceId() ?: return
        if (state.invitations !is LoadState.Loaded || user.id in invitedUserIds()) return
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
        if (userId !in invitedUserIds()) return
        runAction(userId, call = { spacesRepository.removeInvitation(spaceId, userId) }) {
            state = state.copy(invitations = state.invitations.mapLoaded { list -> list.filter { it.user.id != userId } })
        }
    }

    fun deleteSpace() {
        val spaceId: String = currentSpaceId() ?: return
        if (state.deleting || state.deleted) return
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
                is AuthResult.Failure -> when (res.error) {
                    AuthError.AlreadyInvited, AuthError.SpaceInvitationNotFound -> currentSpaceId()?.let { load(it) }
                    AuthError.SpaceNotFound -> showAccessLost()
                    else -> state = state.copy(actionError = res.error)
                }
            }
        }
    }

    private fun currentSpaceId(): String? = (state.space as? LoadState.Loaded)?.data?.id

    private fun invitedUserIds(): Set<String> =
        (state.invitations as? LoadState.Loaded)?.data?.map { it.user.id }?.toSet().orEmpty()

    companion object {
        private const val TAG: String = "SpaceDetailVM"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                SpaceDetailViewModel(app.spacesRepository, app.friendsRepository, app.realtimeClient)
            }
        }
    }
}

private fun <T> LoadState<T>?.mapLoaded(transform: (T) -> T): LoadState<T>? =
    when (this) {
        is LoadState.Loaded -> LoadState.Loaded(transform(data))
        else -> this
    }
