package com.campushangout.android.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.ReportTarget
import com.campushangout.android.core.model.ReportValues
import com.campushangout.android.core.model.RoomDetail
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.model.isAnonymous
import com.campushangout.android.core.model.isMine
import com.campushangout.android.core.model.isSystem
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.formatChatClock
import com.campushangout.android.core.ui.formatChatDay
import com.campushangout.android.core.ui.formatMeetupTime
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIconButton
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.report.ReportSheet
import com.campushangout.android.push.PushNotifications
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Navigation out of a chat room. */
data class ChatRoomActions(
    val back: () -> Unit,
    val roomDetails: (Long) -> Unit,
    val participants: (Long) -> Unit,
    /** Snackbar text, for example after a report was sent. */
    val showMessage: (String) -> Unit = {},
)

private enum class ChatDialog { None, Leave, Cancel, Block }

/** Figma "Chat room" (real-name and anonymous) and the 1:1 chat with a friend. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(roomId: Long, actions: ChatRoomActions) {
    val container = LocalAppContainer.current
    val viewModel: ChatRoomViewModel = viewModel(key = "chat-$roomId") {
        ChatRoomViewModel(
            roomId,
            container.chatRepository,
            container.roomRepository,
            container.chatSocket,
            container.friendRepository,
            container.blockRepository,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf("") }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf(ChatDialog.None) }
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var peerMenuOpen by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    // Short drops (opening the screen, switching networks) are not worth a banner.
    var offlineBanner by remember { mutableStateOf(false) }
    LaunchedEffect(state.connected) {
        if (state.connected) {
            offlineBanner = false
        } else {
            delay(OFFLINE_BANNER_DELAY_MS)
            offlineBanner = true
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResumed()
        // This chat is on screen: its notification has done its job.
        PushNotifications.clearChat(context, roomId)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPaused() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            dialog = ChatDialog.None
            when (event) {
                ChatRoomEvent.Left -> actions.back()
                is ChatRoomEvent.Blocked -> {
                    actions.showMessage(context.getString(R.string.block_done, event.name))
                    if (state.isDirect) actions.back()
                }
            }
        }
    }

    val room = state.room
    Scaffold(
        topBar = {
            ChTopAppBar(
                title = room?.title ?: state.peer?.name.orEmpty(),
                subtitle = room?.let { headerLine(it) },
                onBack = actions.back,
                // A 1:1 chat has no room details to open.
                onTitleClick = if (room != null) ({ actions.roomDetails(roomId) }) else null,
                actions = {
                    if (room != null && !state.notMember) {
                        ChIconButton(ChIcons.More, stringResource(R.string.chat_room_menu), onClick = {
                            focusManager.clearFocus()
                            menuOpen = true
                        })
                    }
                    if (state.peer?.userId != null) {
                        ChIconButton(ChIcons.More, stringResource(R.string.chat_room_menu), onClick = {
                            focusManager.clearFocus()
                            peerMenuOpen = true
                        })
                    }
                },
            )
        },
        bottomBar = {
            if (state.ready && !state.notMember && state.loadError == null) {
                ChatInputBar(
                    draft = draft,
                    onDraftChange = { if (it.length <= ChatValues.BODY_MAX) draft = it },
                    canSend = state.canSend,
                    onSend = {
                        viewModel.send(draft)
                        draft = ""
                    },
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        val loadError = state.loadError
        when {
            state.loading -> ChLoading(modifier = Modifier.padding(padding))
            state.notMember -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.chat_not_member_title),
                body = stringResource(R.string.chat_not_member_body),
                modifier = Modifier.padding(padding),
            ) {
                ChButton(text = stringResource(R.string.chat_view_room), onClick = { actions.roomDetails(roomId) })
                ChButton(text = stringResource(R.string.action_back), onClick = actions.back, style = ChButtonStyle.Secondary)
            }
            loadError != null -> ChStatusPage(
                standalone = false,
                title = stringResource(R.string.chat_load_error),
                body = loadError.asString(),
                modifier = Modifier.padding(padding),
            ) {
                ChButton(text = stringResource(R.string.action_retry), onClick = viewModel::load)
                ChButton(text = stringResource(R.string.action_back), onClick = actions.back, style = ChButtonStyle.Secondary)
            }
            else -> Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                if (offlineBanner) Banner(stringResource(R.string.chat_reconnecting))
                state.actionError?.let { error ->
                    ChErrorText(
                        text = error.asString(),
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                    )
                }
                MessageList(
                    state = state,
                    anonymous = room?.isAnonymous == true,
                    onLoadOlder = viewModel::loadOlder,
                    onRetry = viewModel::retry,
                    onDiscard = viewModel::discard,
                    onReport = { message ->
                        focusManager.clearFocus()
                        val sender = message.sender
                        reportTarget = ReportTarget(
                            type = ReportValues.TARGET_MESSAGE,
                            id = message.id,
                            label = context.getString(R.string.report_target_message, sender?.displayName.orEmpty()),
                            // Anonymous rooms hide who wrote it, so only the message can be reported there.
                            userId = sender?.userId?.takeIf { !sender.isMe },
                            personName = sender?.displayName,
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (menuOpen && room != null) {
        ModalBottomSheet(
            onDismissRequest = { menuOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RoomMenu(
                room = room,
                onClose = { menuOpen = false },
                onDetails = {
                    menuOpen = false
                    actions.roomDetails(roomId)
                },
                onParticipants = {
                    menuOpen = false
                    actions.participants(roomId)
                },
                onLeave = {
                    menuOpen = false
                    viewModel.clearActionError()
                    dialog = ChatDialog.Leave
                },
                onCancel = {
                    menuOpen = false
                    viewModel.clearActionError()
                    dialog = ChatDialog.Cancel
                },
                onReport = {
                    menuOpen = false
                    reportTarget = ReportTarget(ReportValues.TARGET_ROOM, roomId, context.getString(R.string.report_target_room, room.title))
                },
            )
        }
    }

    val peer = state.peer
    if (peerMenuOpen && peer?.userId != null) {
        ModalBottomSheet(
            onDismissRequest = { peerMenuOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(bottom = Spacing.xl)) {
                MenuItem(stringResource(R.string.report_user_action, peer.name), destructive = true, onClick = {
                    peerMenuOpen = false
                    reportTarget = ReportTarget(ReportValues.TARGET_USER, peer.userId, peer.name, userId = peer.userId, personName = peer.name)
                })
                MenuItem(stringResource(R.string.block_action, peer.name), destructive = true, onClick = {
                    peerMenuOpen = false
                    viewModel.clearActionError()
                    dialog = ChatDialog.Block
                })
            }
        }
    }

    reportTarget?.let { target ->
        ReportSheet(
            target = target,
            onDone = { text ->
                reportTarget = null
                actions.showMessage(text)
            },
            onDismiss = { reportTarget = null },
            onBlocked = {
                if (state.isDirect) actions.back() else viewModel.load()
            },
        )
    }

    when (dialog) {
        ChatDialog.Leave -> if (room != null) ChDialog(
            title = stringResource(R.string.leave_title),
            body = stringResource(R.string.leave_body, room.title),
            confirmLabel = stringResource(R.string.leave_confirm),
            onConfirm = viewModel::leave,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { dialog = ChatDialog.None },
            destructive = true,
            loading = state.working,
        )
        ChatDialog.Cancel -> if (room != null) ChDialog(
            title = stringResource(R.string.cancel_room_title),
            body = stringResource(R.string.cancel_room_body),
            confirmLabel = stringResource(R.string.cancel_room_confirm),
            onConfirm = {
                viewModel.cancelMeetup()
                dialog = ChatDialog.None
            },
            dismissLabel = stringResource(R.string.cancel_room_keep),
            onDismiss = { dialog = ChatDialog.None },
            destructive = true,
            loading = state.working,
        )
        ChatDialog.Block -> if (peer?.userId != null) ChDialog(
            title = stringResource(R.string.block_title, peer.name),
            body = stringResource(R.string.block_body),
            confirmLabel = stringResource(R.string.block_confirm),
            onConfirm = {
                viewModel.block(peer.userId, peer.name)
                dialog = ChatDialog.None
            },
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { dialog = ChatDialog.None },
            destructive = true,
            loading = state.working,
            icon = ChIcons.Lock,
        )
        ChatDialog.None -> Unit
    }
}

/** "6 people, Sat, Nov 21, 14:00". */
@Composable
private fun headerLine(room: RoomDetail): String {
    val time = formatMeetupTime(room.startsAt)
    return if (time.isEmpty()) {
        stringResource(R.string.chat_header_people, room.memberCount)
    } else {
        stringResource(R.string.chat_header_line, room.memberCount, time)
    }
}

