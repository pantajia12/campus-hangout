package com.campushangout.android.data.report

import com.campushangout.android.core.model.ReportBody
import com.campushangout.android.core.model.ReportResult
import com.campushangout.android.core.model.ReportTarget
import com.campushangout.android.core.network.ApiResult
import com.campushangout.android.core.network.apiCall
import kotlinx.serialization.json.Json

class ReportRepository(
    private val api: ReportApi,
    private val json: Json,
) {
    suspend fun report(target: ReportTarget, reason: String, detail: String): ApiResult<ReportResult> =
        apiCall(json) { api.report(ReportBody(target.type, target.id, reason, detail.trim().ifEmpty { null })) }
}
