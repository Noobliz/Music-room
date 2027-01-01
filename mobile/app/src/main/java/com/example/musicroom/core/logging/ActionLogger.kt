package com.example.musicroom.core.logging

import com.example.musicroom.core.player.PlayerState
import com.example.musicroom.core.session.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.IOException

class ActionLogger(
    private val api: LogsApiService,
    private val sessionManager: SessionManager,
) {
    private class Pending(val userId: String, val action: LocalAction)

    private val queue: Channel<Pending> =
        Channel(capacity = 50, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (pending in queue) {
                if (pending.userId != currentUserId()) continue
                try {
                    api.send(pending.action)
                } catch (_: IOException) {
                }
            }
        }
    }

    fun openScreen(screen: String) = log(LocalAction(LocalActionType.OPEN_SCREEN, screen = screen))

    fun playback(type: LocalActionType, state: PlayerState) {
        val trackId: String? = when (state) {
            is PlayerState.Loading -> state.track.id
            is PlayerState.Playing -> state.track.id
            is PlayerState.Failed -> state.track.id
            PlayerState.Idle -> null
        }
        log(LocalAction(type, trackId = trackId))
    }

    private fun log(action: LocalAction) {
        currentUserId()?.let { queue.trySend(Pending(it, action)) }
    }

    private fun currentUserId(): String? = sessionManager.currentUser.value?.id
}
