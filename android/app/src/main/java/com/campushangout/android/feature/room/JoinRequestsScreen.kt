package com.campushangout.android.feature.room

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.JoinRequest
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.displayName
import com.campushangout.android.core.model.isClosed
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.room.HostRequests
import com.campushangout.android.data.room.RoomRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChInfoBox
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.friends.personLine
import com.campushangout.android.feature.friends.timeAgoText
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JoinRequestsUiState(
    val room: RoomDetail? = null,
    val requests: List<JoinRequest> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadError: UiText? = null,
    /** An Accept or Decline failed. */
    val actionError: UiText? = null,
    /** Requests with an Accept or Decline in flight. */
    val busy: Set<Long> = emptySet(),
) {
    val isFull: Boolean get() = room != null && room.memberCount >= room.maxMembers
    val isClosed: Boolean get() = room?.isClosed == true
}

/**
 * Host only: people waiting to join an approval room. New requests arrive live on the WebSocket.
 * The room is loaded too, so the screen can show the free seats and block Accept when it is full.
 */
class JoinRequestsViewModel(
    private val roomId: Long,
    private val rooms: RoomRepository,
    private val hostRequests: HostRequests,
    socket: ChatSocket,
) : ViewModel() {

    private val _state = MutableStateFlow(JoinRequestsUiState())
    val state: StateFlow<JoinRequestsUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var soonJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            socket.events
                .filter { it.roomId == roomId && it.type in LIVE_EVENTS }
                .collect { loadSoon() }
        }
        viewModelScope.launch {
            socket.connected.collect { connected -> if (connected && !_state.value.loading) loadSoon() }
        }
    }

    fun load(pull: Boolean = false) {
        loadJob?.cancel()
        _state.update { it.copy(loading = it.room == null && !pull, refreshing = pull, loadError = null) }
        loadJob = viewModelScope.launch {
            val roomCall = async { rooms.detail(roomId) }
            val requests = rooms.joinRequests(roomId)
            val room = roomCall.await()
            _state.update {
                when {
                    room is ApiResult.Success && requests is ApiResult.Success -> it.copy(
                        room = room.data,
                        requests = requests.data,
                        loading = false,
                        refreshing = false,
                    )
                    else -> it.copy(
                        room = (room as? ApiResult.Success)?.data ?: it.room,
                        loading = false,
                        refreshing = false,
                        loadError = (if (room !is ApiResult.Success) room else requests).toUiText(),
                    )
                }
            }
        }
    }

    fun accept(requestId: Long) = decide(requestId) { rooms.acceptRequest(roomId, requestId) }

    fun decline(requestId: Long) = decide(requestId) { rooms.declineRequest(roomId, requestId) }

    private fun decide(requestId: Long, call: suspend () -> ApiResult<Unit>) {
        if (requestId in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + requestId, actionError = null) }
        viewModelScope.launch {
            val result = call()
            // Already answered, or the person canceled their request: it is gone either way.
            val gone = result is ApiResult.Success || (result as? ApiResult.Failure)?.code == "ROOM_REQUEST_NOT_FOUND"
            _state.update { state ->
                val done = state.copy(busy = state.busy - requestId)
                if (gone) {
                    done.copy(requests = done.requests.filterNot { it.requestId == requestId })
                } else {
                    done.copy(actionError = result.toUiText(HOST_REQUEST_ERRORS))
                }
            }
            // Accepting takes a seat, so refresh the count (and the list, if someone else changed it).
            // The Chats tab shows the same requests, so it is refreshed too.
            if (gone) {
                load()
                hostRequests.refresh()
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
        val LIVE_EVENTS = setOf(ChatValues.SOCKET_JOIN_REQUEST_CREATED, ChatValues.SOCKET_ROOM_UPDATED)
    }
}

/** Accept/Decline errors: the default texts are written for the person joining; the host needs other words. */
val HOST_REQUEST_ERRORS: Map<String, Int> = mapOf(
    "ROOM_FULL" to R.string.join_requests_error_full,
    "ROOM_NICKNAME_TAKEN" to R.string.join_requests_error_nickname,
    "ROOM_ALREADY_MEMBER" to R.string.join_requests_error_member,
)

