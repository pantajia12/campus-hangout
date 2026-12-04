package com.campushangout.server.account.controller

import com.campushangout.server.account.dto.AdminStudentVerificationResponse
import com.campushangout.server.account.dto.RejectStudentVerificationRequest
import com.campushangout.server.account.entity.StudentVerificationStatus
import com.campushangout.server.account.service.AdminStudentVerificationService
import com.campushangout.server.common.response.ApiResponse
import jakarta.validation.Valid
import org.springframework.core.io.Resource
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/admin/student-verifications")
class AdminStudentVerificationController(
    private val adminService: AdminStudentVerificationService
) {

    @GetMapping
    fun getVerifications(
        @RequestParam(required = false)
        status: StudentVerificationStatus?
    ): ResponseEntity<
        ApiResponse<List<AdminStudentVerificationResponse>>
        > {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ApiResponse.ok(
                    adminService.getVerifications(status)
                )
            )
    }

    @GetMapping("/{verificationId}/image")
    fun getImage(
        @PathVariable verificationId: Long
    ): ResponseEntity<Resource> {

        val image = adminService.getImage(verificationId)

        val mediaType = if (
            image.filename?.endsWith(".png") == true
        ) {
            MediaType.IMAGE_PNG
        } else {
            MediaType.IMAGE_JPEG
        }

        return ResponseEntity.ok()
            .contentType(mediaType)
            .cacheControl(CacheControl.noStore())
            .header("X-Content-Type-Options", "nosniff")
            .body(image)
    }

    @PostMapping("/{verificationId}/approve")
    fun approve(
        @PathVariable verificationId: Long
    ): ResponseEntity<
        ApiResponse<AdminStudentVerificationResponse>
        > {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ApiResponse.ok(
                    adminService.approve(verificationId)
                )
            )
    }

    @PostMapping("/{verificationId}/reject")
    fun reject(
        @PathVariable verificationId: Long,
        @Valid @RequestBody
        request: RejectStudentVerificationRequest
    ): ResponseEntity<
        ApiResponse<AdminStudentVerificationResponse>
        > {

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(
                ApiResponse.ok(
                    adminService.reject(
                        verificationId,
                        request.reason
                    )
                )
            )
    }
}
