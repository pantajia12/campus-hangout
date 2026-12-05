package com.campushangout.android.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatSummary
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.displayName
import com.campushangout.android.core.model.isMine
import com.campushangout.android.core.model.isSystem
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.chatLocalDateTime
import com.campushangout.android.core.ui.formatChatClock
import com.campushangout.android.core.ui.formatChatShortDate
import com.campushangout.android.core.ui.meetupDateTime
import com.campushangout.android.data.room.HostRequest
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.friends.personLine
import com.campushangout.android.feature.friends.timeAgoText
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate

/**
 * Figma "My chats": every room I am in, most recent activity first, with unread counts.
 * Hosts also see who is waiting to join their rooms at the top, until they accept or decline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    onOpenChat: (Long) -> Unit,
    onOpenRequests: (roomId: Long) -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val viewModel: ChatListViewModel = viewModel {
        ChatListViewModel(container.chatRepository, container.hostRequests, container.chatSocket)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Coming back from a chat: its unread count is now zero.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.chats_title), large = true)
        val error = state.error
        when {
            state.loading -> ChLoading()
            state.chats.isEmpty() && state.requests.isEmpty() && error != null -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.chats_load_error),
                body = error.asString(),
            ) {
                ChButton(text = stringResource(R.string.action_retry), onClick = { viewModel.load() })
            }
            else -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = { viewModel.load(pull = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                ChatList(
                    state = state,
                    onOpenChat = onOpenChat,
                    requestActions = RequestActions(
                        open = onOpenRequests,
                        accept = viewModel::accept,
                        decline = viewModel::decline,
                    ),
                    onGoHome = onGoHome,
                )
            }
        }
    }
}

/** What a join request card can do. */
private class RequestActions(
    val open: (roomId: Long) -> Unit,
    val accept: (HostRequest) -> Unit,
    val decline: (HostRequest) -> Unit,
)

