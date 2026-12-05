package com.campushangout.android.feature.friends

import androidx.compose.foundation.background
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Knock
import com.campushangout.android.core.model.UserSummary
import com.campushangout.android.core.ui.TimeAgo
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.countryName
import com.campushangout.android.core.ui.formatChatShortDate
import com.campushangout.android.core.ui.timeAgo
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChInfoBox
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChSegmented
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate

/** The two tabs of Figma "Meet people". */
enum class FriendsTab { People, Knocks }

/**
 * Figma "Meet people" / "Your Knocks". The tab is owned by the caller (the nav entry's saved state),
 * so "View Knocks" elsewhere in the app can open this screen on the Knocks tab.
 */
@Composable
fun FriendsScreen(
    tab: FriendsTab,
    onTabChange: (FriendsTab) -> Unit,
    onOpenRequest: (Long) -> Unit,
    onExplore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(
            title = stringResource(if (tab == FriendsTab.Knocks) R.string.knocks_title else R.string.friends_title),
            large = true,
        )
        ChSegmented(
            options = listOf(
                stringResource(R.string.friends_tab_people) to null,
                stringResource(R.string.friends_tab_knocks) to ChIcons.Knock,
            ),
            selectedIndex = tab.ordinal,
            onSelect = { onTabChange(FriendsTab.entries[it]) },
            modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
        )
        when (tab) {
            FriendsTab.People -> PeopleTab(onExplore = onExplore)
            FriendsTab.Knocks -> KnocksTab(onOpenRequest = onOpenRequest, onExplore = onExplore)
        }
    }
}

/** Recommendations need GET /friends/recommendations, which the server does not have yet. */
@Composable
private fun PeopleTab(onExplore: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
    ) {
        item {
            ChInfoBox(
                title = stringResource(R.string.friends_banner_title),
                body = stringResource(R.string.friends_banner_body),
            )
        }
        item {
            ChEmptyState(
                title = stringResource(R.string.friends_empty_title),
                body = stringResource(R.string.friends_empty_body),
                icon = ChIcons.Knock,
                actionLabel = stringResource(R.string.chats_explore),
                onAction = onExplore,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KnocksTab(onOpenRequest: (Long) -> Unit, onExplore: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: KnocksViewModel = viewModel { KnocksViewModel(container.friendRepository, container.chatSocket) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Back from a request that was answered: it should be gone from the list.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.load() }

    val error = state.error
    when {
        state.loading -> ChLoading()
        state.isEmpty && error != null -> ChStatusPage(
            standalone = false,
            title = stringResource(R.string.knocks_load_error),
            body = error.asString(),
        ) {
            ChButton(text = stringResource(R.string.action_retry), onClick = { viewModel.load() })
        }
        else -> PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.load(pull = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            KnockList(
                state = state,
                onOpenRequest = onOpenRequest,
                onDelete = viewModel::delete,
                onCancel = viewModel::cancel,
                onExplore = onExplore,
            )
        }
    }
}

@Composable
private fun KnockList(
    state: KnocksUiState,
    onOpenRequest: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onExplore: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        (state.error ?: state.actionError)?.let { error ->
            item(key = "error") { ChErrorText(error.asString()) }
        }
        item(key = "received-header") {
            SectionHeader(
                title = stringResource(R.string.knocks_received_title),
                body = stringResource(R.string.knocks_received_body),
            )
        }
        if (state.received.isEmpty()) {
            item(key = "received-empty") {
                Text(
                    text = stringResource(R.string.knocks_received_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(state.received, key = { "r${it.id}" }) { knock ->
            KnockCard(person = knock.from, knock = knock, today = today) {
                ChButton(
                    text = stringResource(R.string.knocks_delete),
                    onClick = { onDelete(knock.id) },
                    style = ChButtonStyle.Secondary,
                    loading = knock.id in state.busy,
                    modifier = Modifier.weight(1f),
                )
                ChButton(
                    text = stringResource(R.string.knocks_view_request),
                    onClick = { onOpenRequest(knock.id) },
                    enabled = knock.id !in state.busy,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (state.sent.isNotEmpty()) {
            item(key = "sent-header") {
                SectionHeader(
                    title = stringResource(R.string.knocks_sent_title),
                    body = stringResource(R.string.knocks_sent_body),
                    modifier = Modifier.padding(top = Spacing.md),
                )
            }
            items(state.sent, key = { "s${it.id}" }) { knock ->
                KnockCard(person = knock.to, knock = knock, today = today) {
                    ChButton(
                        text = stringResource(R.string.knocks_cancel),
                        onClick = { onCancel(knock.id) },
                        style = ChButtonStyle.Secondary,
                        loading = knock.id in state.busy,
                    )
                }
            }
        }
        if (state.isEmpty) {
            item(key = "explore") {
                ChEmptyState(
                    title = stringResource(R.string.knocks_empty_title),
                    body = stringResource(R.string.knocks_empty_body),
                    icon = ChIcons.Knock,
                    actionLabel = stringResource(R.string.chats_explore),
                    onAction = onExplore,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Figma knock card: who, where they are from, when, their message, then the actions. */
@Composable
private fun KnockCard(
    person: UserSummary,
    knock: Knock,
    today: LocalDate,
    actions: @Composable RowScope.() -> Unit,
) {
    ChCard {
        PersonHeader(person = person, extra = timeAgoText(knock.createdAt, today))
        Text(text = knock.message, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
            actions()
        }
    }
}

/** Avatar, name and "Spain, Business, 15 min ago". Shared with the request and send screens. */
@Composable
fun PersonHeader(person: UserSummary, modifier: Modifier = Modifier, extra: String? = null) {
    Row(modifier = modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        ChAvatar(name = person.displayName, colorIndex = person.avatarColor, size = 48.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(person.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = personLine(person, extra)
            if (line.isNotEmpty()) {
                Text(
                    text = line,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

fun personLine(person: UserSummary, extra: String? = null): String =
    listOfNotNull(
        countryName(person.nationality).takeIf { it.isNotBlank() },
        person.major?.takeIf { it.isNotBlank() },
        extra,
    ).joinToString(", ")

/** "Just now", "15 min ago", "2 hr ago" or "Nov 6". Also used by the host's Join requests. */
@Composable
fun timeAgoText(createdAt: String, today: LocalDate): String? = when (val ago = timeAgo(createdAt)) {
    null -> null
    TimeAgo.JustNow -> stringResource(R.string.time_just_now)
    is TimeAgo.Minutes -> stringResource(R.string.time_minutes_ago, ago.count)
    is TimeAgo.Hours -> stringResource(R.string.time_hours_ago, ago.count)
    is TimeAgo.OnDay -> formatChatShortDate(ago.date, today)
}
