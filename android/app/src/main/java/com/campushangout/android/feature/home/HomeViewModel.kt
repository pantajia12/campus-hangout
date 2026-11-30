package com.campushangout.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.room.RoomRepository
import com.campushangout.android.feature.room.RoomCardAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Long? = null,
    val rooms: List<RoomSummary> = emptyList(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val joiningRoomId: Long? = null,
) {
    val selectedCategory: Category? get() = categories.firstOrNull { it.id == selectedCategoryId }

    /** Figma "Popular this week": the three open rooms with the most people. */
    val popular: List<RoomSummary>
        get() = if (selectedCategoryId != null) emptyList() else rooms
            .filter { it.status == RoomValues.STATUS_OPEN }
            .sortedByDescending { it.memberCount }
            .take(POPULAR_COUNT)
}

private const val POPULAR_COUNT = 3

sealed interface HomeEvent {
    data class OpenRoom(val roomId: Long) : HomeEvent
    data class Joined(val roomId: Long) : HomeEvent
    data class OpenChat(val roomId: Long) : HomeEvent
    data class Error(val text: UiText) : HomeEvent
}

/** Explore: categories from the server and the upcoming meetups for the selected one. */
class HomeViewModel(private val rooms: RoomRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = _events.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    /** [quiet] keeps the current list on screen while reloading (returning from a room). */
    fun refresh(quiet: Boolean = false) {
        if (_state.value.categories.isEmpty()) {
            viewModelScope.launch {
                val result = rooms.categories()
                if (result is ApiResult.Success) _state.update { it.copy(categories = result.data) }
            }
        }
        loadRooms(quiet)
    }

    fun selectCategory(categoryId: Long?) {
        if (categoryId == _state.value.selectedCategoryId) return
        _state.update { it.copy(selectedCategoryId = categoryId, rooms = emptyList()) }
        loadRooms(quiet = false)
    }

    /** The card button. Rooms that need a nickname or the host's approval open the details instead. */
    fun onCardAction(room: RoomSummary, action: RoomCardAction) {
        when (action) {
            RoomCardAction.OpenChat -> _events.trySend(HomeEvent.OpenChat(room.id))
            RoomCardAction.Join -> if (room.mode == RoomValues.MODE_ANONYMOUS) {
                _events.trySend(HomeEvent.OpenRoom(room.id))
            } else {
                join(room.id)
            }
            else -> _events.trySend(HomeEvent.OpenRoom(room.id))
        }
    }

    private fun join(roomId: Long) {
        if (_state.value.joiningRoomId != null) return
        _state.update { it.copy(joiningRoomId = roomId) }
        viewModelScope.launch {
            when (val result = rooms.join(roomId)) {
                is ApiResult.Success -> if (result.data.myStatus == RoomValues.MY_MEMBER) {
                    _events.send(HomeEvent.Joined(roomId))
                } else {
                    _events.send(HomeEvent.OpenRoom(roomId))
                }
                else -> _events.send(HomeEvent.Error(result.toUiText()))
            }
            _state.update { it.copy(joiningRoomId = null) }
            loadRooms(quiet = true)
        }
    }

    private fun loadRooms(quiet: Boolean) {
        loadJob?.cancel()
        _state.update { it.copy(loading = !quiet || it.rooms.isEmpty(), error = null) }
        loadJob = viewModelScope.launch {
            when (val result = rooms.explore(categoryId = _state.value.selectedCategoryId, size = 50)) {
                is ApiResult.Success -> _state.update { it.copy(rooms = result.data.items, loading = false) }
                else -> _state.update { it.copy(loading = false, error = result.toUiText()) }
            }
        }
    }
}
