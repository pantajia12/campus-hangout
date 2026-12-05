package com.campushangout.server.social.report.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.report.dto.CreateReportRequest
import com.campushangout.server.social.report.dto.ReportResponse
import com.campushangout.server.social.report.service.ReportService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/reports")
class ReportController(
    private val reportService: ReportService,
) {

    @PostMapping
    fun report(
        @CurrentUser user: AuthUser,
        @Valid @RequestBody request: CreateReportRequest,
    ): ResponseEntity<ApiResponse<ReportResponse>> =
        ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.ok(reportService.report(user.userId, request.targetType!!, request.targetId!!, request.reason!!, request.detail)),
        )
}
