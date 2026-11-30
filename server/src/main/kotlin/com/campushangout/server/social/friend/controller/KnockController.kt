package com.campushangout.server.social.friend.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.friend.dto.AcceptKnockResponse
import com.campushangout.server.social.friend.dto.KnockResponse
import com.campushangout.server.social.friend.dto.SendKnockRequest
import com.campushangout.server.social.friend.service.KnockService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/knocks")
class KnockController(
    private val knockService: KnockService,
) {

    @PostMapping
    fun send(
        @CurrentUser user: AuthUser,
        @Valid @RequestBody request: SendKnockRequest,
    ): ResponseEntity<ApiResponse<KnockResponse>> =
        ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok(knockService.send(user.userId, request.toUserId!!, request.message!!)))

    /** `box=received` (default) or `box=sent`. Pending knocks only, newest first. */
    @GetMapping
    fun list(
        @CurrentUser user: AuthUser,
        @RequestParam(name = "box", defaultValue = "received") box: String,
    ): ResponseEntity<ApiResponse<List<KnockResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(knockService.list(user.userId, box)))

    @PostMapping("/{knockId}/accept")
    fun accept(
        @CurrentUser user: AuthUser,
        @PathVariable("knockId") knockId: Long,
    ): ResponseEntity<ApiResponse<AcceptKnockResponse>> =
        ResponseEntity.ok(ApiResponse.ok(knockService.accept(user.userId, knockId)))

    @PostMapping("/{knockId}/decline")
    fun decline(
        @CurrentUser user: AuthUser,
        @PathVariable("knockId") knockId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        knockService.decline(user.userId, knockId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    /** The sender takes the knock back. */
    @DeleteMapping("/{knockId}")
    fun cancel(
        @CurrentUser user: AuthUser,
        @PathVariable("knockId") knockId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        knockService.cancel(user.userId, knockId)
        return ResponseEntity.ok(ApiResponse.ok())
    }
}
