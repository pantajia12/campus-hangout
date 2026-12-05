package com.campushangout.android.feature.room

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.isAnonymous
import com.campushangout.android.core.model.isJoined
import com.campushangout.android.core.model.hostHasRequests
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.formatMeetupClock
import com.campushangout.android.core.ui.formatMeetupDate
import com.campushangout.android.core.ui.label
import com.campushangout.android.core.ui.meetupDateTime
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChAvatarStack
import com.campushangout.android.designsystem.component.ChBadge
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIconButton
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer

/** Navigation out of Room details. */
data class RoomDetailActions(
    val back: () -> Unit,
    val joined: (Long) -> Unit,
    val edit: (Long) -> Unit,
    val participants: (Long) -> Unit,
    val openChat: (Long) -> Unit,
    val joinRequests: (Long) -> Unit,
)

private enum class RoomDialog { None, Identity, Leave, Cancel }

/** Figma 09 "Room details" with its default, member, full and host states. */
@Composable
fun RoomDetailScreen(roomId: Long, actions: RoomDetailActions) {
    val container = LocalAppContainer.current
    val viewModel: RoomDetailViewModel = viewModel(key = "room-$roomId") {
        RoomDetailViewModel(roomId, container.roomRepository, container.chatSocket)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf(RoomDialog.None) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            dialog = RoomDialog.None
            when (event) {
                is RoomDetailEvent.Joined -> actions.joined(event.roomId)
                RoomDetailEvent.Left, RoomDetailEvent.Canceled -> actions.back()
            }
        }
    }

    val room = state.room
    Scaffold(
        topBar = {
            ChTopAppBar(
                title = stringResource(R.string.room_details_title),
                onBack = actions.back,
                actions = {
                    if (room != null && room.isJoined) {
                        Box {
                            ChIconButton(ChIcons.More, stringResource(R.string.room_menu), onClick = { menuOpen = true })
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.room_menu_participants)) },
                                    onClick = {
                                        menuOpen = false
                                        actions.participants(roomId)
                                    },
                                )
                                if (room.myStatus == RoomValues.MY_HOST) {
                                    if (room.hostHasRequests) {
                                        DropdownMenuItem(
                                            text = { Text(joinRequestsLabel(room.pendingRequestCount)) },
                                            onClick = {
                                                menuOpen = false
                                                actions.joinRequests(roomId)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.room_menu_edit)) },
                                        onClick = {
                                            menuOpen = false
                                            actions.edit(roomId)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.room_menu_cancel), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            dialog = RoomDialog.Cancel
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.room_menu_leave), color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            menuOpen = false
                                            dialog = RoomDialog.Leave
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (room != null) {
                JoinBar(
                    room = room,
                    working = state.working,
                    // While the nickname dialog is open, its error is shown inside the dialog instead.
                    error = if (dialog == RoomDialog.Identity) null else state.actionError?.asString(),
                    onJoin = { if (room.isAnonymous) dialog = RoomDialog.Identity else viewModel.join(null) },
                    onCancelRequest = viewModel::cancelRequest,
                    onOpenChat = { actions.openChat(roomId) },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val loadError = state.loadError
        when {
            state.loading -> ChLoading(modifier = Modifier.padding(padding))
            room == null -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.room_load_error),
                body = loadError?.asString().orEmpty(),
                modifier = Modifier.padding(padding),
            ) {
                ChButton(text = stringResource(R.string.action_retry), onClick = viewModel::load)
                ChButton(text = stringResource(R.string.back_to_home), onClick = actions.back, style = ChButtonStyle.Secondary)
            }
            else -> RoomBody(
                room = room,
                onParticipants = { if (room.isJoined) actions.participants(roomId) },
                onJoinRequests = { actions.joinRequests(roomId) },
                modifier = Modifier.padding(padding),
            )
        }
    }

    val current = room
    when (dialog) {
        RoomDialog.Identity -> if (current != null) IdentityDialog(
            working = state.working,
            error = state.actionError?.asString(),
            onEdit = viewModel::clearActionError,
            onJoin = viewModel::join,
            onDismiss = {
                viewModel.clearActionError()
                dialog = RoomDialog.None
            },
        )
        RoomDialog.Leave -> if (current != null) ChDialog(
            title = stringResource(R.string.leave_title),
            body = stringResource(R.string.leave_body, current.title),
            confirmLabel = stringResource(R.string.leave_confirm),
            onConfirm = viewModel::leave,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { dialog = RoomDialog.None },
            destructive = true,
            loading = state.working,
        )
        RoomDialog.Cancel -> if (current != null) ChDialog(
            title = stringResource(R.string.cancel_room_title),
            body = stringResource(R.string.cancel_room_body),
            confirmLabel = stringResource(R.string.cancel_room_confirm),
            onConfirm = viewModel::cancelRoom,
            dismissLabel = stringResource(R.string.cancel_room_keep),
            onDismiss = { dialog = RoomDialog.None },
            destructive = true,
            loading = state.working,
        )
        RoomDialog.None -> Unit
    }
}

