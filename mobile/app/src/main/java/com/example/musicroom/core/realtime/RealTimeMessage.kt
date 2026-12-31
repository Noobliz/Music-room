package com.example.musicroom.core.realtime

import com.example.musicroom.feature.playlist.data.Playlist
import com.example.musicroom.feature.playlist.data.PlaylistItems
import com.example.musicroom.feature.spaces.data.Space
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
enum class ClientMessageType {
    @SerialName("subscribe") SUBSCRIBE,
    @SerialName("unsubscribe") UNSUBSCRIBE,

}

@Serializable
data class ClientMessage(
    val type: ClientMessageType,
    val spaceId: String
)


@Serializable
data class ServerMessage(
    val type: String,
    val spaceId: String?,
    val version: Int?,
    val data: JsonElement?
)

@Serializable
data class RealtimeErrorData(
    val code: String,
    val message: String,
)
sealed interface RealtimeEvent {
    data class SpaceDeleted(val spaceId: String, val version: Int) : RealtimeEvent
    data class SpaceUpdated(val space: Space, val version: Int): RealtimeEvent
    data class PlaylistUpdated(val spaceId: String, val playlist: Playlist) : RealtimeEvent
    data class SpaceAccessRevoked(val spaceId: String, val version: Int) : RealtimeEvent
    data class Subscribed(val spaceId: String, val version: Int) : RealtimeEvent
    data class ServerError(val serverError: RealtimeErrorData, val spaceId: String?): RealtimeEvent
    // Not sent by the server: emitted by RealtimeClient after a lost connection came back
    data object Reconnected : RealtimeEvent
}

fun ServerMessage.toEvent(json: Json): RealtimeEvent? {
    return when (type) {
        "subscribed" ->
            if (spaceId == null || version == null) null
            else RealtimeEvent.Subscribed(spaceId, version)
        "space.deleted" ->
            if (spaceId == null || version == null) null
            else RealtimeEvent.SpaceDeleted(spaceId, version)
        "space.access_revoked" ->
            if (spaceId == null || version == null) null
            else RealtimeEvent.SpaceAccessRevoked(spaceId, version)
        "space.updated" ->
            if (data == null || version == null) null
            else {
                val space: Space = json.decodeFromJsonElement<Space>(data)
                RealtimeEvent.SpaceUpdated(space, version)
            }
        "playlist.updated" ->
            if (data == null || spaceId == null || version == null) null
            else {
                val items: PlaylistItems = json.decodeFromJsonElement<PlaylistItems>(data)
                RealtimeEvent.PlaylistUpdated(spaceId, Playlist(version, items.items))
            }
        "error" ->
            if (data == null) null
            else {
                val errorData: RealtimeErrorData = json.decodeFromJsonElement<RealtimeErrorData>(data)
                RealtimeEvent.ServerError(errorData, spaceId)
            }
        else -> null   // queue.updated for now and potential futur types
    }
}
