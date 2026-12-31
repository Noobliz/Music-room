package com.example.musicroom.feature.spaces.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.AppTextField
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceVisibility

// LOCATION_TIME needs a place and a time slot, which have no form yet
val BASIC_ACCESS_MODES: List<SpaceAccessMode> = listOf(SpaceAccessMode.EVERYONE, SpaceAccessMode.INVITED_ONLY)

fun AuthError?.nameMessage(): String? =
    (this as? AuthError.Validation)?.fields?.firstOrNull { it.field == "name" }?.message

// Fields shared by the create and edit forms
@Composable
fun SpaceFormFields(
    name: String,
    nameError: String?,
    description: String,
    visibility: SpaceVisibility,
    accessMode: SpaceAccessMode,
    accessModes: List<SpaceAccessMode>,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onVisibilityChange: (SpaceVisibility) -> Unit,
    onAccessModeChange: (SpaceAccessMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppTextField(
            value = name,
            onValueChange = onNameChange,
            label = "Nom",
            errorMessage = nameError,
        )
        OutlinedTextField(
            value = description,
            onValueChange = onDescriptionChange,
            label = { Text("Description (facultative)") },
            supportingText = { Text("${description.length} / $SPACE_DESCRIPTION_MAX_LENGTH") },
            minLines = 3,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow(
            label = "Visibilité",
            options = SpaceVisibility.entries,
            selected = visibility,
            optionLabel = { it.label() },
            onSelect = onVisibilityChange,
        )
        HintText(
            if (visibility == SpaceVisibility.PUBLIC) "Tout le monde peut trouver et ouvrir l'espace."
            else "Seuls vous et les personnes invitées le voient."
        )
        ChoiceRow(
            label = "Qui peut participer",
            options = accessModes,
            selected = accessMode,
            optionLabel = { it.label() },
            onSelect = onAccessModeChange,
        )
        HintText(accessHint(visibility, accessMode))
    }
}

private fun accessHint(visibility: SpaceVisibility, accessMode: SpaceAccessMode): String =
    when {
        accessMode == SpaceAccessMode.LOCATION_TIME -> "Il faut être sur place, pendant l'horaire prévu."
        // Everyone who can open a private space is invited, whatever the mode
        visibility == SpaceVisibility.PRIVATE -> "Vous et les personnes invitées pouvez participer."
        accessMode == SpaceAccessMode.EVERYONE -> "Toute personne qui ouvre l'espace peut participer."
        else -> "Les autres peuvent ouvrir l'espace, sans participer."
    }

@Composable
internal fun <T> ChoiceRow(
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