@Composable
private fun ChatList(
    state: ChatListUiState,
    onOpenChat: (Long) -> Unit,
    requestActions: RequestActions,
    onGoHome: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    // Scrollable even when empty, so pull to refresh works on the empty page too.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Spacing.lg),
    ) {
        if (state.requests.isNotEmpty()) {
            item(key = "requests-header") {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.screen).padding(top = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Text(stringResource(R.string.chats_requests_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.chats_requests_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.requestError?.let { error ->
                item(key = "requests-error") {
                    ChErrorText(error.asString(), modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs))
                }
            }
            items(state.requests, key = { "request-${it.request.requestId}" }) { item ->
                JoinRequestCard(
                    item = item,
                    today = today,
                    busy = item.request.requestId in state.busy,
                    actions = requestActions,
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs),
                )
            }
        }
        if (state.chats.isEmpty()) {
            if (state.error == null) {
                item(key = "empty") {
                    ChEmptyState(
                        title = stringResource(R.string.chats_empty_title),
                        body = stringResource(R.string.chats_empty_body),
                        actionLabel = stringResource(R.string.chats_explore),
                        onAction = onGoHome,
                    )
                }
            } else {
                item(key = "chats-error") {
                    ChErrorText(
                        state.error.asString(),
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                    )
                }
            }
            return@LazyColumn
        }
        item(key = "header") {
            ChCard(modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md)) {
                Text(stringResource(R.string.chats_header), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (state.withNewMessages == 0) {
                        stringResource(R.string.chats_all_read)
                    } else {
                        pluralStringResource(R.plurals.chats_new_count, state.withNewMessages, state.withNewMessages)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.error?.let { error ->
            item(key = "error") {
                ChErrorText(error.asString(), modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs))
            }
        }
        items(state.chats, key = { it.roomId }) { chat ->
            ChatRow(chat = chat, today = today, onClick = { onOpenChat(chat.roomId) })
        }
    }
}

@Composable
private fun ChatRow(chat: ChatSummary, today: LocalDate, onClick: () -> Unit) {
    val preview = chat.lastMessage?.let { previewText(it) } ?: stringResource(R.string.chats_no_messages)
    val time = chat.lastMessage?.let { listTime(it, today) }.orEmpty()
    // Several rooms can share a title, so open rooms show their meetup day next to it ("Dec 1").
    val sideLabel = when (chat.status) {
        RoomValues.STATUS_CANCELED -> stringResource(R.string.room_status_canceled)
        RoomValues.STATUS_ENDED -> stringResource(R.string.room_status_ended)
        else -> meetupDateTime(chat.startsAt)?.first?.let { formatChatShortDate(it, today) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChAvatar(name = chat.title, colorIndex = chat.avatarColor, size = 48.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (sideLabel != null) {
                    Spacer(Modifier.width(Spacing.sm))
                    Text(sideLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = preview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (chat.unreadCount > 0) UnreadBadge(chat.unreadCount)
        }
    }
}

/**
 * Someone waiting to join a room I host: who, which room, when, and Accept or Decline right here.
 * Tapping the card opens that room's Join requests.
 */
@Composable
private fun JoinRequestCard(
    item: HostRequest,
    today: LocalDate,
    busy: Boolean,
    actions: RequestActions,
    modifier: Modifier = Modifier,
) {
    val request = item.request
    val applicant = request.applicant
    val asked = timeAgoText(request.requestedAt, today)
    Surface(
        onClick = { actions.open(item.roomId) },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(modifier = Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                ChAvatar(
                    name = request.displayName,
                    colorIndex = applicant?.avatarColor ?: 1,
                    size = 44.dp,
                    anonymous = applicant == null,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        stringResource(R.string.chats_request_line, request.displayName, item.roomTitle),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val line = listOfNotNull(
                        applicant?.let { personLine(it) }?.takeIf { it.isNotEmpty() },
                        asked,
                    ).joinToString(", ")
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
            if (item.roomFull) {
                Text(
                    stringResource(R.string.chats_request_full),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                ChButton(
                    text = stringResource(R.string.join_requests_decline),
                    onClick = { actions.decline(item) },
                    style = ChButtonStyle.Secondary,
                    size = ChButtonSize.Small,
                    loading = busy,
                    modifier = Modifier.weight(1f),
                )
                ChButton(
                    text = stringResource(R.string.join_requests_accept),
                    onClick = { actions.accept(item) },
                    size = ChButtonSize.Small,
                    enabled = !busy && !item.roomFull,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Blue count bubble. Screen readers hear "3 unread" instead of "3". */
@Composable
private fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.chats_unread_count, count)
    Box(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = label }
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/** "Mina: See you at 6", "You: On my way", or a room event in the phone's language. */
@Composable
private fun previewText(message: ChatMessage): String = when {
    message.isSystem -> systemText(message)
    message.isMine -> stringResource(R.string.chats_preview, stringResource(R.string.chat_you), message.content)
    else -> stringResource(R.string.chats_preview, message.sender?.displayName.orEmpty(), message.content)
}

/** The sentence for a SYSTEM message ("Mina joined"). Shared by the chat and the chat list. */
@Composable
fun systemText(message: ChatMessage): String = when (message.systemEvent) {
    ChatValues.EVENT_MEMBER_JOINED -> stringResource(R.string.chat_system_joined, message.content)
    ChatValues.EVENT_MEMBER_LEFT -> stringResource(R.string.chat_system_left, message.content)
    ChatValues.EVENT_ROOM_CANCELED -> stringResource(R.string.chat_system_canceled)
    else -> stringResource(R.string.chat_system_updated)
}

/** Today: "14:05". Yesterday: "Yesterday". Older: "Nov 6". */
@Composable
private fun listTime(message: ChatMessage, today: LocalDate): String {
    val time = chatLocalDateTime(message.createdAt) ?: return ""
    val date = time.toLocalDate()
    return when (date) {
        today -> formatChatClock(time)
        today.minusDays(1) -> stringResource(R.string.chats_yesterday)
        else -> formatChatShortDate(date, today)
    }
}

private const val MAX_BADGE = 99