@Composable
private fun Banner(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
    )
}

/** Newest at the bottom. Older pages load when the top comes into view. */
@Composable
private fun MessageList(
    state: ChatRoomUiState,
    anonymous: Boolean,
    onLoadOlder: () -> Unit,
    onRetry: (Long) -> Unit,
    onDiscard: (Long) -> Unit,
    onReport: (ChatMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(state.messages, state.pending, state.firstUnreadId) {
        buildChatRows(state.messages, state.pending, firstUnreadId = state.firstUnreadId).asReversed()
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    // The list is upside down (index 0 is the newest), so "near the end" means near the top.
    LaunchedEffect(listState, state.hasOlder, state.messages.size) {
        snapshotFlow {
            val info = listState.layoutInfo
            // Before the first layout there are no items yet: not "near the top".
            info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - OLDER_THRESHOLD
        }.collect { nearTop -> if (nearTop && state.hasOlder) onLoadOlder() }
    }

    // Follow new messages when already at the bottom, and always after sending.
    val newest = rows.firstOrNull()
    val newestMine = newest is ChatRow.Pending || (newest is ChatRow.Message && newest.message.isMine)
    // Messages from others that arrived while scrolled up, for the "New messages" button.
    var unseenBelow by remember { mutableIntStateOf(0) }
    LaunchedEffect(newest?.key) {
        if (newest == null) return@LaunchedEffect
        if (listState.firstVisibleItemIndex <= FOLLOW_THRESHOLD || newestMine) {
            listState.animateScrollToItem(0)
        } else if (newest is ChatRow.Message && !newest.message.isSystem) {
            unseenBelow += 1
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { if (it == 0) unseenBelow = 0 }
    }
    // Opening with more unread messages than fit: start at the "read up to here" line instead of the newest.
    var placedAtUnread by remember { mutableStateOf(false) }
    LaunchedEffect(state.firstUnreadId, rows.size) {
        if (placedAtUnread || state.firstUnreadId == null) return@LaunchedEffect
        val lineIndex = rows.indexOf(ChatRow.Unread)
        if (lineIndex < 0) return@LaunchedEffect
        placedAtUnread = true
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.size }.first { it > 0 }
        val farthestVisible = listState.layoutInfo.visibleItemsInfo.last().index
        if (lineIndex > farthestVisible) {
            // The list is upside down: put the line at the bottom edge, then scroll it up near the top.
            listState.scrollToItem(lineIndex)
            listState.scrollBy(-listState.layoutInfo.viewportSize.height * UNREAD_LINE_FROM_TOP)
        }
    }
    val showJump by remember { derivedStateOf { listState.firstVisibleItemIndex > JUMP_THRESHOLD } }

    // Tapping empty space between messages closes the keyboard, like other messengers.
    Box(modifier = modifier.fillMaxWidth().clearFocusOnTap()) {
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
        ) {
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is ChatRow.Day -> DayDivider(formatChatDay(row.date, today))
                    ChatRow.Unread -> UnreadLine()
                    is ChatRow.Message -> if (row.message.isSystem) {
                        SystemLine(row.message)
                    } else {
                        MessageBubbleRow(row = row, anonymous = anonymous, onReport = onReport)
                    }
                    is ChatRow.Pending -> PendingRow(
                        pending = row.pending,
                        onRetry = { onRetry(row.pending.localId) },
                        onDiscard = { onDiscard(row.pending.localId) },
                    )
                }
            }
            item(key = "top") {
                TopOfList(
                    loading = state.loadingOlder,
                    failed = state.olderFailed,
                    reachedStart = !state.hasOlder && state.messages.isNotEmpty(),
                    empty = state.messages.isEmpty() && state.pending.isEmpty(),
                    onRetry = onLoadOlder,
                )
            }
        }
        if (showJump || unseenBelow > 0) {
            ChButton(
                text = if (unseenBelow > 0) {
                    pluralStringResource(R.plurals.chat_new_below, unseenBelow, unseenBelow)
                } else {
                    stringResource(R.string.chat_latest)
                },
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                style = ChButtonStyle.Secondary,
                size = ChButtonSize.Small,
                fillWidth = false,
                icon = ChIcons.ChevronDown,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.md),
            )
        }
    }
}

