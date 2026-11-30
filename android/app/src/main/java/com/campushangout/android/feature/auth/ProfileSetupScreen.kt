package com.campushangout.android.feature.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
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
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChTopAppBar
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
            _state.update { it.copy(error = UiText.Res(R.string.profile_error_required)) }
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

/** Figma "Your profile" (step 2 of 4). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(me: Me) {
    val container = LocalAppContainer.current
    val viewModel: ProfileSetupViewModel = viewModel(key = "profile-setup-${me.userId}") {
        ProfileSetupViewModel(container.authRepository, container.sessionManager)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showCountries by rememberSaveable { mutableStateOf(false) }

    Scaffold(topBar = { ChTopAppBar(title = stringResource(R.string.profile_setup_title)) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(R.string.signup_step, 2, 4),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.profile_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.field_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { showCountries = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = state.country?.let { stringResource(R.string.field_nationality_value, it.name) }
                        ?: stringResource(R.string.field_nationality_choose),
                )
            }
            OutlinedTextField(
                value = state.major,
                onValueChange = viewModel::onMajorChange,
                label = { Text(stringResource(R.string.field_major)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.field_languages), style = MaterialTheme.typography.titleSmall)
            if (state.loadingLanguages) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    state.languages.forEach { language ->
                        FilterChip(
                            selected = language.id in state.selectedLanguageIds,
                            onClick = { viewModel.toggleLanguage(language.id) },
                            label = { Text(language.name) },
                        )
                    }
                }
                if (state.languages.isEmpty()) {
                    TextButton(onClick = viewModel::loadLanguages) { Text(stringResource(R.string.action_retry)) }
                }
            }
            state.error?.let { ChErrorText(it.asString()) }
            Spacer(Modifier.height(Spacing.xs))
            Button(
                onClick = viewModel::submit,
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.action_next))
                }
            }
            TextButton(
                onClick = container.sessionManager::signOut,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.action_logout))
            }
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
        title = { Text(stringResource(R.string.field_nationality_choose)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.country_search)) },
                    modifier = Modifier.fillMaxWidth(),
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
    )
}
