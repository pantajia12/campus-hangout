package com.campushangout.android.feature.room

import androidx.compose.foundation.layout.Arrangement
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.feature.friends.SendKnockSheet
import com.campushangout.android.core.model.UserSummary
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.MemberView
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.isAnonymous
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.formatMeetupTime
import com.campushangout.android.core.ui.label
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.room.RoomRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChIconButton
import com.campushangout.android.designsystem.component.ChSegmented
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Loads one thing and keeps loading / error / data together. Used by the small screens below. */
data class LoadState<T>(val data: T? = null, val loading: Boolean = true, val error: UiText? = null)

class RoomLoaderViewModel<T>(private val loader: suspend () -> ApiResult<T>) : ViewModel() {
    private val _state = MutableStateFlow(LoadState<T>())
    val state: StateFlow<LoadState<T>> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = it.data == null, error = null) }
        viewModelScope.launch {
            when (val result = loader()) {
                is ApiResult.Success -> _state.update { LoadState(data = result.data, loading = false) }
                else -> _state.update { it.copy(loading = false, error = result.toUiText()) }
            }
        }
    }
}

@Composable
private inline fun <reified T> rememberLoader(
    key: String,
    noinline loader: suspend (RoomRepository) -> ApiResult<T>,
): RoomLoaderViewModel<T> {
    val rooms = LocalAppContainer.current.roomRepository
    return viewModel(key = key) { RoomLoaderViewModel { loader(rooms) } }
}

/** Figma "Your room is ready" after creating a room. */
@Composable
fun RoomCreatedScreen(roomId: Long, onViewRoom: () -> Unit, onOpenChat: () -> Unit, onBack: () -> Unit) {
    val loader = rememberLoader("room-created-$roomId") { it.detail(roomId) }
    val state by loader.state.collectAsStateWithLifecycle()
    ResultPage(
        title = stringResource(R.string.room_ready_title),
        body = stringResource(R.string.room_ready_body),
        room = state.data,
        line = state.data?.let { "${it.category.label()}, ${formatMeetupTime(it.startsAt)}" },
        onBack = onBack,
    ) {
        ChButton(text = stringResource(R.string.room_view_my_room), onClick = onViewRoom)
        ChButton(text = stringResource(R.string.room_open_chat), onClick = onOpenChat, style = ChButtonStyle.Secondary)
    }
}

/** Figma "You're in!" after joining. */
@Composable
fun JoinedScreen(roomId: Long, onOpenChat: () -> Unit, onHome: () -> Unit) {
    val loader = rememberLoader("room-joined-$roomId") { it.detail(roomId) }
    val state by loader.state.collectAsStateWithLifecycle()
    val room = state.data
    ResultPage(
        title = stringResource(R.string.joined_title),
        body = if (room?.myNickname != null && room.isAnonymous) {
            stringResource(R.string.joined_body_nickname, room.myNickname)
        } else {
            stringResource(R.string.joined_body)
        },
        room = room,
        line = room?.let { stringResource(R.string.joined_line, it.memberCount, it.maxMembers) },
        onBack = onHome,
    ) {
        ChButton(text = stringResource(R.string.room_open_chat), onClick = onOpenChat)
        ChButton(text = stringResource(R.string.back_to_home), onClick = onHome, style = ChButtonStyle.Secondary)
    }
}

