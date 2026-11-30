package com.campushangout.android.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer

/** Shown while the app checks the saved login at start-up. */
@Composable
fun SplashScreen() {
    Surface(modifier = Modifier.fillMaxSize()) { ChLoading() }
}

/** Figma "Waiting for approval" (step 4 of 4). */
@Composable
fun WaitingForApprovalScreen() {
    val session = LocalAppContainer.current.sessionManager
    CenteredStatus(
        step = stringResource(R.string.signup_step, 4, 4),
        title = stringResource(R.string.waiting_title),
        body = stringResource(R.string.waiting_body),
    ) {
        Button(onClick = session::reloadInBackground) { Text(stringResource(R.string.action_refresh)) }
        TextButton(onClick = session::signOut) { Text(stringResource(R.string.action_logout)) }
    }
}

/** The saved login exists, but the server does not answer. */
@Composable
fun OfflineScreen(serverUrl: String) {
    val session = LocalAppContainer.current.sessionManager
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    CenteredStatus(
        step = null,
        title = stringResource(R.string.offline_title),
        body = stringResource(R.string.offline_body, serverUrl),
    ) {
        Button(onClick = session::reloadInBackground) { Text(stringResource(R.string.action_retry)) }
        OutlinedButton(onClick = { showServerDialog = true }) { Text(stringResource(R.string.server_title)) }
        TextButton(onClick = session::signOut) { Text(stringResource(R.string.action_logout)) }
    }
    if (showServerDialog) {
        ServerSettingsDialog(onDismiss = { showServerDialog = false })
    }
}

@Composable
private fun CenteredStatus(
    step: String?,
    title: String,
    body: String,
    actions: @Composable () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (step != null) {
                Text(step, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.sm))
            actions()
        }
    }
}
