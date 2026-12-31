package com.example.musicroom.feature.spaces.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.musicroom.core.ui.ErrorBanner
import com.example.musicroom.core.ui.PrimaryButton
import com.example.musicroom.core.ui.ScreenHeader
import com.example.musicroom.core.ui.UserAvatar
import com.example.musicroom.feature.auth.data.AuthError
import com.example.musicroom.feature.auth.ui.toMessage
import com.example.musicroom.feature.friends.data.FriendUser
import com.example.musicroom.feature.friends.ui.LoadState
import com.example.musicroom.feature.friends.ui.formatDate
import com.example.musicroom.feature.spaces.data.Space
import com.example.musicroom.feature.spaces.data.SpaceInvitation
import com.example.musicroom.feature.spaces.data.SpaceRole
import com.example.musicroom.ui.theme.MusicroomTheme

@Composable
fun SpaceDetailScreen(
    state: SpaceDetailState,
    onRetryClick: () -> Unit,
    onInviteClick: () -> Unit,
    onInviteFriend: (FriendUser) -> Unit,
    onCloseInviteDialog: () -> Unit,
    onRemoveInvitation: (String) -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Confirmation window
    var confirmDelete: Boolean by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val space: LoadState<Space> = state.space
        item { ScreenHeader(title = (space as? LoadState.Loaded)?.data?.name, onBackClick = onBackClick) }

        when (space) {
            LoadState.Loading -> item { CenteredLoader() }
            is LoadState.Failed -> item { RetryError(space.error, onRetryClick) }
            is LoadState.Loaded -> {
                item { SpaceInfo(space.data) }
                if (space.data.myRole == SpaceRole.OWNER) item {
                    OutlinedButton(
                        onClick = onEditClick,
                        enabled = !state.deleting,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Modifier l'espace")
                    }
                }
                val actionError: AuthError? = state.actionError
                if (actionError != null) {
                    item { ErrorBanner(message = actionError.toMessage()) }
                }
                val invitations: LoadState<List<SpaceInvitation>>? = state.invitations
                if (invitations != null) {
                    invitationsSection(
                        invitations = invitations,
                        busyUserIds = state.busyUserIds,
                        onInviteClick = onInviteClick,
                        onRemoveInvitation = onRemoveInvitation,
                        onRetryClick = onRetryClick,
                    )
                }
                if (space.data.myRole == SpaceRole.OWNER) item {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        enabled = !state.deleting,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (state.deleting) "Suppression…" else "Supprimer l'espace")
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer cet espace ?") },
            text = { Text("Il disparaîtra pour tout le monde, avec ses invitations. Impossible de revenir en arrière.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDeleteClick()
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }

    val friends: LoadState<List<FriendUser>>? = state.invitableFriends
    if (friends != null) {
        InviteFriendDialog(
            friends = friends,
            busyUserIds = state.busyUserIds,
            onInviteFriend = onInviteFriend,
            onDismiss = onCloseInviteDialog,
        )
    }
}

@Composable
private fun SpaceInfo(space: Space) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "${space.kind.label()} · ${space.visibility.label()} · ${space.accessMode.label()}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val roleText: String = when (space.myRole) {
            SpaceRole.OWNER -> "Vous êtes propriétaire"
            SpaceRole.INVITED -> "Créé par ${space.owner.username}, vous êtes invité"
            SpaceRole.NONE -> "Créé par ${space.owner.username}"
        }
        Text(text = roleText, style = MaterialTheme.typography.bodyMedium)
        val description: String? = space.description
        if (description != null) {
            Text(text = description, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
        }
        HintText(
            text = if (space.canAct) "Vous pouvez participer." else "Lecture seule : seules les personnes invitées participent.",
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private fun LazyListScope.invitationsSection(
    invitations: LoadState<List<SpaceInvitation>>,
    busyUserIds: Set<String>,
    onInviteClick: () -> Unit,
    onRemoveInvitation: (String) -> Unit,
    onRetryClick: () -> Unit,
) {
    item {
        Text(
            text = "Invités",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    item {
        PrimaryButton(
            text = "Inviter un ami",
            onClick = onInviteClick,
            enabled = invitations is LoadState.Loaded,
        )
    }
    when (invitations) {
        LoadState.Loading -> item { CenteredLoader() }
        is LoadState.Failed -> item { RetryError(invitations.error, onRetryClick) }
        is LoadState.Loaded -> {
            if (invitations.data.isEmpty()) {
                item { HintText("Personne n'est encore invité.") }
            }
            items(invitations.data, key = { it.user.id }) { invitation ->
                UserRow(
                    user = invitation.user,
                    subtitle = "Invité le ${formatDate(invitation.invitedAt)}",
                    busy = invitation.user.id in busyUserIds,
                    actionText = "Retirer",
                    onAction = { onRemoveInvitation(invitation.user.id) },
                )
            }
        }
    }
}

@Composable
private fun InviteFriendDialog(
    friends: LoadState<List<FriendUser>>,
    busyUserIds: Set<String>,
    onInviteFriend: (FriendUser) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inviter un ami") },
        text = {
            when (friends) {
                LoadState.Loading -> CenteredLoader()
                is LoadState.Failed -> ErrorBanner(message = friends.error.toMessage())
                is LoadState.Loaded -> {
                    if (friends.data.isEmpty()) {
                        HintText("Tous vos amis sont déjà invités, ou vous n'avez pas encore d'amis.")
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                            items(friends.data, key = { it.id }) { friend: FriendUser ->
                                UserRow(
                                    user = friend,
                                    subtitle = null,
                                    busy = friend.id in busyUserIds,
                                    actionText = "Inviter",
                                    onAction = { onInviteFriend(friend) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
private fun UserRow(
    user: FriendUser,
    subtitle: String?,
    busy: Boolean,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClick = onAction)
            .padding(vertical = 6.dp),
    ) {
        UserAvatar(
            username = user.username,
            avatarUrl = user.avatarUrl,
            size = 40.dp,
            initialStyle = MaterialTheme.typography.titleMedium,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = user.username, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

// ── Previews

@Preview(showBackground = true, name = "Propriétaire")
@Composable
private fun SpaceDetailOwnerPreview() {
    MusicroomTheme {
        SpaceDetailScreen(
            state = SpaceDetailState(
                space = LoadState.Loaded(previewSpace("1", "Soirée chill", SpaceRole.OWNER)),
                invitations = LoadState.Loaded(
                    listOf(SpaceInvitation(FriendUser("u2", "alex", null), "2026-12-17T10:15:00.000Z"))
                ),
            ),
            onRetryClick = {}, onInviteClick = {}, onInviteFriend = {}, onCloseInviteDialog = {},
            onRemoveInvitation = {}, onEditClick = {}, onDeleteClick = {}, onBackClick = {},
        )
    }
}

@Preview(showBackground = true, name = "Introuvable")
@Composable
private fun SpaceDetailNotFoundPreview() {
    MusicroomTheme {
        SpaceDetailScreen(
            state = SpaceDetailState(space = LoadState.Failed(AuthError.SpaceNotFound)),
            onRetryClick = {}, onInviteClick = {}, onInviteFriend = {}, onCloseInviteDialog = {},
            onRemoveInvitation = {}, onEditClick = {}, onDeleteClick = {}, onBackClick = {},
        )
    }
}
