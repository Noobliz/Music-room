package com.example.musicroom.feature.tracks.data


import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query


interface TracksApiService {

    @GET("tracks")
    suspend fun getTracks(@Query("q") q: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): Response<TrackPage>

    @GET("tracks/{id}/stream")
    suspend fun getStream(@Path("id") id: String): Response<TrackStream>
}