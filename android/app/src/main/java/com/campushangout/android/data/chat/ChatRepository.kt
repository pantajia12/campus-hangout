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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

class ChatRepository(
    private val api: ChatApi,
    private val json: Json,
) {
    private val _unreadTotal = MutableStateFlow(0)

    /** Unread messages over all my chats, for the badge on the Chats tab. */
    val unreadTotal: StateFlow<Int> = _unreadTotal.asStateFlow()

    /** Newest first; [before] = the oldest id already shown, to load older messages. */
    suspend fun messages(roomId: Long, before: Long? = null, size: Int = ChatValues.PAGE_SIZE): ApiResult<MessagePage> =
        apiCall(json) { api.messages(roomId, before, size) }

    suspend fun send(roomId: Long, content: String): ApiResult<ChatMessage> =
        apiCall(json) { api.send(roomId, SendMessageBody(content.trim())) }

    suspend fun markRead(roomId: Long, messageId: Long): ApiResult<Unit> =
        apiCallUnit(json) { api.markRead(roomId, MarkReadBody(messageId)) }

    /** My chats, most recent activity first. Also updates [unreadTotal]. */
    suspend fun chats(): ApiResult<List<ChatSummary>> {
        val result = apiCall(json) { api.chats() }
        if (result is ApiResult.Success) _unreadTotal.value = result.data.sumOf { it.unreadCount }
        return result
    }

    /** Re-counts unread messages; failures keep the last known count. */
    suspend fun refreshUnread() {
        chats()
    }

    /** Signed out: nothing is unread for the next account. */
    fun clear() {
        _unreadTotal.value = 0
    }
}
