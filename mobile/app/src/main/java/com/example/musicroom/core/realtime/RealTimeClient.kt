package com.example.musicroom.core.realtime

import android.util.Log
import com.example.musicroom.BuildConfig
import com.example.musicroom.core.storage.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

// One WebSocket for the whole app, opened only while at least one
// space is open. Created once in MusicRoomApp, like AudioPlayer.
// Everything runs on the main thread: OkHttp calls the listener on its own threads,
// so each callback only hops to `scope` (Main) before touching our fields.
class RealtimeClient(
    private val client: OkHttpClient,
    private val serverConfig: ServerConfig,
    private val json: Json,
) {
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var webSocket: WebSocket? = null    // null = no connection
    private var isOpen: Boolean = false         // onOpen received for the current webSocket

    // spaceId -> number of screens subscribed to it. A counter, not a set: the same space
    // can be twice in the back stack, and closing one must not unsubscribe the other.
    private val subscriptions: MutableMap<String, Int> = mutableMapOf()

    // we add buffer capacity because we will use tryemit(event) on the same thread, so it has to have
    // a storage capacity until the viewModel is ready to receive the event
    private val _events: MutableSharedFlow<RealtimeEvent> = MutableSharedFlow(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow() //public but readonly

    fun subscribe(spaceId: String) {
        val previous: Int = subscriptions[spaceId] ?: 0
        subscriptions[spaceId] = previous + 1
        // Someone was already subscribed: the server already knows
        if (previous > 0) return
        when {
            webSocket == null -> connect()      // onOpen will subscribe to every key of the map
            isOpen -> send(ClientMessage(ClientMessageType.SUBSCRIBE, spaceId))
            else -> Unit                        // still connecting: onOpen will do it
        }
    }

    fun unsubscribe(spaceId: String) {
        // Not subscribed (double unsubscribe): nothing to undo
        val previous: Int = subscriptions[spaceId] ?: return
        if (previous > 1) {
            subscriptions[spaceId] = previous - 1
            return
        }
        // if there was only 1 subscription left, we close the socket
        subscriptions.remove(spaceId)
        if (subscriptions.isEmpty()) {
            disconnect()
        } else if (isOpen) { //there are other subscriptions, so we just unsub for this space
            send(ClientMessage(ClientMessageType.UNSUBSCRIBE, spaceId))
        }
    }

    private fun connect() {
        if (webSocket != null) return
        val url: HttpUrl = serverConfig.baseUrl.resolve("realtime") ?: return
        val request: Request = Request.Builder().url(url).build()
        webSocket = client.newWebSocket(request, listener)
    }

    private fun disconnect() {
        // 1000 = normal closure
        webSocket?.close(1000, null)
        webSocket = null
        isOpen = false
    }

    private fun send(message: ClientMessage) {
        val text: String = json.encodeToString(message)
        webSocket?.send(text)
    }

    // Called by onClosed / onFailure, already on the main thread
    private fun onDisconnected() {
        webSocket = null
        isOpen = false
        // TODO 7d: if subscriptions is not empty, reconnect with backoff
    }

    private fun handle(text: String) {
        // Same reaction whether the text or its data is malformed: ignore this message only,
        // the connection stays usable (tolerant reader, see toEvent)
        val event: RealtimeEvent? = try {
            json.decodeFromString<ServerMessage>(text).toEvent(json)
        } catch (e: SerializationException) {
            null
        }
        if (event == null) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Ignored realtime message")
            return
        }
        _events.tryEmit(event)
    }

    // Every callback first checks that `socket` is still the current one: after disconnect()
    // (or a reconnection), the old socket can still call us, and must not reset the new state.
    private val listener: WebSocketListener = object : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            scope.launch {
                if (webSocket !== this@RealtimeClient.webSocket) return@launch
                isOpen = true
                for (spaceId: String in subscriptions.keys) {
                    send(ClientMessage(ClientMessageType.SUBSCRIBE, spaceId))
                }
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            scope.launch {
                if (webSocket !== this@RealtimeClient.webSocket) return@launch
                handle(text)
            }
        }

        // The server asks to close ( code 4401 when the token expired): we answer,
        // onClosed follows
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            scope.launch {
                if (webSocket !== this@RealtimeClient.webSocket) return@launch
                onDisconnected()
            }
        }

        // Network loss, server stopped, upgrade refused (401 the refresh could not fix)
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            scope.launch {
                if (webSocket !== this@RealtimeClient.webSocket) return@launch
                onDisconnected()
            }
        }
    }

    private companion object {
        const val TAG: String = "RealtimeClient"
    }
}
