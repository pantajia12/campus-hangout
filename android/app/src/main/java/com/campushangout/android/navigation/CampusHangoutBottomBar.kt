package com.campushangout.android.navigation

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.campushangout.android.R

/**
 * Bottom navigation: icons only (team decision in Figma), the selected one filled blue inside a light
 * blue pill. Chats shows how many messages are unread (Figma "My chats").
 */
@Composable
fun CampusHangoutBottomBar(
    currentDestination: NavDestination?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    unreadChats: Int = 0,
    /** Join requests waiting in rooms I host. They are listed in Chats, so they count on its badge. */
    joinRequests: Int = 0,
) {
    NavigationBar(modifier = modifier, containerColor = MaterialTheme.colorScheme.surface) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentDestination.isInHierarchy(destination)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(destination) },
                icon = {
                    val isChats = destination == TopLevelDestination.CHATS
                    val messages = if (isChats) unreadChats else 0
                    val requests = if (isChats) joinRequests else 0
                    val unread = messages + requests
                    val label = stringResource(destination.labelRes)
                    val description = when {
                        requests > 0 && messages > 0 -> stringResource(R.string.nav_chats_unread_requests, label, messages, requests)
                        requests > 0 -> stringResource(R.string.nav_chats_requests, label, requests)
                        messages > 0 -> stringResource(R.string.nav_chats_unread, label, messages)
                        else -> label
                    }
                    BadgedBox(
                        badge = {
                            if (unread > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ) {
                                    Text(if (unread > MAX_BADGE) "$MAX_BADGE+" else unread.toString())
                                }
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(if (selected) destination.selectedIconRes else destination.iconRes),
                            contentDescription = description,
                        )
                    }
                },
                alwaysShowLabel = false,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
    }
}

/** True while one of the tab roots is on screen; pages on top of the tabs hide the bar. */
fun NavDestination?.isTopLevel(): Boolean =
    TopLevelDestination.entries.any { destination -> this?.hasRoute(destination.route::class) == true }

private fun NavDestination?.isInHierarchy(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

private const val MAX_BADGE = 99
