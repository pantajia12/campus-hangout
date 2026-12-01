package com.campushangout.android.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.campushangout.android.designsystem.component.ChSignupStepper
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignupUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val emailError: UiText? = null,
    val passwordError: UiText? = null,
    val error: UiText? = null,
)

class SignupViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(SignupUiState())
    val state: StateFlow<SignupUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, emailError = null, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, passwordError = null, error = null) }

    fun submit() {
        val current = _state.value
        if (current.loading) return
        val emailError = if (isValidEmail(current.email)) null else UiText.Res(R.string.signup_error_email)
        val passwordError = if (isValidPassword(current.password)) null else UiText.Res(R.string.signup_error_password)
        if (emailError != null || passwordError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }

        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val email = current.email.trim()
            when (val signup = auth.signup(email, current.password)) {
                is ApiResult.Success -> when (val login = auth.login(email, current.password)) {
                    is ApiResult.Success -> session.onLoggedIn(login.data)
                    else -> _state.update { it.copy(error = login.toUiText()) }
                }
                is ApiResult.Failure -> if (signup.httpStatus == 409 || signup.code == "AUTH_DUPLICATE_EMAIL") {
                    _state.update { it.copy(emailError = UiText.Res(R.string.signup_error_taken)) }
                } else {
                    _state.update { it.copy(error = signup.toUiText()) }
                }
                is ApiResult.NetworkError -> _state.update { it.copy(error = signup.toUiText()) }
            }
            _state.update { it.copy(loading = false) }
        }
    }
}

/** Figma A06 "Create account" (A23 with errors). Email verification (A07-A09) is not in this version. */
@Composable
fun SignupScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: SignupViewModel = viewModel { SignupViewModel(container.authRepository, container.sessionManager) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        viewModel.submit()
    }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.signup_title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .clearFocusOnTap()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ChSignupStepper(current = 0)
            ChScreenHeader(
                title = stringResource(R.string.signup_header),
                subtitle = stringResource(R.string.signup_subtitle),
            )
            ChTextField(
                value = state.email,
                onValueChange = viewModel::onEmailChange,
                label = stringResource(R.string.field_email),
                placeholder = stringResource(R.string.field_email_placeholder),
                helper = stringResource(R.string.signup_email_helper),
                error = state.emailError?.asString(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            ChTextField(
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                label = stringResource(R.string.field_password),
                placeholder = stringResource(R.string.signup_password_placeholder),
                helper = stringResource(R.string.signup_password_rule),
                error = state.passwordError?.asString(),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                trailing = { PasswordToggle(visible = showPassword, onToggle = { showPassword = !showPassword }) },
            )
            Text(
                text = stringResource(R.string.signup_terms),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let { ChErrorText(it.asString()) }
            Spacer(Modifier.height(Spacing.lg))
            ChButton(text = stringResource(R.string.action_next), onClick = { submit() }, loading = state.loading)
            ChButton(text = stringResource(R.string.signup_to_login), onClick = onBack, style = ChButtonStyle.Secondary)
            ChFooterNote(text = stringResource(R.string.footer_trust))
        }
    }
}