/** Host only: accept or decline the people who asked to join. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinRequestsScreen(roomId: Long, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: JoinRequestsViewModel = viewModel(key = "join-requests-$roomId") {
        JoinRequestsViewModel(roomId, container.roomRepository, container.hostRequests, container.chatSocket)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val room = state.room

    Scaffold(
        topBar = {
            ChTopAppBar(
                title = stringResource(R.string.join_requests_title),
                subtitle = room?.title,
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val loadError = state.loadError
        when {
            state.loading -> ChLoading(modifier = Modifier.padding(padding))
            room == null -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.join_requests_load_error),
                body = loadError?.asString().orEmpty(),
                modifier = Modifier.padding(padding),
            ) {
                ChButton(text = stringResource(R.string.action_retry), onClick = { viewModel.load() })
                ChButton(text = stringResource(R.string.action_back), onClick = onBack, style = ChButtonStyle.Secondary)
            }
            else -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { viewModel.load(pull = true) },
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                RequestList(
                    room = room,
                    state = state,
                    onAccept = viewModel::accept,
                    onDecline = viewModel::decline,
                )
            }
        }
    }
}

@Composable
private fun RequestList(
    room: RoomDetail,
    state: JoinRequestsUiState,
    onAccept: (Long) -> Unit,
    onDecline: (Long) -> Unit,
) {
    val today = remember { LocalDate.now() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "seats") {
            val spots = (room.maxMembers - room.memberCount).coerceAtLeast(0)
            ChInfoBox(
                title = if (spots == 0) {
                    stringResource(R.string.room_participants_full, room.memberCount, room.maxMembers)
                } else {
                    stringResource(R.string.room_participants_spots, room.memberCount, room.maxMembers, spots)
                },
                body = stringResource(
                    when {
                        state.isClosed -> R.string.join_requests_note_closed
                        state.isFull -> R.string.join_requests_note_full
                        else -> R.string.join_requests_note
                    },
                ),
                icon = ChIcons.People,
            )
        }
        (state.actionError ?: state.loadError)?.let { error ->
            item(key = "error") { ChErrorText(error.asString()) }
        }
        if (state.requests.isEmpty()) {
            item(key = "empty") {
                ChEmptyState(
                    title = stringResource(R.string.join_requests_empty_title),
                    body = stringResource(R.string.join_requests_empty_body),
                    icon = ChIcons.People,
                )
            }
        }
        items(state.requests, key = { it.requestId }) { request ->
            val busy = request.requestId in state.busy
            RequestCard(request = request, today = today) {
                ChButton(
                    text = stringResource(R.string.join_requests_decline),
                    onClick = { onDecline(request.requestId) },
                    style = ChButtonStyle.Secondary,
                    loading = busy,
                    modifier = Modifier.weight(1f),
                )
                ChButton(
                    text = stringResource(R.string.join_requests_accept),
                    onClick = { onAccept(request.requestId) },
                    enabled = !busy && !state.isFull && !state.isClosed,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Who asked and when. In anonymous rooms only the nickname is known. */
@Composable
private fun RequestCard(
    request: JoinRequest,
    today: LocalDate,
    actions: @Composable RowScope.() -> Unit,
) {
    val applicant = request.applicant
    val asked = timeAgoText(request.requestedAt, today)
    ChCard {
        Row(modifier = Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            ChAvatar(
                name = request.displayName,
                colorIndex = applicant?.avatarColor ?: 1,
                size = 48.dp,
                anonymous = applicant == null,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    request.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val line = if (applicant != null) {
                    personLine(applicant, asked)
                } else {
                    listOfNotNull(stringResource(R.string.join_requests_nickname), asked).joinToString(", ")
                }
                if (line.isNotEmpty()) {
                    Text(
                        line,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
            actions()
        }
    }
}