@Composable
private fun TopOfList(loading: Boolean, failed: Boolean, reachedStart: Boolean, empty: Boolean, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md), contentAlignment = Alignment.Center) {
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.chat_older_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
            }
            empty -> QuietText(stringResource(R.string.chat_empty))
            reachedStart -> QuietText(stringResource(R.string.chat_start))
        }
    }
}

@Composable
private fun QuietText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DayDivider(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.md),
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Where reading stopped last time; the newer messages below it are the ones that were unread. */
@Composable
private fun UnreadLine() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.chat_read_up_to_here),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = Spacing.md),
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
    }
}

/** "Mina joined" and other room events, centered and quiet. */
@Composable
private fun SystemLine(message: ChatMessage) {
    Text(
        text = systemText(message),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        textAlign = TextAlign.Center,
    )
}

private val AVATAR_SIZE = 32.dp
private val BUBBLE_MAX_WIDTH = 280.dp

/**
 * Others: avatar and name on the first message of a run, white bubble (team decision in Figma).
 * Mine: blue bubble on the right. The time shows under the last message of a run.
 */
@Composable
private fun MessageBubbleRow(row: ChatRow.Message, anonymous: Boolean, onReport: (ChatMessage) -> Unit) {
    val message = row.message
    val mine = message.isMine
    val sender = message.sender
    val time = row.time?.let(::formatChatClock)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (row.first) Spacing.md else Spacing.xs),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        if (mine) {
            Bubble(text = message.content, mine = true, first = row.first)
            if (row.last && time != null) TimeText(time)
        } else {
            // Tapping someone's avatar or name opens the report sheet for that message (text stays selectable).
            val reportLabel = stringResource(R.string.report_message_action)
            Row(verticalAlignment = Alignment.Top) {
                if (row.first && sender != null) {
                    ChAvatar(
                        name = sender.displayName,
                        colorIndex = sender.avatarColor,
                        anonymous = anonymous,
                        size = AVATAR_SIZE,
                        photoUrl = sender.photoUrl,
                        modifier = Modifier.clickable(onClickLabel = reportLabel) { onReport(message) },
                    )
                } else {
                    Spacer(Modifier.width(AVATAR_SIZE))
                }
                Spacer(Modifier.width(Spacing.sm))
                Column {
                    if (row.first) {
                        Text(
                            text = sender?.displayName.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(onClickLabel = reportLabel) { onReport(message) }
                                .padding(bottom = Spacing.xs),
                        )
                    }
                    Bubble(text = message.content, mine = false, first = row.first)
                    if (row.last && time != null) TimeText(time)
                }
            }
        }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, first: Boolean, faded: Boolean = false, failed: Boolean = false) {
    val corner = 16.dp
    val tail = if (first) 4.dp else corner
    val shape = if (mine) {
        RoundedCornerShape(topStart = corner, topEnd = tail, bottomEnd = corner, bottomStart = corner)
    } else {
        RoundedCornerShape(topStart = tail, topEnd = corner, bottomEnd = corner, bottomStart = corner)
    }
    val colors = MaterialTheme.colorScheme
    val container = when {
        failed -> colors.surface
        mine -> if (faded) colors.primary.copy(alpha = 0.6f) else colors.primary
        else -> colors.surface
    }
    val content = if (mine && !failed) colors.onPrimary else colors.onSurface
    val border = when {
        failed -> Modifier.border(1.dp, colors.error, shape)
        mine -> Modifier
        else -> Modifier.border(1.dp, colors.outlineVariant, shape)
    }
    SelectionContainer {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = content,
            modifier = Modifier
                .widthIn(max = BUBBLE_MAX_WIDTH)
                .background(container, shape)
                .then(border)
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
    }
}

