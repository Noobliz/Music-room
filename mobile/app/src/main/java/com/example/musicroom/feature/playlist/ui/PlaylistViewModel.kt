package com.example.musicroom.feature.playlist.ui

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
import com.example.musicroom.core.player.AudioPlayer
import com.example.musicroom.core.player.track
import com.example.musicroom.core.realtime.RealtimeClient
import com.example.musicroom.core.realtime.RealtimeEvent
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.data.AuthResult
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.playlist.data.Playlist
import com.example.musicroom.feature.playlist.data.PlaylistItem
import com.example.musicroom.feature.playlist.data.PlaylistMove
import com.example.musicroom.feature.playlist.data.PlaylistRepository
import com.example.musicroom.feature.playlist.data.withMove
import com.example.musicroom.feature.profile.data.ProfileRepository
import com.example.musicroom.feature.spaces.data.SpacesRepository
import com.example.musicroom.feature.tracks.data.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

// One instance per PlaylistRoute entry, shared with the "add tracks" screen opened from it.
class PlaylistViewModel(
    private val playlistRepository: PlaylistRepository,
    private val spacesRepository: SpacesRepository,
    private val profileRepository: ProfileRepository,
    private val realtimeClient: RealtimeClient,
    private val audioPlayer: AudioPlayer,
    private val currentUserId: String?,
) : ViewModel() {
    var state: PlaylistState by mutableStateOf(PlaylistState(currentUserId = currentUserId))
        private set

    val playingTrackId: String? get() = audioPlayer.state.track?.id

    private var loadJob: Job? = null
    private var subscribedSpaceId: String? = null
    private var versionDuringLoad: Int = 0
    private val requestedUserIds: MutableSet<String> = mutableSetOf()

    private val content: PlaylistContent? get() = (state.content as? LoadState.Loaded)?.data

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

    private fun onRealtimeEvent(event: RealtimeEvent) {
        val id: String = subscribedSpaceId ?: return
        when (event) {
            is RealtimeEvent.Subscribed -> {
                if (event.spaceId != id) return
                if (loadJob?.isActive == true) versionDuringLoad = event.version
                else if (event.version > (content?.version ?: 0)) load(id)
            }
            is RealtimeEvent.PlaylistUpdated -> {
                if (event.spaceId == id) onVersioned(id, event.playlist.version) { it.withNewer(event.playlist) }
            }
            is RealtimeEvent.SpaceUpdated -> {
                if (event.space.id == id) onVersioned(id, event.version) { it.withNewer(event.space) }
            }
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
                if (event.serverError.code == "SPACE_NOT_FOUND") showAccessLost()
                else if (BuildConfig.DEBUG) Log.w(TAG, "Realtime error ${event.serverError.code}")
            }
            RealtimeEvent.Reconnected -> load(id)
        }
    }

    // Every message is a full snapshot, so it is applied even after a gap. The gap still means
    // that the other half (space or tracks) may have changed without us: reload both.
    private fun onVersioned(spaceId: String, version: Int, update: (PlaylistContent) -> PlaylistContent) {
        val known: PlaylistContent = content ?: return
        show(update(known))
        if (version > known.version + 1 && loadJob?.isActive != true) load(spaceId)
    }

    private fun show(newContent: PlaylistContent) {
        state = state.copy(content = LoadState.Loaded(newContent))
        audioPlayer.updateQueue(newContent.space.id, newContent.items.map { it.track })
        loadUsernames(newContent)
    }

    private fun showAccessLost() {
        loadJob?.cancel()
        unsubscribe()
        state = PlaylistState(content = LoadState.Failed(AuthError.SpaceNotFound), currentUserId = currentUserId)
        requestedUserIds.clear()
    }

    fun loadIfNeeded(spaceId: String) {
        if (loadJob == null) load(spaceId)
    }

    // Keeps the current list on screen while it reloads: only the first load shows the loader.
    fun load(spaceId: String) {
        loadJob?.cancel()
        versionDuringLoad = 0
        if (content == null) state = state.copy(content = LoadState.Loading)
        loadJob = viewModelScope.launch {
            val spaceCall = async { spacesRepository.getSpace(spaceId) }
            val playlistCall = async { playlistRepository.getPlaylist(spaceId) }
            val space = spaceCall.await()
            val playlist = playlistCall.await()
            if (space !is AuthResult.Success || playlist !is AuthResult.Success) {
                val error: AuthError = (space as? AuthResult.Failure ?: playlist as AuthResult.Failure).error
                if (error == AuthError.SpaceNotFound) showAccessLost()
                else state = state.copy(content = LoadState.Failed(error))
                return@launch
            }
            // A live update may have been applied while the two requests were running
            val loaded: PlaylistContent = content?.withNewer(space.data)?.withNewer(playlist.data)
                ?: PlaylistContent(space.data, playlist.data)
            show(loaded)
            if (subscribedSpaceId == null) {
                subscribedSpaceId = spaceId
                realtimeClient.subscribe(spaceId)
            }
            if (loaded.version < versionDuringLoad) load(spaceId)
        }
    }

    // The API only gives the id of the contributors
    private fun loadUsernames(newContent: PlaylistContent) {
        val owner = newContent.space.owner
        state = state.copy(usernames = state.usernames + (owner.id to owner.username))
        val missing: Set<String> = newContent.items.mapNotNull { it.addedBy }.toSet() -
            state.usernames.keys - requestedUserIds - setOfNotNull(currentUserId)
        for (userId: String in missing) {
            requestedUserIds += userId
            viewModelScope.launch {
                when (val res = profileRepository.getProfile(userId)) {
                    is AuthResult.Success ->
                        state = state.copy(usernames = state.usernames + (userId to res.data.username))
                    // Asked again with the next update of the playlist
                    is AuthResult.Failure -> requestedUserIds -= userId
                }
            }
        }
    }

    fun addTrack(track: Track) {
        val current: PlaylistContent = content ?: return
        if (!current.canEdit || track.id in state.addingTrackIds) return
        if (current.items.any { it.track.id == track.id }) return
        state = state.copy(addingTrackIds = state.addingTrackIds + track.id)
        viewModelScope.launch {
            val res = playlistRepository.addTrack(current.space.id, track.id, current.playlist.version)
            state = state.copy(addingTrackIds = state.addingTrackIds - track.id)
            onEdited(current.space.id, res)
        }
    }

    fun removeTrack(item: PlaylistItem) {
        val current: PlaylistContent = content ?: return
        if (!current.canEdit || item.id in state.removingEntryIds) return
        state = state.copy(removingEntryIds = state.removingEntryIds + item.id)
        viewModelScope.launch {
            val res = playlistRepository.removeTrack(current.space.id, item.id, current.playlist.version)
            state = state.copy(removingEntryIds = state.removingEntryIds - item.id)
            onEdited(current.space.id, res)
        }
    }

    // One move at a time: the list shows the dropped place until the server gives the real order.
    fun moveTrack(move: PlaylistMove) {
        val current: PlaylistContent = content ?: return
        if (!current.canEdit || state.pendingMove != null) return
        val ids: Set<String> = current.items.map { it.id }.toSet()
        if (move.entryId !in ids || (move.afterId != null && move.afterId !in ids)) {
            // Removed by someone else during the drag
            state = state.copy(notice = AuthError.PlaylistConflict(current.playlist))
            return
        }
        if (current.items.withMove(move) == current.items) return
        state = state.copy(pendingMove = move)
        viewModelScope.launch {
            val res = playlistRepository.moveTrack(current.space.id, move)
            state = state.copy(pendingMove = null)
            onEdited(current.space.id, res)
        }
    }

    private fun onEdited(spaceId: String, res: AuthResult<Playlist>) {
        when (res) {
            is AuthResult.Success -> content?.let { show(it.withNewer(res.data)) }
            is AuthResult.Failure -> when (val error = res.error) {
                is AuthError.PlaylistConflict -> onConflict(error.current, error)
                is AuthError.TrackAlreadyInPlaylist -> onConflict(error.current, error)
                AuthError.SpaceNotFound -> showAccessLost()
                AuthError.SpaceActionForbidden -> {
                    state = state.copy(notice = error)
                    load(spaceId)
                }
                else -> state = state.copy(notice = error)
            }
        }
    }

    private fun onConflict(current: Playlist, error: AuthError) {
        content?.let { show(it.withNewer(current)) }
        state = state.copy(notice = error)
    }

    fun onNoticeShown() {
        state = state.copy(notice = null)
    }

    fun play(item: PlaylistItem) {
        val current: PlaylistContent = content ?: return
        audioPlayer.playFrom(current.space.id, current.items.map { it.track }, item.track)
    }

    fun playAll() {
        content?.items?.firstOrNull()?.let { play(it) }
    }

    companion object {
        private const val TAG: String = "PlaylistVM"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                PlaylistViewModel(
                    app.playlistRepository,
                    app.spacesRepository,
                    app.profileRepository,
                    app.realtimeClient,
                    app.audioPlayer,
                    app.sessionManager.currentUser.value?.id,
                )
            }
        }
    }
}
