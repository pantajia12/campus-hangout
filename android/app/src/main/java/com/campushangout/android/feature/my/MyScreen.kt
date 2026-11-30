package com.campushangout.android.feature.my

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campushangout.android.R
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.ui.countryName
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.auth.ServerSettingsDialog
import com.campushangout.android.ui.LocalAppContainer

/** My campus tab: profile summary, server address and logout. Profile editing comes next. */
@Composable
fun MyScreen(me: Me, modifier: Modifier = Modifier) {
    val session = LocalAppContainer.current.sessionManager
    val serverUrl by session.serverUrl.collectAsStateWithLifecycle()
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    val profile = me.profile
    val name = profile?.name ?: me.email

    Column(modifier = modifier.fillMaxSize()) {
        ChTopAppBar(title = stringResource(R.string.my_title))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChAvatar(name = name, colorIndex = profile?.color ?: 1, size = 64.dp)
                Spacer(Modifier.width(Spacing.lg))
                Column {
                    Text(name, style = MaterialTheme.typography.titleLarge)
                    Text(me.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
            InfoRow(stringResource(R.string.field_major), profile?.major.orEmpty())
            InfoRow(stringResource(R.string.field_nationality), countryName(profile?.nationality))
            profile?.bio?.takeIf { it.isNotBlank() }?.let { InfoRow(stringResource(R.string.my_bio), it) }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.server_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = serverUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showServerDialog = true }) { Text(stringResource(R.string.action_change)) }
            }
            Spacer(Modifier.height(Spacing.md))
            OutlinedButton(onClick = session::signOut, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_logout))
            }
        }
    }

    if (showServerDialog) {
        ServerSettingsDialog(onDismiss = { showServerDialog = false })
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "-" }, style = MaterialTheme.typography.bodyLarge)
    }
}
