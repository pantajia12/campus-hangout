package com.campushangout.android.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.campushangout.android.R
import com.campushangout.android.core.network.ServerConfig
import com.campushangout.android.core.network.normalizeServerUrl
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer

/**
 * Lets testers point the app at another server without rebuilding it:
 * the emulator's host PC, a PC on the same Wi-Fi, or the deployed server.
 */
@Composable
fun ServerSettingsDialog(onDismiss: () -> Unit) {
    val session = LocalAppContainer.current.sessionManager
    var text by rememberSaveable { mutableStateOf(session.currentServerUrl) }
    var invalid by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    text = stringResource(R.string.server_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        invalid = false
                    },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.server_hint)) },
                    isError = invalid,
                    supportingText = if (invalid) {
                        { Text(stringResource(R.string.server_invalid)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                TextButton(onClick = {
                    text = ServerConfig.EMULATOR_URL
                    invalid = false
                }) {
                    Text(stringResource(R.string.server_use_emulator))
                }
                TextButton(onClick = {
                    text = ServerConfig.USB_URL
                    invalid = false
                }) {
                    Text(stringResource(R.string.server_use_usb))
                }
                TextButton(onClick = {
                    session.changeServerInBackground(null)
                    onDismiss()
                }) {
                    Text(stringResource(R.string.server_reset))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val url = normalizeServerUrl(text)
                if (url == null) {
                    invalid = true
                } else {
                    session.changeServerInBackground(url)
                    onDismiss()
                }
            }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
