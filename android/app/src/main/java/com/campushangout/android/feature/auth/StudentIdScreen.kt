package com.campushangout.android.feature.auth

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.Me
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChDialog
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChFooterNote
import com.campushangout.android.designsystem.component.ChIconBadge
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChInfoBox
import com.campushangout.android.designsystem.component.ChInfoTone
import com.campushangout.android.designsystem.component.ChScreenHeader
import com.campushangout.android.designsystem.component.ChSignupStepper
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.ChTheme
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StudentIdUiState(
    val photo: Uri? = null,
    val submitting: Boolean = false,
    val showUnreadable: Boolean = false,
    val error: UiText? = null,
)

class StudentIdViewModel(
    private val auth: AuthRepository,
    private val session: SessionManager,
) : ViewModel() {

    private val _state = MutableStateFlow(StudentIdUiState())
    val state: StateFlow<StudentIdUiState> = _state.asStateFlow()

    fun onPhotoPicked(uri: Uri?) {
        if (uri != null) _state.update { it.copy(photo = uri, error = null, showUnreadable = false) }
    }

    fun dismissUnreadable() = _state.update { it.copy(showUnreadable = false) }

    fun submit() {
        val photo = _state.value.photo ?: return
        if (_state.value.submitting) return
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            when (val result = auth.submitStudentId(photo)) {
                is ApiResult.Success -> session.reload()
                is ApiResult.Failure -> if (result.isUnreadableImage()) {
                    _state.update { it.copy(showUnreadable = true) }
                } else {
                    _state.update { it.copy(error = result.toUiText()) }
                }
                is ApiResult.NetworkError -> _state.update { it.copy(error = result.toUiText()) }
            }
            _state.update { it.copy(submitting = false) }
        }
    }

    private fun ApiResult.Failure.isUnreadableImage(): Boolean =
        code == "IMAGE_UNREADABLE" || httpStatus == 413 || code.contains("IMAGE") || code.contains("FILE")
}

/** Figma A11-A15: upload, "Looking good?", rejected, and "This image can't be uploaded". */
@Composable
fun StudentIdScreen(me: Me, rejected: Boolean, rejectionReason: String?) {
    val container = LocalAppContainer.current
    val viewModel: StudentIdViewModel = viewModel(key = "student-id-${me.userId}") {
        StudentIdViewModel(container.authRepository, container.sessionManager)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onPhotoPicked(uri)
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val photo = state.photo
    val preview = rememberPhotoPreview(photo)
    val fileInfo = rememberFileInfo(photo)

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(R.string.student_id_title)) },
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
            ChSignupStepper(current = 2)
            when {
                photo != null -> ChScreenHeader(
                    title = stringResource(R.string.student_id_check_title),
                    subtitle = stringResource(R.string.student_id_check_body),
                )
                rejected -> ChScreenHeader(
                    title = stringResource(R.string.student_id_rejected_title),
                    subtitle = stringResource(R.string.student_id_rejected_body),
                )
                else -> ChScreenHeader(
                    title = stringResource(R.string.student_id_header),
                    subtitle = stringResource(R.string.student_id_body),
                )
            }
            if (rejected && photo == null) {
                ChInfoBox(
                    title = stringResource(R.string.student_id_rejected_box),
                    body = rejectionReason?.takeIf { it.isNotBlank() } ?: stringResource(R.string.student_id_rejected_no_reason),
                    tone = ChInfoTone.Error,
                    icon = ChIcons.Camera,
                )
            }
            if (photo == null) {
                UploadBox(onPick = pickPhoto)
            } else {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = stringResource(R.string.student_id_preview),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(ChTheme.colors.roomCard),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(ChIcons.Check), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = fileInfo ?: stringResource(R.string.student_id_file_chosen),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ChInfoBox(
                title = stringResource(R.string.student_id_tip_title),
                body = stringResource(R.string.student_id_tip_body),
            )
            state.error?.let { ChErrorText(it.asString()) }
            Spacer(Modifier.height(Spacing.sm))
            ChButton(
                text = stringResource(R.string.student_id_submit),
                onClick = viewModel::submit,
                enabled = photo != null,
                loading = state.submitting,
            )
            if (photo != null) {
                ChButton(text = stringResource(R.string.student_id_change), onClick = pickPhoto, style = ChButtonStyle.Secondary)
            }
            ChFooterNote(text = stringResource(R.string.student_id_footer))
            ChButton(
                text = stringResource(R.string.action_logout),
                onClick = container.sessionManager::signOut,
                style = ChButtonStyle.Text,
            )
        }
    }

    if (state.showUnreadable) {
        ChDialog(
            title = stringResource(R.string.student_id_unreadable_title),
            body = stringResource(R.string.student_id_unreadable_body),
            confirmLabel = stringResource(R.string.student_id_change),
            onConfirm = {
                viewModel.dismissUnreadable()
                pickPhoto()
            },
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = viewModel::dismissUnreadable,
        )
    }
}

/** Dashed-looking upload card: icon, title, rules and a "Choose image file" button. */
@Composable
private fun UploadBox(onPick: () -> Unit) {
    ChCard(
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            ChIconBadge(icon = ChIcons.Camera)
            Text(text = stringResource(R.string.student_id_add), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(R.string.student_id_rules),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChButton(
                text = stringResource(R.string.student_id_pick),
                onClick = onPick,
                style = ChButtonStyle.Secondary,
                size = ChButtonSize.Small,
                fillWidth = false,
            )
        }
    }
}

/** A small preview of the chosen photo, decoded off the main thread. */
@Composable
private fun rememberPhotoPreview(uri: Uri?): ImageBitmap? {
    val context = LocalContext.current
    val preview by produceState<ImageBitmap?>(initialValue = null, uri) {
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    return preview
}

/** "student-id.jpg · 1.8 MB" for the chosen file. */
@Composable
private fun rememberFileInfo(uri: Uri?): String? {
    val context = LocalContext.current
    val info by produceState<String?>(initialValue = null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) { fileInfo(context, uri) }
    }
    return info
}

private fun fileInfo(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getString(0)
            val size = if (cursor.isNull(1)) null else Formatter.formatShortFileSize(context, cursor.getLong(1))
            listOfNotNull(name, size).joinToString(" · ")
        }
}.getOrNull()
