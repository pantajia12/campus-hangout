package com.campushangout.server.social.room.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.common.response.PageResponse
import com.campushangout.server.social.room.RoomRules
import com.campushangout.server.social.room.dto.CategoryResponse
import com.campushangout.server.social.room.dto.CreateRoomRequest
import com.campushangout.server.social.room.dto.RoomDetailResponse
import com.campushangout.server.social.room.dto.RoomSummaryResponse
import com.campushangout.server.social.room.dto.UpdateRoomRequest
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.service.RoomService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1")
class RoomController(
    private val roomService: RoomService,
) {

    @GetMapping("/room-categories")
    fun categories(): ResponseEntity<ApiResponse<List<CategoryResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(roomService.categories()))

    @GetMapping("/rooms")
    fun explore(
        @CurrentUser user: AuthUser,
        @RequestParam(name = "categoryId", required = false) categoryId: Long?,
        @RequestParam(name = "q", required = false) query: String?,
        @RequestParam(name = "page", defaultValue = "0") page: Int,
        @RequestParam(name = "size", defaultValue = "" + RoomRules.DEFAULT_PAGE_SIZE) size: Int,
    ): ResponseEntity<ApiResponse<PageResponse<RoomSummaryResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(roomService.explore(user.userId, categoryId, query, page, size)))

    @PostMapping("/rooms")
    fun create(
        @CurrentUser user: AuthUser,
        @Valid @RequestBody request: CreateRoomRequest,
    ): ResponseEntity<ApiResponse<RoomDetailResponse>> =
        ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(roomService.create(user.userId, request)))

    @GetMapping("/rooms/{roomId}")
    fun detail(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<RoomDetailResponse>> =
        ResponseEntity.ok(ApiResponse.ok(roomService.detail(user.userId, roomId)))

    @PatchMapping("/rooms/{roomId}")
    fun update(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
        @Valid @RequestBody request: UpdateRoomRequest,
    ): ResponseEntity<ApiResponse<RoomDetailResponse>> =
        ResponseEntity.ok(ApiResponse.ok(roomService.update(user.userId, roomId, request)))

    @DeleteMapping("/rooms/{roomId}")
    fun cancel(
        @CurrentUser user: AuthUser,
        @PathVariable("roomId") roomId: Long,
    ): ResponseEntity<ApiResponse<Unit>> {
        roomService.cancel(user.userId, roomId)
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @GetMapping("/me/rooms")
    fun myRooms(
        @CurrentUser user: AuthUser,
        @RequestParam(name = "role", required = false) role: MemberRole?,
        @RequestParam(name = "page", defaultValue = "0") page: Int,
        @RequestParam(name = "size", defaultValue = "" + RoomRules.DEFAULT_PAGE_SIZE) size: Int,
    ): ResponseEntity<ApiResponse<PageResponse<RoomSummaryResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(roomService.myRooms(user.userId, role, page, size)))
}
