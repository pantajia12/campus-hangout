package com.campushangout.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.campushangout.android.core.model.Me
import com.campushangout.android.feature.chat.ChatListScreen
import com.campushangout.android.feature.friends.FriendsScreen
import com.campushangout.android.feature.home.HomeActions
import com.campushangout.android.feature.home.HomeScreen
import com.campushangout.android.feature.home.SearchScreen
import com.campushangout.android.feature.my.HelpScreen
import com.campushangout.android.feature.my.MyActions
import com.campushangout.android.feature.my.MyScreen
import com.campushangout.android.feature.room.JoinedScreen
import com.campushangout.android.feature.room.MyRoomsScreen
import com.campushangout.android.feature.room.ParticipantsScreen
import com.campushangout.android.feature.room.RoomCreatedScreen
import com.campushangout.android.feature.room.RoomDetailActions
import com.campushangout.android.feature.room.RoomDetailScreen
import com.campushangout.android.feature.room.RoomFormScreen

/**
 * Everything an approved user can reach. [openChat] is a placeholder until group chat ships;
 * [showMessage] shows a snackbar.
 */
@Composable
fun CampusHangoutNavHost(
    navController: NavHostController,
    me: Me,
    openChat: () -> Unit,
    showMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val back: () -> Unit = { navController.popBackStack() }
    val openRoom: (Long) -> Unit = { navController.navigate(RoomDetailRoute(it)) }
    val goHome: () -> Unit = { navController.navigateToTopLevel(TopLevelDestination.HOME) }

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
        composable<ChatsRoute> { ChatListScreen(onExplore = goHome, onMyRooms = { navController.navigate(MyRoomsRoute) }) }
        composable<FriendsRoute> { FriendsScreen(onExplore = goHome) }
        composable<MyRoute> {
            MyScreen(
                me = me,
                actions = MyActions(
                    myRooms = { navController.navigate(MyRoomsRoute) },
                    help = { navController.navigate(HelpRoute) },
                    showMessage = showMessage,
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
                onOpenChat = openChat,
                onBack = back,
            )
        }
        composable<JoinedRoute> { entry ->
            JoinedScreen(roomId = entry.toRoute<JoinedRoute>().roomId, onOpenChat = openChat, onHome = goHome)
        }
        composable<ParticipantsRoute> { entry ->
            ParticipantsScreen(roomId = entry.toRoute<ParticipantsRoute>().roomId, onBack = back)
        }
        composable<MyRoomsRoute> {
            MyRoomsScreen(onBack = back, onOpenRoom = openRoom, onOpenChat = openChat, onExplore = goHome)
        }
        composable<HelpRoute> { HelpScreen(onBack = back) }
    }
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
