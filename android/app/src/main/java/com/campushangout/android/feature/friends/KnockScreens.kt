package com.campushangout.android.feature.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.campushangout.android.R
import com.campushangout.android.core.model.KnockValues
import com.campushangout.android.core.model.UserSummary
import com.campushangout.android.core.ui.asString
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChButtonStyle
import com.campushangout.android.designsystem.component.ChCard
import com.campushangout.android.designsystem.component.ChErrorText
import com.campushangout.android.designsystem.component.ChIconButton
import com.campushangout.android.designsystem.component.ChIcons
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer

/**
 * Figma "Message request" for one received knock: Reply or Delete. Reply asks for a first message
 * ("Reply to Sofia"); sending it accepts the knock and opens the new private chat.
 * [onOpenChat] gets the chat's room id and whether the reply failed to send (the chat exists anyway).
 */
@Composable
fun KnockRequestScreen(
    knockId: Long,
    onBack: () -> Unit,
    onOpenChat: (roomId: Long, replyFailed: Boolean) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: KnockRequestViewModel = viewModel(key = "knock-$knockId") {
        KnockRequestViewModel(knockId, container.friendRepository, container.chatRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openChat by rememberUpdatedState(onOpenChat)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is KnockRequestEvent.OpenChat -> openChat(event.roomId, event.replyFailed)
            }
        }
    }

    val knock = state.knock
    val loadError = state.loadError
    when {
        state.loading -> Scaffold(topBar = { ChTopAppBar(title = stringResource(R.string.knock_request_title), onBack = onBack) }) {
            ChLoading(modifier = Modifier.padding(it))
        }
        knock == null -> ChStatusPage(
            title = stringResource(R.string.knock_request_gone_title),
            body = loadError?.asString().orEmpty(),
        ) {
            ChButton(text = stringResource(R.string.action_retry), onClick = viewModel::load)
            ChButton(text = stringResource(R.string.knock_back_to_requests), onClick = onBack, style = ChButtonStyle.Secondary)
        }
        state.step == RequestStep.Deleted -> ChStatusPage(
            title = stringResource(R.string.knock_deleted_title),
            body = stringResource(R.string.knock_deleted_body),
        ) {
            ChCard {
                Text(stringResource(R.string.knock_deleted_card_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.knock_deleted_card_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChButton(text = stringResource(R.string.knock_back_to_requests), onClick = onBack)
            }
        }
        state.step == RequestStep.Reply -> RequestPage(
            title = stringResource(R.string.knock_reply_title, knock.from.displayName),
            body = stringResource(R.string.knock_reply_body),
            onBack = viewModel::cancelReply,
        ) {
            ChCard {
                ChTextField(
                    value = state.reply,
                    onValueChange = viewModel::onReplyChange,
                    label = stringResource(R.string.knock_reply_label),
                    placeholder = stringResource(R.string.knock_reply_placeholder, knock.from.displayName),
                    singleLine = false,
                    minLines = 3,
                    enabled = !state.working,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                state.actionError?.let { ChErrorText(it.asString()) }
                ChButton(
                    text = stringResource(R.string.knock_send_reply),
                    onClick = viewModel::sendReply,
                    enabled = state.reply.isNotBlank(),
                    loading = state.working,
                )
                ChButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = viewModel::cancelReply,
                    style = ChButtonStyle.Secondary,
                    enabled = !state.working,
                )
            }
        }
        else -> RequestPage(
            title = stringResource(R.string.knock_request_title),
            body = stringResource(R.string.knock_request_body),
            onBack = onBack,
        ) {
            ChCard {
                PersonHeader(person = knock.from)
                Text(knock.message, style = MaterialTheme.typography.bodyMedium)
                state.actionError?.let { ChErrorText(it.asString()) }
                ChButton(text = stringResource(R.string.knock_reply), onClick = viewModel::startReply, enabled = !state.working)
                ChButton(
                    text = stringResource(R.string.knock_delete_request),
                    onClick = viewModel::delete,
                    style = ChButtonStyle.Secondary,
                    loading = state.working,
                )
            }
        }
    }
}

@Composable
private fun RequestPage(title: String, body: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = { ChTopAppBar(title = title, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

/** Figma "Knock sent": the hello is on its way, the chat starts when they reply. */
@Composable
fun KnockSentScreen(name: String, onViewKnocks: () -> Unit, onMeetMore: () -> Unit) {
    ChStatusPage(
        title = stringResource(R.string.knock_sent_title),
        body = stringResource(R.string.knock_sent_body),
        icon = null,
        content = {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.knock_sent_detail),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        ChButton(text = stringResource(R.string.knock_view_knocks), onClick = onViewKnocks)
        ChButton(text = stringResource(R.string.knock_meet_more), onClick = onMeetMore, style = ChButtonStyle.Secondary)
    }
}

/**
 * Figma "Send a friendly Knock" bottom sheet. [onSent] runs after the server accepted the knock.
 * Anonymous members have no user id and cannot be knocked on, so callers only offer it for real names.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendKnockSheet(person: UserSummary, onDismiss: () -> Unit, onSent: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: SendKnockViewModel = viewModel(key = "send-knock-${person.userId}") {
        SendKnockViewModel(person.userId, container.friendRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sent by rememberUpdatedState(onSent)
    LaunchedEffect(viewModel) { viewModel.sent.collect { sent() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Spacing.screen)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.knock_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                ChIconButton(iconRes = ChIcons.Close, contentDescription = stringResource(R.string.action_close), onClick = onDismiss)
            }
            PersonHeader(person = person)
            Text(
                stringResource(R.string.knock_sheet_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChTextField(
                value = state.message,
                onValueChange = viewModel::onMessageChange,
                label = stringResource(R.string.knock_sheet_message_label),
                placeholder = stringResource(R.string.knock_sheet_placeholder, person.displayName),
                helper = stringResource(R.string.knock_sheet_limit, KnockValues.MESSAGE_MAX),
                counter = "${state.message.length}/${KnockValues.MESSAGE_MAX}",
                error = state.error?.asString(),
                singleLine = false,
                minLines = 3,
                enabled = !state.sending,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            ChButton(
                text = stringResource(R.string.knock_send),
                onClick = viewModel::send,
                icon = ChIcons.Knock,
                enabled = state.message.isNotBlank(),
                loading = state.sending,
            )
            Text(
                stringResource(R.string.knock_sheet_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
