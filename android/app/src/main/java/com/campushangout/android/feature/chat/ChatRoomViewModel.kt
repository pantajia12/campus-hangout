package com.campushangout.android.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.MessagePage
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.SocketEvent
import com.campushangout.android.core.model.isMine
import com.campushangout.android.core.model.isSystem
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.block.BlockRepository
import com.campushangout.android.data.chat.ChatRepository
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.friend.FriendRepository
import com.campushangout.android.data.room.RoomRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The other person of a 1:1 chat (a room of type DIRECT has no room details). */
data class ChatPeer(val name: String, val avatarColor: Int, val userId: Long? = null)

data class ChatRoomUiState(
    val room: RoomDetail? = null,
    val peer: ChatPeer? = null,
    /** Oldest first, no duplicates. */
    val messages: List<ChatMessage> = emptyList(),
    val pending: List<PendingMessage> = emptyList(),
    val loading: Boolean = true,
    val loadError: UiText? = null,
    /** Left the room (here or on another phone) or never joined: the chat is closed to us. */
    val notMember: Boolean = false,
    val hasOlder: Boolean = false,
    val loadingOlder: Boolean = false,
    val olderFailed: Boolean = false,
    /** Live updates are on. When off, a quiet banner says messages may be late. */
    val connected: Boolean = true,
    val working: Boolean = false,
    val actionError: UiText? = null,
    /** First message that was unread when the chat opened: the "read up to here" line goes above it. */
    val firstUnreadId: Long? = null,
) {
    val canceled: Boolean get() = room?.status == RoomValues.STATUS_CANCELED
    val isHost: Boolean get() = room?.myStatus == RoomValues.MY_HOST
    /** Room details (meetup room) or the other person (1:1 chat) are known. */
    val ready: Boolean get() = room != null || peer != null
    val isDirect: Boolean get() = peer != null
    val canSend: Boolean get() = ready && !notMember && !canceled
}

sealed interface ChatRoomEvent {
    data object Left : ChatRoomEvent

    /** I blocked [name]: a 1:1 chat closes, a meetup chat hides their messages. */
    data class Blocked(val name: String) : ChatRoomEvent
}

/**
 * Chat of one meetup room or one 1:1 chat. History comes over REST (newest page first, older pages on scroll);
 * new messages arrive on the WebSocket. Sending goes through REST, one message at a time so the
 * order is kept, and a message that fails stays on screen with Retry.
 */
