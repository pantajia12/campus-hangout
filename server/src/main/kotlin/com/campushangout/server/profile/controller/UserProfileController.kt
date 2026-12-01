package com.campushangout.server.profile.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.profile.dto.CreateProfileRequest
import com.campushangout.server.profile.dto.UserProfileResponse
import com.campushangout.server.profile.service.ProfileService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import tools.jackson.databind.JsonNode

@RestController
@RequestMapping("/api/v1/users")
class UserProfileController(
    private val profileService: ProfileService
) {

    @GetMapping("/me")
    fun getMe(
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<UserProfileResponse>> {
        return ResponseEntity.ok(
            ApiResponse.ok(profileService.getMyProfile(user.userId))
        )
    }

    @PostMapping("/me/profile")
    fun createProfile(
        @Valid @RequestBody request: CreateProfileRequest,
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<UserProfileResponse>> {
        return ResponseEntity.status(HttpStatus.CREATED).body(
            ApiResponse.ok(profileService.createProfile(user.userId, request))
        )
    }

    @PatchMapping("/me/profile")
    fun patchProfile(
        @RequestBody request: JsonNode,
        @CurrentUser user: AuthUser
    ): ResponseEntity<ApiResponse<UserProfileResponse>> {
        return ResponseEntity.ok(
            ApiResponse.ok(profileService.patchProfile(user.userId, request))
        )
    }
}
