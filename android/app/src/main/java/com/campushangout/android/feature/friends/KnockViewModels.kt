package com.campushangout.android.feature.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.KnockValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.chat.ChatRepository
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.friend.FriendRepository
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

data class KnocksUiState(
    val received: List<Knock> = emptyList(),
    val sent: List<Knock> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    /** Loading failed. Shown as a page when there is nothing to show yet, otherwise above the list. */
    val error: UiText? = null,
    /** A Delete or Cancel failed. */
    val actionError: UiText? = null,
    /** Knocks with a Delete or Cancel in flight. */
    val busy: Set<Long> = emptySet(),
) {
    val isEmpty: Boolean get() = received.isEmpty() && sent.isEmpty()
}

/** Figma "Your Knocks": knocks waiting for my answer, and the ones I sent. Live via the WebSocket. */
class KnocksViewModel(
    private val friends: FriendRepository,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(KnocksUiState())
    val state: StateFlow<KnocksUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var soonJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            socket.events.collect { event ->
                if (event.type == KnockValues.SOCKET_KNOCK_RECEIVED || event.type == KnockValues.SOCKET_KNOCK_ACCEPTED) {
                    loadSoon()
                }
            }
        }
        viewModelScope.launch {
            socket.connected.collect { connected -> if (connected && !_state.value.loading) loadSoon() }
        }
    }

    fun load(pull: Boolean = false) {
        loadJob?.cancel()
        _state.update { it.copy(loading = it.isEmpty && it.error == null && !pull, refreshing = pull) }
        loadJob = viewModelScope.launch {
            val received = async { friends.received() }
            val sent = async { friends.sent() }
            val r = received.await()
            val s = sent.await()
            if (r is ApiResult.Success && s is ApiResult.Success) {
                _state.update {
                    it.copy(received = r.data, sent = s.data, loading = false, refreshing = false, error = null)
                }
            } else {
                val failed = if (r !is ApiResult.Success) r else s
                _state.update { it.copy(loading = false, refreshing = false, error = failed.toUiText()) }
            }
        }
    }

    /** Receiver: decline. The sender is not told; the knock just leaves both lists. */
    fun delete(knockId: Long) = act(knockId) { friends.decline(knockId) }

    /** Sender: take the knock back. */
    fun cancel(knockId: Long) = act(knockId) { friends.cancel(knockId) }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    private fun act(knockId: Long, call: suspend () -> ApiResult<Unit>) {
        if (knockId in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + knockId, actionError = null) }
        viewModelScope.launch {
            val result = call()
            _state.update { state ->
                val done = state.copy(busy = state.busy - knockId)
                when {
                    // Already answered or canceled elsewhere: it is gone either way.
                    result is ApiResult.Success || (result as? ApiResult.Failure)?.code == "KNOCK_NOT_FOUND" ->
                        done.copy(received = done.received.filterNot { it.id == knockId }, sent = done.sent.filterNot { it.id == knockId })
                    else -> done.copy(actionError = result.toUiText())
                }
            }
        }
    }

    private fun loadSoon() {
        soonJob?.cancel()
        soonJob = viewModelScope.launch {
            delay(RELOAD_DELAY_MS)
            load()
        }
    }

    private companion object {
        const val RELOAD_DELAY_MS = 300L
    }
}

/** Which step of Figma "Message request" is showing. */
enum class RequestStep { View, Reply, Deleted }

data class KnockRequestUiState(
    val knock: Knock? = null,
    val loading: Boolean = true,
    val loadError: UiText? = null,
    val step: RequestStep = RequestStep.View,
    val reply: String = "",
    val working: Boolean = false,
    val actionError: UiText? = null,
)

/** One-shot results the screen acts on. */
sealed interface KnockRequestEvent {
    /** The chat exists. [replyFailed]: accepted, but the reply itself did not go through. */
    data class OpenChat(val roomId: Long, val replyFailed: Boolean) : KnockRequestEvent
}

/**
 * Figma "Message request" -> "Reply to (name)" -> private chat, or -> "Request deleted".
 * The server has no single-knock endpoint, so the knock is found in my received list.
 */
class KnockRequestViewModel(
    private val knockId: Long,
    private val friends: FriendRepository,
    private val chats: ChatRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(KnockRequestUiState())
    val state: StateFlow<KnockRequestUiState> = _state.asStateFlow()

    private val _events = Channel<KnockRequestEvent>(Channel.BUFFERED)
    val events: Flow<KnockRequestEvent> = _events.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            when (val result = friends.received()) {
                is ApiResult.Success -> {
                    val knock = result.data.firstOrNull { it.id == knockId }
                    _state.update {
                        it.copy(
                            knock = knock,
                            loading = false,
                            loadError = if (knock == null) ApiResult.Failure("KNOCK_NOT_FOUND", null, 404).toUiText() else null,
                        )
                    }
                }
                else -> _state.update { it.copy(loading = false, loadError = result.toUiText()) }
            }
        }
    }

    fun startReply() = _state.update { it.copy(step = RequestStep.Reply, actionError = null) }

    fun cancelReply() = _state.update { it.copy(step = RequestStep.View, actionError = null) }

    fun onReplyChange(text: String) = _state.update { it.copy(reply = text.take(REPLY_MAX), actionError = null) }

    /** Accept (we become friends, the chat opens with their knock message), then send my reply into it. */
    fun sendReply() {
        val current = _state.value
        val text = current.reply.trim()
        if (current.working || text.isEmpty()) return
        _state.update { it.copy(working = true, actionError = null) }
        viewModelScope.launch {
            when (val accepted = friends.accept(knockId)) {
                is ApiResult.Success -> {
                    val sent = chats.send(accepted.data, text)
                    _state.update { it.copy(working = false) }
                    _events.send(KnockRequestEvent.OpenChat(accepted.data, replyFailed = sent !is ApiResult.Success))
                }
                else -> _state.update { it.copy(working = false, actionError = accepted.toUiText()) }
            }
        }
    }

    fun delete() {
        if (_state.value.working) return
        _state.update { it.copy(working = true, actionError = null) }
        viewModelScope.launch {
            val result = friends.decline(knockId)
            val gone = result is ApiResult.Success || (result as? ApiResult.Failure)?.code == "KNOCK_NOT_FOUND"
            _state.update {
                if (gone) it.copy(working = false, step = RequestStep.Deleted) else it.copy(working = false, actionError = result.toUiText())
            }
        }
    }

    private companion object {
        /** Chat messages can be longer, but a first reply is short like the knock itself. */
        const val REPLY_MAX = 1000
    }
}

data class SendKnockUiState(
    val message: String = "",
    val sending: Boolean = false,
    val error: UiText? = null,
)

/** Figma "Send a friendly Knock" sheet. */
class SendKnockViewModel(
    private val toUserId: Long,
    private val friends: FriendRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SendKnockUiState())
    val state: StateFlow<SendKnockUiState> = _state.asStateFlow()

    private val _sent = Channel<Unit>(Channel.BUFFERED)
    val sent: Flow<Unit> = _sent.receiveAsFlow()

    fun onMessageChange(text: String) =
        _state.update { it.copy(message = text.take(KnockValues.MESSAGE_MAX), error = null) }

    fun send() {
        val current = _state.value
        if (current.sending || current.message.isBlank()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            when (val result = friends.sendKnock(toUserId, current.message)) {
                is ApiResult.Success -> {
                    _state.update { SendKnockUiState() }
                    _sent.send(Unit)
                }
                else -> _state.update { it.copy(sending = false, error = result.toUiText()) }
            }
        }
    }
}
