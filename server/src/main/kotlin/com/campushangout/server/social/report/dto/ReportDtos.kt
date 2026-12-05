package com.campushangout.server.social.report.dto

import com.campushangout.server.social.report.entity.ReportReason
import com.campushangout.server.social.report.entity.ReportTargetType
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size

data class CreateReportRequest(
    @field:NotNull
    val targetType: ReportTargetType?,

    @field:NotNull
    val targetId: Long?,

    @field:NotNull
    val reason: ReportReason?,

    @field:Size(max = DETAIL_MAX)
    val detail: String? = null,
) {
    companion object {
        const val DETAIL_MAX = 500
    }
}

data class ReportResponse(val reportId: Long)
