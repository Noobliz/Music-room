package com.example.musicroom.feature.settings.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.core.storage.ServerConfig
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY

class ServerSettingsViewModel(
    private val serverConfig: ServerConfig
) : ViewModel() {
    var currentUrl: String by mutableStateOf(serverConfig.baseUrl.toString())
        private set

    //    true si la derniere adresse saisie etait invalide
    var isInvalid: Boolean by mutableStateOf(false)
        private set

    fun save(input: String): Boolean {
        val saved: Boolean = serverConfig.save(input)

        isInvalid = !saved
        if (saved) currentUrl = serverConfig.baseUrl.toString()
        return saved
    }

    fun reset() {
        serverConfig.reset()
        isInvalid = false
        currentUrl = serverConfig.baseUrl.toString()
    }

    fun clearError() {
        isInvalid = false
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                ServerSettingsViewModel(app.serverConfig)
            }
        }
    }


}