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
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.feature.spaces.data.SpacesRepository
import kotlinx.coroutines.launch

class EditSpaceViewModel(
    private val repository: SpacesRepository,
) : ViewModel() {
    // null until the space is known
    var state: EditSpaceState? by mutableStateOf(null)
        private set

    // Later updates of the space do not touch what the user is typing
    fun startIfNeeded(space: Space) {
        if (state == null) state = EditSpaceState(initial = space)
    }

    fun onNameChange(value: String) {
        state = state?.copy(name = value.take(SPACE_NAME_MAX_LENGTH), nameError = null, error = null)
    }

    fun onDescriptionChange(value: String) {
        state = state?.copy(description = value.take(SPACE_DESCRIPTION_MAX_LENGTH), error = null)
    }

    fun onVisibilityChange(visibility: SpaceVisibility) {
        state = state?.copy(visibility = visibility, error = null)
    }

    fun onAccessModeChange(accessMode: SpaceAccessMode) {
        state = state?.copy(accessMode = accessMode, error = null)
    }

    fun submit() {
        val form: EditSpaceState = state ?: return
        if (form.submitting || form.saved != null || !form.hasChanges) return
        if (form.name.isBlank()) {
            state = form.copy(nameError = "Le nom est obligatoire.")
            return
        }
        state = form.copy(submitting = true, error = null)
        viewModelScope.launch {
            val res: AuthResult<Space> = repository.updateSpace(form.initial.id, form.changes)
            state = when (res) {
                is AuthResult.Success -> state?.copy(submitting = false, saved = res.data)
                is AuthResult.Failure -> state?.copy(submitting = false, error = res.error)
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app: MusicRoomApp = this[APPLICATION_KEY] as MusicRoomApp
                EditSpaceViewModel(app.spacesRepository)
            }
        }
    }
}
