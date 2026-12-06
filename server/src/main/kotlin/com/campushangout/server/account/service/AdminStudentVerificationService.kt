package com.campushangout.server.account.service

import com.campushangout.server.account.dto.AdminStudentVerificationResponse
import com.campushangout.server.account.entity.StudentVerification
import com.campushangout.server.account.entity.StudentVerificationStatus
import com.campushangout.server.account.exception.AccountErrorCode
import com.campushangout.server.account.repository.StudentVerificationRepository
import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.storage.FileStorage
import org.springframework.core.io.Resource
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class AdminStudentVerificationService(
    private val verificationRepository: StudentVerificationRepository,
    private val fileStorage: FileStorage
) {

    fun getVerifications(
        status: StudentVerificationStatus?
    ): List<AdminStudentVerificationResponse> {

        val verifications = if (status == null) {
            verificationRepository
                .findAllByOrderBySubmittedAtDescVerificationIdDesc()
        } else {
            verificationRepository
                .findAllByStatusOrderBySubmittedAtDescVerificationIdDesc(
                    status
                )
        }

        return verifications.map { it.toResponse() }
    }

    fun getImage(verificationId: Long): Resource {

        val verification = verificationRepository
            .findById(verificationId)
            .orElseThrow {
                BusinessException(
                    AccountErrorCode.VERIFY_NOT_FOUND
                )
            }

        return fileStorage.load(verification.imageUrl)
    }

    @Transactional
    fun approve(
        verificationId: Long
    ): AdminStudentVerificationResponse {

        val verification = getPendingVerification(
            verificationId
        )

        verification.status =
            StudentVerificationStatus.APPROVED

        verification.rejectionReason = null
        verification.reviewedAt = LocalDateTime.now()
        verification.user.verified = true

        return verification.toResponse()
    }

    @Transactional
    fun reject(
        verificationId: Long,
        reason: String
    ): AdminStudentVerificationResponse {

        val verification = getPendingVerification(
            verificationId
        )

        verification.status =
            StudentVerificationStatus.REJECTED

        verification.rejectionReason = reason.trim()
        verification.reviewedAt = LocalDateTime.now()
        verification.user.verified = false

        return verification.toResponse()
    }

    private fun getPendingVerification(
        verificationId: Long
    ): StudentVerification {

        val verification = verificationRepository
            .findByIdForUpdate(verificationId)
            ?: throw BusinessException(
                AccountErrorCode.VERIFY_NOT_FOUND
            )

        if (
            verification.status !=
            StudentVerificationStatus.PENDING
        ) {
            throw BusinessException(
                AccountErrorCode.VERIFY_ALREADY_REVIEWED
            )
        }

        return verification
    }

    private fun StudentVerification.toResponse() =
        AdminStudentVerificationResponse(
            verificationId = requireNotNull(verificationId),
            userId = requireNotNull(user.userId),
            email = user.email,
            status = status,
            rejectionReason = rejectionReason,
            submittedAt = submittedAt,
            reviewedAt = reviewedAt
        )
}
