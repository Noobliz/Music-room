package com.example.musicroom.feature.spaces.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.AppTextField
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.friends.data.FriendUser
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceAccessMode
import com.example.musicroom.feature.spaces.data.SpaceKind
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.data.SpaceVisibility
import com.example.musicroom.feature.spaces.ui.SpacesState.PublicSpaces
import com.example.musicroom.ui.theme.MusicroomTheme

@Composable
fun SpacesScreen(
    state: SpacesState,
    onTabSelected: (SpacesTab) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onLoadMorePublic: () -> Unit,
    onRefreshClick: () -> Unit,
    onCreateClick: () -> Unit,
    onSpaceClick: (Space) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenHeader(title = "Espaces", onBackClick = onBackClick, modifier = Modifier.weight(1f))
            TextButton(onClick = onRefreshClick) { Text("Actualiser") }
        }
        PrimaryButton(text = "Créer un espace", onClick = onCreateClick)

        PrimaryTabRow(selectedTabIndex = state.tab.ordinal, containerColor = Color.Transparent) {
            Tab(
                selected = state.tab == SpacesTab.PUBLIC,
                onClick = { onTabSelected(SpacesTab.PUBLIC) },
                text = { Text("Publics") },
            )
            Tab(
                selected = state.tab == SpacesTab.MINE,
                onClick = { onTabSelected(SpacesTab.MINE) },
                text = { Text("Les miens") },
            )
            Tab(
                selected = state.tab == SpacesTab.INVITED,
                onClick = { onTabSelected(SpacesTab.INVITED) },
                text = { Text("Invité") },
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state.tab) {
                SpacesTab.PUBLIC -> PublicTab(state, onQueryChange, onSearchClick, onLoadMorePublic, onSpaceClick)
                SpacesTab.MINE -> SpaceListContent(
                    spaces = state.owned,
                    emptyText = "Vous n'avez encore créé aucun espace.",
                    onRetryClick = onRefreshClick,
                    onSpaceClick = onSpaceClick,
                )
                SpacesTab.INVITED -> SpaceListContent(
                    spaces = state.invited,
                    emptyText = "Personne ne vous a encore invité dans un espace :(",
                    onRetryClick = onRefreshClick,
                    onSpaceClick = onSpaceClick,
                )
            }
        }
    }
}

@Composable
private fun PublicTab(
    state: SpacesState,
    onQueryChange: (String) -> Unit,
    onSearchClick: () -> Unit,
    onLoadMore: () -> Unit,
    onSpaceClick: (Space) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppTextField(
                value = state.query,
                onValueChange = onQueryChange,
                label = "Nom de l'espace",
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSearchClick) { Text("Chercher") }
        }
        when (val result: PublicSpaces = state.publicSpaces) {
            PublicSpaces.Loading -> CenteredLoader()
            is PublicSpaces.Failed -> RetryError(result.error, onSearchClick)
            is PublicSpaces.Loaded -> {
                if (result.spaces.isEmpty()) {
                    HintText("Aucun espace public trouvé.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(result.spaces, key = { it.id }) { space: Space ->
                            SpaceRow(space = space, onClick = { onSpaceClick(space) })
                        }
                        item(key = "load-more") {
                            val loadMoreError: AuthError? = result.loadMoreError
                            when {
                                result.loadingMore -> CenteredLoader()
                                loadMoreError != null -> RetryError(loadMoreError, onLoadMore)
                                result.hasMore -> LaunchedEffect(result.spaces.size) { onLoadMore() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceListContent(
    spaces: LoadState<List<Space>>,
    emptyText: String,
    onRetryClick: () -> Unit,
    onSpaceClick: (Space) -> Unit,
) {
    when (spaces) {
        LoadState.Loading -> CenteredLoader()
        is LoadState.Failed -> RetryError(spaces.error, onRetryClick)
        is LoadState.Loaded -> {
            if (spaces.data.isEmpty()) {
                HintText(emptyText)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(spaces.data, key = { it.id }) { space: Space ->
                        SpaceRow(space = space, onClick = { onSpaceClick(space) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceRow(space: Space, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = space.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${space.kind.label()} · ${space.visibility.label()} · par ${space.owner.username}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CenteredLoader() {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp))
    }
}

@Composable
internal fun RetryError(error: AuthError, onRetryClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ErrorBanner(message = error.toMessage())
        TextButton(onClick = onRetryClick) { Text("Réessayer") }
    }
}

@Composable
internal fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

// ── Previews

internal fun previewSpace(id: String, name: String, role: SpaceRole, owner: String = "lise"): Space =
    Space(
        id = id, kind = SpaceKind.PLAYLIST, name = name, description = "Pour la soirée de vendredi",
        visibility = SpaceVisibility.PRIVATE, accessMode = SpaceAccessMode.INVITED_ONLY,
        owner = FriendUser("u-$owner", owner, null), myRole = role, canAct = true, voteZone = null,
        version = 1, createdAt = "2026-12-17T10:00:00.000Z", updatedAt = "2026-12-17T10:00:00.000Z",
    )

@Preview(showBackground = true, name = "Publics")
@Composable
private fun SpacesPublicPreview() {
    MusicroomTheme {
        SpacesScreen(
            state = SpacesState(
                publicSpaces = PublicSpaces.Loaded(
                    query = null,
                    spaces = listOf(
                        previewSpace("1", "Soirée chill", SpaceRole.NONE, "alex"),
                        previewSpace("2", "Road trip", SpaceRole.OWNER),
                    ),
                    total = 2,
                ),
            ),
            onTabSelected = {}, onQueryChange = {}, onSearchClick = {}, onLoadMorePublic = {},
            onRefreshClick = {}, onCreateClick = {}, onSpaceClick = {}, onBackClick = {},
        )
    }
}
