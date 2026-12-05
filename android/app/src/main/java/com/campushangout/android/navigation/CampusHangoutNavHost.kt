package com.campushangout.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campushangout.android.R
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.campushangout.android.core.model.Me
import com.campushangout.android.feature.chat.ChatListScreen
import com.campushangout.android.feature.chat.ChatRoomActions
import com.campushangout.android.feature.chat.ChatRoomScreen
import com.campushangout.android.feature.friends.FriendsScreen
import com.campushangout.android.feature.friends.FriendsTab
import com.campushangout.android.feature.friends.KnockRequestScreen
import com.campushangout.android.feature.friends.KnockSentScreen
import com.campushangout.android.feature.home.HomeActions
import com.campushangout.android.feature.home.HomeScreen
import com.campushangout.android.feature.home.SearchScreen
import com.campushangout.android.feature.my.EditProfileScreen
import com.campushangout.android.feature.my.HelpScreen
import com.campushangout.android.feature.my.MyActions
import com.campushangout.android.feature.my.MyScreen
import com.campushangout.android.feature.room.JoinRequestsScreen
import com.campushangout.android.feature.room.JoinedScreen
import com.campushangout.android.feature.room.MyRoomsScreen
import com.campushangout.android.feature.room.ParticipantsScreen
import com.campushangout.android.feature.room.RoomCreatedScreen
import com.campushangout.android.feature.room.RoomDetailActions
import com.campushangout.android.feature.room.RoomDetailScreen
import com.campushangout.android.feature.room.RoomFormScreen

