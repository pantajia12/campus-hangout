package com.campushangout.server.account.service

import com.campushangout.server.account.dto.SignupRequest
import com.campushangout.server.account.entity.User
import com.campushangout.server.account.entity.UserConsent
import com.campushangout.server.account.exception.DuplicateEmailException
import com.campushangout.server.account.repository.UserConsentRepository
import com.campushangout.server.account.repository.UserRepository
import com.campushangout.server.common.legal.LegalDocuments
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Service
class SignupService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
    private val userConsentRepository: UserConsentRepository,
    private val clock: Clock
) {

    @Transactional
    fun signup(request: SignupRequest): Long {

        if (userRepository.existsByEmail(request.email)) {
            throw DuplicateEmailException()
        }

        val encodedPassword = passwordEncoder.encode(request.password)
            ?: throw IllegalStateException("비밀번호 암호화에 실패했습니다.")

        val user = User(
            email = request.email,
            password = encodedPassword,
            verified = false
        )

        val savedUser = userRepository.save(user)
        val userId = savedUser.userId
            ?: throw IllegalStateException("회원 ID 생성에 실패했습니다.")

        // 요청 검증(@AssertTrue)을 통과했으므로 세 가지 모두 동의한 상태
        userConsentRepository.save(
            UserConsent(
                userId = userId,
                termsVersion = LegalDocuments.TERMS_VERSION,
                privacyVersion = LegalDocuments.PRIVACY_VERSION,
                ageConfirmed = request.ageConfirmed,
                agreedAt = clock.instant()
            )
        )

        return userId
    }
}
