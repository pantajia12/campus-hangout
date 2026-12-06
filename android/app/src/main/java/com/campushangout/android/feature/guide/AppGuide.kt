package com.campushangout.android.feature.guide

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.push.rememberNotificationAccess

private data class GuidePage(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val body: Int)

private val PAGES = listOf(
    GuidePage(ChIcons.HomeFilled, R.string.guide_rooms_title, R.string.guide_rooms_body),
    GuidePage(ChIcons.Knock, R.string.guide_knock_title, R.string.guide_knock_body),
    GuidePage(ChIcons.Bell, R.string.guide_safety_title, R.string.guide_safety_body),
)

/**
 * "How Campus Hangout works", once after the first approval on this phone: meetups, Knocks, then safety
 * and notifications (the Android 13+ permission is asked here, with the reason on screen).
 * [pushAvailable] is false in builds without Firebase: then notifications are not mentioned as a button.
 */
@Composable
fun AppGuide(pushAvailable: Boolean, onNotificationsAllowed: () -> Unit, onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val notifications = rememberNotificationAccess { granted ->
        if (granted) onNotificationsAllowed()
        onDone()
    }
    val last = page == PAGES.lastIndex
    BackHandler { if (page > 0) page-- else onDone() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.guide_step, page + 1, PAGES.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (!last) {
                    ChButton(
                        text = stringResource(R.string.onboarding_skip),
                        onClick = onDone,
                        style = ChButtonStyle.Secondary,
                        size = ChButtonSize.Small,
                        fillWidth = false,
                    )
                }
            }
            Crossfade(targetState = page, modifier = Modifier.weight(1f), label = "guide") { current ->
                val item = PAGES[current]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg, Alignment.CenterVertically),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .background(MaterialTheme.colorScheme.background, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(item.icon),
                                    contentDescription = null,
                                    tint = ChTheme.colors.textAccent,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(item.title),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(item.body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Dots(count = PAGES.size, current = page)
            when {
                !last -> ChButton(text = stringResource(R.string.action_next), onClick = { page++ })
                pushAvailable && !notifications.enabled -> {
                    ChButton(text = stringResource(R.string.guide_notifications_on), onClick = notifications.ask, icon = ChIcons.Bell)
                    ChButton(text = stringResource(R.string.guide_notifications_later), onClick = onDone, style = ChButtonStyle.Secondary)
                }
                else -> ChButton(text = stringResource(R.string.guide_start), onClick = onDone)
            }
        }
    }
}

@Composable
private fun Dots(count: Int, current: Int) {
    val label = stringResource(R.string.guide_step, current + 1, count)
    Row(
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == current) 10.dp else 8.dp)
                    .background(
                        if (index == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
            )
        }
    }
}
