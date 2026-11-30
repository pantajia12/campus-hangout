package com.campushangout.android.feature.my

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.model.Option
import com.campushangout.android.core.model.PatchProfileBody
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.resolve
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChChip
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.AVATAR_COLOR_COUNT
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.designsystem.theme.avatarColors
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val BIO_MAX = 150

data class EditProfileUiState(
    val bio: String = "",
    val color: Int = 1,
    val interestIds: Set<Long> = emptySet(),
    val interests: List<Option> = emptyList(),
    val loadingInterests: Boolean = true,
    val saving: Boolean = false,
    val error: UiText? = null,
)

class EditProfileViewModel(
    me: Me,
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(
        EditProfileUiState(
            bio = me.profile?.bio.orEmpty(),
            color = me.profile?.color ?: 1,
            interestIds = me.profile?.interestIds.orEmpty().toSet(),
        ),
    )
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()

    private val _saved = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = _saved.receiveAsFlow()

    init {
        loadInterests()
    }

    fun loadInterests() {
        _state.update { it.copy(loadingInterests = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.interests()) {
                is ApiResult.Success -> _state.update { it.copy(interests = result.data, loadingInterests = false) }
                else -> _state.update { it.copy(loadingInterests = false, error = result.toUiText()) }
            }
        }
    }

    fun onBio(value: String) = _state.update { it.copy(bio = value.take(BIO_MAX), error = null) }

    fun onColor(value: Int) = _state.update { it.copy(color = value, error = null) }

    fun toggleInterest(id: Long) = _state.update {
        val ids = if (id in it.interestIds) it.interestIds - id else it.interestIds + id
        it.copy(interestIds = ids, error = null)
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val body = PatchProfileBody(bio = s.bio.trim(), color = s.color, interestIds = s.interestIds.toList())
            when (val result = auth.patchProfile(body)) {
                is ApiResult.Success -> {
                    session.reload()
                    _saved.send(Unit)
                }
                else -> _state.update { it.copy(error = result.toUiText()) }
            }
            _state.update { it.copy(saving = false) }
        }
    }
}

/**
 * Edit profile: status message, avatar color and interests. These are the profile fields the
 * server can change; name, major and nationality come from sign-up.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(me: Me, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: EditProfileViewModel = viewModel(key = "edit-profile-${me.userId}") {
        EditProfileViewModel(me, container.authRepository, container.sessionManager)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val name = me.profile?.name ?: me.email

    LaunchedEffect(viewModel) {
        viewModel.saved.collect { onSaved(UiText.Res(R.string.edit_profile_saved).resolve(context)) }
    }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.my_edit_profile), onBack = onBack) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        state.error?.let { ChErrorText(it.asString()) }
                        ChButton(text = stringResource(R.string.room_form_save), onClick = viewModel::save, loading = state.saving)
                    }
                }
            }
        },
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
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.edit_profile_color), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    ChAvatar(name = name, colorIndex = state.color, size = 56.dp)
                    (1..AVATAR_COLOR_COUNT).forEach { index ->
                        ColorOption(index = index, selected = state.color == index, onClick = { viewModel.onColor(index) })
                    }
                }
            }
            ChTextField(
                value = state.bio,
                onValueChange = viewModel::onBio,
                label = stringResource(R.string.edit_profile_bio),
                placeholder = stringResource(R.string.edit_profile_bio_placeholder),
                counter = stringResource(R.string.room_form_counter, state.bio.length, BIO_MAX),
                singleLine = false,
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.my_interests), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.edit_profile_interests_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.loadingInterests) {
                    ChLoading(modifier = Modifier.size(48.dp))
                } else if (state.interests.isEmpty()) {
                    ChButton(text = stringResource(R.string.action_retry), onClick = viewModel::loadInterests, fillWidth = false)
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        state.interests.forEach { interest ->
                            ChChip(
                                text = interest.name,
                                selected = interest.id in state.interestIds,
                                onClick = { viewModel.toggleInterest(interest.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One avatar color: a filled circle, outlined with a check when chosen. */
@Composable
private fun ColorOption(index: Int, selected: Boolean, onClick: () -> Unit) {
    val (fill, content) = avatarColors(index)
    val label = stringResource(R.string.edit_profile_color_option, index)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(fill)
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
                role = Role.RadioButton
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(ChIcons.Check), contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
    }
}
