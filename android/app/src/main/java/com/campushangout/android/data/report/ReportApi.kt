package com.campushangout.android.data.report

import com.campushangout.android.core.model.ReportBody
import com.campushangout.android.core.model.ReportResult
import com.campushangout.android.core.network.ApiEnvelope
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface ReportApi {
    @POST("api/v1/reports")
    suspend fun report(@Body body: ReportBody): Response<ApiEnvelope<ReportResult>>
}
