package com.campushangout.server.account.dto

import jakarta.validation.constraints.NotBlank

/** 탈퇴 확인용 현재 비밀번호 */
data class DeleteAccountRequest(
    @field:NotBlank(message = "비밀번호를 입력해주세요.")
    val password: String
)
