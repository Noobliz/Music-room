package com.example.musicroom.core.logging

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface LogsApiService {

    @POST("logs/actions")
    suspend fun send(@Body action: LocalAction): Response<Unit>
}
