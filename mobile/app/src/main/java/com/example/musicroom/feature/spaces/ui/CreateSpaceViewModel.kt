package com.example.musicroom.feature.spaces.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.musicroom.MusicRoomApp
import com.example.musicroom.feature.auth.data.AuthResult
import com.example.musicroom.feature.spaces.data.CreateSpaceRequest
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.feature.spaces.data.SpacesRepository
import kotlinx.coroutines.launch

class CreateSpaceViewModel(
    private val repository: SpacesRepository,
) : ViewModel() {
    var state: CreateSpaceState by mutableStateOf(CreateSpaceState())
        private set

    fun onKindChange(kind: SpaceKind) {
        state = state.copy(kind = kind)
    }

    fun onNameChange(value: String) {
        state = state.copy(name = value.take(SPACE_NAME_MAX_LENGTH), nameError = null)
    }

    fun onDescriptionChange(value: String) {
        state = state.copy(description = value.take(SPACE_DESCRIPTION_MAX_LENGTH))
    }

    fun onVisibilityChange(visibility: SpaceVisibility) {
        state = state.copy(visibility = visibility)
    }

    fun onAccessModeChange(accessMode: SpaceAccessMode) {
        state = state.copy(accessMode = accessMode)
    }

    fun submit() {
        if (state.submitting || state.created != null) return
        val name: String = state.name.trim()
        if (name.isEmpty()) {
            state = state.copy(nameError = "Le nom est obligatoire.")
            return
        }
        val request = CreateSpaceRequest(
            kind = state.kind,
            name = name,
            visibility = state.visibility,
            accessMode = state.accessMode,
            description = state.description.trim().ifBlank { null },
        )
        state = state.copy(submitting = true, error = null)
        viewModelScope.launch {
            state = when (val res = repository.createSpace(request)) {
                is AuthResult.Success -> state.copy(submitting = false, created = res.data)
                is AuthResult.Failure -> state.copy(submitting = false, error = res.error)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                CreateSpaceViewModel(app.spacesRepository)
            }
        }
    }
}
