package com.campushangout.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.FriendValues
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.isMine
import com.campushangout.android.navigation.CampusHangoutBottomBar
import com.campushangout.android.navigation.CampusHangoutNavHost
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
    val unreadChats by LocalAppContainer.current.chatRepository.unreadTotal.collectAsStateWithLifecycle()
    val newKnocks by LocalAppContainer.current.friendRepository.newKnocks.collectAsStateWithLifecycle()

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
                    newKnocks = newKnocks,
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
    val friends = container.friendRepository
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
        scope.launch { friends.refreshNewKnocks() }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            socket.stop()
            chats.clear()
            friends.clear()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { chats.refreshUnread() }
        scope.launch { friends.refreshNewKnocks() }
    }
    LaunchedEffect(socket) {
        socket.events.collect { event ->
            when (event.type) {
                FriendValues.SOCKET_KNOCK_RECEIVED -> friends.refreshNewKnocks()
                // A friend accepted my Knock: the new 1:1 chat shows up in My chats.
                FriendValues.SOCKET_KNOCK_ACCEPTED -> chats.refreshUnread()
            }
        }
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

private const val UNREAD_DELAY_MS = 500L
