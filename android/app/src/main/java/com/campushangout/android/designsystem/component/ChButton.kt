package com.campushangout.android.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campushangout.android.designsystem.theme.Coral200
import com.campushangout.android.designsystem.theme.Coral500
import com.campushangout.android.designsystem.theme.Coral900
import com.campushangout.android.designsystem.theme.Ink300
import com.campushangout.android.designsystem.theme.Ink500
import com.campushangout.android.designsystem.theme.Ink700
import com.campushangout.android.designsystem.theme.Navy600
import com.campushangout.android.designsystem.theme.Red600
import com.campushangout.android.designsystem.theme.Sky50
import com.campushangout.android.designsystem.theme.White

/** Figma button styles. Orange is for Knock; Danger only for "Leave" style confirmations. */
enum class ChButtonStyle { Primary, Secondary, Tonal, Orange, Text, Danger }

/** Large 52dp for screen actions, Small for dialogs and cards. */
enum class ChButtonSize { Large, Small }

@Composable
fun ChButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ChButtonStyle = ChButtonStyle.Primary,
    size: ChButtonSize = ChButtonSize.Large,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes icon: Int? = null,
    fillWidth: Boolean = true,
) {
    val (container, content) = when (style) {
        ChButtonStyle.Primary -> Navy600 to White
        ChButtonStyle.Secondary -> White to Coral900
        ChButtonStyle.Tonal -> Coral200 to Coral900
        ChButtonStyle.Orange -> Coral500 to Coral900
        ChButtonStyle.Text -> Color.Transparent to Coral900
        ChButtonStyle.Danger -> Red600 to White
    }
    val large = size == ChButtonSize.Large
    val widthModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier
    Button(
        onClick = { if (!loading) onClick() },
        modifier = modifier.then(widthModifier).heightIn(min = if (large) 52.dp else 36.dp),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = if (style == ChButtonStyle.Text) Color.Transparent else Sky50,
            disabledContentColor = Ink500,
        ),
        border = if (style == ChButtonStyle.Secondary) BorderStroke(1.dp, if (enabled) Ink700 else Ink300) else null,
        contentPadding = PaddingValues(horizontal = if (large) 24.dp else 16.dp),
        elevation = null,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = if (large) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
