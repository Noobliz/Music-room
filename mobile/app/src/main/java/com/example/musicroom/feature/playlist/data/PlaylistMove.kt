package com.example.musicroom.feature.playlist.data

data class PlaylistMove(
    val entryId: String,
    val afterId: String?,
    val version: Int,
)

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

fun List<PlaylistItem>.dragOver(move: PlaylistMove, targetId: String): PlaylistMove {
    val shown: List<String> = withMove(move).map { it.id }
    val target: Int = shown.indexOf(targetId)
    if (target < 0 || move.entryId !in shown) return move
    return move.copy(afterId = (shown - move.entryId).getOrNull(target - 1))
}