@Composable
private fun ResultPage(
    title: String,
    body: String,
    room: RoomDetail?,
    line: String?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit,
) {
    Scaffold(
        // A close button at the top right instead of a back arrow: this page ends a flow (team decision in Figma).
        topBar = {
            ChTopAppBar(
                title = "",
                actions = { ChIconButton(ChIcons.Close, stringResource(R.string.action_close), onBack) },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ChScreenHeader(title = title, subtitle = body)
            ChCard {
                if (room == null) {
                    ChLoading(modifier = Modifier.height(80.dp))
                } else {
                    Text(room.title, style = MaterialTheme.typography.titleMedium)
                    if (line != null) {
                        Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    actions()
                }
            }
        }
    }
}

/** My rooms: rooms I host (to manage them) and rooms I joined, in two tabs. */
@Composable
fun MyRoomsScreen(
    onBack: () -> Unit,
    onOpenRoom: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
    onExplore: () -> Unit,
    onCreate: () -> Unit,
) {
    var hosting by rememberSaveable { mutableStateOf(true) }
    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.my_rooms_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ChSegmented(
                options = listOf(
                    stringResource(R.string.my_rooms_hosting) to null,
                    stringResource(R.string.my_rooms_joined) to null,
                ),
                selectedIndex = if (hosting) 0 else 1,
                onSelect = { hosting = it == 0 },
                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
            )
            MyRoomsList(
                role = if (hosting) RoomValues.ROLE_HOST else RoomValues.ROLE_MEMBER,
                onOpenRoom = onOpenRoom,
                onOpenChat = onOpenChat,
                onEmptyAction = if (hosting) onCreate else onExplore,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MyRoomsList(
    role: String,
    onOpenRoom: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loader = rememberLoader<List<RoomSummary>>("my-rooms-$role") { rooms ->
        when (val result = rooms.myRooms(role = role)) {
            is ApiResult.Success -> ApiResult.Success(result.data.items)
            is ApiResult.Failure -> result
            is ApiResult.NetworkError -> result
        }
    }
    val state by loader.state.collectAsStateWithLifecycle()
    LaunchedEffect(role) { loader.load() }
    val hosting = role == RoomValues.ROLE_HOST
    val data = state.data
    val error = state.error
    when {
        state.loading -> ChLoading(modifier = modifier)
        data == null -> ChStatusPage(
            standalone = false,
            title = stringResource(R.string.home_error_title),
            body = error?.asString().orEmpty(),
            modifier = modifier,
        ) { ChButton(text = stringResource(R.string.action_retry), onClick = loader::load) }
        data.isEmpty() -> ChEmptyState(
            title = stringResource(if (hosting) R.string.my_rooms_hosting_empty_title else R.string.my_rooms_empty_title),
            body = stringResource(if (hosting) R.string.my_rooms_hosting_empty_body else R.string.my_rooms_empty_body),
            icon = ChIcons.HomeOutline,
            actionLabel = stringResource(if (hosting) R.string.create_room_title else R.string.search_explore_all),
            onAction = onEmptyAction,
            modifier = modifier,
        )
        else -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(data, key = { it.id }) { room ->
                RoomCard(
                    room = room,
                    onClick = { onOpenRoom(room.id) },
                    onAction = { action -> if (action == RoomCardAction.OpenChat) onOpenChat(room.id) else onOpenRoom(room.id) },
                )
            }
        }
    }
}

/** Figma "Participants (6)": members of a room I am in. */
@Composable
fun ParticipantsScreen(roomId: Long, onBack: () -> Unit, onKnockSent: (name: String) -> Unit) {
    var knockTarget by remember { mutableStateOf<UserSummary?>(null) }
    val loader = rememberLoader("participants-$roomId") { it.members(roomId) }
    val state by loader.state.collectAsStateWithLifecycle()
    val members = state.data

    Scaffold(
        topBar = {
            ChTopAppBar(
                title = if (members == null) {
                    stringResource(R.string.room_menu_participants)
                } else {
                    stringResource(R.string.participants_title, members.size)
                },
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val error = state.error
        when {
            state.loading -> ChLoading(modifier = Modifier.padding(padding))
            members == null -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.room_load_error),
                body = error?.asString().orEmpty(),
                modifier = Modifier.padding(padding),
            ) { ChButton(text = stringResource(R.string.action_retry), onClick = loader::load) }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(members, key = { it.memberId }) { member ->
                    MemberRow(member = member, onKnock = { knockTarget = it })
                }
                item(key = "note") {
                    Text(
                        text = stringResource(R.string.participants_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    knockTarget?.let { person ->
        SendKnockSheet(
            person = person,
            onDismiss = { knockTarget = null },
            onSent = {
                knockTarget = null
                onKnockSent(person.displayName)
            },
        )
    }
}

@Composable
private fun MemberRow(member: MemberView, onKnock: (UserSummary) -> Unit) {
    val anonymous = member.userId == null && !member.isMe
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChAvatar(name = member.displayName, colorIndex = member.avatarColor, size = 44.dp, anonymous = anonymous)
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(member.displayName, style = MaterialTheme.typography.titleSmall)
            val role = listOfNotNull(
                stringResource(R.string.participants_host).takeIf { member.role == RoomValues.ROLE_HOST },
                stringResource(R.string.participants_you).takeIf { member.isMe },
            ).joinToString(", ")
            if (role.isNotEmpty()) {
                Text(role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Knocks use real names, so anonymous members (no user id) cannot be knocked on.
        val userId = member.userId
        if (userId != null && !member.isMe) {
            ChButton(
                text = stringResource(R.string.knock_action),
                onClick = { onKnock(UserSummary(userId, member.displayName, avatarColor = member.avatarColor)) },
                icon = ChIcons.Knock,
                style = ChButtonStyle.Tonal,
                size = ChButtonSize.Small,
                fillWidth = false,
            )
        }
    }
}
