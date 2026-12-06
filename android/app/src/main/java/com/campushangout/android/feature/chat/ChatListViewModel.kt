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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatListUiState(
    val chats: List<ChatSummary> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: UiText? = null,
) {
    val withNewMessages: Int get() = chats.count { it.unreadCount > 0 }
}

/** My chats. Reloads when a message arrives anywhere, so order and unread counts stay current. */
class ChatListViewModel(
    private val chats: ChatRepository,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatListUiState())
    val state: StateFlow<ChatListUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var soonJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            socket.events.collect { event ->
                if (event.type == ChatValues.SOCKET_MESSAGE_CREATED || event.type == ChatValues.SOCKET_ROOM_UPDATED) {
                    loadSoon()
                }
            }
        }
        viewModelScope.launch {
            socket.connected.collect { connected -> if (connected && !_state.value.loading) loadSoon() }
        }
        // A chat closed right before this list came back sends its read marker a moment later.
        viewModelScope.launch { chats.reads.collect { loadSoon() } }
    }

    /** [pull]: the user pulled to refresh, so show the spinner. */
    fun load(pull: Boolean = false) {
        loadJob?.cancel()
        _state.update { it.copy(loading = it.chats.isEmpty() && it.error == null && !pull, refreshing = pull) }
        loadJob = viewModelScope.launch {
            when (val result = chats.chats()) {
                is ApiResult.Success -> _state.update {
                    ChatListUiState(chats = result.data, loading = false, refreshing = false, error = null)
                }
                else -> _state.update { it.copy(loading = false, refreshing = false, error = result.toUiText()) }
            }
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
