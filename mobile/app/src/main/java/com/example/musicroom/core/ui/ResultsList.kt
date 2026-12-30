package com.example.musicroom.core.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp

// A fast retry can replace its button with a clickable row before the second tap.
internal class ResultClicks(private val doubleTapMillis: Long) {
    private var blockedUntil = 0L
    private var lastId: String? = null

    fun run(id: String? = null, action: () -> Unit) {
        val now = SystemClock.elapsedRealtime()
        if (now < blockedUntil && (lastId == null || lastId == id)) return
        lastId = id
        blockedUntil = now + doubleTapMillis
        action()
    }
}

@Composable
internal fun rememberResultClicks(): ResultClicks {
    val timeout = LocalViewConfiguration.current.doubleTapTimeoutMillis
    return remember(timeout) { ResultClicks(timeout) }
}

// Keep searches independent of row taps, even when the response arrives between taps.
@Composable
internal fun guardedSearchClick(query: String, onSearch: () -> Unit): () -> Unit {
    val clicks = rememberResultClicks()
    return { clicks.run(query.trim(), onSearch) }
}

@Composable
internal fun ResultsList(
    modifier: Modifier = Modifier,
    listKey: Any = Unit,
    controls: @Composable () -> Unit,
    results: LazyListScope.() -> Unit,
) {
    // Two tabs may share row IDs. Their scroll anchors must remain independent.
    val listState = key(listKey) { rememberLazyListState() }
    BoxWithConstraints(modifier.fillMaxSize().padding(24.dp)) {
        // In landscape the player can leave less room than the controls alone need.
        val scrollControls = maxHeight < 360.dp
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!scrollControls) controls()
            LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (scrollControls) item { controls() }
                results()
            }
        }
    }
}