@Composable
private fun RoomBody(
    room: RoomDetail,
    onParticipants: () -> Unit,
    onJoinRequests: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateTime = meetupDateTime(room.startsAt)
    val anonymous = room.isAnonymous
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            ChBadge(text = room.category.label())
            if (anonymous) ChBadge(text = stringResource(R.string.room_tag_anonymous), icon = ChIcons.Mask)
            StatusBadge(status = room.status)
        }
        Text(text = room.title, style = MaterialTheme.typography.headlineSmall)
        if (room.hostHasRequests) {
            JoinRequestsCard(count = room.pendingRequestCount ?: 0, onOpen = onJoinRequests)
        }
        room.host?.let { host ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChAvatar(name = host.displayName, colorIndex = host.avatarColor, anonymous = anonymous)
                Spacer(Modifier.width(Spacing.md))
                // Everyone here is a verified student, so no "verified" line (team decision in Figma).
                Text(stringResource(R.string.room_host_line, host.displayName), style = MaterialTheme.typography.titleSmall)
            }
        }
        if (dateTime != null) {
            InfoLine(icon = ChIcons.Calendar, text = formatMeetupDate(dateTime.first))
            InfoLine(icon = ChIcons.Clock, text = stringResource(R.string.room_time_kst, formatMeetupClock(dateTime.second)))
        }
        InfoLine(icon = ChIcons.Pin, text = room.location)
        val spots = (room.maxMembers - room.memberCount).coerceAtLeast(0)
        InfoLine(
            icon = ChIcons.People,
            text = if (spots == 0) {
                stringResource(R.string.room_participants_full, room.memberCount, room.maxMembers)
            } else {
                stringResource(R.string.room_participants_spots, room.memberCount, room.maxMembers, spots)
            },
        )
        if (room.description.isNotBlank()) {
            Text(stringResource(R.string.room_about_plan), style = MaterialTheme.typography.titleSmall)
            Text(room.description, style = MaterialTheme.typography.bodyMedium)
        }
        Column(
            modifier = Modifier.fillMaxWidth().clickable(enabled = room.isJoined, onClick = onParticipants),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(stringResource(R.string.room_participants_count, room.memberCount), style = MaterialTheme.typography.titleSmall)
            ChAvatarStack(
                people = room.memberPreview.take(3).map { it.displayName to it.avatarColor },
                anonymous = anonymous,
                size = 36.dp,
                ring = false,
                extra = (room.memberCount - room.memberPreview.take(3).size).coerceAtLeast(0),
            )
        }
    }
}