class ChatRoomViewModel(
    private val roomId: Long,
    private val chats: ChatRepository,
    private val rooms: RoomRepository,
    private val socket: ChatSocket,
    private val friends: FriendRepository,
    private val blocks: BlockRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatRoomUiState(connected = socket.connected.value))
    val state: StateFlow<ChatRoomUiState> = _state.asStateFlow()

    private val _events = Channel<ChatRoomEvent>(Channel.BUFFERED)
    val events: Flow<ChatRoomEvent> = _events.receiveAsFlow()

    private val sendLock = Mutex()
    private var nextLocalId = -1L
    private var readJob: Job? = null
    private var lastReadSent = 0L
    // Messages count as read only while the chat is on screen.
    private var visible = false

    init {
        load()
        viewModelScope.launch { socket.events.collect(::onSocketEvent) }
        viewModelScope.launch {
            socket.connected.collect { connected ->
                val wasConnected = _state.value.connected
                _state.update { it.copy(connected = connected) }
                // Events sent while we were offline are not replayed, so fetch what we missed.
                if (connected && !wasConnected && !_state.value.loading) refreshLatest()
            }
        }
    }

    /** Room and newest messages together. The server marks the newest message read. */
    fun load() {
        _state.update { it.copy(loading = !it.ready, loadError = null) }
        viewModelScope.launch {
            val roomCall = async { rooms.detail(roomId) }
            val page = chats.messages(roomId)
            val room = roomCall.await()
            // A 1:1 chat has messages but no room details; its name and color come from My chats.
            if (room is ApiResult.Failure && room.code == ROOM_NOT_FOUND && page is ApiResult.Success) {
                val peer = findPeer() ?: ChatPeer(name = "", avatarColor = 1)
                _state.update {
                    it.copy(
                        loading = false,
                        peer = peer,
                        notMember = false,
                        messages = page.data.items.reversed(),
                        hasOlder = page.data.hasNext,
                        olderFailed = false,
                        firstUnreadId = it.firstUnreadId ?: firstUnread(page.data),
                    )
                }
                lastReadSent = page.data.items.firstOrNull()?.id ?: lastReadSent
                return@launch
            }
            when {
                page.isNotMember() || (room is ApiResult.Success && !room.data.isMember()) ->
                    _state.update { it.copy(loading = false, notMember = true, room = (room as? ApiResult.Success)?.data) }
                room !is ApiResult.Success -> _state.update { it.copy(loading = false, loadError = room.toUiText()) }
                page !is ApiResult.Success -> _state.update { it.copy(loading = false, room = room.data, loadError = page.toUiText()) }
                else -> {
                    _state.update {
                        it.copy(
                            loading = false,
                            room = room.data,
                            notMember = false,
                            messages = page.data.items.reversed(),
                            hasOlder = page.data.hasNext,
                            olderFailed = false,
                            firstUnreadId = it.firstUnreadId ?: firstUnread(page.data),
                        )
                    }
                    lastReadSent = page.data.items.firstOrNull()?.id ?: lastReadSent
                    chats.refreshUnread()
                }
            }
        }
    }

    /** Back on screen (from room details, or the app was in the background). */
    fun onResumed() {
        visible = true
        chats.openChat(roomId)
        if (_state.value.loading) return
        reloadRoom()
        markReadSoon()
    }

    /** Off screen: new messages stay unread until the chat is seen again. */
    fun onPaused() {
        visible = false
        chats.closeChat(roomId)
        flushReadDetached()
    }

    override fun onCleared() {
        chats.closeChat(roomId)
        flushReadDetached()
        super.onCleared()
    }

    fun loadOlder() {
        val current = _state.value
        val oldest = current.messages.firstOrNull()?.id ?: return
        if (!current.hasOlder || current.loadingOlder) return
        _state.update { it.copy(loadingOlder = true, olderFailed = false) }
        viewModelScope.launch {
            when (val page = chats.messages(roomId, before = oldest)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        loadingOlder = false,
                        messages = mergeMessages(it.messages, page.data.items),
                        hasOlder = page.data.hasNext,
                    )
                }
                else -> _state.update { it.copy(loadingOlder = false, olderFailed = true) }
            }
        }
    }

    fun send(text: String) {
        val content = text.trim().take(ChatValues.BODY_MAX)
        if (content.isEmpty() || !_state.value.canSend) return
        val pending = PendingMessage(localId = nextLocalId--, content = content)
        _state.update { it.copy(pending = it.pending + pending) }
        deliver(pending)
    }

    fun retry(localId: Long) {
        val pending = _state.value.pending.firstOrNull { it.localId == localId } ?: return
        if (!pending.failed || !_state.value.canSend) return
        updatePending(localId) { it.copy(failed = false) }
        deliver(pending.copy(failed = false))
    }

    fun discard(localId: Long) {
        _state.update { state -> state.copy(pending = state.pending.filterNot { it.localId == localId }) }
    }

    fun leave() = act {
        val result = rooms.leave(roomId)
        if (result is ApiResult.Success) {
            chats.refreshUnread()
            _events.send(ChatRoomEvent.Left)
            null
        } else {
            result.toUiText()
        }
    }

    /** Blocks the friend of this 1:1 chat; the server closes the chat for both. */
    fun block(userId: Long, name: String) = act {
        val result = blocks.block(userId)
        if (result is ApiResult.Success) {
            onBlocked(name)
            null
        } else {
            result.toUiText()
        }
    }

    /** After a block (here or from the report sheet). */
    fun onBlocked(name: String) {
        viewModelScope.launch {
            chats.refreshUnread()
            if (_state.value.isDirect) {
                _events.send(ChatRoomEvent.Blocked(name))
            } else {
                // Their messages disappear from this chat on the next load.
                load()
                _events.send(ChatRoomEvent.Blocked(name))
            }
        }
    }

    /** Host only. The chat stays readable for everyone; nobody can send any more. */
    fun cancelMeetup() = act {
        val result = rooms.cancel(roomId)
        if (result is ApiResult.Success) {
            reloadRoom()
            null
        } else {
            result.toUiText()
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    private fun deliver(pending: PendingMessage) {
        viewModelScope.launch {
            val result = sendLock.withLock { chats.send(roomId, pending.content) }
            when {
                result is ApiResult.Success -> _state.update { state ->
                    state.copy(
                        pending = state.pending.filterNot { it.localId == pending.localId },
                        messages = mergeMessages(state.messages, listOf(result.data)),
                    )
                }
                result.isNotMember() -> {
                    updatePending(pending.localId) { it.copy(failed = true) }
                    _state.update { it.copy(notMember = true) }
                }
                result is ApiResult.Failure && result.code == READ_ONLY -> {
                    updatePending(pending.localId) { it.copy(failed = true) }
                    reloadRoom()
                }
                else -> updatePending(pending.localId) { it.copy(failed = true) }
            }
        }
    }

    private fun onSocketEvent(event: SocketEvent) {
        if (event.roomId != roomId) return
        when (event.type) {
            ChatValues.SOCKET_MESSAGE_CREATED -> event.message?.let(::onMessage)
            ChatValues.SOCKET_ROOM_UPDATED -> reloadRoom()
        }
    }

    private fun onMessage(message: ChatMessage) {
        _state.update { state ->
            // My own message from the socket can beat the REST answer: drop the matching pending copy.
            val pending = if (message.isMine) {
                val match = state.pending.firstOrNull { !it.failed && it.content == message.content }
                if (match == null) state.pending else state.pending - match
            } else {
                state.pending
            }
            state.copy(messages = mergeMessages(state.messages, listOf(message)), pending = pending)
        }
        // Joins, leaves and plan changes alter the member count and the header.
        if (message.isSystem) reloadRoom()
        if (!message.isMine && visible) markReadSoon()
    }

    /** After a reconnect: newest page, merged. If more than a page was missed, start over from it. */
    private fun refreshLatest() {
        viewModelScope.launch {
            val page = chats.messages(roomId) as? ApiResult.Success ?: return@launch
            val items = page.data.items
            _state.update { state ->
                val newestKnown = state.messages.lastOrNull()?.id ?: 0L
                val gap = page.data.hasNext && (items.lastOrNull()?.id ?: 0L) > newestKnown
                if (gap) {
                    state.copy(messages = items.reversed(), hasOlder = true)
                } else {
                    state.copy(messages = mergeMessages(state.messages, items))
                }
            }
            reloadRoom()
            chats.refreshUnread()
        }
    }

    private suspend fun findPeer(): ChatPeer? {
        val list = chats.chats() as? ApiResult.Success ?: return null
        val summary = list.data.firstOrNull { it.roomId == roomId && it.type == ChatValues.ROOM_DIRECT } ?: return null
        // The friend's user id, for reporting; the chat works without it.
        val friendId = (friends.friends() as? ApiResult.Success)?.data?.firstOrNull { it.roomId == roomId }?.user?.userId
        return ChatPeer(name = summary.title, avatarColor = summary.avatarColor, userId = friendId)
    }

    private fun reloadRoom() {
        if (_state.value.isDirect) return
        viewModelScope.launch {
            when (val room = rooms.detail(roomId)) {
                is ApiResult.Success -> _state.update { it.copy(room = room.data, notMember = !room.data.isMember()) }
                else -> Unit
            }
        }
    }

    /** One read update for a burst of messages. */
    private fun markReadSoon() {
        readJob?.cancel()
        readJob = viewModelScope.launch {
            delay(READ_DELAY_MS)
            val newest = unreadNewest() ?: return@launch
            if (chats.markRead(roomId, newest) is ApiResult.Success) lastReadSent = newest
        }
    }

    /**
     * Leaving the chat (or the app) right after a message came in: the delayed update above would be
     * cancelled with this screen, so send it now in the app's scope. Only messages seen on screen count.
     */
    private fun flushReadDetached() {
        val waiting = readJob?.isActive == true
        readJob?.cancel()
        if (!waiting) return
        val newest = unreadNewest() ?: return
        lastReadSent = newest
        chats.markReadDetached(roomId, newest)
    }

    private fun unreadNewest(): Long? {
        val newest = _state.value.messages.lastOrNull()?.id ?: return null
        if (newest <= lastReadSent || _state.value.notMember) return null
        return newest
    }

    /** The oldest message on [page] that someone else wrote after my read marker (the server's value before opening). */
    private fun firstUnread(page: MessagePage): Long? {
        val marker = page.lastReadMessageId ?: return null
        return page.items.lastOrNull { it.id > marker && !it.isMine && !it.isSystem }?.id
    }

    private fun updatePending(localId: Long, change: (PendingMessage) -> PendingMessage) {
        _state.update { state -> state.copy(pending = state.pending.map { if (it.localId == localId) change(it) else it }) }
    }

    private fun act(block: suspend () -> UiText?) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, actionError = null) }
        viewModelScope.launch {
            val error = block()
            _state.update { it.copy(working = false, actionError = error) }
        }
    }

    private fun RoomDetail.isMember(): Boolean = myStatus == RoomValues.MY_MEMBER || myStatus == RoomValues.MY_HOST

    private fun ApiResult<*>.isNotMember(): Boolean = this is ApiResult.Failure && code == NOT_MEMBER

    private companion object {
        const val NOT_MEMBER = "ROOM_NOT_MEMBER"
        const val ROOM_NOT_FOUND = "ROOM_NOT_FOUND"
        const val READ_ONLY = "CHAT_ROOM_READ_ONLY"
        const val READ_DELAY_MS = 400L
    }
}
