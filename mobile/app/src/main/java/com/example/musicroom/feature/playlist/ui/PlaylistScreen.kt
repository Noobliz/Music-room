package com.example.musicroom.feature.playlist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.R
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.playlist.data.Playlist
import com.example.musicroom.feature.playlist.data.PlaylistItem
import com.example.musicroom.feature.playlist.data.PlaylistMove
import com.example.musicroom.feature.playlist.data.dragOver
import com.example.musicroom.feature.playlist.data.withMove
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.feature.spaces.ui.CenteredLoader
import com.example.musicroom.feature.spaces.ui.HintText
import com.example.musicroom.feature.spaces.ui.RetryError
import com.example.musicroom.feature.spaces.ui.previewSpace
import com.example.musicroom.feature.tracks.data.Track
import com.example.musicroom.feature.tracks.ui.TrackRow
import com.example.musicroom.feature.tracks.ui.formatDuration
import com.example.musicroom.ui.theme.MusicroomTheme
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.abs

@Composable
fun PlaylistScreen(
    state: PlaylistState,
    playingTrackId: String?,
    onRetryClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onAddClick: () -> Unit,
    onPlayClick: () -> Unit,
    onTrackClick: (PlaylistItem) -> Unit,
    onMove: (PlaylistMove) -> Unit,
    onRemoveClick: (PlaylistItem) -> Unit,
    onNoticeShown: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content: PlaylistContent? = (state.content as? LoadState.Loaded)?.data
    val items: List<PlaylistItem> = content?.items.orEmpty()
    val canEdit: Boolean = content?.canEdit == true

    // The move being dragged. The list under the finger is always the last server order with this
    // move applied on top, so live updates keep coming in during the drag.
    var drag: PlaylistMove? by remember { mutableStateOf(null) }
    val latestItems by rememberUpdatedState(items)
    val latestVersion by rememberUpdatedState(content?.playlist?.version ?: 0)
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { _, to ->
        drag = drag?.let { latestItems.dragOver(it, targetId = to.key.toString()) }
    }
    fun drop() {
        drag?.let(onMove)
        drag = null
    }
    LaunchedEffect(canEdit) { if (!canEdit) drag = null }
    LaunchedEffect(items) {
        val dragged: PlaylistMove = drag ?: return@LaunchedEffect
        if (items.none { it.id == dragged.entryId }) drop()
    }

    val shownItems: List<PlaylistItem> = items.withMove(drag ?: state.pendingMove)
    KeepScrollPlace(listState, ids = shownItems.map { it.id }, draggedId = drag?.entryId)

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScreenHeader(
                        title = content?.space?.name,
                        onBackClick = onBackClick,
                        modifier = Modifier.weight(1f),
                    )
                    if (content != null) TextButton(onClick = onDetailsClick) { Text("Détails") }
                }
            }
            when (val loadState = state.content) {
                LoadState.Loading -> item(key = "loading") { CenteredLoader() }
                is LoadState.Failed -> item(key = "error") { RetryError(loadState.error, onRetryClick) }
                is LoadState.Loaded -> {
                    item(key = "actions") {
                        PlaylistActions(loadState.data, onAddClick = onAddClick, onPlayClick = onPlayClick)
                    }
                    items(shownItems, key = { it.id }) { item ->
                        ReorderableItem(reorderState, key = item.id, enabled = canEdit) { isDragging ->
                            PlaylistRow(
                                item = item,
                                contributor = state.contributorText(item),
                                isPlaying = item.track.id == playingTrackId,
                                isDragging = isDragging,
                                onClick = { onTrackClick(item) },
                                editControls = if (!canEdit) null else {
                                    {
                                        RemoveButton(
                                            title = item.track.title,
                                            removing = item.id in state.removingEntryIds,
                                            onClick = { onRemoveClick(item) },
                                        )
                                        DragHandle(
                                            title = item.track.title,
                                            busy = state.pendingMove?.entryId == item.id,
                                            enabled = state.pendingMove == null,
                                            onDragStarted = {
                                                drag = latestItems.moveBy(item.id, 0, latestVersion)
                                            },
                                            onDragStopped = { drop() },
                                            onStep = { step ->
                                                latestItems.moveBy(item.id, step, latestVersion)?.let(onMove)
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        NoticeSnackbar(state.notice, onNoticeShown, Modifier.align(Alignment.BottomCenter))
    }
}

// LazyColumn follows its first visible row by key: when another user sends that row far away, the
// screen would jump with it. Stay at the same place in the list instead. Any other change shifts
// the row by one place at most, and following it is then what we want.
@Composable
private fun KeepScrollPlace(listState: LazyListState, ids: List<String>, draggedId: String?) {
    val previousIds: Array<List<String>> = remember { arrayOf(ids) }
    SideEffect {
        val index: Int = listState.firstVisibleItemIndex
        val firstId: Any? = listState.layoutInfo.visibleItemsInfo.find { it.index == index }?.key
        val before: Int = previousIds[0].indexOf(firstId)
        val after: Int = ids.indexOf(firstId)
        previousIds[0] = ids
        // The dragged row is handled by the reorderable list
        if (before < 0 || after < 0 || firstId == draggedId) return@SideEffect
        if (abs(after - before) > 1) {
            listState.requestScrollToItem(index, listState.firstVisibleItemScrollOffset)
        }
    }
}

// Same entry `step` places lower (or higher when negative). null when it would leave the list.
private fun List<PlaylistItem>.moveBy(entryId: String, step: Int, version: Int): PlaylistMove? {
    val target: Int = indexOfFirst { it.id == entryId } + step
    if (target !in indices) return null
    val others: List<PlaylistItem> = filter { it.id != entryId }
    return PlaylistMove(entryId, afterId = others.getOrNull(target - 1)?.id, version = version)
}

private fun PlaylistState.contributorText(item: PlaylistItem): String? =
    when (val userId: String? = item.addedBy) {
        null -> "Ajouté par un compte supprimé"
        currentUserId -> "Ajouté par vous"
        // Name still loading
        else -> usernames[userId]?.let { "Ajouté par $it" }
    }

@Composable
private fun PlaylistActions(content: PlaylistContent, onAddClick: () -> Unit, onPlayClick: () -> Unit) {
    val count: Int = content.items.size
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        HintText("$count ${if (count > 1) "morceaux" else "morceau"} · créée par ${content.space.owner.username}")
        if (!content.canEdit) {
            HintText("Lecture seule : seules les personnes invitées peuvent la modifier.")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (count > 0) {
                OutlinedButton(
                    onClick = onPlayClick,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Tout lire") }
            }
            if (content.canEdit) {
                PrimaryButton(text = "Ajouter", onClick = onAddClick, modifier = Modifier.weight(1f))
            }
        }
        if (count == 0) {
            HintText(
                if (content.canEdit) "Aucun morceau pour l'instant. Ajoutez le premier !"
                else "Aucun morceau pour l'instant."
            )
        }
    }
}

@Composable
private fun PlaylistRow(
    item: PlaylistItem,
    contributor: String?,
    isPlaying: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    editControls: (@Composable () -> Unit)?,
) {
    Surface(
        color = if (isDragging) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (isDragging) 6.dp else 0.dp,
        shape = MaterialTheme.shapes.small,
    ) {
        TrackRow(
            track = item.track,
            onClick = onClick,
            subtitle = "${item.track.artist} · ${formatDuration(item.track.durationMs)}",
            note = contributor,
            highlighted = isPlaying,
        ) {
            if (editControls != null) Row { editControls() }
        }
    }
}

@Composable
private fun RemoveButton(title: String, removing: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !removing) {
        if (removing) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "Retirer $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReorderableCollectionItemScope.DragHandle(
    title: String,
    busy: Boolean,
    enabled: Boolean,
    onDragStarted: () -> Unit,
    onDragStopped: () -> Unit,
    onStep: (Int) -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .draggableHandle(
                enabled = enabled,
                onDragStarted = { onDragStarted() },
                onDragStopped = onDragStopped,
            )
            // Dragging is not possible with TalkBack: same moves as actions
            .semantics {
                contentDescription = "Déplacer $title"
                customActions = listOf(
                    CustomAccessibilityAction("Monter") { onStep(-1); true },
                    CustomAccessibilityAction("Descendre") { onStep(1); true },
                )
            },
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ── Previews

private fun previewContent(role: SpaceRole, canAct: Boolean, titles: List<String>): PlaylistContent =
    PlaylistContent(
        space = previewSpace("1", "Road trip", role).copy(canAct = canAct),
        playlist = Playlist(
            version = 4,
            items = titles.mapIndexed { index, title ->
                PlaylistItem(
                    id = "e$index",
                    track = Track("t$index", title, "Broke For Free", null, 197_000, null, null, null),
                    addedBy = if (index % 2 == 0) "me" else "u-lise",
                    addedAt = "2026-12-31T10:00:00.000Z",
                )
            },
        ),
    )

@Composable
private fun PlaylistPreview(content: PlaylistContent) {
    MusicroomTheme {
        PlaylistScreen(
            state = PlaylistState(
                content = LoadState.Loaded(content),
                currentUserId = "me",
                usernames = mapOf("u-lise" to "lise"),
            ),
            playingTrackId = "t1",
            onRetryClick = {}, onDetailsClick = {}, onAddClick = {}, onPlayClick = {}, onTrackClick = {},
            onMove = {}, onRemoveClick = {}, onNoticeShown = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Édition")
@Composable
private fun PlaylistEditablePreview() {
    PlaylistPreview(previewContent(SpaceRole.OWNER, true, listOf("Night Owl", "Enthusiast", "Something Elated")))
}

@Preview(showBackground = true, name = "Lecture seule")
@Composable
private fun PlaylistReadOnlyPreview() {
    PlaylistPreview(previewContent(SpaceRole.NONE, false, listOf("Night Owl", "Enthusiast")))
}

@Preview(showBackground = true, name = "Vide")
@Composable
private fun PlaylistEmptyPreview() {
    PlaylistPreview(previewContent(SpaceRole.OWNER, true, emptyList()))
}
