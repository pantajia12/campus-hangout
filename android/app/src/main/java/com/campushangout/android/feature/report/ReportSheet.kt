package com.campushangout.android.feature.report

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.campushangout.android.R
import com.campushangout.android.core.model.ReportTarget
import com.campushangout.android.core.model.ReportValues
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.ui.UiText
import com.campushangout.android.core.ui.asString
import com.campushangout.android.core.ui.toUiText
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChChoiceRow
import com.campushangout.android.designsystem.component.ChTextField
import com.campushangout.android.designsystem.component.clearFocusOnTap
import com.campushangout.android.designsystem.theme.Spacing
import com.campushangout.android.ui.LocalAppContainer
import kotlinx.coroutines.launch

/**
 * Report a room, a message or a user: pick a reason, add an optional note, send. When the person behind
 * it is known, "Also block" is offered (blocked people can no longer message or Knock).
 * [onDone] gets the text for a snackbar; [onBlocked] runs after a block; [onDismiss] closes without sending.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    target: ReportTarget,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
    onBlocked: (Long) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val repository = container.reportRepository
    val blocks = container.blockRepository
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by rememberSaveable(target) { mutableStateOf<String?>(null) }
    var detail by rememberSaveable(target) { mutableStateOf("") }
    var alsoBlock by rememberSaveable(target) { mutableStateOf(false) }
    var sending by remember(target) { mutableStateOf(false) }
    var error by remember(target) { mutableStateOf<UiText?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!sending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clearFocusOnTap()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screen, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(text = stringResource(R.string.report_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.report_body, target.label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ReportValues.REASONS.forEach { code ->
                    ChChoiceRow(
                        text = stringResource(reasonLabel(code)),
                        selected = reason == code,
                        onClick = { reason = code },
                    )
                }
            }
            ChTextField(
                value = detail,
                onValueChange = { if (it.length <= ReportValues.DETAIL_MAX) detail = it },
                label = stringResource(R.string.report_detail_label),
                placeholder = stringResource(R.string.report_detail_placeholder),
                counter = "${detail.length}/${ReportValues.DETAIL_MAX}",
                singleLine = false,
                minLines = 2,
                enabled = !sending,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            val blockUserId = target.userId
            if (blockUserId != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = alsoBlock, role = Role.Checkbox, enabled = !sending, onValueChange = { alsoBlock = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = alsoBlock, onCheckedChange = null, modifier = Modifier.padding(end = Spacing.sm))
                    Column {
                        Text(
                            text = stringResource(R.string.report_also_block, target.personName.orEmpty()),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.report_also_block_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            error?.let { Text(text = it.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            ChButton(
                text = stringResource(R.string.report_send),
                onClick = {
                    val chosen = reason ?: return@ChButton
                    sending = true
                    error = null
                    scope.launch {
                        val result = repository.report(target, chosen, detail)
                        val reported = result is ApiResult.Success ||
                            (result is ApiResult.Failure && result.code == ReportValues.ERROR_DUPLICATE)
                        // The block goes ahead even when the report was already sent before.
                        val blockedId = blockUserId
                            ?.takeIf { reported && alsoBlock }
                            ?.takeIf { blocks.block(it) is ApiResult.Success }
                        when {
                            blockedId != null -> {
                                onDone(context.getString(R.string.report_sent_blocked, target.personName.orEmpty()))
                                onBlocked(blockedId)
                            }
                            result is ApiResult.Success -> onDone(context.getString(R.string.report_sent))
                            else -> {
                                if (result is ApiResult.Failure && result.code == ReportValues.ERROR_DUPLICATE) {
                                    // Already reported: nothing more to do, so close like a success.
                                    onDone(context.getString(R.string.report_already))
                                } else {
                                    error = result.toUiText(
                                        mapOf(
                                            ReportValues.ERROR_NOT_FOUND to R.string.report_error_gone,
                                            ReportValues.ERROR_SELF to R.string.report_error_self,
                                        ),
                                    )
                                }
                            }
                        }
                        sending = false
                    }
                },
                enabled = reason != null,
                loading = sending,
            )
        }
    }
}

@StringRes
private fun reasonLabel(code: String): Int = when (code) {
    "SPAM" -> R.string.report_reason_spam
    "HARASSMENT" -> R.string.report_reason_harassment
    "INAPPROPRIATE" -> R.string.report_reason_inappropriate
    else -> R.string.report_reason_other
}
