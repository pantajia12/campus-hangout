package com.campushangout.android.feature.my

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.countryName
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChListRow
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.auth.ServerSettingsDialog
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Interest and language names, so the profile shows words instead of ids. */
class MyViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _interests = MutableStateFlow<List<Option>>(emptyList())
    val interests: StateFlow<List<Option>> = _interests.asStateFlow()

    init {
        viewModelScope.launch {
            val result = auth.interests()
            if (result is ApiResult.Success) _interests.value = result.data
        }
    }
}

/** Navigation out of My campus. */
data class MyActions(
    val myRooms: () -> Unit,
    val help: () -> Unit,
    val showMessage: (String) -> Unit,
)

/** Figma "My campus": profile card, interests, menu and log out (A24). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyScreen(me: Me, actions: MyActions, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val session = container.sessionManager
    val viewModel: MyViewModel = viewModel { MyViewModel(container.authRepository) }
    val allInterests by viewModel.interests.collectAsStateWithLifecycle()
    val serverUrl by session.serverUrl.collectAsStateWithLifecycle()
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    var showLogout by rememberSaveable { mutableStateOf(false) }
    val profile = me.profile
    val name = profile?.name ?: me.email
    val interests = allInterests.filter { it.id in profile?.interestIds.orEmpty() }
    val editSoon = stringResource(R.string.edit_profile_coming_soon)

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.my_title), large = true)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            ProfileCard(
                name = name,
                colorIndex = profile?.color ?: 1,
                line = listOf(profile?.major.orEmpty(), countryName(profile?.nationality)).filter { it.isNotBlank() }.joinToString(" · "),
                bio = profile?.bio,
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.my_interests), style = MaterialTheme.typography.titleSmall)
                if (interests.isEmpty()) {
                    Text(
                        stringResource(R.string.my_interests_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        interests.forEach { interest ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(Spacing.xs))
                                Text(interest.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Column {
                    ChListRow(
                        title = stringResource(R.string.my_edit_profile),
                        subtitle = stringResource(R.string.my_edit_profile_sub),
                        icon = ChIcons.MyOutline,
                        onClick = { actions.showMessage(editSoon) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(
                        title = stringResource(R.string.my_rooms_title),
                        subtitle = stringResource(R.string.my_rooms_sub),
                        icon = ChIcons.HomeOutline,
                        onClick = actions.myRooms,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(
                        title = stringResource(R.string.help_title),
                        subtitle = stringResource(R.string.help_sub),
                        icon = ChIcons.Lock,
                        onClick = actions.help,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(
                        title = stringResource(R.string.server_title),
                        subtitle = serverUrl,
                        icon = ChIcons.Globe,
                        onClick = { showServerDialog = true },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(
                        title = stringResource(R.string.action_logout),
                        icon = ChIcons.Lock,
                        tint = MaterialTheme.colorScheme.error,
                        showChevron = false,
                        onClick = { showLogout = true },
                    )
                }
            }
            Text(
                text = stringResource(R.string.my_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showServerDialog) {
        ServerSettingsDialog(onDismiss = { showServerDialog = false })
    }
    if (showLogout) {
        ChDialog(
            title = stringResource(R.string.logout_title),
            body = stringResource(R.string.logout_body),
            confirmLabel = stringResource(R.string.action_logout),
            onConfirm = {
                showLogout = false
                session.signOut()
            },
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { showLogout = false },
            icon = ChIcons.Lock,
        )
    }
}

/** Navy card with the avatar, name, major and country, and the status message. */
@Composable
private fun ProfileCard(name: String, colorIndex: Int, line: String, bio: String?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Column(modifier = Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChAvatar(name = name, colorIndex = colorIndex, size = 56.dp)
                Spacer(Modifier.width(Spacing.md))
                Column {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (!bio.isNullOrBlank()) Text(bio, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Figma "Help & Safety". */
@Composable
fun HelpScreen(onBack: () -> Unit) {
    androidx.compose.material3.Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.help_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.help_intro), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.help_report_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.help_report_body), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.help_leave_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.help_leave_body), style = MaterialTheme.typography.bodyMedium)
            ChButton(text = stringResource(R.string.help_back), onClick = onBack, style = ChButtonStyle.Secondary)
        }
    }
}
