package com.campushangout.android.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.campushangout.android.R
import com.campushangout.android.designsystem.theme.Ink900
import com.campushangout.android.designsystem.theme.White

/**
 * Figma top app bar: white, back chevron + title on the left, actions on the right.
 * Tab roots use [large] titles and may show the logo ("Explore rooms").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    large: Boolean = false,
    showLogo: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showLogo) {
                    Image(
                        painter = painterResource(R.drawable.logo_campus_hangout),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = title,
                    style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(ChIcons.ChevronLeft), contentDescription = stringResource(R.string.action_back))
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = White,
            scrolledContainerColor = White,
            titleContentColor = Ink900,
            navigationIconContentColor = Ink900,
            actionIconContentColor = Ink900,
        ),
    )
}

/** A 48dp icon button with a Figma icon, for top bar actions. */
@Composable
fun ChIconButton(iconRes: Int, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(iconRes), contentDescription = contentDescription)
    }
}
