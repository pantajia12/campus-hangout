package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

// Server enums stay String so a new value never crashes the app. Known values are in RoomValues.

@Serializable
data class Category(
    val id: Long,
    val code: String,
    val name: String,
    val nameKo: String,
)

/** A member as others see them. In anonymous rooms only the nickname is shown and userId is null. */
@Serializable
data class MemberView(
    val memberId: Long,
    val userId: Long? = null,
    val displayName: String,
    val avatarColor: Int = 1,
    val role: String = RoomValues.ROLE_MEMBER,
    val isMe: Boolean = false,
    /** Real-name rooms and 1:1 chats only; anonymous rooms never show photos. */
    val photoUrl: String? = null,
)

@Serializable
data class RoomSummary(
    val id: Long,
    val title: String,
    val category: Category,
    val startsAt: String? = null,
    val location: String,
    val maxMembers: Int,
    val memberCount: Int,
    val mode: String,
    val joinPolicy: String,
    val status: String,
    val myStatus: String,
    /** Added by the server for room cards; empty on older servers. */
    val host: MemberView? = null,
    val memberPreview: List<MemberView> = emptyList(),
)

@Serializable
data class RoomDetail(
    val id: Long,
    val title: String,
    val category: Category,
    val startsAt: String? = null,
    val location: String,
    val maxMembers: Int,
    val memberCount: Int,
    val mode: String,
    val joinPolicy: String,
    val status: String,
    val myStatus: String,
    val description: String = "",
    val host: MemberView? = null,
    val myNickname: String? = null,
    val pendingRequestCount: Int? = null,
    val memberPreview: List<MemberView> = emptyList(),
)

@Serializable
data class CreateRoomBody(
    val title: String,
    val description: String?,
    val categoryId: Long,
    val startsAt: String,
    val location: String,
    val maxMembers: Int,
    val mode: String,
    val joinPolicy: String,
    val hostNickname: String?,
)

/** Only non-null fields are sent (the JSON setup drops nulls), so only those change. */
@Serializable
data class UpdateRoomBody(
    val title: String? = null,
    val description: String? = null,
    val startsAt: String? = null,
    val location: String? = null,
    val maxMembers: Int? = null,
)

@Serializable
data class JoinRoomBody(val nickname: String? = null)

@Serializable
data class JoinResult(val myStatus: String, val requestId: Long? = null)

@Serializable
data class Page<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val hasNext: Boolean,
)

/** Known values of the server's room enums and limits (server RoomRules). */
object RoomValues {
    const val MODE_REAL_NAME = "REAL_NAME"
    const val MODE_ANONYMOUS = "ANONYMOUS"
    const val POLICY_OPEN = "OPEN"
    const val POLICY_APPROVAL = "APPROVAL"
    const val STATUS_OPEN = "OPEN"
    const val STATUS_FULL = "FULL"
    const val STATUS_ENDED = "ENDED"
    const val STATUS_CANCELED = "CANCELED"
    const val MY_NONE = "NONE"
    const val MY_PENDING = "PENDING"
    const val MY_MEMBER = "MEMBER"
    const val MY_HOST = "HOST"
    const val ROLE_HOST = "HOST"
    const val ROLE_MEMBER = "MEMBER"

    const val TITLE_MAX = 40
    const val DESCRIPTION_MAX = 1000
    const val LOCATION_MAX = 100
    const val MIN_MEMBERS = 2
    const val MAX_MEMBERS = 30
    const val DEFAULT_MEMBERS = 6
    const val NICKNAME_MIN = 2
    const val NICKNAME_MAX = 20
}

val RoomSummary.isJoined: Boolean get() = myStatus == RoomValues.MY_MEMBER || myStatus == RoomValues.MY_HOST
val RoomDetail.isJoined: Boolean get() = myStatus == RoomValues.MY_MEMBER || myStatus == RoomValues.MY_HOST
val RoomSummary.isAnonymous: Boolean get() = mode == RoomValues.MODE_ANONYMOUS
val RoomDetail.isAnonymous: Boolean get() = mode == RoomValues.MODE_ANONYMOUS
