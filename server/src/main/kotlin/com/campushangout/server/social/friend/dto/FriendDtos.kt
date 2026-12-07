package com.campushangout.server.social.friend.dto

import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.social.friend.FriendRules
import com.campushangout.server.social.friend.entity.KnockStatus
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant

// Shapes follow docs/api/social.md, section 6.

/**
 * A person outside real-name rooms (Knocks, friends, recommendations, blocked list): the nickname when
 * they set one, else the real name. The real name itself is not sent here.
 */
data class PersonResponse(
    val userId: Long,
    val displayName: String,
    val nationality: String?,
    val major: String?,
    val avatarColor: Int,
    /** Server-relative photo URL (load with the token), or null. */
    val photoUrl: String?,
) {
    companion object {
        fun from(summary: UserSummary) = PersonResponse(
            userId = summary.userId,
            displayName = summary.publicName(),
            nationality = summary.nationality,
            major = summary.major,
            avatarColor = summary.avatarColor,
            photoUrl = summary.photoUrl,
        )

        /** Someone who is no longer visible (not approved, no profile, deleted) still gets a row. */
        fun unknown(userId: Long) = PersonResponse(
            userId = userId,
            displayName = UNKNOWN_NAME,
            nationality = null,
            major = null,
            avatarColor = 1,
            photoUrl = null,
        )

        private const val UNKNOWN_NAME = "Unknown"
    }
}

data class SendKnockRequest(
    @field:NotNull
    val toUserId: Long?,

    @field:NotBlank
    @field:Size(max = FriendRules.KNOCK_MESSAGE_MAX)
    val message: String?,
)

data class KnockResponse(
    val id: Long,
    val from: PersonResponse,
    val to: PersonResponse,
    val message: String,
    val status: KnockStatus,
    /** The 1:1 chat, once accepted. */
    val roomId: Long?,
    val createdAt: Instant,
)

data class AcceptKnockResponse(val roomId: Long)

data class RecommendationResponse(
    val user: PersonResponse,
    val sharedInterestIds: List<Long>,
    val sharedLanguageIds: List<Long>,
    /** 0..1, see FriendRecommender. */
    val score: Double,
)

data class FriendResponse(
    val user: PersonResponse,
    /** The 1:1 chat with this friend. */
    val roomId: Long,
    val since: Instant,
)
