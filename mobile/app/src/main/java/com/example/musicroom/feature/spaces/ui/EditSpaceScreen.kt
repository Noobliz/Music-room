package com.example.musicroom.feature.spaces.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.ui.theme.MusicroomTheme

@Composable
fun EditSpaceScreen(
    state: EditSpaceState?,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onVisibilityChange: (SpaceVisibility) -> Unit,
    onAccessModeChange: (SpaceAccessMode) -> Unit,
    onSubmitClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(title = "Modifier l'espace", onBackClick = onBackClick)

        if (state == null) {
            CenteredLoader()
            return@Column
        }
        val error: AuthError? = state.error
        val serverNameError: String? = error.nameMessage()
        if (error != null && serverNameError == null) {
            ErrorBanner(message = error.toMessage())
        }

        // An event limited to a place and a time slot can keep that mode, or leave it
        val hadVoteZone: Boolean = state.initial.accessMode == SpaceAccessMode.LOCATION_TIME
        SpaceFormFields(
            name = state.name,
            nameError = state.nameError ?: serverNameError,
            description = state.description,
            visibility = state.visibility,
            accessMode = state.accessMode,
            accessModes = if (hadVoteZone) SpaceAccessMode.entries else BASIC_ACCESS_MODES,
            onNameChange = onNameChange,
            onDescriptionChange = onDescriptionChange,
            onVisibilityChange = onVisibilityChange,
            onAccessModeChange = onAccessModeChange,
        )
        if (hadVoteZone && state.accessMode != SpaceAccessMode.LOCATION_TIME) {
            HintText("Le lieu et l'horaire enregistrés seront supprimés.")
        }

        PrimaryButton(
            text = "Enregistrer",
            onClick = onSubmitClick,
            enabled = state.hasChanges,
            loading = state.submitting,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EditSpacePreview() {
    MusicroomTheme {
        EditSpaceScreen(
            state = EditSpaceState(
                initial = previewSpace("1", "Soirée chill", SpaceRole.OWNER),
                accessMode = SpaceAccessMode.INVITED_ONLY,
            ),
            onNameChange = {}, onDescriptionChange = {}, onVisibilityChange = {},
            onAccessModeChange = {}, onSubmitClick = {}, onBackClick = {},
        )
    }
}
