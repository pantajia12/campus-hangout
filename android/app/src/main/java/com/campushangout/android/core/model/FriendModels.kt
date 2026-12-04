package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

// Knocks and friends, docs/api/social.md section 6. Enums stay String, like the room models.

/** Another student's public card. Knocks always use real names. */
@Serializable
data class UserSummary(
    val userId: Long,
    val displayName: String,
    /** ISO 3166-1 alpha-2, e.g. "KR". */
    val nationality: String? = null,
    val major: String? = null,
    val avatarColor: Int = 1,
)

/** A friend request with a short first message (Figma "Send a friendly Knock"). */
@Serializable
data class Knock(
    val id: Long,
    val from: UserSummary,
    val to: UserSummary,
    val message: String,
    val status: String = KnockValues.STATUS_PENDING,
    /** The 1:1 chat, once accepted. */
    val roomId: Long? = null,
    val createdAt: String,
)

@Serializable
data class SendKnockBody(val toUserId: Long, val message: String)

@Serializable
data class AcceptKnockResult(val roomId: Long)

@Serializable
data class Friend(
    val user: UserSummary,
    val roomId: Long,
    val since: String,
)

object KnockValues {
    const val STATUS_PENDING = "PENDING"

    const val BOX_RECEIVED = "received"
    const val BOX_SENT = "sent"

    const val SOCKET_KNOCK_RECEIVED = "KNOCK_RECEIVED"
    const val SOCKET_KNOCK_ACCEPTED = "KNOCK_ACCEPTED"

    /** Figma "Up to 100 characters". The server allows 200, so the app's limit is the stricter one. */
    const val MESSAGE_MAX = 100
}
