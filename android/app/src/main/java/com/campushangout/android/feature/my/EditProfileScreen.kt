package com.campushangout.android.feature.my

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.campushangout.android.core.model.ProfileValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.resolve
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChAvatar
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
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
    val nickname: String = "",
    val photoUrl: String? = null,
    val photoBusy: Boolean = false,
    val photoError: UiText? = null,
    val nicknameError: UiText? = null,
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
            nickname = me.profile?.nickname.orEmpty(),
            photoUrl = me.profile?.photoUrl,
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

    fun onNickname(value: String) = _state.update {
        it.copy(nickname = value.take(ProfileValues.NICKNAME_MAX), nicknameError = null, error = null)
    }

    /** A new photo is saved right away (like most chat apps), apart from the Save button. */
    fun uploadPhoto(uri: Uri) = changePhoto { auth.uploadPhoto(uri) }

    fun removePhoto() = changePhoto { auth.removePhoto() }

    private fun changePhoto(call: suspend () -> ApiResult<Me>) {
        if (_state.value.photoBusy) return
        _state.update { it.copy(photoBusy = true, photoError = null) }
        viewModelScope.launch {
            when (val result = call()) {
                is ApiResult.Success -> {
                    _state.update { it.copy(photoUrl = result.data.profile?.photoUrl) }
                    session.reloadInBackground()
                }
                else -> _state.update {
                    it.copy(
                        photoError = result.toUiText(
                            mapOf(
                                ProfileValues.ERROR_PHOTO_INVALID to R.string.edit_profile_photo_invalid,
                                ProfileValues.ERROR_PHOTO_TOO_LARGE to R.string.edit_profile_photo_too_large,
                            ),
                        ),
                    )
                }
            }
            _state.update { it.copy(photoBusy = false) }
        }
    }

    fun onColor(value: Int) = _state.update { it.copy(color = value, error = null) }

    fun toggleInterest(id: Long) = _state.update {
        val ids = if (id in it.interestIds) it.interestIds - id else it.interestIds + id
        it.copy(interestIds = ids, error = null)
    }

    fun save() {
        val s = _state.value
        if (s.saving) return
        val nickname = s.nickname.trim()
        if (nickname.isNotEmpty() && nickname.length < ProfileValues.NICKNAME_MIN) {
            _state.update { it.copy(nicknameError = UiText.Res(R.string.edit_profile_nickname_short, listOf(ProfileValues.NICKNAME_MIN))) }
            return
        }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            // An empty nickname is sent as "" so the server removes it.
            val body = PatchProfileBody(bio = s.bio.trim(), color = s.color, interestIds = s.interestIds.toList(), nickname = nickname)
            when (val result = auth.patchProfile(body)) {
                is ApiResult.Success -> {
                    session.reload()
                    _saved.send(Unit)
                }
                is ApiResult.Failure -> if (result.code == ProfileValues.ERROR_INVALID_NICKNAME) {
                    _state.update { it.copy(nicknameError = UiText.Res(R.string.edit_profile_nickname_invalid)) }
                } else {
                    _state.update { it.copy(error = result.toUiText()) }
                }
                is ApiResult.NetworkError -> _state.update { it.copy(error = result.toUiText()) }
            }
            _state.update { it.copy(saving = false) }
        }
    }
}

/**
 * Edit profile: photo, nickname, status message, avatar color and interests. These are the profile
 * fields the server can change; the verified name, major and nationality come from sign-up.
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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.uploadPhoto(uri)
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
            PhotoSection(
                name = state.nickname.trim().ifEmpty { name },
                color = state.color,
                photoUrl = state.photoUrl,
                busy = state.photoBusy,
                error = state.photoError?.asString(),
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = viewModel::removePhoto,
            )
            ChTextField(
                value = state.nickname,
                onValueChange = viewModel::onNickname,
                label = stringResource(R.string.edit_profile_nickname),
                placeholder = stringResource(R.string.edit_profile_nickname_placeholder),
                helper = stringResource(R.string.edit_profile_nickname_help, name),
                error = state.nicknameError?.asString(),
                counter = stringResource(R.string.room_form_counter, state.nickname.length, ProfileValues.NICKNAME_MAX),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.edit_profile_color), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(R.string.edit_profile_color_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    ChAvatar(name = state.nickname.trim().ifEmpty { name }, colorIndex = state.color, size = 56.dp)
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

/** The photo (or initials) with "Choose photo" and "Remove". Not shown in anonymous rooms. */
@Composable
private fun PhotoSection(
    name: String,
    color: Int,
    photoUrl: String?,
    busy: Boolean,
    error: String?,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.edit_profile_photo), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Box(contentAlignment = Alignment.Center) {
                ChAvatar(name = name, colorIndex = color, size = 88.dp, photoUrl = photoUrl)
                if (busy) ChLoading(modifier = Modifier.size(88.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ChButton(
                    text = stringResource(if (photoUrl == null) R.string.edit_profile_photo_add else R.string.edit_profile_photo_change),
                    onClick = onPick,
                    style = ChButtonStyle.Secondary,
                    size = ChButtonSize.Small,
                    icon = ChIcons.Camera,
                    enabled = !busy,
                    fillWidth = false,
                )
                if (photoUrl != null) {
                    ChButton(
                        text = stringResource(R.string.edit_profile_photo_remove),
                        onClick = onRemove,
                        style = ChButtonStyle.Text,
                        size = ChButtonSize.Small,
                        enabled = !busy,
                        fillWidth = false,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.edit_profile_photo_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { ChErrorText(it) }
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
