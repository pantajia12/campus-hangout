package com.campushangout.server.account.dto

import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class SignupRequest(

    @field:NotBlank(message = "이메일을 입력해주세요.")
    @field:Email(message = "올바른 이메일 형식이 아닙니다.")
    val email: String,

    @field:NotBlank(message = "비밀번호를 입력해주세요.")
    @field:Size(min = 8, message = "비밀번호는 8자 이상이어야 합니다.")
    val password: String,

    // 필수 동의 3가지. 앱의 가입 화면에서 체크하며, 동의한 문서 버전과 시각은 user_consents에 남는다.
    @field:AssertTrue(message = "이용약관에 동의해주세요.")
    val termsAgreed: Boolean = false,

    @field:AssertTrue(message = "개인정보 수집 및 이용에 동의해주세요.")
    val privacyAgreed: Boolean = false,

    @field:AssertTrue(message = "만 14세 이상만 가입할 수 있습니다.")
    val ageConfirmed: Boolean = false
)
