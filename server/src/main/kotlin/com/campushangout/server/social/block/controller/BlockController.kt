package com.campushangout.server.social.block.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.block.dto.BlockRequest
import com.campushangout.server.social.block.dto.BlockedUserResponse
import com.campushangout.server.social.block.service.BlockService
import com.campushangout.server.social.friend.dto.PersonResponse
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** docs/api/social.md section 8. */
@RestController
@RequestMapping("/api/v1/blocks")
class BlockController(private val blockService: BlockService) {

    @GetMapping
    fun list(@CurrentUser user: AuthUser): ResponseEntity<ApiResponse<List<BlockedUserResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(blockService.list(user.userId)))

    @PostMapping
    fun block(
        @CurrentUser user: AuthUser,
        @Valid @RequestBody request: BlockRequest,
    ): ResponseEntity<ApiResponse<PersonResponse>> =
        ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(blockService.block(user.userId, request.userId!!)))

    @DeleteMapping("/{userId}")
    fun unblock(@CurrentUser user: AuthUser, @PathVariable userId: Long): ResponseEntity<ApiResponse<Unit>> {
        blockService.unblock(user.userId, userId)
        return ResponseEntity.ok(ApiResponse.ok())
    }
}
