package com.campushangout.android.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.CreateProfileBody
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.Country
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.allCountries
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChChoiceRow
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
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

data class ProfileSetupUiState(
    val name: String = "",
    val country: Country? = null,
    val major: String = "",
    val languages: List<Option> = emptyList(),
    val selectedLanguageIds: Set<Long> = emptySet(),
    val loadingLanguages: Boolean = true,
    val submitting: Boolean = false,
    val showErrors: Boolean = false,
    val error: UiText? = null,
)

class ProfileSetupViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(ProfileSetupUiState())
    val state: StateFlow<ProfileSetupUiState> = _state.asStateFlow()

    init {
        loadLanguages()
    }

    fun loadLanguages() {
        _state.update { it.copy(loadingLanguages = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.languages()) {
                is ApiResult.Success -> _state.update { it.copy(languages = result.data, loadingLanguages = false) }
                else -> _state.update { it.copy(loadingLanguages = false, error = result.toUiText()) }
            }
        }
    }

    fun onNameChange(value: String) = _state.update { it.copy(name = value, error = null) }
    fun onMajorChange(value: String) = _state.update { it.copy(major = value, error = null) }
    fun onCountryChange(value: Country) = _state.update { it.copy(country = value, error = null) }

    fun toggleLanguage(id: Long) = _state.update {
        val selected = if (id in it.selectedLanguageIds) it.selectedLanguageIds - id else it.selectedLanguageIds + id
        it.copy(selectedLanguageIds = selected, error = null)
    }

    fun submit() {
        val current = _state.value
        if (current.submitting) return
        val country = current.country
        if (current.name.isBlank() || country == null || current.major.isBlank() || current.selectedLanguageIds.isEmpty()) {
            _state.update { it.copy(showErrors = true, error = UiText.Res(R.string.profile_error_required)) }
            return
        }
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val body = CreateProfileBody(
                name = current.name.trim(),
                nationality = country.code,
                major = current.major.trim(),
                languageIds = current.selectedLanguageIds.toList(),
            )
            when (val result = auth.createProfile(body)) {
                is ApiResult.Success -> session.reload()
                else -> _state.update { it.copy(error = result.toUiText()) }
            }
            _state.update { it.copy(submitting = false) }
        }
    }
}

/** Figma A10 "Your profile" (step 2 of 4) and A25 "Languages you use". */
@Composable
fun ProfileSetupScreen(me: Me) {
    val container = LocalAppContainer.current
    val viewModel: ProfileSetupViewModel = viewModel(key = "profile-setup-${me.userId}") {
        ProfileSetupViewModel(container.authRepository, container.sessionManager)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCountries by rememberSaveable { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    val required = stringResource(R.string.field_required)
    val languageNames = state.languages.filter { it.id in state.selectedLanguageIds }.joinToString(", ") { it.name }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.profile_setup_title)) },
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
            ChSignupStepper(current = 1)
            ChScreenHeader(title = stringResource(R.string.profile_setup_header), subtitle = null)
            ChTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = stringResource(R.string.field_name),
                placeholder = stringResource(R.string.field_name_placeholder),
                error = if (state.showErrors && state.name.isBlank()) required else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            )
            ChTextField(
                value = state.country?.name.orEmpty(),
                onValueChange = {},
                label = stringResource(R.string.field_nationality),
                placeholder = stringResource(R.string.field_nationality_choose),
                error = if (state.showErrors && state.country == null) required else null,
                trailing = { Icon(painterResource(ChIcons.ChevronDown), contentDescription = null) },
                onClick = { showCountries = true },
            )
            ChTextField(
                value = state.major,
                onValueChange = viewModel::onMajorChange,
                label = stringResource(R.string.field_major),
                placeholder = stringResource(R.string.field_major_placeholder),
                error = if (state.showErrors && state.major.isBlank()) required else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            )
            ChTextField(
                value = languageNames,
                onValueChange = {},
                label = stringResource(R.string.field_languages),
                placeholder = stringResource(R.string.field_languages_choose),
                helper = stringResource(R.string.field_languages_helper),
                error = if (state.showErrors && state.selectedLanguageIds.isEmpty()) required else null,
                trailing = {
                    if (state.loadingLanguages) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(painterResource(ChIcons.ChevronDown), contentDescription = null)
                    }
                },
                onClick = {
                    if (state.languages.isEmpty()) viewModel.loadLanguages() else showLanguages = true
                },
            )
            state.error?.let { ChErrorText(it.asString()) }
            Spacer(Modifier.height(Spacing.lg))
            ChButton(text = stringResource(R.string.action_next), onClick = viewModel::submit, loading = state.submitting)
            ChButton(
                text = stringResource(R.string.action_logout),
                onClick = container.sessionManager::signOut,
                style = ChButtonStyle.Text,
            )
        }
    }

    if (showCountries) {
        CountryPickerDialog(
            onPick = {
                viewModel.onCountryChange(it)
                showCountries = false
            },
            onDismiss = { showCountries = false },
        )
    }
    if (showLanguages) {
        LanguagesDialog(
            languages = state.languages,
            selected = state.selectedLanguageIds,
            onToggle = viewModel::toggleLanguage,
            onDone = { showLanguages = false },
        )
    }
}

/** Figma A25 "Languages you use", shown full screen. */
@Composable
private fun LanguagesDialog(languages: List<Option>, selected: Set<Long>, onToggle: (Long) -> Unit, onDone: () -> Unit) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .safeDrawingPadding()
                .padding(horizontal = Spacing.screen, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ChScreenHeader(
                title = stringResource(R.string.languages_title),
                subtitle = stringResource(R.string.languages_body),
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(languages, key = { it.id }) { language ->
                    ChChoiceRow(text = language.name, selected = language.id in selected, onClick = { onToggle(language.id) })
                }
            }
            ChButton(text = stringResource(R.string.action_done), onClick = onDone)
        }
    }
}

@Composable
private fun CountryPickerDialog(onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    val countries = remember { allCountries() }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) countries else countries.filter { it.name.contains(q, ignoreCase = true) || it.code.equals(q, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.field_nationality_choose), style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ChTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.country_search),
                    trailing = { Icon(painterResource(ChIcons.Search), contentDescription = null) },
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.code }) { country ->
                        Text(
                            text = country.name,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(country) }
                                .padding(vertical = Spacing.md),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

