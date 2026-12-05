package com.campushangout.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.campushangout.android.R
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.isMine
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.navigation.CampusHangoutBottomBar
import com.campushangout.android.navigation.CampusHangoutNavHost
import com.campushangout.android.navigation.JoinRequestsRoute
import com.campushangout.android.navigation.isTopLevel
import com.campushangout.android.navigation.navigateToTopLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Main screen for approved users: the tabs and the pages on top of them.
 * Which screen a not-yet-approved user sees is decided in [AppRoot].
 */
@Composable
fun CampusHangoutApp(
    me: Me,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { text -> scope.launch { snackbarHostState.showSnackbar(text) } }

    LiveUpdates()
    JoinRequestAlerts(navController = navController, snackbarHostState = snackbarHostState)
    val unreadChats by LocalAppContainer.current.chatRepository.unreadTotal.collectAsStateWithLifecycle()
    val joinRequests by LocalAppContainer.current.hostRequests.items.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        // Each page handles the top inset with its top bar; the bottom bar handles the bottom inset.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (destination == null || destination.isTopLevel()) {
                CampusHangoutBottomBar(
                    currentDestination = destination,
                    unreadChats = unreadChats,
                    joinRequests = joinRequests.size,
                    onSelect = { navController.navigateToTopLevel(it) },
                )
            }
        },
    ) { innerPadding ->
        CampusHangoutNavHost(
            navController = navController,
            me = me,
            showMessage = showMessage,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/**
 * Keeps the WebSocket open while the app is on screen (closed in the background to save battery,
 * reopened against the new address when the server changes) and keeps the unread badge current.
 */
@Composable
private fun LiveUpdates() {
    val container = LocalAppContainer.current
    val socket = container.chatSocket
    val chats = container.chatRepository
    val hostRequests = container.hostRequests
    val serverUrl by container.sessionManager.serverUrl.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner, serverUrl) {
        socket.stop()
        // Adding the observer replays the current state, so a started screen connects right away.
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> socket.start()
                Lifecycle.Event.ON_STOP -> socket.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        scope.launch { chats.refreshUnread() }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            socket.stop()
            chats.clear()
            hostRequests.clear()
        }
    }

    // Requests that came in while the app was closed are not replayed, so they are fetched here.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { chats.refreshUnread() }
        scope.launch { hostRequests.refresh() }
    }
    LaunchedEffect(socket) {
        socket.events
            .filter { it.type == ChatValues.SOCKET_JOIN_REQUEST_CREATED }
            .collectLatest { hostRequests.refresh() }
    }
    LaunchedEffect(socket) {
        socket.events
            .filter { it.type == ChatValues.SOCKET_MESSAGE_CREATED && it.message?.isMine != true }
            .collectLatest {
                // One count for a burst of messages.
                delay(UNREAD_DELAY_MS)
                chats.refreshUnread()
            }
    }
}

/**
 * Host: someone asked to join one of my rooms. Wherever I am in the app, a message names the room
 * and offers Review, which opens its Join requests. Not shown while that list is already open,
 * because it updates itself.
 *
 * This only works while the app is open: the server sends the event over the WebSocket, and phone
 * notifications for a closed app need push (FCM), which the team cut from the scope.
 */
@Composable
private fun JoinRequestAlerts(navController: NavHostController, snackbarHostState: SnackbarHostState) {
    val container = LocalAppContainer.current
    val socket = container.chatSocket
    val rooms = container.roomRepository
    val context = LocalContext.current
    LaunchedEffect(socket) {
        socket.events
            .filter { it.type == ChatValues.SOCKET_JOIN_REQUEST_CREATED && it.roomId != null }
            .collect { event ->
                val roomId = event.roomId ?: return@collect
                if (navController.isShowingJoinRequests(roomId)) return@collect
                // The event has only the room id; the title makes the message clear.
                val title = (rooms.detail(roomId) as? ApiResult.Success)?.data?.title
                val text = if (title != null) {
                    context.getString(R.string.join_request_alert, title)
                } else {
                    context.getString(R.string.join_request_alert_generic)
                }
                // Launched separately so a second request while this one shows is not lost.
                launch {
                    val result = snackbarHostState.showSnackbar(
                        message = text,
                        actionLabel = context.getString(R.string.join_request_alert_review),
                        withDismissAction = true,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        navController.navigate(JoinRequestsRoute(roomId)) { launchSingleTop = true }
                    }
                }
            }
    }
}

private fun NavHostController.isShowingJoinRequests(roomId: Long): Boolean {
    val entry = currentBackStackEntry ?: return false
    return entry.destination.hasRoute(JoinRequestsRoute::class) && entry.toRoute<JoinRequestsRoute>().roomId == roomId
}

private const val UNREAD_DELAY_MS = 500L
