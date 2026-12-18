package com.example.musicroom.feature.spaces.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.AppTextField
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.ui.theme.MusicroomTheme

private val ACCESS_MODES: List<SpaceAccessMode> = listOf(SpaceAccessMode.EVERYONE, SpaceAccessMode.INVITED_ONLY)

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
    val serverNameError: String? =
        (error as? AuthError.Validation)?.fields?.firstOrNull { it.field == "name" }?.message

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
        AppTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = "Nom",
            errorMessage = state.nameError ?: serverNameError,
        )
        OutlinedTextField(
            value = state.description,
            onValueChange = onDescriptionChange,
            label = { Text("Description (facultative)") },
            supportingText = { Text("${state.description.length} / $SPACE_DESCRIPTION_MAX_LENGTH") },
            minLines = 3,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow(
            label = "Visibilité",
            options = SpaceVisibility.entries,
            selected = state.visibility,
            optionLabel = { it.label() },
            onSelect = onVisibilityChange,
        )
        HintText(
            if (state.visibility == SpaceVisibility.PUBLIC) "Tout le monde peut trouver et ouvrir l'espace."
            else "Seuls vous et les personnes invitées le voient."
        )
        ChoiceRow(
            label = "Qui peut participer",
            options = ACCESS_MODES,
            selected = state.accessMode,
            optionLabel = { it.label() },
            onSelect = onAccessModeChange,
        )

        PrimaryButton(text = "Créer", onClick = onSubmitClick, loading = state.submitting)
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option: T ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(optionLabel(option)) },
                )
            }
        }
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
