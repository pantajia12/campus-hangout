package com.campushangout.android.feature.my

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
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
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChListRow
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.auth.ServerSettingsDialog
import com.campushangout.android.feature.legal.LegalDocument
import com.campushangout.android.push.rememberNotificationAccess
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
    val editProfile: () -> Unit,
    val myRooms: () -> Unit,
    val help: () -> Unit,
    val blockedUsers: () -> Unit,
    val document: (LegalDocument) -> Unit,
    val deleteAccount: () -> Unit,
)

/**
 * My campus: one plain profile card and a short menu of item names only, as the team agreed in
 * Figma (fewer colors, no icons or descriptions in lists).
 */
@Composable
fun MyScreen(me: Me, actions: MyActions, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val session = container.sessionManager
    val viewModel: MyViewModel = viewModel { MyViewModel(container.authRepository) }
    val allInterests by viewModel.interests.collectAsStateWithLifecycle()
    val serverUrl by session.serverUrl.collectAsStateWithLifecycle()
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    var showLogout by rememberSaveable { mutableStateOf(false) }
    val notifications = rememberNotificationAccess()
    val profile = me.profile
    val name = profile?.publicName ?: me.email
    val interests = allInterests.filter { it.id in profile?.interestIds.orEmpty() }.joinToString(", ") { it.name }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ChTopAppBar(title = stringResource(R.string.my_title), large = true)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            ChCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChAvatar(name = name, colorIndex = profile?.color ?: 1, size = 56.dp, photoUrl = profile?.photoUrl)
                    Spacer(Modifier.width(Spacing.md))
                    Column {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        // With a nickname, say which name real-name rooms show.
                        if (profile != null && profile.publicName != profile.name) {
                            Text(
                                stringResource(R.string.my_real_name, profile.name),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val line = listOf(profile?.major.orEmpty(), countryName(profile?.nationality)).filter { it.isNotBlank() }
                        if (line.isNotEmpty()) {
                            Text(
                                line.joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                ProfileLine(label = stringResource(R.string.edit_profile_bio), value = profile?.bio.orEmpty())
                ProfileLine(label = stringResource(R.string.my_interests), value = interests)
                ChButton(
                    text = stringResource(R.string.my_edit_profile),
                    onClick = actions.editProfile,
                    style = ChButtonStyle.Secondary,
                    size = ChButtonSize.Small,
                )
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Column {
                    ChListRow(title = stringResource(R.string.my_rooms_title), onClick = actions.myRooms)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(title = stringResource(R.string.blocked_title), onClick = actions.blockedUsers)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (container.pushManager.available) {
                        // Opens the system settings for this app, where notifications are turned on or off.
                        ChListRow(
                            title = stringResource(R.string.my_notifications),
                            subtitle = stringResource(if (notifications.enabled) R.string.my_notifications_on else R.string.my_notifications_off),
                            onClick = notifications.openSettings,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    ChListRow(title = stringResource(R.string.help_title), onClick = actions.help)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // Release builds always use the cloud server: no server row.
                    if (container.serverConfig.switchable) {
                        ChListRow(title = stringResource(R.string.server_title), subtitle = serverUrl, onClick = { showServerDialog = true })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    ChListRow(
                        title = stringResource(R.string.action_logout),
                        tint = MaterialTheme.colorScheme.error,
                        showChevron = false,
                        onClick = { showLogout = true },
                    )
                }
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Column {
                    ChListRow(title = stringResource(R.string.legal_terms), onClick = { actions.document(LegalDocument.TERMS) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(title = stringResource(R.string.legal_privacy), onClick = { actions.document(LegalDocument.PRIVACY) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ChListRow(
                        title = stringResource(R.string.delete_account_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = actions.deleteAccount,
                    )
                }
            }
        }
    }

    if (showServerDialog && container.serverConfig.switchable) {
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
            destructive = true,
            icon = ChIcons.Lock,
        )
    }
}

/** "Status message: ..." inside the profile card; an empty value shows a gray hint. */
@Composable
private fun ProfileLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value.ifBlank { stringResource(R.string.my_not_set) },
            style = MaterialTheme.typography.bodyMedium,
            color = if (value.isBlank()) ChTheme.colors.textMuted else MaterialTheme.colorScheme.onSurface,
        )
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
