package com.campushangout.server.account.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class RejectStudentVerificationRequest(

    @field:NotBlank(
        message = "거절 사유를 입력해주세요."
    )
    @field:Size(
        max = 255,
        message = "거절 사유는 255자 이하여야 합니다."
    )
    val reason: String
)
