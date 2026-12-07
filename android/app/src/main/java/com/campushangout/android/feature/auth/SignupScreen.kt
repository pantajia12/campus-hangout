package com.campushangout.android.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChSignupStepper
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.feature.legal.LegalDocument
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignupUiState(
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    val ageConfirmed: Boolean = false,
    val termsAgreed: Boolean = false,
    val privacyAgreed: Boolean = false,
    val loading: Boolean = false,
    val emailError: UiText? = null,
    val passwordError: UiText? = null,
    val confirmError: UiText? = null,
    val agreementError: UiText? = null,
    val error: UiText? = null,
) {
    val allAgreed: Boolean get() = ageConfirmed && termsAgreed && privacyAgreed
}

class SignupViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(SignupUiState())
    val state: StateFlow<SignupUiState> = _state.asStateFlow()

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, emailError = null, error = null) }
    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, passwordError = null, confirmError = null, error = null) }
    fun onConfirmChange(value: String) = _state.update { it.copy(confirm = value, confirmError = null, error = null) }

    fun onAgreeAll(checked: Boolean) = _state.update {
        it.copy(ageConfirmed = checked, termsAgreed = checked, privacyAgreed = checked, agreementError = null)
    }
    fun onAge(checked: Boolean) = _state.update { it.copy(ageConfirmed = checked, agreementError = null) }
    fun onTerms(checked: Boolean) = _state.update { it.copy(termsAgreed = checked, agreementError = null) }
    fun onPrivacy(checked: Boolean) = _state.update { it.copy(privacyAgreed = checked, agreementError = null) }

    fun submit() {
        val current = _state.value
        if (current.loading) return
        val emailError = if (isValidEmail(current.email)) null else UiText.Res(R.string.signup_error_email)
        val passwordError = if (isValidPassword(current.password)) null else UiText.Res(R.string.signup_error_password)
        val confirmError = if (current.confirm == current.password) null else UiText.Res(R.string.signup_error_confirm)
        val agreementError = if (current.allAgreed) null else UiText.Res(R.string.signup_error_agreements)
        if (emailError != null || passwordError != null || confirmError != null || agreementError != null) {
            _state.update {
                it.copy(emailError = emailError, passwordError = passwordError, confirmError = confirmError, agreementError = agreementError)
            }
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

/**
 * Figma A06 "Create account" (A23 with errors), with the password typed twice, the password rules
 * checked while typing, and the required agreements (14 or older, terms, privacy) before the account exists.
 * Email verification (A07-A09) is not in this version.
 */
@Composable
fun SignupScreen(onBack: () -> Unit, onOpenDocument: (LegalDocument) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: SignupViewModel = viewModel { SignupViewModel(container.authRepository, container.sessionManager) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val submit = {
        focusManager.clearFocus()
        viewModel.submit()
    }
    val transformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()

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
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ChTextField(
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    label = stringResource(R.string.field_password),
                    placeholder = stringResource(R.string.signup_password_placeholder),
                    error = state.passwordError?.asString(),
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    trailing = { PasswordToggle(visible = showPassword, onToggle = { showPassword = !showPassword }) },
                )
                // The rules light up as they are met, so nobody has to guess why "Next" fails.
                RuleLine(text = stringResource(R.string.signup_rule_length), met = state.password.length >= PASSWORD_MIN_LENGTH)
                RuleLine(text = stringResource(R.string.signup_rule_digit), met = state.password.any(Char::isDigit))
            }
            val matches = state.confirm.isNotEmpty() && state.confirm == state.password
            // Say "do not match" only once the second entry is as long as the first (not after every key).
            val mismatchWhileTyping = state.confirm.isNotEmpty() && !matches && state.confirm.length >= state.password.length
            ChTextField(
                value = state.confirm,
                onValueChange = viewModel::onConfirmChange,
                label = stringResource(R.string.field_password_confirm),
                placeholder = stringResource(R.string.signup_confirm_placeholder),
                error = (state.confirmError?.asString()) ?: if (mismatchWhileTyping) stringResource(R.string.signup_error_confirm) else null,
                visualTransformation = transformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            )
            if (matches) RuleLine(text = stringResource(R.string.signup_confirm_match), met = true)

            Agreements(
                state = state,
                onAgreeAll = viewModel::onAgreeAll,
                onAge = viewModel::onAge,
                onTerms = viewModel::onTerms,
                onPrivacy = viewModel::onPrivacy,
                onOpenDocument = onOpenDocument,
            )
            state.agreementError?.let { ChErrorText(it.asString()) }
            state.error?.let { ChErrorText(it.asString()) }
            Spacer(Modifier.height(Spacing.sm))
            ChButton(text = stringResource(R.string.action_next), onClick = { submit() }, loading = state.loading)
            ChButton(text = stringResource(R.string.signup_to_login), onClick = onBack, style = ChButtonStyle.Secondary)
            ChFooterNote(text = stringResource(R.string.footer_trust))
        }
    }
}

/** A password rule with a check when it is met. */
@Composable
private fun RuleLine(text: String, met: Boolean) {
    val color = if (met) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(
            painter = painterResource(if (met) ChIcons.Check else ChIcons.Dot),
            contentDescription = if (met) stringResource(R.string.signup_rule_met) else null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

/** "Agree to all", then each required item; terms and privacy can be read first. */
@Composable
private fun Agreements(
    state: SignupUiState,
    onAgreeAll: (Boolean) -> Unit,
    onAge: (Boolean) -> Unit,
    onTerms: (Boolean) -> Unit,
    onPrivacy: (Boolean) -> Unit,
    onOpenDocument: (LegalDocument) -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.padding(vertical = Spacing.xs)) {
            CheckRow(
                text = stringResource(R.string.signup_agree_all),
                checked = state.allAgreed,
                onCheckedChange = onAgreeAll,
                strong = true,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = Spacing.md))
            CheckRow(text = stringResource(R.string.signup_agree_age), checked = state.ageConfirmed, onCheckedChange = onAge)
            CheckRow(
                text = stringResource(R.string.signup_agree_terms),
                checked = state.termsAgreed,
                onCheckedChange = onTerms,
                onView = { onOpenDocument(LegalDocument.TERMS) },
            )
            CheckRow(
                text = stringResource(R.string.signup_agree_privacy),
                checked = state.privacyAgreed,
                onCheckedChange = onPrivacy,
                onView = { onOpenDocument(LegalDocument.PRIVACY) },
            )
        }
    }
}

@Composable
private fun CheckRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    strong: Boolean = false,
    onView: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(start = Spacing.xs, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(Spacing.sm))
        Text(
            text = text,
            style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (onView != null) {
            TextButton(onClick = onView) {
                Text(stringResource(R.string.signup_agree_view), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The server's rule (account docs): at least 8 characters. The app also asks for a number (Figma). */
private const val PASSWORD_MIN_LENGTH = 8
