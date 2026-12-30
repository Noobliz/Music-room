package com.example.musicroom.core.network

import com.example.musicroom.core.session.SessionManager
import com.example.musicroom.core.session.SessionManager.SessionKey
import com.example.musicroom.feature.auth.data.AuthApiService
import com.example.musicroom.feature.auth.data.AuthResponse
import com.example.musicroom.feature.auth.data.RefreshRequest
import kotlinx.serialization.SerializationException
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import retrofit2.Response as RetrofitResponse

class TokenAuthenticator(
    private val sessionManager: SessionManager,
    private val authApi: AuthApiService,
) : Authenticator {
    private val lock: Any = Any()
    private val transientErrors = setOf(408, 429)

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null

        // Serialize refreshes, but never replay another session's request.
        synchronized(lock) {
            val (key, session) = sessionManager.credentials() ?: return null
            if (response.request.tag(SessionKey::class.java) !== key) return null
            if (response.request.header("Authorization") != "Bearer ${session.accessToken}") {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer ${session.accessToken}")
                    .build()
            }
            try {
                val refreshResponse: RetrofitResponse<AuthResponse> =
                    authApi.refreshBlocking(RefreshRequest(session.refreshToken)).execute()
                val body: AuthResponse? = refreshResponse.body()
                if (refreshResponse.isSuccessful && body != null) {
                    if (!sessionManager.refreshIfCurrent(key, body)) return null
                    return response.request.newBuilder()
                        .header("Authorization", "Bearer ${body.session.accessToken}")
                        .build()
                }
                if (refreshResponse.code() in 400..499 && refreshResponse.code() !in transientErrors) {
                    sessionManager.clearIfCurrent(key)
                }
                return null
            } catch (_: IOException) {
                return null
            } catch (_: SerializationException) {
                return null
            }
        }
    }
}