@Composable
private fun TimeText(time: String) {
    Text(
        text = time,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.xs),
    )
}

/** My message on its way, or one that failed with Retry and Delete. */
@Composable
private fun PendingRow(pending: PendingMessage, onRetry: () -> Unit, onDiscard: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
        horizontalAlignment = Alignment.End,
    ) {
        Bubble(text = pending.content, mine = true, first = false, faded = !pending.failed, failed = pending.failed)
        if (pending.failed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.chat_not_sent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetry) { Text(stringResource(R.string.chat_retry)) }
                TextButton(onClick = onDiscard) { Text(stringResource(R.string.chat_delete)) }
            }
        } else {
            TimeText(stringResource(R.string.chat_sending))
        }
    }
}

/** Message field and send button. A canceled meetup shows why sending is off instead. */
@Composable
private fun ChatInputBar(draft: String, onDraftChange: (String) -> Unit, canSend: Boolean, onSend: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
            HorizontalDivider(color = colors.outlineVariant)
            if (canSend) {
                MessageField(draft = draft, onDraftChange = onDraftChange, onSend = onSend)
            } else {
                Text(
                    text = stringResource(R.string.chat_read_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.lg),
                )
            }
        }
    }
}

@Composable
private fun MessageField(draft: String, onDraftChange: (String) -> Unit, onSend: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.screen, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.Bottom,
        ) {
            val placeholder = stringResource(R.string.chat_input_placeholder)
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = INPUT_MAX_LINES,
                modifier = Modifier.weight(1f),
                decorationBox = { field ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .background(colors.background, RoundedCornerShape(24.dp))
                            .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp))
                            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (draft.isEmpty()) {
                            Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.outline)
                        }
                        field()
                    }
                },
            )
            Spacer(Modifier.width(Spacing.sm))
            val enabled = draft.isNotBlank()
            IconButton(
                onClick = onSend,
                enabled = enabled,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                    disabledContainerColor = colors.outlineVariant,
                    disabledContentColor = colors.surface,
                ),
            ) {
                Icon(painterResource(ChIcons.Send), contentDescription = stringResource(R.string.chat_send))
            }
        }
        if (draft.length > COUNTER_FROM) {
            Text(
                text = stringResource(R.string.chat_counter, draft.length, ChatValues.BODY_MAX),
                style = MaterialTheme.typography.labelSmall,
                color = if (draft.length >= ChatValues.BODY_MAX) colors.error else colors.onSurfaceVariant,
                modifier = Modifier.align(Alignment.End).padding(end = Spacing.screen, bottom = Spacing.sm),
            )
        }
    }
}

