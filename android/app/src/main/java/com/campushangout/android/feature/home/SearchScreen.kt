package com.campushangout.android.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.label
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.room.RoomRepository
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.room.RoomCard
import com.campushangout.android.feature.room.RoomCardAction
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val categories: List<Category> = emptyList(),
    /** What the results are for: the typed words or a category name. Null before the first search. */
    val searchedFor: String? = null,
    val results: List<RoomSummary> = emptyList(),
    val loading: Boolean = false,
    val error: UiText? = null,
)

class SearchViewModel(private val rooms: RoomRepository) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val result = rooms.categories()
            if (result is ApiResult.Success) _state.update { it.copy(categories = result.data) }
        }
    }

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    fun search() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        run(label = query) { rooms.explore(query = query, size = 50) }
    }

    fun searchCategory(category: Category, label: String) = run(label = label) { rooms.explore(categoryId = category.id, size = 50) }

    /** "All" in the category list: every upcoming room (team decision in Figma). */
    fun searchAll(label: String) = run(label = label) { rooms.explore(size = 50) }

    fun clear() = _state.update { it.copy(query = "", searchedFor = null, results = emptyList(), error = null) }

    private fun run(label: String, call: suspend () -> ApiResult<com.campushangout.android.core.model.Page<RoomSummary>>) {
        job?.cancel()
        _state.update { it.copy(loading = true, error = null, searchedFor = label) }
        job = viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> _state.update { it.copy(results = result.data.items, loading = false) }
                else -> _state.update { it.copy(results = emptyList(), loading = false, error = result.toUiText()) }
            }
        }
    }
}

/** Figma "Search rooms" and "No rooms found". */
@Composable
fun SearchScreen(onBack: () -> Unit, onOpenRoom: (Long) -> Unit, onOpenChat: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: SearchViewModel = viewModel { SearchViewModel(container.roomRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.search_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val focusManager = LocalFocusManager.current
        val search = {
            focusManager.clearFocus()
            viewModel.search()
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).clearFocusOnTap(),
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "form") {
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    ChScreenHeader(title = stringResource(R.string.search_title), subtitle = stringResource(R.string.search_body))
                    ChTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        placeholder = stringResource(R.string.search_placeholder),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                    )
                    ChButton(text = stringResource(R.string.search_button), onClick = { search() }, icon = ChIcons.Search)
                }
            }
            val searched = state.searchedFor
            when {
                state.loading -> item(key = "loading") { ChLoading() }
                searched == null -> {
                    item(key = "try") { Text(stringResource(R.string.search_try_category), style = MaterialTheme.typography.titleSmall) }
                    item(key = "all") {
                        val allLabel = stringResource(R.string.category_all)
                        ChButton(text = allLabel, onClick = { viewModel.searchAll(allLabel) }, style = ChButtonStyle.Secondary)
                    }
                    items(state.categories, key = { it.id }) { category ->
                        val label = category.label()
                        ChButton(
                            text = label,
                            onClick = { viewModel.searchCategory(category, label) },
                            style = ChButtonStyle.Secondary,
                        )
                    }
                    item(key = "home") {
                        ChButton(text = stringResource(R.string.back_to_home), onClick = onBack, style = ChButtonStyle.Text)
                    }
                }
                state.error != null -> {
                    val error = state.error
                    item(key = "error") { ChErrorText(error?.asString().orEmpty()) }
                }
                state.results.isEmpty() -> item(key = "none") {
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        ChScreenHeader(
                            title = stringResource(R.string.search_none_title),
                            subtitle = stringResource(R.string.search_none_body, searched),
                        )
                        ChButton(text = stringResource(R.string.search_again), onClick = viewModel::clear)
                        ChButton(text = stringResource(R.string.search_explore_all), onClick = onBack, style = ChButtonStyle.Secondary)
                    }
                }
                else -> {
                    item(key = "header") {
                        Text(stringResource(R.string.search_results_for, searched), style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.results, key = { it.id }) { room ->
                        RoomCard(
                            room = room,
                            onClick = { onOpenRoom(room.id) },
                            onAction = { action -> if (action == RoomCardAction.OpenChat) onOpenChat(room.id) else onOpenRoom(room.id) },
                        )
                    }
                }
            }
        }
    }
}
