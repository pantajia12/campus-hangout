package com.campushangout.android.feature.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Friend
import com.campushangout.android.core.model.FriendValues
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.Person
import com.campushangout.android.core.model.Recommendation
import com.campushangout.android.core.model.ReportTarget
import com.campushangout.android.core.model.ReportValues
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.chatLocalDateTime
import com.campushangout.android.core.ui.countryName
import com.campushangout.android.core.ui.formatChatClock
import com.campushangout.android.core.ui.formatChatShortDate
import com.campushangout.android.core.ui.resolve
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChBadge
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChSegmented
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.report.ReportSheet
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate
import kotlin.math.roundToInt

/** Figma "Find friends": Recommended, My friends and Knocks, with the Knock sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    onExplore: () -> Unit,
    onOpenChat: (Long) -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val viewModel: FriendsViewModel = viewModel {
        FriendsViewModel(container.friendRepository, container.authRepository, container.chatSocket)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }
    // A Knock notification was tapped: show the Knocks tab.
    val knocksRequested by container.deepLinks.knocksTab.collectAsStateWithLifecycle()
    LaunchedEffect(knocksRequested) {
        if (knocksRequested) {
            viewModel.selectTab(FriendsTab.KNOCKS)
            container.deepLinks.knocksTabShown()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FriendsEvent.OpenChat -> onOpenChat(event.roomId)
                is FriendsEvent.Message -> showMessage(event.text.resolve(context))
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.friends_title), large = true)
        val knocksLabel = if (state.received.isEmpty()) {
            stringResource(R.string.friends_tab_knocks)
        } else {
            stringResource(R.string.friends_tab_knocks_count, state.received.size)
        }
        ChSegmented(
            options = listOf(
                stringResource(R.string.friends_tab_recommended) to null,
                stringResource(R.string.friends_tab_friends) to null,
                knocksLabel to null,
            ),
            selectedIndex = state.tab.ordinal,
            onSelect = { viewModel.selectTab(FriendsTab.entries[it]) },
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        )
        when {
            state.loading -> ChLoading()
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.sm, bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                state.error?.let { error -> item { ChErrorText(text = error.asString()) } }
                when (state.tab) {
                    FriendsTab.RECOMMENDED -> recommendedTab(state, onKnock = viewModel::openKnock, onExplore = onExplore)
                    FriendsTab.FRIENDS -> friendsTab(state.friends, onOpenChat = onOpenChat, onFind = { viewModel.selectTab(FriendsTab.RECOMMENDED) })
                    FriendsTab.KNOCKS -> knocksTab(
                        state,
                        onAccept = viewModel::accept,
                        onDecline = viewModel::decline,
                        onCancel = viewModel::cancel,
                        onReport = { person ->
                            reportTarget = ReportTarget(
                                type = ReportValues.TARGET_USER,
                                id = person.userId,
                                label = person.displayName,
                                userId = person.userId,
                                personName = person.displayName,
                            )
                        },
                    )
                }
            }
        }
    }

    reportTarget?.let { target ->
        ReportSheet(
            target = target,
            onDone = { text ->
                reportTarget = null
                showMessage(text)
            },
            onDismiss = { reportTarget = null },
            onBlocked = { viewModel.load() },
        )
    }

    val target = state.knockTarget
    if (target != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeKnock,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            KnockSheet(
                person = target,
                sending = state.sending,
                error = state.sendError?.asString(),
                onSend = viewModel::send,
            )
        }
    }
}

private fun LazyListScope.recommendedTab(state: FriendsUiState, onKnock: (Person) -> Unit, onExplore: () -> Unit) {
    if (state.recommendations.isEmpty()) {
        item {
            ChEmptyState(
                title = stringResource(R.string.friends_recommended_empty_title),
                body = stringResource(R.string.friends_recommended_empty_body),
                icon = ChIcons.FriendsOutline,
                actionLabel = stringResource(R.string.chats_explore),
                onAction = onExplore,
            )
        }
        return
    }
    item {
        Text(
            text = stringResource(R.string.friends_recommended_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    items(state.recommendations, key = { it.user.userId }) { item ->
        RecommendationCard(item = item, interests = state.interests, languages = state.languages, onKnock = { onKnock(item.user) })
    }
}

private fun LazyListScope.friendsTab(friends: List<Friend>, onOpenChat: (Long) -> Unit, onFind: () -> Unit) {
    if (friends.isEmpty()) {
        item {
            ChEmptyState(
                title = stringResource(R.string.friends_mine_empty_title),
                body = stringResource(R.string.friends_mine_empty_body),
                icon = ChIcons.FriendsOutline,
                actionLabel = stringResource(R.string.friends_find),
                onAction = onFind,
            )
        }
        return
    }
    items(friends, key = { it.user.userId }) { friend ->
        ChCard(modifier = Modifier.clickable { onOpenChat(friend.roomId) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonLine(person = friend.user, modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.friends_open_chat),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun LazyListScope.knocksTab(
    state: FriendsUiState,
    onAccept: (Knock) -> Unit,
    onDecline: (Knock) -> Unit,
    onCancel: (Knock) -> Unit,
    onReport: (Person) -> Unit,
) {
    if (state.received.isEmpty() && state.sent.isEmpty()) {
        item {
            ChEmptyState(
                title = stringResource(R.string.friends_knocks_empty_title),
                body = stringResource(R.string.friends_knocks_empty_body),
                icon = ChIcons.Knock,
            )
        }
        return
    }
    if (state.received.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.friends_knocks_received)) }
        items(state.received, key = { "in-${it.id}" }) { knock ->
            KnockCard(knock = knock, person = knock.from, incoming = true) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    ChButton(
                        text = stringResource(R.string.knock_decline),
                        onClick = { onDecline(knock) },
                        style = ChButtonStyle.Secondary,
                        size = ChButtonSize.Small,
                        enabled = knock.id !in state.busy,
                        modifier = Modifier.weight(1f),
                    )
                    ChButton(
                        text = stringResource(R.string.knock_accept),
                        onClick = { onAccept(knock) },
                        size = ChButtonSize.Small,
                        loading = knock.id in state.busy,
                        modifier = Modifier.weight(1f),
                    )
                }
                // A Knock from someone unwanted: report it, and block them from the same sheet.
                ChButton(
                    text = stringResource(R.string.knock_report),
                    onClick = { onReport(knock.from) },
                    style = ChButtonStyle.Text,
                    size = ChButtonSize.Small,
                    enabled = knock.id !in state.busy,
                    fillWidth = false,
                )
            }
        }
    }
    if (state.sent.isNotEmpty()) {
        item { SectionTitle(stringResource(R.string.friends_knocks_sent)) }
        items(state.sent, key = { "out-${it.id}" }) { knock ->
            KnockCard(knock = knock, person = knock.to, incoming = false) {
                ChButton(
                    text = stringResource(R.string.knock_cancel),
                    onClick = { onCancel(knock) },
                    style = ChButtonStyle.Text,
                    size = ChButtonSize.Small,
                    enabled = knock.id !in state.busy,
                    fillWidth = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecommendationCard(
    item: Recommendation,
    interests: Map<Long, String>,
    languages: Map<Long, String>,
    onKnock: () -> Unit,
) {
    ChCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonLine(person = item.user, modifier = Modifier.weight(1f))
            if (item.score > 0) {
                // The match score from our own algorithm, in the warm accent so people stand out from rooms.
                ChBadge(
                    text = stringResource(R.string.friends_match, (item.score * 100).roundToInt()),
                    container = ChTheme.colors.warmContainer,
                    content = ChTheme.colors.warm,
                )
            }
        }
        val shared = item.sharedInterestIds.mapNotNull { interests[it] }
        if (shared.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                shared.forEach { ChBadge(text = it) }
            }
        }
        val spoken = item.sharedLanguageIds.mapNotNull { languages[it] }
        if (spoken.isNotEmpty()) {
            Text(
                text = stringResource(R.string.friends_shared_languages, spoken.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ChButton(text = stringResource(R.string.knock_action), onClick = onKnock, size = ChButtonSize.Small, icon = ChIcons.Knock)
    }
}

@Composable
private fun KnockCard(
    knock: Knock,
    person: Person,
    incoming: Boolean,
    actions: @Composable () -> Unit,
) {
    ChCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonLine(person = person, modifier = Modifier.weight(1f))
            Text(
                text = knockTime(knock.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The message in a soft bubble: warm for a Knock I received, neutral for one I sent.
        Text(
            text = knock.message,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (incoming) ChTheme.colors.warmContainer else MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.shapes.medium,
                )
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
        actions()
    }
}

@Composable
private fun PersonLine(person: Person, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        ChAvatar(name = person.displayName, colorIndex = person.avatarColor, size = 44.dp, photoUrl = person.photoUrl)
        Spacer(Modifier.width(Spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = person.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(person.nationality?.let { countryName(it) }?.takeIf { it.isNotBlank() }, person.major?.takeIf { it.isNotBlank() })
            if (details.isNotEmpty()) {
                Text(
                    text = details.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Spacing.sm))
}

/** Figma "Send a friendly Knock": a short message; if they accept, a 1:1 chat starts with it. */
@Composable
private fun KnockSheet(person: Person, sending: Boolean, error: String?, onSend: (String) -> Unit) {
    var message by rememberSaveable(person.userId) { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearFocusOnTap()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        PersonLine(person = person)
        Text(text = stringResource(R.string.knock_sheet_title, person.displayName), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.knock_sheet_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChTextField(
            value = message,
            onValueChange = { if (it.length <= FriendValues.KNOCK_MESSAGE_MAX) message = it },
            placeholder = stringResource(R.string.knock_sheet_placeholder),
            counter = "${message.length}/${FriendValues.KNOCK_MESSAGE_MAX}",
            error = error,
            singleLine = false,
            minLines = 3,
            enabled = !sending,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        ChButton(
            text = stringResource(R.string.knock_send),
            onClick = { onSend(message) },
            enabled = message.isNotBlank(),
            loading = sending,
            icon = ChIcons.Knock,
        )
    }
}

@Composable
private fun knockTime(createdAt: String?): String {
    val time = chatLocalDateTime(createdAt) ?: return ""
    val today = LocalDate.now()
    return if (time.toLocalDate() == today) formatChatClock(time) else formatChatShortDate(time.toLocalDate(), today)
}
