package com.campushangout.android.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.ChatSummary
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.chat.ChatRepository
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.room.HostRequest
import com.campushangout.android.data.room.HostRequests
import com.campushangout.android.feature.room.HOST_REQUEST_ERRORS
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatListUiState(
    val chats: List<ChatSummary> = emptyList(),
    /** People waiting to join rooms I host. Each stays until I accept or decline it. */
    val requests: List<HostRequest> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: UiText? = null,
    /** An Accept or Decline failed. */
    val requestError: UiText? = null,
    /** Request ids with an Accept or Decline in flight. */
    val busy: Set<Long> = emptySet(),
) {
    val withNewMessages: Int get() = chats.count { it.unreadCount > 0 }
}

/**
 * My chats, plus the join requests waiting in the rooms I host. Reloads when a message or a request
 * arrives anywhere, so order, unread counts and requests stay current.
 */
class ChatListViewModel(
    private val chats: ChatRepository,
    private val hostRequests: HostRequests,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatListUiState(requests = hostRequests.items.value))
    val state: StateFlow<ChatListUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var soonJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            hostRequests.items.collect { items -> _state.update { it.copy(requests = items) } }
        }
        viewModelScope.launch {
            // New join requests are fetched app-wide (CampusHangoutApp), so only chat events here.
            socket.events.collect { event ->
                if (event.type == ChatValues.SOCKET_MESSAGE_CREATED || event.type == ChatValues.SOCKET_ROOM_UPDATED) {
                    loadSoon()
                }
            }
        }
        viewModelScope.launch {
            socket.connected.collect { connected -> if (connected && !_state.value.loading) loadSoon() }
        }
    }

    /** [pull]: the user pulled to refresh, so show the spinner. */
    fun load(pull: Boolean = false) {
        loadJob?.cancel()
        _state.update { it.copy(loading = it.chats.isEmpty() && it.error == null && !pull, refreshing = pull) }
        loadJob = viewModelScope.launch {
            // Requests are shown even if the chats fail, so they are loaded on their own.
            launch { hostRequests.refresh() }
            when (val result = chats.chats()) {
                is ApiResult.Success -> _state.update {
                    it.copy(chats = result.data, loading = false, refreshing = false, error = null)
                }
                else -> _state.update { it.copy(loading = false, refreshing = false, error = result.toUiText()) }
            }
        }
    }

    fun accept(item: HostRequest) = decide(item) { hostRequests.accept(item) }

    fun decline(item: HostRequest) = decide(item) { hostRequests.decline(item) }

    private fun decide(item: HostRequest, call: suspend () -> ApiResult<Unit>) {
        val id = item.request.requestId
        if (id in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + id, requestError = null) }
        viewModelScope.launch {
            val result = call()
            _state.update {
                it.copy(
                    busy = it.busy - id,
                    requestError = if (result is ApiResult.Success) null else result.toUiText(HOST_REQUEST_ERRORS),
                )
            }
            // Accepting adds the person to the group chat, which changes its row.
            if (result is ApiResult.Success) loadSoon()
        }
    }

    /** One reload for a burst of events. */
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
