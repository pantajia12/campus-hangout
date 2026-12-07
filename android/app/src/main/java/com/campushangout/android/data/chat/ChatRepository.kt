package com.campushangout.android.data.chat

import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatSummary
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.MarkReadBody
import com.campushangout.android.core.model.MessagePage
import com.campushangout.android.core.model.SendMessageBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import com.campushangout.android.core.network.apiCallUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicLong

/**
 * Messages and the unread count. [scope] lives as long as the app, so a read marker sent while
 * leaving a chat still reaches the server (a screen's own scope would cancel it).
 */
class ChatRepository(
    private val api: ChatApi,
    private val json: Json,
    private val scope: CoroutineScope,
) {
    private val _unreadTotal = MutableStateFlow(0)

    /** Unread messages over all my chats, for the badge on the Chats tab. */
    val unreadTotal: StateFlow<Int> = _unreadTotal.asStateFlow()

    private val _openChat = MutableStateFlow<Long?>(null)

    /** The chat on screen right now, or null. Its new messages are read as they arrive. */
    val openChat: StateFlow<Long?> = _openChat.asStateFlow()

    private val _reads = MutableSharedFlow<Long>(extraBufferCapacity = READ_EVENTS_BUFFER)

    /** A read marker reached the server for this room: lists with unread counts reload. */
    val reads: SharedFlow<Long> = _reads.asSharedFlow()

    // Overlapping count requests can answer out of order. Only the newest request may set the badge.
    private val countRequests = AtomicLong(0)

    /** Newest first; [before] = the oldest id already shown, to load older messages. */
    suspend fun messages(roomId: Long, before: Long? = null, size: Int = ChatValues.PAGE_SIZE): ApiResult<MessagePage> =
        apiCall(json) { api.messages(roomId, before, size) }

    suspend fun send(roomId: Long, content: String): ApiResult<ChatMessage> =
        apiCall(json) { api.send(roomId, SendMessageBody(content.trim())) }

    /** Everything up to [messageId] is read. Then the badge is re-counted and chat lists reload. */
    suspend fun markRead(roomId: Long, messageId: Long): ApiResult<Unit> {
        val result = apiCallUnit(json) { api.markRead(roomId, MarkReadBody(messageId)) }
        if (result is ApiResult.Success) {
            _reads.tryEmit(roomId)
            refreshUnread()
        }
        return result
    }

    /** [markRead] that keeps going after the caller is gone (a chat closed right after a message came in). */
    fun markReadDetached(roomId: Long, messageId: Long) {
        scope.launch { markRead(roomId, messageId) }
    }

    fun openChat(roomId: Long) {
        _openChat.value = roomId
    }

    /** Only clears when [roomId] is still the open chat (the next chat may already have opened). */
    fun closeChat(roomId: Long) {
        _openChat.compareAndSet(roomId, null)
    }

    /** My chats, most recent activity first. Also updates [unreadTotal]. */
    suspend fun chats(): ApiResult<List<ChatSummary>> {
        val request = countRequests.incrementAndGet()
        val result = apiCall(json) { api.chats() }
        if (result is ApiResult.Success && request == countRequests.get()) {
            _unreadTotal.value = result.data.sumOf { it.unreadCount }
        }
        return result
    }

    /** Re-counts unread messages; failures keep the last known count. */
    suspend fun refreshUnread() {
        chats()
    }

    /** Signed out: nothing is unread for the next account. */
    fun clear() {
        countRequests.incrementAndGet()
        _unreadTotal.value = 0
        _openChat.value = null
    }

    private companion object {
        const val READ_EVENTS_BUFFER = 8
    }
}