/** Figma "Room menu" sheet: item names only (team decision in Figma). */
@Composable
private fun RoomMenu(
    room: RoomDetail,
    onClose: () -> Unit,
    onDetails: () -> Unit,
    onParticipants: () -> Unit,
    onLeave: () -> Unit,
    onCancel: () -> Unit,
    onReport: () -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = Spacing.xl)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.screen, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.chat_room_menu),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            ChIconButton(ChIcons.Close, stringResource(R.string.action_close), onClick = onClose)
        }
        MenuItem(stringResource(R.string.chat_menu_details), onClick = onDetails)
        MenuItem(stringResource(R.string.room_menu_participants), onClick = onParticipants)
        val closed = room.status == RoomValues.STATUS_CANCELED || room.status == RoomValues.STATUS_ENDED
        when {
            room.myStatus == RoomValues.MY_HOST && !closed ->
                MenuItem(stringResource(R.string.room_menu_cancel), onClick = onCancel, destructive = true)
            room.myStatus == RoomValues.MY_MEMBER ->
                MenuItem(stringResource(R.string.room_menu_leave), onClick = onLeave, destructive = true)
        }
        if (room.myStatus != RoomValues.MY_HOST) {
            MenuItem(stringResource(R.string.report_room_action), onClick = onReport, destructive = true)
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit, destructive: Boolean = false) {
    Column {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = Spacing.screen))
    }
}

private const val OLDER_THRESHOLD = 5
private const val FOLLOW_THRESHOLD = 2
private const val JUMP_THRESHOLD = 6
// Share of the screen height between the top and the "read up to here" line when a chat opens there.
private const val UNREAD_LINE_FROM_TOP = 0.7f
private const val INPUT_MAX_LINES = 5
private const val COUNTER_FROM = 900
private const val OFFLINE_BANNER_DELAY_MS = 2_000L
