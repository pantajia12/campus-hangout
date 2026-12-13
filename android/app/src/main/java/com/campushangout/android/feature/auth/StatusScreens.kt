package com.campushangout.android.feature.auth

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChAvatarStack
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChFooterNote
import com.campushangout.android.designsystem.component.ChIconBadge
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChSignupStepper
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.StackPerson
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.delay

/** Figma A01: logo, name and tagline while the saved login is checked. */
@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Image(
                painter = painterResource(R.drawable.logo_campus_hangout),
                contentDescription = null,
                modifier = Modifier.size(128.dp).clip(RoundedCornerShape(30.dp)),
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = ChTheme.colors.textAccent,
            )
            Text(
                text = stringResource(R.string.login_subtitle_short),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.splash_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.xl),
        )
    }
}

/** Figma A02-A03: two intro pages with Skip and Next. */
@Composable
fun OnboardingScreen() {
    val session = LocalAppContainer.current.sessionManager
    var page by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.logo_campus_hangout),
                contentDescription = null,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.weight(1f))
            ChButton(
                text = stringResource(R.string.onboarding_skip),
                onClick = session::finishOnboarding,
                style = ChButtonStyle.Secondary,
                size = ChButtonSize.Small,
                fillWidth = false,
            )
        }
        Crossfade(targetState = page, modifier = Modifier.weight(1f), label = "onboarding") { current ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = ChTheme.colors.roomCard,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (current == 0) PeopleIllustration() else MeetupIllustration()
                    }
                }
                Text(
                    text = stringResource(if (current == 0) R.string.onboarding_people_title else R.string.onboarding_meet_title),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(if (current == 0) R.string.onboarding_people_body else R.string.onboarding_meet_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        PageDots(count = 2, current = page)
        ChButton(
            text = stringResource(R.string.action_next),
            onClick = { if (page == 0) page = 1 else session.finishOnboarding() },
        )
        Text(
            text = stringResource(R.string.onboarding_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PeopleIllustration() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ChAvatar(name = "A K", colorIndex = 1, size = 48.dp)
            ChAvatar(name = "J L", colorIndex = 1, size = 64.dp)
            ChAvatar(name = "M S", colorIndex = 1, size = 48.dp)
        }
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
            Row(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(ChIcons.ChatOutline), contentDescription = null, tint = ChTheme.colors.textAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(Spacing.sm))
                Column {
                    Text(stringResource(R.string.onboarding_people_card_title), style = MaterialTheme.typography.labelMedium)
                    Text(
                        stringResource(R.string.onboarding_people_card_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MeetupIllustration() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.width(240.dp)) {
            Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(ChIcons.Calendar), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.sm))
                    Column {
                        Text(stringResource(R.string.onboarding_meet_card_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.onboarding_meet_card_time),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(ChIcons.Pin), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        stringResource(R.string.onboarding_meet_card_place),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ChAvatarStack(
                    people = listOf(StackPerson("J L", 1), StackPerson("P", 1), StackPerson("H", 1)),
                    size = 28.dp,
                    ring = false,
                    extra = 3,
                )
            }
        }
        Text(
            stringResource(R.string.onboarding_meet_caption),
            style = MaterialTheme.typography.labelSmall,
            color = ChTheme.colors.textAccent,
        )
    }
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (index == current) 18.dp else 6.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(if (index == current) MaterialTheme.colorScheme.primary else ChTheme.colors.roomCardBorder.copy(alpha = 0.4f)),
            )
        }
    }
}

/** Figma "Student verification": waiting for an admin, with a small timeline. */
@Composable
fun WaitingForApprovalScreen() {
    val session = LocalAppContainer.current.sessionManager
    var checking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(checking) {
        // The state only changes when the review is done; stop the spinner after a short wait.
        if (checking) {
            delay(1_500)
            checking = false
        }
    }
    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.waiting_bar_title)) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ChSignupStepper(current = 3)
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ChIconBadge(icon = ChIcons.Clock)
                Text(stringResource(R.string.waiting_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.waiting_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(stringResource(R.string.waiting_in_progress), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            ChCard {
                TimelineRow(icon = ChIcons.Check, title = stringResource(R.string.waiting_step_submitted), body = stringResource(R.string.waiting_step_submitted_body), done = true)
                TimelineRow(icon = ChIcons.Clock, title = stringResource(R.string.waiting_step_review), body = stringResource(R.string.waiting_step_review_body), done = true)
                TimelineRow(icon = null, title = stringResource(R.string.waiting_step_approved), body = stringResource(R.string.waiting_step_approved_body), done = false)
            }
            Spacer(Modifier.weight(1f))
            ChButton(
                text = stringResource(R.string.waiting_check),
                onClick = {
                    checking = true
                    session.reloadInBackground()
                },
                loading = checking,
            )
            ChButton(text = stringResource(R.string.back_to_login), onClick = session::signOut, style = ChButtonStyle.Secondary)
            ChFooterNote(text = stringResource(R.string.waiting_footer))
        }
    }
}

@Composable
private fun TimelineRow(icon: Int?, title: String, body: String, done: Boolean) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (done) MaterialTheme.colorScheme.primaryContainer else ChTheme.colors.quiet),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = ChTheme.colors.textAccent, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Figma A21 "You're offline": the saved login exists, but the server does not answer. */
@Composable
fun OfflineScreen(serverUrl: String) {
    val container = LocalAppContainer.current
    val session = container.sessionManager
    // Release builds always use the cloud server: only "Retry" and "Back to login".
    val serverSwitch = container.serverConfig.switchable
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    ChStatusPage(
        title = stringResource(R.string.offline_title),
        body = stringResource(R.string.offline_body),
        content = {
            if (serverSwitch) {
                Text(
                    text = stringResource(R.string.server_current, serverUrl),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        ChButton(text = stringResource(R.string.action_retry), onClick = session::reloadInBackground)
        if (serverSwitch) {
            ChButton(text = stringResource(R.string.server_title), onClick = { showServerDialog = true }, style = ChButtonStyle.Secondary)
        }
        ChButton(text = stringResource(R.string.back_to_login), onClick = session::signOut, style = ChButtonStyle.Text)
    }
    if (showServerDialog && serverSwitch) {
        ServerSettingsDialog(onDismiss = { showServerDialog = false })
    }
}

/** Figma A19 "Please sign in again": the token expired while using the app. */
@Composable
fun SessionExpiredScreen() {
    val session = LocalAppContainer.current.sessionManager
    ChStatusPage(
        title = stringResource(R.string.expired_title),
        body = stringResource(R.string.expired_body),
    ) {
        ChButton(text = stringResource(R.string.expired_button), onClick = session::showLogin)
    }
}

