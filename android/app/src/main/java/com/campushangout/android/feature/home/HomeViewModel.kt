package com.campushangout.android.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.room.RoomRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: Long? = null,
    val rooms: List<RoomSummary> = emptyList(),
    val loading: Boolean = true,
    val error: UiText? = null,
)

/** Explore: categories from the server and the upcoming meetups for the selected one. */
class HomeViewModel(private val rooms: RoomRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        if (_state.value.categories.isEmpty()) {
            viewModelScope.launch {
                val result = rooms.categories()
                if (result is ApiResult.Success) _state.update { it.copy(categories = result.data) }
            }
        }
        loadRooms()
    }

    fun selectCategory(categoryId: Long?) {
        if (categoryId == _state.value.selectedCategoryId) return
        _state.update { it.copy(selectedCategoryId = categoryId, rooms = emptyList()) }
        loadRooms()
    }

    private fun loadRooms() {
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            when (val result = rooms.explore(categoryId = _state.value.selectedCategoryId)) {
                is ApiResult.Success -> _state.update { it.copy(rooms = result.data.items, loading = false) }
                else -> _state.update { it.copy(loading = false, error = result.toUiText()) }
            }
        }
    }
}
