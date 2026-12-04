package com.campushangout.server.social.friend.dto

import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.entity.KnockStatus
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant

// Shapes follow docs/api/social.md, section 6.

data class SendKnockRequest(
    @field:NotNull
    val toUserId: Long?,

    @field:NotBlank
    @field:Size(max = FriendRules.KNOCK_MESSAGE_MAX)
    val message: String?,
)

data class KnockResponse(
    val id: Long,
    val from: UserSummary,
    val to: UserSummary,
    val message: String,
    val status: KnockStatus,
    /** The 1:1 chat, once accepted. */
    val roomId: Long?,
    val createdAt: Instant,
)

data class AcceptKnockResponse(val roomId: Long)

data class RecommendationResponse(
    val user: UserSummary,
    val sharedInterestIds: List<Long>,
    val sharedLanguageIds: List<Long>,
    /** 0..1, see FriendRecommender. */
    val score: Double,
)

data class FriendResponse(
    val user: UserSummary,
    /** The 1:1 chat with this friend. */
    val roomId: Long,
    val since: Instant,
)
