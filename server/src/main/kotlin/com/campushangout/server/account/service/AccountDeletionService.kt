package com.campushangout.server.account.service

import com.campushangout.server.account.exception.AccountErrorCode
import com.campushangout.server.account.repository.AccountCleanupRepository
import com.campushangout.server.account.repository.UserConsentRepository
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDeletingEvent
import org.springframework.context.ApplicationEventPublisher
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager

/**
 * 회원 탈퇴: 비밀번호를 확인한 뒤 모든 영역의 데이터를 한 트랜잭션에서 지운다.
 * 다른 영역(프로필, 모임, 채팅, 노크 등)은 [UserDeletingEvent]를 받아 자기 데이터를 지운다.
 * 학생증 이미지 파일은 커밋된 뒤에 지운다 (롤백되면 파일은 남는다).
 */
@Service
class AccountDeletionService(
    private val userRepository: UserRepository,
    private val userConsentRepository: UserConsentRepository,
    private val cleanupRepository: AccountCleanupRepository,
    private val passwordEncoder: PasswordEncoder,
    private val studentIdFiles: StudentIdFiles,
    private val events: ApplicationEventPublisher,
) {

    @Transactional
    fun delete(userId: Long, password: String) {
        val user = userRepository.findById(userId).orElseThrow {
            BusinessException(AccountErrorCode.VERIFY_USER_NOT_FOUND)
        }
        if (!passwordEncoder.matches(password, user.password)) {
            throw BusinessException(AccountErrorCode.ACCOUNT_PASSWORD_MISMATCH)
        }

        events.publishEvent(UserDeletingEvent(userId))

        val verifications = cleanupRepository.findAllByUserUserId(userId)
        val imageKeys = verifications.map { it.imageUrl }
        cleanupRepository.deleteAll(verifications)
        if (userConsentRepository.existsById(userId)) userConsentRepository.deleteById(userId)
        userRepository.delete(user)
        userRepository.flush()

        afterCommit { imageKeys.forEach(studentIdFiles::delete) }
    }

    private fun afterCommit(action: () -> Unit) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action()
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() = action()
            },
        )
    }
}
