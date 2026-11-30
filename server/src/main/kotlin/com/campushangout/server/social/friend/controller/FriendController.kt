package com.campushangout.server.social.friend.controller

import com.campushangout.server.common.auth.AuthUser
import com.campushangout.server.common.auth.CurrentUser
import com.campushangout.server.common.response.ApiResponse
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.dto.FriendResponse
import com.campushangout.server.social.friend.dto.RecommendationResponse
import com.campushangout.server.social.friend.service.FriendService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/friends")
class FriendController(
    private val friendService: FriendService,
) {

    @GetMapping
    fun friends(@CurrentUser user: AuthUser): ResponseEntity<ApiResponse<List<FriendResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(friendService.friends(user.userId)))

    /** Find friends -> Recommended. `size` 1..50, default 20. */
    @GetMapping("/recommendations")
    fun recommendations(
        @CurrentUser user: AuthUser,
        @RequestParam(name = "size", defaultValue = FriendRules.RECOMMENDATION_DEFAULT_SIZE) size: Int,
    ): ResponseEntity<ApiResponse<List<RecommendationResponse>>> =
        ResponseEntity.ok(ApiResponse.ok(friendService.recommendations(user.userId, size)))
}