/** Host of an approval room: how many people are waiting, and the way to answer them. */
@Composable
private fun JoinRequestsCard(count: Int, onOpen: () -> Unit) {
    ChCard {
        Text(stringResource(R.string.join_requests_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = if (count == 0) {
                stringResource(R.string.join_requests_card_none)
            } else {
                pluralStringResource(R.plurals.join_requests_card_waiting, count, count)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChButton(
            text = stringResource(R.string.join_requests_review),
            onClick = onOpen,
            style = if (count == 0) ChButtonStyle.Secondary else ChButtonStyle.Primary,
            size = ChButtonSize.Small,
            fillWidth = false,
        )
    }
}

/** "Join requests (2)", or without a number when nobody is waiting. Shared with the chat's room menu. */
@Composable
fun joinRequestsLabel(count: Int?): String =
    if (count == null || count == 0) {
        stringResource(R.string.join_requests_title)
    } else {
        stringResource(R.string.join_requests_menu_count, count)
    }

/** White bar at the bottom with one note and the main action. */
@Composable
private fun JoinBar(
    room: RoomDetail,
    working: Boolean,
    error: String?,
    onJoin: () -> Unit,
    onCancelRequest: () -> Unit,
    onOpenChat: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                val (note, button) = when {
                    room.isJoined -> R.string.room_note_member to R.string.room_open_chat
                    room.status == RoomValues.STATUS_CANCELED -> R.string.room_note_canceled to R.string.room_status_canceled
                    room.status == RoomValues.STATUS_ENDED -> R.string.room_note_ended to R.string.room_status_ended
                    room.myStatus == RoomValues.MY_PENDING -> R.string.room_note_pending to R.string.room_cancel_request
                    room.status == RoomValues.STATUS_FULL -> R.string.room_note_full to R.string.room_full
                    room.joinPolicy == RoomValues.POLICY_APPROVAL -> R.string.room_note_approval to R.string.room_ask_to_join
                    else -> R.string.room_note_join to R.string.room_join_hangout
                }
                Text(
                    text = if (note == R.string.room_note_full) stringResource(note, room.maxMembers) else stringResource(note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { ChErrorText(it) }
                when {
                    room.isJoined -> ChButton(text = stringResource(button), onClick = onOpenChat)
                    room.myStatus == RoomValues.MY_PENDING -> ChButton(
                        text = stringResource(button),
                        onClick = onCancelRequest,
                        style = ChButtonStyle.Secondary,
                        loading = working,
                    )
                    room.status == RoomValues.STATUS_OPEN -> ChButton(text = stringResource(button), onClick = onJoin, loading = working)
                    else -> ChButton(text = stringResource(button), onClick = {}, enabled = false)
                }
            }
        }
    }
}

/**
 * Anonymous rooms: pick the nickname others will see. If the nickname is taken, the dialog stays
 * open with the error so the user can type another one (team decision in Figma).
 */
@Composable
private fun IdentityDialog(
    working: Boolean,
    error: String?,
    onEdit: () -> Unit,
    onJoin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var nickname by rememberSaveable { mutableStateOf("") }
    val valid = nickname.trim().length in RoomValues.NICKNAME_MIN..RoomValues.NICKNAME_MAX
    ChDialog(
        title = stringResource(R.string.identity_title),
        body = stringResource(R.string.identity_body),
        confirmLabel = stringResource(R.string.room_join_hangout),
        onConfirm = { onJoin(nickname.trim()) },
        dismissLabel = stringResource(R.string.action_cancel),
        onDismiss = onDismiss,
        loading = working,
        confirmEnabled = valid,
        icon = ChIcons.Mask,
    ) {
        ChTextField(
            value = nickname,
            onValueChange = {
                if (it.length <= RoomValues.NICKNAME_MAX) nickname = it
                onEdit()
            },
            label = stringResource(R.string.identity_nickname),
            helper = stringResource(R.string.identity_nickname_rule, RoomValues.NICKNAME_MIN, RoomValues.NICKNAME_MAX),
            error = error,
        )
    }
}
