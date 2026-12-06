package com.campushangout.server.social.notification.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.notification.dto.DeviceTokenRequest
import com.campushangout.server.social.notification.service.DeviceService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/** docs/api/social.md section 9. */
@RestController
@RequestMapping("/api/v1/me/devices")
class DeviceController(private val deviceService: DeviceService) {

    @PutMapping
    fun register(@CurrentUser user: AuthUser, @Valid @RequestBody request: DeviceTokenRequest): ResponseEntity<ApiResponse<Unit>> {
        deviceService.register(user.userId, request.token!!.trim())
        return ResponseEntity.ok(ApiResponse.ok())
    }

    @DeleteMapping
    fun unregister(@CurrentUser user: AuthUser, @Valid @RequestBody request: DeviceTokenRequest): ResponseEntity<ApiResponse<Unit>> {
        deviceService.unregister(user.userId, request.token!!.trim())
        return ResponseEntity.ok(ApiResponse.ok())
    }
}
