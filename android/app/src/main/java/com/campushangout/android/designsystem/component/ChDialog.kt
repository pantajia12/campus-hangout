package com.campushangout.android.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.campushangout.android.designsystem.theme.Coral900
import com.campushangout.android.designsystem.theme.White

/** Figma dialog: icon, title, body, a quiet dismiss button and a filled confirm button. */
@Composable
fun ChDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    loading: Boolean = false,
    confirmEnabled: Boolean = true,
    @DrawableRes icon: Int = ChIcons.ChatOutline,
    content: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(icon), contentDescription = null, tint = Coral900) },
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = body, style = MaterialTheme.typography.bodyMedium)
                content?.invoke()
            }
        },
        confirmButton = {
            ChButton(
                text = confirmLabel,
                onClick = onConfirm,
                style = if (destructive) ChButtonStyle.Danger else ChButtonStyle.Primary,
                size = ChButtonSize.Small,
                fillWidth = false,
                loading = loading,
                enabled = confirmEnabled,
            )
        },
        dismissButton = {
            ChButton(
                text = dismissLabel,
                onClick = onDismiss,
                style = ChButtonStyle.Text,
                size = ChButtonSize.Small,
                fillWidth = false,
            )
        },
        containerColor = White,
        shape = MaterialTheme.shapes.large,
    )
}
