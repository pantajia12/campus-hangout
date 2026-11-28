package com.campushangout.server.social.room.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.room.dto.JoinRequestResponse
import com.campushangout.server.social.room.dto.JoinResultResponse
import com.campushangout.server.social.room.dto.JoinRoomRequest
import com.campushangout.server.social.room.dto.MemberView
import com.campushangout.server.social.room.dto.MyRoomStatus
import com.campushangout.server.social.room.service.RoomMembershipService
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

@RestController
@RequestMapping("/api/v1/rooms/{roomId}")
class RoomMembershipController(
    private val membershipService: RoomMembershipService,
) {

    /** 201 when joined right away (OPEN), 202 when waiting for the host (APPROVAL). */
    @PostMapping("/join")
    fun join(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
        @Valid @RequestBody(required = false) request: JoinRoomRequest?,
    ): ResponseEntity<ApiResponse<JoinResultResponse>> {
        val result = membershipService.join(user.userId, roomId, request?.nickname)
        val status = if (result.myStatus == MyRoomStatus.MEMBER) HttpStatus.CREATED else HttpStatus.ACCEPTED
        return ResponseEntity.status(status).body(ApiResponse.ok(result))
    }

    @DeleteMapping("/join-request")
    fun cancelRequest(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        membershipService.cancelRequest(user.userId, roomId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @PostMapping("/leave")
    fun leave(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        membershipService.leave(user.userId, roomId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @GetMapping("/members")
    fun members(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<List<MemberView>>> =
        ResponseEntity.ok(ApiResponse.ok(membershipService.members(user.userId, roomId)))

    @GetMapping("/join-requests")
    fun pendingRequests(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<List<JoinRequestResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(membershipService.pendingRequests(user.userId, roomId)))

    @PostMapping("/join-requests/{requestId}/accept")
    fun accept(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
        @PathVariable("requestId") requestId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        membershipService.accept(user.userId, roomId, requestId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @PostMapping("/join-requests/{requestId}/decline")
    fun decline(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
        @PathVariable("requestId") requestId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        membershipService.decline(user.userId, roomId, requestId)
        return ResponseEntity.ok(ApiResponse.ok())
    }
}
