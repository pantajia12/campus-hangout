package com.campushangout.server.social.friend.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.friend.dto.FriendResponse
import com.campushangout.server.social.friend.service.FriendService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/friends")
class FriendController(
    private val friendService: FriendService,
) {

    @GetMapping
    fun friends(@CurrentUser user: AuthUser): ResponseEntity<ApiResponse<List<FriendResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(friendService.friends(user.userId)))
}
