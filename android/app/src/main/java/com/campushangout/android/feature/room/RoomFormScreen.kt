package com.campushangout.android.feature.room

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.RoomValues
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.formatMeetupClock
import com.campushangout.android.core.ui.formatMeetupDate
import com.campushangout.android.core.ui.label
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonSize
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChChip
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChSegmented
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import java.time.LocalDate
import java.time.LocalTime

/** Figma 08 "Create room"; with [roomId] it edits the host's room instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomFormScreen(roomId: Long?, onBack: () -> Unit, onCreated: (Long) -> Unit, onSaved: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: RoomFormViewModel = viewModel(key = "room-form-${roomId ?: "new"}") {
        RoomFormViewModel(roomId, container.roomRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is RoomFormEvent.Created -> onCreated(event.roomId)
                RoomFormEvent.Saved -> onSaved()
            }
        }
    }

    val pickDate = {
        DatePickerDialog(
            context,
            { _, year, month, day -> viewModel.onDate(LocalDate.of(year, month + 1, day)) },
            state.date.year,
            state.date.monthValue - 1,
            state.date.dayOfMonth,
        ).show()
    }
    val pickTime = {
        TimePickerDialog(
            context,
            { _, hour, minute -> viewModel.onTime(LocalTime.of(hour, minute)) },
            state.time.hour,
            state.time.minute,
            true,
        ).show()
    }

    Scaffold(
        topBar = {
            ChTopAppBar(
                title = stringResource(if (state.editing) R.string.edit_room_title else R.string.create_room_title),
                onBack = onBack,
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Text(
                            text = stringResource(R.string.room_form_visible),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.error?.let { ChErrorText(it.asString()) }
                        ChButton(
                            text = stringResource(if (state.editing) R.string.room_form_save else R.string.create_room_title),
                            onClick = viewModel::submit,
                            loading = state.submitting,
                            enabled = !state.loading,
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (state.loading) {
            ChLoading(modifier = Modifier.padding(padding))
        } else {
        val required = stringResource(R.string.field_required)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .clearFocusOnTap()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            if (!state.editing) {
                Text(
                    text = stringResource(R.string.room_form_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ChTextField(
                value = state.title,
                onValueChange = viewModel::onTitle,
                label = stringResource(R.string.room_form_title),
                placeholder = stringResource(R.string.room_form_title_placeholder),
                counter = stringResource(R.string.room_form_counter, state.title.length, RoomValues.TITLE_MAX),
                error = if (state.errors.title) required else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.room_form_category), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    state.categories.forEach { category ->
                        ChChip(
                            text = category.label(),
                            selected = state.categoryId == category.id,
                            onClick = { viewModel.onCategory(category.id) },
                            enabled = !state.editing,
                        )
                    }
                }
                if (state.errors.category) ChErrorText(stringResource(R.string.room_form_category_error))
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.room_form_identity), style = MaterialTheme.typography.labelLarge)
                ChSegmented(
                    options = listOf(
                        stringResource(R.string.room_tag_real_name) to ChIcons.MyOutline,
                        stringResource(R.string.room_tag_anonymous) to ChIcons.Mask,
                    ),
                    selectedIndex = if (state.anonymous) 1 else 0,
                    onSelect = { viewModel.onAnonymous(it == 1) },
                    enabled = !state.editing,
                )
                Text(
                    text = stringResource(if (state.anonymous) R.string.room_form_anonymous_help else R.string.room_form_real_name_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // The server cannot switch a room between real-name and anonymous later.
                Text(
                    text = stringResource(if (state.editing) R.string.room_form_fixed_edit else R.string.room_form_fixed_create),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.anonymous && !state.editing) {
                    ChTextField(
                        value = state.hostNickname,
                        onValueChange = viewModel::onNickname,
                        label = stringResource(R.string.identity_nickname),
                        helper = stringResource(R.string.identity_nickname_rule, RoomValues.NICKNAME_MIN, RoomValues.NICKNAME_MAX),
                        error = if (state.errors.nickname) {
                            stringResource(R.string.identity_nickname_rule, RoomValues.NICKNAME_MIN, RoomValues.NICKNAME_MAX)
                        } else {
                            null
                        },
                    )
                }
            }
            // Figma "Open join / Host approval". Unlike real-name/anonymous, this can change later.
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.room_form_join_policy), style = MaterialTheme.typography.labelLarge)
                ChSegmented(
                    options = listOf(
                        stringResource(R.string.room_form_open_join) to null,
                        stringResource(R.string.room_form_host_approval) to ChIcons.Lock,
                    ),
                    selectedIndex = if (state.approval) 1 else 0,
                    onSelect = { viewModel.onApproval(it == 1) },
                )
                Text(
                    text = stringResource(if (state.approval) R.string.room_form_approval_help else R.string.room_form_open_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ChTextField(
                value = state.description,
                onValueChange = viewModel::onDescription,
                label = stringResource(R.string.room_form_description),
                placeholder = stringResource(R.string.room_form_description_placeholder),
                helper = stringResource(R.string.room_form_description_help),
                singleLine = false,
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                ChTextField(
                    value = formatMeetupDate(state.date),
                    onValueChange = {},
                    label = stringResource(R.string.room_form_date),
                    onClick = pickDate,
                    error = if (state.errors.when_) stringResource(R.string.room_form_when_error) else null,
                    modifier = Modifier.weight(1.4f),
                )
                ChTextField(
                    value = formatMeetupClock(state.time),
                    onValueChange = {},
                    label = stringResource(R.string.room_form_time),
                    onClick = pickTime,
                    modifier = Modifier.weight(1f),
                )
            }
            ChTextField(
                value = state.location,
                onValueChange = viewModel::onLocation,
                label = stringResource(R.string.room_form_location),
                placeholder = stringResource(R.string.room_form_location_placeholder),
                error = if (state.errors.location) required else null,
                trailing = { Icon(painterResource(ChIcons.Pin), contentDescription = null) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(R.string.room_form_people), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    val fewer = stringResource(R.string.room_form_people_fewer)
                    ChButton(
                        text = "-",
                        onClick = { viewModel.changeMaxMembers(-1) },
                        modifier = Modifier.semantics { contentDescription = fewer },
                        style = ChButtonStyle.Secondary,
                        size = ChButtonSize.Small,
                        fillWidth = false,
                    )
                    Text(
                        text = stringResource(R.string.room_form_people_value, state.maxMembers),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    val more = stringResource(R.string.room_form_people_more)
                    ChButton(
                        text = "+",
                        onClick = { viewModel.changeMaxMembers(1) },
                        modifier = Modifier.semantics { contentDescription = more },
                        style = ChButtonStyle.Secondary,
                        size = ChButtonSize.Small,
                        fillWidth = false,
                    )
                }
                Text(
                    text = stringResource(R.string.room_form_people_help, RoomValues.MIN_MEMBERS, RoomValues.MAX_MEMBERS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    }
}
