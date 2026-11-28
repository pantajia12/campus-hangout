package com.campushangout.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campushangout.android.core.session.SessionState
import com.campushangout.android.feature.auth.AuthFlow
import com.campushangout.android.feature.auth.OfflineScreen
import com.campushangout.android.feature.auth.OnboardingScreen
import com.campushangout.android.feature.auth.ProfileSetupScreen
import com.campushangout.android.feature.auth.SessionExpiredScreen
import com.campushangout.android.feature.auth.SplashScreen
import com.campushangout.android.feature.auth.StudentIdScreen
import com.campushangout.android.feature.auth.WaitingForApprovalScreen

/** Picks the screen for the current step of the sign-up journey; the main tabs only for approved users. */
@Composable
fun AppRoot() {
    val session = LocalAppContainer.current.sessionManager
    val state by session.state.collectAsStateWithLifecycle()

    when (val current = state) {
        SessionState.Loading -> SplashScreen()
        SessionState.Onboarding -> OnboardingScreen()
        SessionState.SignedOut -> AuthFlow()
        SessionState.Expired -> SessionExpiredScreen()
        is SessionState.Offline -> OfflineScreen(serverUrl = current.serverUrl)
        is SessionState.NeedsProfile -> ProfileSetupScreen(me = current.me)
        is SessionState.NeedsStudentId -> StudentIdScreen(
            me = current.me,
            rejected = current.rejected,
            rejectionReason = current.rejectionReason,
        )
        is SessionState.PendingApproval -> WaitingForApprovalScreen()
        is SessionState.Active -> CampusHangoutApp(me = current.me)
    }
}
