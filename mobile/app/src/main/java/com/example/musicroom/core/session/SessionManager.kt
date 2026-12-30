package com.example.musicroom.core.session

import com.example.musicroom.core.storage.SessionStorage
import com.example.musicroom.feature.auth.data.AuthResponse
import com.example.musicroom.feature.auth.data.AuthUser
import com.example.musicroom.feature.auth.data.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionManager(
    private val storage: SessionStorage
) {
    private val _currentUser: MutableStateFlow<AuthUser?> = MutableStateFlow(
        if (storage.read() != null) storage.readUser() else null
    )
    val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    // Local request tag. It survives token rotation, but never a new login.
    internal class SessionKey
    private var key = SessionKey()

    @Synchronized
    internal fun credentials(): Pair<SessionKey, Session>? = storage.read()?.let { key to it }

    @Synchronized
    fun updateUser(user: AuthUser) {
        if (user.id != _currentUser.value?.id) return
        storage.saveUser(user)
        _currentUser.value = user
    }

    @Synchronized
    fun onAuthenticated(response: AuthResponse) {
        key = SessionKey()
        save(response)
    }

    @Synchronized
    internal fun refreshIfCurrent(expected: SessionKey, response: AuthResponse): Boolean {
        if (key !== expected || response.user.id != _currentUser.value?.id) return false
        save(response)
        return true
    }

    private fun save(response: AuthResponse) {
        storage.save(response.session)
        storage.saveUser(response.user)
        _currentUser.value = response.user
    }

    @Synchronized
    internal fun clearIfCurrent(expected: SessionKey) {
        if (key === expected) clear()
    }

    @Synchronized
    fun clear() {
        key = SessionKey()
        storage.clear()
        _currentUser.value = null
    }
}
