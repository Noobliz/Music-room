package com.example.musicroom.feature.playlist.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage

// Short message that goes away on its own: the list behind it is already up to date.
@Composable
internal fun NoticeSnackbar(notice: AuthError?, onShown: () -> Unit, modifier: Modifier = Modifier) {
    val hostState: SnackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        hostState.showSnackbar(notice.toMessage())
        onShown()
    }
    SnackbarHost(hostState = hostState, modifier = modifier)
}
