package com.campushangout.android.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChFooterNote
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val emailError: UiText? = null,
    val error: UiText? = null,
)

class LoginViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, emailError = null, error = null) }

    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }

    fun login() {
        val current = _state.value
        if (current.loading) return
        if (!isValidEmail(current.email)) {
            _state.update { it.copy(emailError = UiText.Res(R.string.signup_error_email)) }
            return
        }
        if (current.password.isEmpty()) {
            _state.update { it.copy(error = UiText.Res(R.string.login_error_empty)) }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.login(current.email.trim(), current.password)) {
                is ApiResult.Success -> session.onLoggedIn(result.data)
                else -> _state.update {
                    it.copy(error = result.toUiText(mapOf("AUTH_INVALID_CREDENTIALS" to R.string.login_error_credentials)))
                }
            }
            _state.update { it.copy(loading = false) }
        }
    }
}

/** Figma A04 "Welcome back" (A05 with field errors). */
@Composable
fun LoginScreen(onCreateAccount: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: LoginViewModel = viewModel { LoginViewModel(container.authRepository, container.sessionManager) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val serverUrl by container.sessionManager.serverUrl.collectAsStateWithLifecycle()
    // Release builds always use the cloud server: no server button and no address line.
    val serverSwitch = container.serverConfig.switchable
    var showServerDialog by rememberSaveable { mutableStateOf(false) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // The keyboard goes down while signing in, so errors and the loading button stay visible.
    val submit = {
        focusManager.clearFocus()
        viewModel.login()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .clearFocusOnTap()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (serverSwitch) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showServerDialog = true }) {
                    Text(stringResource(R.string.server_button), style = MaterialTheme.typography.labelMedium)
                }
            }
        } else {
            Spacer(Modifier.height(Spacing.lg))
        }
        Spacer(Modifier.height(Spacing.xl))
        Image(
            painter = painterResource(R.drawable.logo_campus_hangout),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)),
        )
        ChScreenHeader(
            title = stringResource(R.string.login_title),
            subtitle = stringResource(R.string.login_subtitle),
        )
        Spacer(Modifier.height(Spacing.sm))
        ChTextField(
            value = state.email,
            onValueChange = viewModel::onEmailChange,
            label = stringResource(R.string.field_email),
            placeholder = stringResource(R.string.field_email_placeholder),
            error = state.emailError?.asString(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        ChTextField(
            value = state.password,
            onValueChange = viewModel::onPasswordChange,
            label = stringResource(R.string.field_password),
            placeholder = stringResource(R.string.login_password_placeholder),
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailing = { PasswordToggle(visible = showPassword, onToggle = { showPassword = !showPassword }) },
        )
        state.error?.let { ChErrorText(it.asString()) }
        Spacer(Modifier.height(Spacing.sm))
        ChButton(text = stringResource(R.string.login_button), onClick = { submit() }, loading = state.loading)
        Spacer(Modifier.height(Spacing.xxl))
        Text(
            text = stringResource(R.string.login_new_here),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        ChButton(text = stringResource(R.string.login_sign_up), onClick = onCreateAccount, style = ChButtonStyle.Secondary)
        ChFooterNote(text = stringResource(R.string.footer_trust))
        if (serverSwitch) {
            Text(
                text = stringResource(R.string.server_current, serverUrl),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.lg),
            )
        } else {
            Spacer(Modifier.height(Spacing.lg))
        }
    }

    if (showServerDialog && serverSwitch) {
        ServerSettingsDialog(onDismiss = { showServerDialog = false })
    }
}

/** "Show" / "Hide" inside a password field. */
@Composable
internal fun PasswordToggle(visible: Boolean, onToggle: () -> Unit) {
    TextButton(onClick = onToggle) {
        Text(
            text = stringResource(if (visible) R.string.password_hide else R.string.password_show),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val EMAIL_PATTERN = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

internal fun isValidEmail(value: String): Boolean = EMAIL_PATTERN.matches(value.trim())

/** Figma password rule: at least 8 characters, including a number. */
internal fun isValidPassword(value: String): Boolean = value.length >= 8 && value.any(Char::isDigit)

