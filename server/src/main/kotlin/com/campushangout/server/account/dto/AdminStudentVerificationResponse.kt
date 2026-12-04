package com.campushangout.server.account.dto

import com.campushangout.server.account.entity.StudentVerificationStatus
import java.time.LocalDateTime

data class AdminStudentVerificationResponse(
    val verificationId: Long,
    val userId: Long,
    val email: String,
    val status: StudentVerificationStatus,
    val rejectionReason: String?,
    val submittedAt: LocalDateTime,
    val reviewedAt: LocalDateTime?
)
