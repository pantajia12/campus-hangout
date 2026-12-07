package com.campushangout.android.feature.my

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.BlockedUser
import com.campushangout.android.core.model.ProfileValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.resolve
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.data.block.BlockRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChEmptyState
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.auth.PasswordToggle
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- blocked people

data class BlockedUiState(
    val loading: Boolean = true,
    val people: List<BlockedUser> = emptyList(),
    val busy: Set<Long> = emptySet(),
    val error: UiText? = null,
)

class BlockedUsersViewModel(private val blocks: BlockRepository) : ViewModel() {
    private val _state = MutableStateFlow(BlockedUiState())
    val state: StateFlow<BlockedUiState> = _state.asStateFlow()

    private val _messages = Channel<UiText>(Channel.BUFFERED)
    val messages: Flow<UiText> = _messages.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = it.people.isEmpty(), error = null) }
        viewModelScope.launch {
            when (val result = blocks.blocked()) {
                is ApiResult.Success -> _state.update { it.copy(loading = false, people = result.data) }
                else -> _state.update { it.copy(loading = false, error = result.toUiText()) }
            }
        }
    }

    fun unblock(person: BlockedUser) {
        val userId = person.user.userId
        if (userId in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + userId, error = null) }
        viewModelScope.launch {
            when (val result = blocks.unblock(userId)) {
                is ApiResult.Success -> {
                    _state.update { it.copy(people = it.people.filterNot { p -> p.user.userId == userId }) }
                    _messages.send(UiText.Res(R.string.blocked_unblocked, listOf(person.user.displayName)))
                }
                else -> _state.update { it.copy(error = result.toUiText()) }
            }
            _state.update { it.copy(busy = it.busy - userId) }
        }
    }
}

/** People I blocked, with Unblock. Blocking itself starts from a chat, a message or a Knock. */
@Composable
fun BlockedUsersScreen(onBack: () -> Unit, showMessage: (String) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: BlockedUsersViewModel = viewModel { BlockedUsersViewModel(container.blockRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { showMessage(it.resolve(context)) }
    }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.blocked_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        when {
            state.loading -> ChLoading(modifier = Modifier.padding(padding))
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item {
                    Text(
                        stringResource(R.string.blocked_explain),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.error?.let { error ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            ChErrorText(error.asString())
                            ChButton(text = stringResource(R.string.action_retry), onClick = viewModel::load, fillWidth = false)
                        }
                    }
                }
                if (state.people.isEmpty() && state.error == null) {
                    item {
                        ChEmptyState(
                            title = stringResource(R.string.blocked_empty_title),
                            body = stringResource(R.string.blocked_empty_body),
                            icon = ChIcons.Lock,
                        )
                    }
                }
                items(state.people, key = { it.user.userId }) { person ->
                    ChCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChAvatar(
                                name = person.user.displayName,
                                colorIndex = person.user.avatarColor,
                                size = 44.dp,
                                photoUrl = person.user.photoUrl,
                            )
                            Spacer(Modifier.width(Spacing.md))
                            Text(
                                text = person.user.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            ChButton(
                                text = stringResource(R.string.blocked_unblock),
                                onClick = { viewModel.unblock(person) },
                                style = ChButtonStyle.Secondary,
                                size = ChButtonSize.Small,
                                loading = person.user.userId in state.busy,
                                fillWidth = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- delete account

data class DeleteAccountUiState(
    val password: String = "",
    val understood: Boolean = false,
    val deleting: Boolean = false,
    val passwordError: UiText? = null,
    val error: UiText? = null,
) {
    val canDelete: Boolean get() = password.isNotEmpty() && understood && !deleting
}

class DeleteAccountViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {
    private val _state = MutableStateFlow(DeleteAccountUiState())
    val state: StateFlow<DeleteAccountUiState> = _state.asStateFlow()

    fun onPassword(value: String) = _state.update { it.copy(password = value, passwordError = null, error = null) }

    fun onUnderstood(value: Boolean) = _state.update { it.copy(understood = value) }

    fun delete() {
        val current = _state.value
        if (!current.canDelete) return
        _state.update { it.copy(deleting = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.deleteAccount(current.password)) {
                // The session ends here; the app goes back to the login screen.
                is ApiResult.Success -> session.onAccountDeleted()
                is ApiResult.Failure -> if (result.code == ProfileValues.ERROR_PASSWORD_MISMATCH) {
                    _state.update { it.copy(deleting = false, passwordError = UiText.Res(R.string.delete_account_wrong_password)) }
                } else {
                    _state.update { it.copy(deleting = false, error = result.toUiText()) }
                }
                is ApiResult.NetworkError -> _state.update { it.copy(deleting = false, error = result.toUiText()) }
            }
        }
    }
}

/**
 * Delete account (Google Play requires it inside the app): says what is removed, asks for the password
 * and a last confirmation. The same can be done on the web (/legal/delete-account.html).
 */
@Composable
fun DeleteAccountScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: DeleteAccountViewModel = viewModel { DeleteAccountViewModel(container.authRepository, container.sessionManager) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.delete_account_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .clearFocusOnTap()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(stringResource(R.string.delete_account_header), style = MaterialTheme.typography.titleMedium)
            ChCard {
                Text(stringResource(R.string.delete_account_removed), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.delete_account_kept),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ChTextField(
                value = state.password,
                onValueChange = viewModel::onPassword,
                label = stringResource(R.string.field_password),
                placeholder = stringResource(R.string.login_password_placeholder),
                error = state.passwordError?.asString(),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailing = { PasswordToggle(visible = showPassword, onToggle = { showPassword = !showPassword }) },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = state.understood, role = Role.Checkbox, onValueChange = viewModel::onUnderstood),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = state.understood, onCheckedChange = null, modifier = Modifier.padding(end = Spacing.sm))
                Text(stringResource(R.string.delete_account_understood), style = MaterialTheme.typography.bodyMedium)
            }
            state.error?.let { ChErrorText(it.asString()) }
            ChButton(
                text = stringResource(R.string.delete_account_action),
                onClick = { confirm = true },
                style = ChButtonStyle.Danger,
                enabled = state.canDelete,
                loading = state.deleting,
            )
            ChButton(text = stringResource(R.string.action_cancel), onClick = onBack, style = ChButtonStyle.Secondary)
        }
    }

    if (confirm) {
        ChDialog(
            title = stringResource(R.string.delete_account_confirm_title),
            body = stringResource(R.string.delete_account_confirm_body),
            confirmLabel = stringResource(R.string.delete_account_action),
            onConfirm = {
                confirm = false
                viewModel.delete()
            },
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { confirm = false },
            destructive = true,
            icon = ChIcons.Lock,
        )
    }
}
