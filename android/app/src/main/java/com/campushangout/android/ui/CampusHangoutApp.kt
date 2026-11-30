package com.campushangout.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.campushangout.android.core.model.Me
import com.campushangout.android.navigation.CampusHangoutBottomBar
import com.campushangout.android.navigation.CampusHangoutNavHost
import com.campushangout.android.navigation.navigateToTopLevel

/**
 * Main screen for approved users: bottom tabs and their screens.
 * Which screen a not-yet-approved user sees is decided in [AppRoot].
 */
@Composable
fun CampusHangoutApp(
    me: Me,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()

    Scaffold(
        modifier = modifier,
        // 상단 인셋은 각 화면의 TopAppBar가, 하단 인셋은 NavigationBar가 처리하므로 여기서는 적용하지 않는다.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            CampusHangoutBottomBar(
                currentDestination = backStackEntry?.destination,
                onSelect = { navController.navigateToTopLevel(it) },
            )
        },
    ) { innerPadding ->
        CampusHangoutNavHost(
            navController = navController,
            me = me,
            modifier = Modifier.padding(innerPadding),
        )
    }
}
