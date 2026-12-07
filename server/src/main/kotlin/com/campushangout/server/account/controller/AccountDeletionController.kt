package com.campushangout.server.account.controller

import com.campushangout.server.account.dto.DeleteAccountRequest
import com.campushangout.server.account.service.AccountDeletionService
import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/users")
class AccountDeletionController(
    private val accountDeletionService: AccountDeletionService
) {

    /** 회원 탈퇴. 계정과 관련 데이터가 모두 지워지며 되돌릴 수 없다. */
    @DeleteMapping("/me")
    fun deleteMe(
        @Valid @RequestBody request: DeleteAccountRequest,
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<Unit>> {
        accountDeletionService.delete(user.userId, request.password)
        return ResponseEntity.ok(ApiResponse.ok())
    }
}
