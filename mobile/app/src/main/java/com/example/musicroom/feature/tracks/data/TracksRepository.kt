package com.example.musicroom.feature.tracks.data

import com.example.musicroom.core.network.safeApiCall
import com.example.musicroom.feature.auth.data.AuthResult
import kotlinx.serialization.json.Json

class TracksRepository(
    private val api: TracksApiService,
    private val json: Json
) {

    suspend fun getTracks(q: String?, limit: Int, offset: Int): AuthResult<TrackPage> =
        safeApiCall(json) { api.getTracks(q, limit, offset) }

    suspend fun getStream(id: String): AuthResult<TrackStream> =
        safeApiCall(json) { api.getStream(id) }
}