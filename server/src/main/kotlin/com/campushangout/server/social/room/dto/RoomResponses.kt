package com.campushangout.server.social.room.dto

import com.campushangout.server.contract.user.UserSummary
import com.campushangout.server.social.room.entity.JoinPolicy
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.entity.RoomStatus
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/** The viewer's relation to a room. Maps to the five Figma "Room details" states. */
enum class MyRoomStatus { NONE, PENDING, MEMBER, HOST }

data class CategoryResponse(
    val id: Long,
    val code: String,
    val name: String,
    val nameKo: String,
) {
    companion object {
        fun from(category: RoomCategory) = CategoryResponse(
            id = category.categoryId,
            code = category.code,
            name = category.nameEn,
            nameKo = category.nameKo,
        )
    }
}

/** A person in a real-name room (join requests): the verified real name. */
data class UserSummaryResponse(
    val userId: Long,
    val displayName: String,
    val nationality: String?,
    val major: String?,
    val avatarColor: Int,
    val photoUrl: String? = null,
) {
    companion object {
        fun from(summary: UserSummary) = UserSummaryResponse(
            userId = summary.userId,
            displayName = summary.displayName,
            nationality = summary.nationality,
            major = summary.major,
            avatarColor = summary.avatarColor,
            photoUrl = summary.photoUrl,
        )
    }
}

/**
 * A member as others see them. Real-name rooms: the verified name and photo. 1:1 chats: the nickname
 * (else the name) and photo. Anonymous rooms: only the room nickname, never a photo.
 */
data class MemberView(
    val memberId: Long,
    val userId: Long?,
    val displayName: String,
    val avatarColor: Int,
    val role: MemberRole,
    @get:JsonProperty("isMe")
    val isMe: Boolean,
    val photoUrl: String? = null,
)

data class RoomSummaryResponse(
    val id: Long,
    val title: String,
    val category: CategoryResponse,
    val startsAt: Instant?,
    val location: String,
    val maxMembers: Int,
    val memberCount: Int,
    val mode: RoomMode,
    val joinPolicy: JoinPolicy,
    val status: RoomStatus,
    val myStatus: MyRoomStatus,
    /** Shown on room cards as "Host: name". */
    val host: MemberView?,
    /** Up to [com.campushangout.server.social.room.RoomRules.MEMBER_PREVIEW_SIZE] members, host first. */
    val memberPreview: List<MemberView>,
)

data class RoomDetailResponse(
    val id: Long,
    val title: String,
    val category: CategoryResponse,
    val startsAt: Instant?,
    val location: String,
    val maxMembers: Int,
    val memberCount: Int,
    val mode: RoomMode,
    val joinPolicy: JoinPolicy,
    val status: RoomStatus,
    val myStatus: MyRoomStatus,
    val description: String,
    val host: MemberView?,
    val myNickname: String?,
    val pendingRequestCount: Int?,
    val createdAt: Instant,
    val memberPreview: List<MemberView>,
)

data class JoinResultResponse(
    val myStatus: MyRoomStatus,
    val requestId: Long?,
)

data class JoinRequestResponse(
    val requestId: Long,
    val applicant: UserSummaryResponse?,
    val nickname: String?,
    val requestedAt: Instant,
)
