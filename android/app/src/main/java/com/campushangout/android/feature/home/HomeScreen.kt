package com.campushangout.android.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.formatMeetupTime
import com.campushangout.android.core.ui.label
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChMessage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.EmptyState
import com.campushangout.android.designsystem.theme.CampusHangoutTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer

/** Explore tab: upcoming meetups by category (Figma "Explore rooms"). */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val viewModel: HomeViewModel = viewModel { HomeViewModel(container.roomRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    HomeContent(
        state = state,
        onSelectCategory = viewModel::selectCategory,
        onRefresh = viewModel::refresh,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    state: HomeUiState,
    onSelectCategory: (Long?) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        ChTopAppBar(
            title = stringResource(R.string.home_title),
            actions = {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "all") {
                CategoryChip(
                    label = stringResource(R.string.category_all),
                    selected = state.selectedCategoryId == null,
                    onClick = { onSelectCategory(null) },
                )
            }
            items(state.categories, key = { it.id }) { category ->
                CategoryChip(
                    label = category.label(),
                    selected = state.selectedCategoryId == category.id,
                    onClick = { onSelectCategory(category.id) },
                )
            }
        }

        val error = state.error
        when {
            state.loading && state.rooms.isEmpty() -> ChLoading(modifier = Modifier.weight(1f))
            error != null && state.rooms.isEmpty() -> ChMessage(
                title = stringResource(R.string.home_error_title),
                body = error.asString(),
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRefresh,
                modifier = Modifier.weight(1f),
            )
            state.rooms.isEmpty() -> EmptyState(
                title = stringResource(R.string.home_empty_title),
                body = stringResource(R.string.home_empty_body),
                modifier = Modifier.weight(1f),
                iconRes = R.drawable.ic_nav_home,
            )
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                items(state.rooms, key = { it.id }) { room -> RoomCard(room = room) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Composable
private fun RoomCard(room: RoomSummary, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = room.category.label(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                RoomBadges(room)
            }
            Text(
                text = room.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatMeetupTime(room.startsAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = room.location,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.room_members, room.memberCount, room.maxMembers),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** Small labels: my relation to the room, then its state and rules. */
@Composable
private fun RoomBadges(room: RoomSummary) {
    when (room.myStatus) {
        "HOST" -> Badge(stringResource(R.string.room_my_host), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        "MEMBER" -> Badge(stringResource(R.string.room_my_member), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        "PENDING" -> Badge(stringResource(R.string.room_my_pending), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    }
    when (room.status) {
        "FULL" -> Badge(stringResource(R.string.room_status_full), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        "ENDED" -> Badge(stringResource(R.string.room_status_ended), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        "CANCELED" -> Badge(stringResource(R.string.room_status_canceled), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
    }
    if (room.mode == "ANONYMOUS") {
        Badge(stringResource(R.string.room_tag_anonymous), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    }
    if (room.joinPolicy == "APPROVAL") {
        Badge(stringResource(R.string.room_tag_approval), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Badge(text: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.extraSmall) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    val food = Category(1, "FOOD_CAFE", "Food & Cafe", "맛집·카페")
    CampusHangoutTheme {
        HomeContent(
            state = HomeUiState(
                categories = listOf(food),
                rooms = listOf(
                    RoomSummary(
                        id = 1, title = "Korean BBQ near campus", category = food,
                        startsAt = "2026-12-03T09:30:00Z", location = "Heukseok station exit 4",
                        maxMembers = 6, memberCount = 3, mode = "ANONYMOUS", joinPolicy = "APPROVAL",
                        status = "OPEN", myStatus = "MEMBER",
                    ),
                ),
                loading = false,
            ),
            onSelectCategory = {},
            onRefresh = {},
        )
    }
}
