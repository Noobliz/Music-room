package com.example.musicroom.core.player

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.media3.common.AudioAttributes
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

    private val exoPlayer: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .build()

    // Playback continues across screens; logout explicitly calls stop().
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var loadJob: Job? = null
    private var progressJob: Job? = null
    private var resumeAt: Long = 0
    private var queue: PlaybackQueue? = null

    private val listener = object : Player.Listener {

        override fun onIsPlayingChanged(playingNow: Boolean) {
            val current = state
            if (current !is PlayerState.Playing) return
            state = current.copy(position = exoPlayer.currentPosition, isPlaying = playingNow)
            if (playingNow) startProgressLoop() else progressJob?.cancel()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED || state !is PlayerState.Playing) return
            val following: PlaybackQueue = queue?.next() ?: return
            queue = following
            start(following.current)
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

    // A single track: nothing follows it
    fun play(track: Track) {
        queue = null
        start(track)
    }

    // The tracks of a playlist, starting from `track`. sourceId identifies it for updateQueue().
    fun playFrom(sourceId: String, tracks: List<Track>, track: Track) {
        queue = PlaybackQueue(sourceId, tracks, track)
        start(track)
    }

    // The playlist changed while it is played: the current track goes on, what follows is updated
    fun updateQueue(sourceId: String, tracks: List<Track>) {
        val current: PlaybackQueue = queue ?: return
        if (current.sourceId == sourceId) queue = current.withTracks(tracks)
    }

    // startAt : where to start, in ms. 0 (the default) for a new track; retry() passes resumeAt
    // so that a playback error does not make the NEXT track start in the middle.
    private fun start(track: Track, startAt: Long = 0) {
        if ((state as? PlayerState.Loading)?.track?.id == track.id) return
        loadJob?.cancel()
        exoPlayer.stop()
        progressJob?.cancel()
        resumeAt = startAt                  // if the API refuses the link, retry() will start here again
        state = PlayerState.Loading(track)

        loadJob = scope.launch {
            when (val res = tracksRepository.getStream(track.id)) {
                is AuthResult.Success -> {
                    exoPlayer.setMediaItem(MediaItem.fromUri(res.data.url))
                    exoPlayer.seekTo(startAt)
                    exoPlayer.prepare()
                    exoPlayer.play()
                    state = PlayerState.Playing(track, exoPlayer.currentPosition, exoPlayer.isPlaying)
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
        state = current.copy(position = exoPlayer.currentPosition, isPlaying = exoPlayer.isPlaying)
    }

    fun retry() {
        val current = state
        if (current is PlayerState.Failed) start(current.track, resumeAt)
    }

    fun stop() {
        loadJob?.cancel()
        progressJob?.cancel()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        resumeAt = 0
        queue = null
        state = PlayerState.Idle
    }

    // ExoPlayer reports state changes but does not emit periodic progress events.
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
