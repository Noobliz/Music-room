package com.example.musicroom.feature.playlist.data

import com.example.musicroom.core.network.decodeApiError
import com.example.musicroom.core.network.safeApiCall
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.data.AuthResult
import kotlinx.serialization.json.Json
import retrofit2.Response

class PlaylistRepository(
    private val api: PlaylistApiService,
    private val json: Json,
) {
    suspend fun getPlaylist(spaceId: String): AuthResult<Playlist> =
        safeApiCall(json) { api.getPlaylist(spaceId) }

    suspend fun addTrack(spaceId: String, trackId: String, version: Int): AuthResult<Playlist> =
        edit { api.addTrack(spaceId, AddTrackRequest(trackId, version)) }

    suspend fun moveTrack(spaceId: String, move: PlaylistMove): AuthResult<Playlist> =
        edit { api.moveTrack(spaceId, move.entryId, MoveTrackRequest(move.afterId, move.version)) }

    suspend fun removeTrack(spaceId: String, entryId: String, version: Int): AuthResult<Playlist> =
        edit { api.removeTrack(spaceId, entryId, version) }

    private suspend fun edit(call: suspend () -> Response<Playlist>): AuthResult<Playlist> =
        safeApiCall(json, decodeError = ::decodeEditError, call = call)

    private fun decodeEditError(raw: String, httpCode: Int): AuthError {
        if (httpCode != 409) return decodeApiError(json, raw, httpCode)
        val conflict: PlaylistConflictResponse = json.decodeFromString<PlaylistConflictResponse>(raw)
        return if (conflict.error.code == "TRACK_ALREADY_IN_PLAYLIST") {
            AuthError.TrackAlreadyInPlaylist(conflict.playlist)
        } else {
            AuthError.PlaylistConflict(conflict.playlist)
        }
    }
}
