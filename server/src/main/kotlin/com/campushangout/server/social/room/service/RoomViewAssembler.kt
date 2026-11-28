package com.campushangout.server.social.room.service

import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.room.RoomRules
import com.campushangout.server.social.room.dto.CategoryResponse
import com.campushangout.server.social.room.dto.MemberView
import com.campushangout.server.social.room.dto.MyRoomStatus
import com.campushangout.server.social.room.dto.RoomDetailResponse
import com.campushangout.server.social.room.dto.RoomSummaryResponse
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinRequestStatus
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomCategory
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.repository.RoomCategoryRepository
import com.campushangout.server.social.room.repository.RoomJoinRequestRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.stereotype.Component
import java.time.Clock

/** Turns rooms and members into API responses, loading related data in batches (no N+1). */
@Component
class RoomViewAssembler(
    private val categoryRepository: RoomCategoryRepository,
    private val roomMemberRepository: RoomMemberRepository,
    private val joinRequestRepository: RoomJoinRequestRepository,
    private val userDirectory: UserDirectory,
    private val clock: Clock,
) {

    fun summaries(rooms: List<ChatRoom>, viewerId: Long): List<RoomSummaryResponse> {
        if (rooms.isEmpty()) return emptyList()

        val categories = categoriesById()
        val roomIds = rooms.map { it.roomId!! }
        val myMemberships = roomMemberRepository
            .findAllByUserIdAndLeftAtIsNullAndRoomIdIn(viewerId, roomIds)
            .associateBy { it.roomId }
        val myPendingRoomIds = joinRequestRepository
            .findAllByUserIdAndStatusAndRoomIdIn(viewerId, JoinRequestStatus.PENDING, roomIds)
            .map { it.roomId }
            .toSet()

        return rooms.map { room ->
            val roomId = room.roomId!!
            summary(room, categories, myStatus(myMemberships[roomId], roomId in myPendingRoomIds))
        }
    }

    fun detail(room: ChatRoom, viewerId: Long): RoomDetailResponse {
        val roomId = room.roomId!!
        val myMembership = roomMemberRepository.findByRoomIdAndUserIdAndLeftAtIsNull(roomId, viewerId)
        val pending = joinRequestRepository.findByRoomIdAndUserIdAndStatus(roomId, viewerId, JoinRequestStatus.PENDING)
        val summary = summary(room, categoriesById(), myStatus(myMembership, pending != null))
        val hostMember = roomMemberRepository.findFirstByRoomIdAndRoleAndLeftAtIsNull(roomId, MemberRole.HOST)
        val isHost = room.hostUserId == viewerId

        return RoomDetailResponse(
            id = summary.id,
            title = summary.title,
            category = summary.category,
            startsAt = summary.startsAt,
            location = summary.location,
            maxMembers = summary.maxMembers,
            memberCount = summary.memberCount,
            mode = summary.mode,
            joinPolicy = summary.joinPolicy,
            status = summary.status,
            myStatus = summary.myStatus,
            description = room.description,
            host = hostMember?.let { memberViews(room, listOf(it), viewerId).first() },
            myNickname = myMembership?.nickname,
            pendingRequestCount = if (isHost) {
                joinRequestRepository.countByRoomIdAndStatus(roomId, JoinRequestStatus.PENDING).toInt()
            } else {
                null
            },
            createdAt = room.createdAt,
        )
    }

    /** Anonymous rooms reveal only the nickname, and nobody else's user id. */
    fun memberViews(room: ChatRoom, members: List<RoomMember>, viewerId: Long): List<MemberView> {
        val anonymous = room.mode == RoomMode.ANONYMOUS
        val users = if (anonymous) emptyMap() else userDirectory.getSummaries(members.map { it.userId })

        return members.map { member ->
            val memberId = member.memberId!!
            val isMe = member.userId == viewerId
            if (anonymous) {
                MemberView(
                    memberId = memberId,
                    userId = if (isMe) member.userId else null,
                    displayName = member.nickname ?: UNKNOWN_NAME,
                    avatarColor = anonymousAvatarColor(memberId),
                    role = member.role,
                    isMe = isMe,
                )
            } else {
                val user = users[member.userId]
                MemberView(
                    memberId = memberId,
                    userId = member.userId,
                    displayName = user?.displayName ?: UNKNOWN_NAME,
                    avatarColor = user?.avatarColor ?: 1,
                    role = member.role,
                    isMe = isMe,
                )
            }
        }
    }

    private fun summary(room: ChatRoom, categories: Map<Long, RoomCategory>, myStatus: MyRoomStatus): RoomSummaryResponse {
        val category = categories[room.categoryId]
            ?: error("Room ${room.roomId} has unknown category ${room.categoryId}")
        return RoomSummaryResponse(
            id = room.roomId!!,
            title = room.title.orEmpty(),
            category = CategoryResponse.from(category),
            startsAt = room.startsAt,
            location = room.location.orEmpty(),
            maxMembers = room.maxMembers,
            memberCount = room.memberCount,
            mode = room.mode,
            joinPolicy = room.joinPolicy,
            status = room.statusAt(clock.instant()),
            myStatus = myStatus,
        )
    }

    private fun myStatus(membership: RoomMember?, pending: Boolean): MyRoomStatus = when {
        membership?.role == MemberRole.HOST -> MyRoomStatus.HOST
        membership != null -> MyRoomStatus.MEMBER
        pending -> MyRoomStatus.PENDING
        else -> MyRoomStatus.NONE
    }

    private fun categoriesById(): Map<Long, RoomCategory> =
        categoryRepository.findAll().associateBy { it.categoryId }

    private fun anonymousAvatarColor(memberId: Long): Int =
        (memberId % RoomRules.AVATAR_COLOR_COUNT).toInt() + 1

    private companion object {
        const val UNKNOWN_NAME = "Unknown"
    }
}
