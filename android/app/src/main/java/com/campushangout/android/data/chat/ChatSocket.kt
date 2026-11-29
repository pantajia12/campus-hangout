package com.campushangout.android.data.chat

import com.campushangout.android.core.model.SocketEvent
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * The one WebSocket to the server (docs/api/social.md, section 5). The server only sends; messages
 * are sent with [ChatRepository.send].
 *
 * The connection is made with the app's normal OkHttp client, so the server address and the access
 * token are added by the same interceptors as every REST call, and a rejected token (401) signs the
 * user out the same way. Lost connections are retried with a growing pause while [start] is in effect.
 */
class ChatSocket(
    client: OkHttpClient,
    private val json: Json,
    private val scope: CoroutineScope,
) {
    // No read timeout: the connection is idle between messages. Pings keep it alive and detect dead ones.
    private val socketClient: OkHttpClient = client.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(PING_SECONDS, TimeUnit.SECONDS)
        .build()

    private val _events = MutableSharedFlow<SocketEvent>(
        extraBufferCapacity = EVENT_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** Events as they arrive. Nothing is replayed: after a reconnect, screens reload what they show. */
    val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val lock = Any()
    private var socket: WebSocket? = null
    private var wanted = false
    private var attempt = 0
    private var retryJob: Job? = null

    /** Callbacks from a socket that was replaced or stopped are ignored. */
    @Volatile
    private var generation = 0

    /** Connects if not connected. Safe to call again. */
    fun start() {
        synchronized(lock) {
            wanted = true
            if (socket == null && retryJob?.isActive != true) connect()
        }
    }

    /** Disconnects and stops retrying (app in the background, signed out, server changed). */
    fun stop() {
        synchronized(lock) {
            wanted = false
            retryJob?.cancel()
            retryJob = null
            generation++
            socket?.close(NORMAL_CLOSURE, null)
            socket = null
            attempt = 0
            _connected.value = false
        }
    }

    private fun connect() {
        val id = ++generation
        // The host is replaced by BaseUrlInterceptor; OkHttp upgrades http(s) to ws(s) itself.
        val request = Request.Builder().url(SOCKET_URL).build()
        socket = socketClient.newWebSocket(request, Listener(id))
    }

    private fun dropped(id: Int, retry: Boolean) {
        synchronized(lock) {
            if (id != generation) return
            socket = null
            _connected.value = false
            if (!wanted || !retry) return
            val wait = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl min(attempt, MAX_DOUBLINGS))
            attempt++
            retryJob = scope.launch {
                delay(wait)
                synchronized(lock) {
                    retryJob = null
                    if (wanted && socket == null) connect()
                }
            }
        }
    }

    private inner class Listener(private val id: Int) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            synchronized(lock) {
                if (id != generation) return
                attempt = 0
                _connected.value = true
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (id != generation) return
            val event = runCatching { json.decodeFromString(SocketEvent.serializer(), text) }.getOrNull() ?: return
            _events.tryEmit(event)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            dropped(id, retry = true)
        }

        // 401: the token was rejected; the auth interceptor already sent the user to login.
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            dropped(id, retry = response?.code != UNAUTHORIZED)
        }
    }

    private companion object {
        const val SOCKET_URL = "http://localhost/ws"
        const val NORMAL_CLOSURE = 1000
        const val UNAUTHORIZED = 401
        const val PING_SECONDS = 30L
        const val EVENT_BUFFER = 64
        const val BASE_BACKOFF_MS = 1_000L
        const val MAX_BACKOFF_MS = 30_000L
        const val MAX_DOUBLINGS = 5
    }
}
