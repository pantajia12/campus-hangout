package com.campushangout.android.feature.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.room.RoomRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoomDetailUiState(
    val room: RoomDetail? = null,
    val loading: Boolean = true,
    val loadError: UiText? = null,
    val working: Boolean = false,
    val actionError: UiText? = null,
)

sealed interface RoomDetailEvent {
    data class Joined(val roomId: Long) : RoomDetailEvent
    data object Left : RoomDetailEvent
    data object Canceled : RoomDetailEvent
}

class RoomDetailViewModel(
    private val roomId: Long,
    private val rooms: RoomRepository,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(RoomDetailUiState())
    val state: StateFlow<RoomDetailUiState> = _state.asStateFlow()

    private val _events = Channel<RoomDetailEvent>(Channel.BUFFERED)
    val events: Flow<RoomDetailEvent> = _events.receiveAsFlow()

    init {
        load()
        // Live changes: plan edited, someone joined or left, my request was accepted or declined.
        viewModelScope.launch {
            socket.events
                .filter { it.roomId == roomId && it.type in LIVE_EVENTS }
                .collect { if (!_state.value.working) load() }
        }
    }

    fun load() {
        _state.update { it.copy(loading = it.room == null, loadError = null) }
        viewModelScope.launch {
            when (val result = rooms.detail(roomId)) {
                is ApiResult.Success -> _state.update { it.copy(room = result.data, loading = false) }
                else -> _state.update { it.copy(loading = false, loadError = result.toUiText()) }
            }
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    /** [nickname] is required in anonymous rooms. */
    fun join(nickname: String?) = act {
        when (val result = rooms.join(roomId, nickname)) {
            is ApiResult.Success -> {
                if (result.data.myStatus == RoomValues.MY_MEMBER) _events.send(RoomDetailEvent.Joined(roomId))
                null
            }
            else -> result.toUiText()
        }
    }

    fun cancelRequest() = act {
        val result = rooms.cancelJoinRequest(roomId)
        if (result is ApiResult.Success) null else result.toUiText()
    }

    fun leave() = act {
        val result = rooms.leave(roomId)
        if (result is ApiResult.Success) {
            _events.send(RoomDetailEvent.Left)
            null
        } else {
            result.toUiText()
        }
    }

    fun cancelRoom() = act {
        val result = rooms.cancel(roomId)
        if (result is ApiResult.Success) {
            _events.send(RoomDetailEvent.Canceled)
            null
        } else {
            result.toUiText()
        }
    }

    private companion object {
        val LIVE_EVENTS = setOf(
            ChatValues.SOCKET_ROOM_UPDATED,
            ChatValues.SOCKET_JOIN_REQUEST_DECIDED,
            // Host: a new request changes the "waiting" count.
            ChatValues.SOCKET_JOIN_REQUEST_CREATED,
            ChatValues.SOCKET_MESSAGE_CREATED,
        )
    }

    /** Runs one action, shows its error if any, and reloads the room so every badge is current. */
    private fun act(block: suspend () -> UiText?) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, actionError = null) }
        viewModelScope.launch {
            val error = block()
            _state.update { it.copy(working = false, actionError = error) }
            load()
        }
    }
}
