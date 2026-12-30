package com.example.musicroom

import com.example.musicroom.core.network.AuthInterceptor
import com.example.musicroom.core.network.TokenAuthenticator
import com.example.musicroom.core.session.SessionManager
import com.example.musicroom.core.storage.SessionStorage
import com.example.musicroom.feature.auth.data.AuthApiService
import com.example.musicroom.feature.auth.data.AuthResponse
import com.example.musicroom.feature.auth.data.AuthUser
import com.example.musicroom.feature.auth.data.Session
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionRetryTest {
    private val first = account("first")
    private val second = account("second")
    private var stored: Session? = null
    private val storage = mockk<SessionStorage>(relaxUnitFun = true) {
        every { read() } answers { stored }
        every { save(any()) } answers { stored = firstArg() }
        every { clear() } answers { stored = null }
    }
    private val sessions = SessionManager(storage)
    private val api = mockk<AuthApiService>()
    private val authenticator = TokenAuthenticator(sessions, api)

    @Test
    fun lateUnauthorizedResponseIsNeverRetriedOnTheNextAccount() {
        sessions.onAuthenticated(first)
        unauthorized().use { response ->
            sessions.clear()
            sessions.onAuthenticated(second)
            assertNull(authenticator.authenticate(null, response))
        }
    }

    @Test
    fun lateRefreshCannotRestoreThePreviousSession() {
        sessions.onAuthenticated(first)
        val refreshed = first.copy(session = first.session.copy(accessToken = "renewed"))
        every { api.refreshBlocking(any()).execute() } answers {
            sessions.clear()
            sessions.onAuthenticated(second)
            retrofit2.Response.success(refreshed)
        }
        unauthorized().use { response -> assertNull(authenticator.authenticate(null, response)) }
        assertEquals(second.user, sessions.currentUser.value)
        assertEquals(second.session, stored)
    }

    @Test
    fun rejectedRefreshFromBeforeLoginCannotClearANewSessionForTheSameUser() {
        sessions.onAuthenticated(first)
        val loggedInAgain = first.copy(session = first.session.copy(accessToken = "next-login"))
        every { api.refreshBlocking(any()).execute() } answers {
            sessions.clear()
            sessions.onAuthenticated(loggedInAgain)
            retrofit2.Response.error(401, "".toResponseBody())
        }
        unauthorized().use { response -> assertNull(authenticator.authenticate(null, response)) }
        assertEquals(loggedInAgain.session, stored)
    }

    @Test
    fun temporaryRefreshErrorDoesNotLogOutTheUser() {
        sessions.onAuthenticated(first)
        every { api.refreshBlocking(any()).execute() } returns retrofit2.Response.error(429, "".toResponseBody())
        unauthorized().use { response -> assertNull(authenticator.authenticate(null, response)) }
        assertEquals(first.session, stored)
    }

    @Test
    fun requestsFromTheSameSessionShareTheRefreshedToken() {
        sessions.onAuthenticated(first)
        val refreshed = first.copy(session = first.session.copy(accessToken = "renewed"))
        every { api.refreshBlocking(any()).execute() } returns retrofit2.Response.success(refreshed)
        unauthorized().use { response ->
            repeat(2) {
                assertEquals("Bearer renewed", authenticator.authenticate(null, response)?.header("Authorization"))
            }
            verify(exactly = 1) { api.refreshBlocking(any()) }
        }
    }

    private fun unauthorized(): Response {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(sessions))
            .addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(401).message("Expired").body("".toResponseBody()).build()
            }
            .build()
        return client.newCall(Request.Builder().url("https://example.test/spaces/1").delete().build()).execute()
    }

    private fun account(id: String) = AuthResponse(
        AuthUser(id, "$id@example.test", id),
        Session("access-$id", "refresh-$id", "bearer", 60, 120),
    )
}
