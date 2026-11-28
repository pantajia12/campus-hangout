package com.campushangout.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.campushangout.android.R
import com.campushangout.android.core.model.Me
import com.campushangout.android.navigation.CampusHangoutBottomBar
import com.campushangout.android.navigation.CampusHangoutNavHost
import com.campushangout.android.navigation.isTopLevel
import com.campushangout.android.navigation.navigateToTopLevel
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
    val chatComingSoon = stringResource(R.string.chat_coming_soon)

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
                    onSelect = { navController.navigateToTopLevel(it) },
                )
            }
        },
    ) { innerPadding ->
        CampusHangoutNavHost(
            navController = navController,
            me = me,
            openChat = { showMessage(chatComingSoon) },
            showMessage = showMessage,
            modifier = Modifier.padding(innerPadding),
        )
    }
}
