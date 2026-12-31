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
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.ui.theme.MusicroomTheme

@Composable
fun CreateSpaceScreen(
    state: CreateSpaceState,
    onKindChange: (SpaceKind) -> Unit,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onVisibilityChange: (SpaceVisibility) -> Unit,
    onAccessModeChange: (SpaceAccessMode) -> Unit,
    onSubmitClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val error: AuthError? = state.error
    val serverNameError: String? = error.nameMessage()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(title = "Nouvel espace", onBackClick = onBackClick)

        if (error != null && serverNameError == null) {
            ErrorBanner(message = error.toMessage())
        }

        ChoiceRow(
            label = "Type",
            options = SpaceKind.entries,
            selected = state.kind,
            optionLabel = { it.label() },
            onSelect = onKindChange,
        )
        SpaceFormFields(
            name = state.name,
            nameError = state.nameError ?: serverNameError,
            description = state.description,
            visibility = state.visibility,
            accessMode = state.accessMode,
            accessModes = BASIC_ACCESS_MODES,
            onNameChange = onNameChange,
            onDescriptionChange = onDescriptionChange,
            onVisibilityChange = onVisibilityChange,
            onAccessModeChange = onAccessModeChange,
        )

        PrimaryButton(text = "Créer", onClick = onSubmitClick, loading = state.submitting)
    }
}

@Preview(showBackground = true)
@Composable
private fun CreateSpacePreview() {
    MusicroomTheme {
        CreateSpaceScreen(
            state = CreateSpaceState(name = "Soirée chill", visibility = SpaceVisibility.PRIVATE),
            onKindChange = {}, onNameChange = {}, onDescriptionChange = {}, onVisibilityChange = {},
            onAccessModeChange = {}, onSubmitClick = {}, onBackClick = {},
        )
    }
}
