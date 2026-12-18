package com.example.musicroom.core.player

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.musicroom.feature.auth.data.AuthResult
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.data.TracksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioPlayer(
    context: Context,
    private val tracksRepository: TracksRepository,
) {
    var state: PlayerState by mutableStateOf(PlayerState.Idle)
        private set

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()

    // With CoroutineScope we create our own scope for exoPlayer, we want it to last as long as the
    //processus is on (we can change screen with the music still on)
    // , so we will call it from the main one (Dispatcher.Main)
    // - SupervisorJob() : if one of the coroutine fail, it doesn't cancel the others (doesnt kill the scope)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var loadJob: Job? = null        // ask the ongoing stream
    private var progressJob: Job? = null    // for the position in the stream
    private var resumeAt: Long = 0          // where to restart at after an error (read only by retry)

    // "object : Player.Listener { ... }" create an anonymous object that implements a listener
    // ExoPlayer will call the methods when it changes state.
    private val listener = object : Player.Listener {

        override fun onIsPlayingChanged(playingNow: Boolean) {
            val current = state
            if (current !is PlayerState.Playing) return
            state =
                    current.copy(position = exoPlayer.currentPosition, isPlaying = playingNow)
            if (playingNow) startProgressLoop() else progressJob?.cancel()
        }

        override fun onPlayerError(error: PlaybackException) {
            val current = state
            if (current !is PlayerState.Playing) return
            resumeAt = exoPlayer.currentPosition
            progressJob?.cancel()
           state = PlayerState.Failed(track = current.track, error = PlayerError.ExoPlayerError)
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    // startAt : where to start, in ms. 0 (the default) for a new track; retry() passes resumeAt
    // so that a playback error does not make the NEXT track start in the middle.
    fun play(track: Track, startAt: Long = 0) {
        loadJob?.cancel()
        exoPlayer.stop()                    // stop the previous music
        progressJob?.cancel()
        resumeAt = startAt                  // if the API refuses the link, retry() will start here again
        state = PlayerState.Loading(track)

        loadJob = scope.launch {
            when (val res = tracksRepository.getStream(track.id)) {
                is AuthResult.Success -> {
                    exoPlayer.setMediaItem(MediaItem.fromUri(res.data.url))
                    exoPlayer.seekTo(startAt)
                    exoPlayer.prepare()     // dl the beginning of the music file
                    exoPlayer.play()
                    state = PlayerState.Playing(track = track, position = exoPlayer.currentPosition, isPlaying = false)
                }
                is AuthResult.Failure -> {
                    state = PlayerState.Failed(track = track, error = PlayerError.ApiError(res.error))
                }
            }
        }
    }

    fun togglePlayPause() {
        if (state !is PlayerState.Playing) return
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) exoPlayer.seekTo(0)
            exoPlayer.play()
        }

    }

    fun seekTo(positionMs: Long) {
        val current = state
        if (current !is PlayerState.Playing) return
        exoPlayer.seekTo(positionMs)
       state = current.copy(position = exoPlayer.currentPosition)
    }

    fun retry() {
        val current = state
        if (current is PlayerState.Failed) {
            play(current.track, resumeAt)

        }
    }

    fun stop() {
        loadJob?.cancel()
        progressJob?.cancel()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        resumeAt = 0
        state = PlayerState.Idle
    }


    // exoPlayer doesn't tell when the pos is going on, si we have to read it ourselves. IsActive = false
    // when progressJob is canceled (paused, error, stop) so the loop stops.
    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val current = state
                if (current is PlayerState.Playing) {
                    state = current.copy(position = exoPlayer.currentPosition)
                }
                delay(500)
            }
        }
    }
}