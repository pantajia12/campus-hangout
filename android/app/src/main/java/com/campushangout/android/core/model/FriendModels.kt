package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

// Knocks, friends and recommendations (docs/api/social.md, section 6).

/** A person in Knocks, friends, recommendations and blocks: the nickname if they set one, else the real name. */
@Serializable
data class Person(
    val userId: Long,
    val displayName: String,
    val nationality: String? = null,
    val major: String? = null,
    val avatarColor: Int = 1,
    val photoUrl: String? = null,
)

/** Someone I blocked (docs/api/social.md, section 8). */
@Serializable
data class BlockedUser(
    val user: Person,
    val blockedAt: String? = null,
)

@Serializable
data class BlockBody(val userId: Long)

@Serializable
data class Knock(
    val id: Long,
    val from: Person,
    val to: Person,
    val message: String,
    val status: String = FriendValues.KNOCK_PENDING,
    val roomId: Long? = null,
    val createdAt: String? = null,
)

@Serializable
data class AcceptKnockResult(val roomId: Long)

@Serializable
data class Friend(
    val user: Person,
    /** The 1:1 chat with this friend. */
    val roomId: Long,
    val since: String? = null,
)

@Serializable
data class Recommendation(
    val user: Person,
    val sharedInterestIds: List<Long> = emptyList(),
    val sharedLanguageIds: List<Long> = emptyList(),
    /** 0..1 */
    val score: Double = 0.0,
)

@Serializable
data class SendKnockBody(val toUserId: Long, val message: String)

object FriendValues {
    const val KNOCK_PENDING = "PENDING"
    const val KNOCK_MESSAGE_MAX = 200
    const val BOX_RECEIVED = "received"
    const val BOX_SENT = "sent"

    const val SOCKET_KNOCK_RECEIVED = "KNOCK_RECEIVED"
    const val SOCKET_KNOCK_ACCEPTED = "KNOCK_ACCEPTED"

    const val ERROR_ALREADY_PENDING = "KNOCK_ALREADY_PENDING"
    const val ERROR_ALREADY_FRIENDS = "KNOCK_ALREADY_FRIENDS"
    const val ERROR_NOT_FOUND = "KNOCK_NOT_FOUND"
    const val ERROR_TARGET_NOT_FOUND = "KNOCK_TARGET_NOT_FOUND"
    const val ERROR_BLOCK_SELF = "BLOCK_SELF"
}
