package com.example.musicroom.feature.playlist.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface PlaylistApiService {

    @GET("spaces/{id}/playlist")
    suspend fun getPlaylist(@Path("id") spaceId: String): Response<Playlist>

    @POST("spaces/{id}/playlist/tracks")
    suspend fun addTrack(
        @Path("id") spaceId: String,
        @Body body: AddTrackRequest,
    ): Response<Playlist>

    @POST("spaces/{id}/playlist/tracks/{entryId}/move")
    suspend fun moveTrack(
        @Path("id") spaceId: String,
        @Path("entryId") entryId: String,
        @Body body: MoveTrackRequest,
    ): Response<Playlist>

    @DELETE("spaces/{id}/playlist/tracks/{entryId}")
    suspend fun removeTrack(
        @Path("id") spaceId: String,
        @Path("entryId") entryId: String,
        @Query("version") version: Int,
    ): Response<Playlist>
}
