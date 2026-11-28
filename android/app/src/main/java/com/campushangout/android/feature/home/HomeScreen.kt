package com.campushangout.android.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.MemberView
import com.campushangout.android.core.model.RoomSummary
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.categoryEmoji
import com.campushangout.android.core.ui.label
import com.campushangout.android.core.ui.resolve
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChChip
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChIconButton
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.CampusHangoutTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.room.RoomCard
import com.campushangout.android.feature.room.RoomCardAction
import com.campushangout.android.ui.LocalAppContainer

/** Navigation out of Explore. */
data class HomeActions(
    val openRoom: (Long) -> Unit,
    val joined: (Long) -> Unit,
    val openChat: () -> Unit,
    val createRoom: () -> Unit,
    val search: () -> Unit,
    val showMessage: (String) -> Unit,
)

/** Explore tab (Figma 01-07): categories, popular rooms and the room list. */
@Composable
fun HomeScreen(actions: HomeActions, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val viewModel: HomeViewModel = viewModel { HomeViewModel(container.roomRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.refresh(quiet = true) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeEvent.OpenRoom -> actions.openRoom(event.roomId)
                is HomeEvent.Joined -> actions.joined(event.roomId)
                HomeEvent.OpenChat -> actions.openChat()
                is HomeEvent.Error -> actions.showMessage(event.text.resolve(context))
            }
        }
    }

    HomeContent(
        state = state,
        onSelectCategory = viewModel::selectCategory,
        onRetry = { viewModel.refresh() },
        onOpenRoom = actions.openRoom,
        onCardAction = viewModel::onCardAction,
        onCreate = actions.createRoom,
        onSearch = actions.search,
        modifier = modifier,
    )
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onSelectCategory: (Long?) -> Unit,
    onRetry: () -> Unit,
    onOpenRoom: (Long) -> Unit,
    onCardAction: (RoomSummary, RoomCardAction) -> Unit,
    onCreate: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            ChTopAppBar(
                title = stringResource(R.string.home_title),
                large = true,
                showLogo = true,
                actions = { ChIconButton(ChIcons.Search, stringResource(R.string.search_title), onSearch) },
            )
            CategoryChips(state = state, onSelect = onSelectCategory)
            val error = state.error
            when {
                state.loading && state.rooms.isEmpty() -> ChLoading(modifier = Modifier.weight(1f))
                error != null && state.rooms.isEmpty() -> ChStatusPage(
                    standalone = false,
                    title = stringResource(R.string.home_error_title),
                    body = error.asString(),
                    modifier = Modifier.weight(1f),
                ) {
                    ChButton(text = stringResource(R.string.action_retry), onClick = onRetry)
                }
                else -> RoomList(
                    state = state,
                    onOpenRoom = onOpenRoom,
                    onCardAction = onCardAction,
                    onCreate = onCreate,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        FloatingActionButton(
            onClick = onCreate,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.lg).size(60.dp),
        ) {
            Icon(painterResource(ChIcons.Plus), contentDescription = stringResource(R.string.create_room_title))
        }
    }
}

@Composable
private fun CategoryChips(state: HomeUiState, onSelect: (Long?) -> Unit) {
    LazyRow(
        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item(key = "all") {
            ChChip(
                text = stringResource(R.string.category_all),
                selected = state.selectedCategoryId == null,
                onClick = { onSelect(null) },
                emoji = categoryEmoji(null),
            )
        }
        items(state.categories, key = { it.id }) { category ->
            ChChip(
                text = category.label(),
                selected = state.selectedCategoryId == category.id,
                onClick = { onSelect(category.id) },
                emoji = categoryEmoji(category.code),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoomList(
    state: HomeUiState,
    onOpenRoom: (Long) -> Unit,
    onCardAction: (RoomSummary, RoomCardAction) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hero = heroFor(state.selectedCategory?.code)
    val popular = state.popular
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = Spacing.lg, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "hero") {
            Column(modifier = Modifier.padding(horizontal = Spacing.screen), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(hero.first), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(hero.second),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (popular.isNotEmpty()) {
            item(key = "popular") {
                val listState = rememberLazyListState()
                val position by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionHeader(
                        title = stringResource(R.string.home_popular),
                        trailing = stringResource(R.string.home_position, position, popular.size),
                    )
                    LazyRow(
                        state = listState,
                        flingBehavior = rememberSnapFlingBehavior(listState),
                        contentPadding = PaddingValues(horizontal = Spacing.screen),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        items(popular, key = { "popular-${it.id}" }) { room ->
                            RoomCard(
                                room = room,
                                onClick = { onOpenRoom(room.id) },
                                onAction = { onCardAction(room, it) },
                                actionLoading = state.joiningRoomId == room.id,
                                modifier = Modifier.width(300.dp),
                            )
                        }
                    }
                }
            }
        }
        item(key = "list-header") {
            val title = state.selectedCategory?.let { stringResource(R.string.home_category_rooms, it.label()) }
                ?: stringResource(R.string.home_for_you)
            SectionHeader(
                title = title,
                trailing = pluralStringResource(R.plurals.home_room_count, state.rooms.size, state.rooms.size),
            )
        }
        if (state.rooms.isEmpty()) {
            item(key = "empty") {
                ChEmptyState(
                    title = stringResource(R.string.home_empty_title),
                    body = stringResource(R.string.home_empty_body),
                    icon = ChIcons.HomeOutline,
                    actionLabel = stringResource(R.string.create_room_title),
                    onAction = onCreate,
                )
            }
        }
        items(state.rooms, key = { it.id }) { room ->
            RoomCard(
                room = room,
                onClick = { onOpenRoom(room.id) },
                onAction = { onCardAction(room, it) },
                actionLoading = state.joiningRoomId == room.id,
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Figma hero line per category. */
private fun heroFor(code: String?): Pair<Int, Int> = when (code) {
    "FOOD_CAFE" -> R.string.hero_food_title to R.string.hero_food_body
    "STUDY_LANGUAGE" -> R.string.hero_study_title to R.string.hero_study_body
    "HOBBY_CULTURE" -> R.string.hero_hobby_title to R.string.hero_hobby_body
    "SPORTS_OUTDOOR" -> R.string.hero_sports_title to R.string.hero_sports_body
    "TRAVEL_EXPLORE" -> R.string.hero_travel_title to R.string.hero_travel_body
    "CAMPUS_LIFE" -> R.string.hero_campus_title to R.string.hero_campus_body
    else -> R.string.hero_all_title to R.string.hero_all_body
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun HomeContentPreview() {
    val campus = Category(6, "CAMPUS_LIFE", "Campus Life", "캠퍼스 생활")
    val host = MemberView(memberId = 1, displayName = "ParkJinho", role = "HOST")
    val room = RoomSummary(
        id = 1, title = "Han River picnic this Sat", category = campus,
        startsAt = "2026-11-21T05:00:00Z", location = "Yeouinaru Station",
        maxMembers = 8, memberCount = 5, mode = "REAL_NAME", joinPolicy = "OPEN",
        status = "OPEN", myStatus = "NONE", host = host,
        memberPreview = listOf(host, MemberView(memberId = 2, displayName = "Håkon")),
    )
    CampusHangoutTheme {
        HomeContent(
            state = HomeUiState(categories = listOf(campus), rooms = listOf(room, room.copy(id = 2)), loading = false),
            onSelectCategory = {}, onRetry = {}, onOpenRoom = {}, onCardAction = { _, _ -> },
            onCreate = {}, onSearch = {},
        )
    }
}

