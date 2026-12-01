package com.campushangout.server.account.controller

import com.campushangout.server.account.dto.StudentVerificationResponse
import com.campushangout.server.account.service.StudentVerificationService
import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile

@RestController
@RequestMapping("/api/v1/student-verifications")
class StudentVerificationController(
    private val studentVerificationService: StudentVerificationService
) {

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun submit(
        @RequestPart("file") file: MultipartFile,
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<StudentVerificationResponse>> {

        val result = studentVerificationService.submit(user.userId, file)

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok(result))
    }

    @GetMapping("/me")
    fun getMyStatus(
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<StudentVerificationResponse>> {

        return ResponseEntity.ok(
            ApiResponse.ok(
                studentVerificationService.getMyStatus(user.userId)
            )
        )
    }
}
