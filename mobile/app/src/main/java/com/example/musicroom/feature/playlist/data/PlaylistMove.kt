package com.example.musicroom.feature.playlist.data

// "Put entryId after afterId" (null = top), decided while looking at `version`.
data class PlaylistMove(
    val entryId: String,
    val afterId: String?,
    val version: Int,
)

// Order to show while a move is being dragged or sent. It is computed again from each server
// state, so a live update received in the meantime is never hidden.
// Unchanged when the entry or its anchor was removed by someone else.
fun List<PlaylistItem>.withMove(move: PlaylistMove?): List<PlaylistItem> {
    if (move == null) return this
    val moved: PlaylistItem = find { it.id == move.entryId } ?: return this
    val others: List<PlaylistItem> = this - moved
    val index: Int =
        if (move.afterId == null) 0
        else others.indexOfFirst { it.id == move.afterId } + 1
    if (index == 0 && move.afterId != null) return this
    return others.take(index) + moved + others.drop(index)
}

// The dragged entry takes the place currently held by targetId.
fun List<PlaylistItem>.dragOver(move: PlaylistMove, targetId: String): PlaylistMove {
    val shown: List<String> = withMove(move).map { it.id }
    val target: Int = shown.indexOf(targetId)
    if (target < 0 || move.entryId !in shown) return move
    return move.copy(afterId = (shown - move.entryId).getOrNull(target - 1))
}
