package com.example.musicroom.feature.settings.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.example.musicroom.core.ui.AppTextField

// Fenêtre pour changer l'adresse du back-end (exigence du sujet : configurable pour les tests)
@Composable
fun ServerAddressDialog(
    currentUrl: String,
    isInvalid: Boolean,
    onSave: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var input: String by rememberSaveable { mutableStateOf(currentUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adresse du serveur") },
        text = {
            AppTextField(
                value = input,
                onValueChange = { input = it },
                label = "ex. http://192.168.1.20:3000/",
                errorMessage = if (isInvalid) "Adresse invalide (http:// ou https:// attendu)" else null,
                keyboardType = KeyboardType.Uri,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(input) }) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("Par défaut") }
                TextButton(onClick = onDismiss) { Text("Annuler") }
            }
        },
    )
}