/** Everything an approved user can reach. [showMessage] shows a snackbar. */
@Composable
fun CampusHangoutNavHost(
    navController: NavHostController,
    me: Me,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val back: () -> Unit = { navController.popBackStack() }
    val openRoom: (Long) -> Unit = { navController.navigate(RoomDetailRoute(it)) }
    val goHome: () -> Unit = { navController.navigateToTopLevel(TopLevelDestination.HOME) }
    val openChat: (Long) -> Unit = { roomId -> navController.openChat(roomId) }
    val context = LocalContext.current

    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        composable<HomeRoute> {
            HomeScreen(
                actions = HomeActions(
                    openRoom = openRoom,
                    joined = { navController.navigate(JoinedRoute(it)) },
                    openChat = openChat,
                    createRoom = { navController.navigate(CreateRoomRoute) },
                    search = { navController.navigate(SearchRoute) },
                    showMessage = showMessage,
                ),
            )
        }
        composable<ChatsRoute> {
            ChatListScreen(
                onOpenChat = openChat,
                onOpenRequests = { navController.navigate(JoinRequestsRoute(it)) },
                onGoHome = goHome,
            )
        }
        composable<FriendsRoute> { entry ->
            val handle = entry.savedStateHandle
            val tabIndex by handle.getStateFlow(FRIENDS_TAB_KEY, FriendsTab.People.ordinal).collectAsStateWithLifecycle()
            FriendsScreen(
                tab = FriendsTab.entries.getOrElse(tabIndex) { FriendsTab.People },
                onTabChange = { handle[FRIENDS_TAB_KEY] = it.ordinal },
                onOpenRequest = { navController.navigate(KnockRequestRoute(it)) },
                onExplore = goHome,
            )
        }
        composable<MyRoute> {
            MyScreen(
                me = me,
                actions = MyActions(
                    editProfile = { navController.navigate(EditProfileRoute) },
                    myRooms = { navController.navigate(MyRoomsRoute) },
                    help = { navController.navigate(HelpRoute) },
                ),
            )
        }

        composable<SearchRoute> { SearchScreen(onBack = back, onOpenRoom = openRoom, onOpenChat = openChat) }
        composable<CreateRoomRoute> {
            RoomFormScreen(
                roomId = null,
                onBack = back,
                onCreated = { roomId ->
                    navController.navigate(RoomCreatedRoute(roomId)) {
                        popUpTo<CreateRoomRoute> { inclusive = true }
                    }
                },
                onSaved = back,
            )
        }
        composable<EditRoomRoute> { entry ->
            RoomFormScreen(roomId = entry.toRoute<EditRoomRoute>().roomId, onBack = back, onCreated = {}, onSaved = back)
        }
        composable<RoomDetailRoute> { entry ->
            RoomDetailScreen(
                roomId = entry.toRoute<RoomDetailRoute>().roomId,
                actions = RoomDetailActions(
                    back = back,
                    joined = { roomId ->
                        navController.navigate(JoinedRoute(roomId)) {
                            popUpTo<RoomDetailRoute> { inclusive = true }
                        }
                    },
                    edit = { navController.navigate(EditRoomRoute(it)) },
                    participants = { navController.navigate(ParticipantsRoute(it)) },
                    openChat = openChat,
                    joinRequests = { navController.navigate(JoinRequestsRoute(it)) },
                ),
            )
        }
        composable<RoomCreatedRoute> { entry ->
            val roomId = entry.toRoute<RoomCreatedRoute>().roomId
            RoomCreatedScreen(
                roomId = roomId,
                onViewRoom = {
                    navController.navigate(RoomDetailRoute(roomId)) {
                        popUpTo<RoomCreatedRoute> { inclusive = true }
                    }
                },
                onOpenChat = {
                    navController.navigate(ChatRoomRoute(roomId)) {
                        popUpTo<RoomCreatedRoute> { inclusive = true }
                    }
                },
                onBack = back,
            )
        }
        composable<JoinedRoute> { entry ->
            val roomId = entry.toRoute<JoinedRoute>().roomId
            JoinedScreen(
                roomId = roomId,
                onOpenChat = {
                    navController.navigate(ChatRoomRoute(roomId)) {
                        popUpTo<JoinedRoute> { inclusive = true }
                    }
                },
                onHome = goHome,
            )
        }
        composable<ChatRoomRoute> { entry ->
            ChatRoomScreen(
                roomId = entry.toRoute<ChatRoomRoute>().roomId,
                actions = ChatRoomActions(
                    back = back,
                    roomDetails = openRoom,
                    participants = { navController.navigate(ParticipantsRoute(it)) },
                    joinRequests = { navController.navigate(JoinRequestsRoute(it)) },
                ),
            )
        }
        composable<ParticipantsRoute> { entry ->
            ParticipantsScreen(
                roomId = entry.toRoute<ParticipantsRoute>().roomId,
                onBack = back,
                onKnockSent = { name -> navController.navigate(KnockSentRoute(name)) },
            )
        }
        composable<JoinRequestsRoute> { entry ->
            JoinRequestsScreen(roomId = entry.toRoute<JoinRequestsRoute>().roomId, onBack = back)
        }
        composable<KnockRequestRoute> { entry ->
            KnockRequestScreen(
                knockId = entry.toRoute<KnockRequestRoute>().knockId,
                onBack = back,
                onOpenChat = { roomId, replyFailed ->
                    navController.navigate(ChatRoomRoute(roomId)) {
                        popUpTo<KnockRequestRoute> { inclusive = true }
                    }
                    if (replyFailed) showMessage(context.getString(R.string.knock_reply_failed))
                },
            )
        }
        composable<KnockSentRoute> { entry ->
            KnockSentScreen(
                name = entry.toRoute<KnockSentRoute>().name,
                onViewKnocks = { navController.openKnocks() },
                onMeetMore = {
                    navController.navigateToTopLevel(TopLevelDestination.FRIENDS)
                    navController.setFriendsTab(FriendsTab.People)
                },
            )
        }
        composable<MyRoomsRoute> {
            MyRoomsScreen(
                onBack = back,
                onOpenRoom = openRoom,
                onOpenChat = openChat,
                onExplore = goHome,
                onCreate = { navController.navigate(CreateRoomRoute) },
            )
        }
        composable<HelpRoute> { HelpScreen(onBack = back) }
        composable<EditProfileRoute> {
            EditProfileScreen(
                me = me,
                onBack = back,
                onSaved = { message ->
                    navController.popBackStack()
                    showMessage(message)
                },
            )
        }
    }
}

/**
 * Opens a room's chat. Coming from that same chat (chat, then room details, then "Open chat"),
 * it goes back instead of stacking a second copy.
 */
fun NavHostController.openChat(roomId: Long) {
    val previous = previousBackStackEntry
    val cameFromSameChat = previous != null &&
        previous.destination.hasRoute(ChatRoomRoute::class) &&
        previous.toRoute<ChatRoomRoute>().roomId == roomId
    if (cameFromSameChat) {
        popBackStack()
    } else {
        navigate(ChatRoomRoute(roomId)) { launchSingleTop = true }
    }
}

/** Saved-state key of the Friends tab's selected sub-tab (People / Knocks). */
private const val FRIENDS_TAB_KEY = "friends_tab"

/** The Friends tab, opened on Knocks ("View Knocks"). */
fun NavHostController.openKnocks() {
    navigateToTopLevel(TopLevelDestination.FRIENDS)
    setFriendsTab(FriendsTab.Knocks)
}

private fun NavHostController.setFriendsTab(tab: FriendsTab) {
    runCatching { getBackStackEntry(FriendsRoute).savedStateHandle[FRIENDS_TAB_KEY] = tab.ordinal }
}

/**
 * Switches tabs. Each tab keeps its own state (scroll position and so on), and tapping the same
 * tab again does not stack copies of it.
 */
fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
