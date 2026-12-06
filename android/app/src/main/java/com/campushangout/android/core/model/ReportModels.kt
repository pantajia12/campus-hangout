package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

// Reports (docs/api/social.md, section 7).

@Serializable
data class ReportBody(
    val targetType: String,
    val targetId: Long,
    val reason: String,
    val detail: String? = null,
)

@Serializable
data class ReportResult(val reportId: Long)

/**
 * What is being reported, with a short label for the sheet ("Message from Mina").
 * [userId] and [personName] are set when the person behind it is known (not in anonymous rooms),
 * so the sheet can offer to block them too.
 */
data class ReportTarget(
    val type: String,
    val id: Long,
    val label: String,
    val userId: Long? = null,
    val personName: String? = null,
)

object ReportValues {
    const val TARGET_ROOM = "ROOM"
    const val TARGET_MESSAGE = "MESSAGE"
    const val TARGET_USER = "USER"

    /** In the order the sheet shows them. */
    val REASONS = listOf("SPAM", "HARASSMENT", "INAPPROPRIATE", "OTHER")
    const val DETAIL_MAX = 500

    const val ERROR_DUPLICATE = "REPORT_DUPLICATE"
    const val ERROR_NOT_FOUND = "REPORT_TARGET_NOT_FOUND"
    const val ERROR_SELF = "REPORT_SELF"
}
