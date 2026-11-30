package com.campushangout.android.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.campushangout.android.R
import com.campushangout.android.core.network.ApiResult

/** Text a ViewModel wants to show, resolved to a localized string only in the UI. */
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plain(val text: String) : UiText
}

@Composable
fun UiText.asString(): String = when (this) {
    is UiText.Res -> stringResource(id, *args.toTypedArray())
    is UiText.Plain -> text
}

/**
 * Error codes the app knows how to explain in the user's language.
 * Add new codes here (or pass [overrides] from a screen for screen-specific wording).
 */
@StringRes
private fun knownErrorText(code: String): Int? = when (code) {
    "UNAUTHORIZED" -> R.string.error_unauthorized
    "FORBIDDEN" -> R.string.error_forbidden
    "INVALID_INPUT" -> R.string.error_invalid_input
    "IMAGE_UNREADABLE" -> R.string.error_image_unreadable
    else -> null
}

fun ApiResult<*>.toUiText(overrides: Map<String, Int> = emptyMap()): UiText = when (this) {
    is ApiResult.NetworkError -> UiText.Res(R.string.error_network)
    is ApiResult.Failure -> {
        val id = overrides[code] ?: knownErrorText(code)
        when {
            id != null -> UiText.Res(id)
            !message.isNullOrBlank() -> UiText.Plain(message)
            else -> UiText.Res(R.string.error_generic)
        }
    }
    is ApiResult.Success -> UiText.Res(R.string.error_generic)
}
