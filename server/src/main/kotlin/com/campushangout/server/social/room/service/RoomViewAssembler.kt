package com.campushangout.server.social.room.service

import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.contract.user.UserSummary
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
import com.campushangout.server.social.room.entity.RoomType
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

        // One query for the members of every room on the page, one for their names.
        val previewMembers = roomMemberRepository.findAllByRoomIdInAndLeftAtIsNullOrderByMemberIdAsc(roomIds)
            .groupBy { it.roomId }
            .mapValues { (_, members) -> previewOf(members) }
        val namedRoomIds = rooms.filter { it.mode != RoomMode.ANONYMOUS }.map { it.roomId!! }.toSet()
        val users = userDirectory.getSummaries(
            previewMembers.filterKeys { it in namedRoomIds }.values.flatten().map { it.userId }.toSet(),
        )

        return rooms.map { room ->
            val roomId = room.roomId!!
            val members = previewMembers[roomId].orEmpty()
            val isMember = myMemberships[roomId] != null
            val views = memberViews(room, members, viewerId, users, revealNames = isMember)
            summary(
                room = room,
                categories = categories,
                myStatus = myStatus(myMemberships[roomId], roomId in myPendingRoomIds),
                host = hostView(room, members, viewerId, users),
                memberPreview = views,
            )
        }
    }

    fun detail(room: ChatRoom, viewerId: Long): RoomDetailResponse {
        val roomId = room.roomId!!
        val myMembership = roomMemberRepository.findByRoomIdAndUserIdAndLeftAtIsNull(roomId, viewerId)
        val pending = joinRequestRepository.findByRoomIdAndUserIdAndStatus(roomId, viewerId, JoinRequestStatus.PENDING)
        val hostMember = roomMemberRepository.findFirstByRoomIdAndRoleAndLeftAtIsNull(roomId, MemberRole.HOST)
        val host = hostMember?.let { memberViews(room, listOf(it), viewerId).first() }
        val preview = previewOf(roomMemberRepository.findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(roomId))
        val memberPreview = memberViews(room, preview, viewerId, revealNames = myMembership != null)
        val summary = summary(room, categoriesById(), myStatus(myMembership, pending != null), host, memberPreview)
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
            host = host,
            myNickname = myMembership?.nickname,
            pendingRequestCount = if (isHost) {
                joinRequestRepository.countByRoomIdAndStatus(roomId, JoinRequestStatus.PENDING).toInt()
            } else {
                null
            },
            createdAt = room.createdAt,
            memberPreview = summary.memberPreview,
        )
    }

    /**
     * Anonymous rooms reveal only the nickname, and nobody else's user id.
     * Without [revealNames] (a viewer who is not a member), names become initials ("J L") and user ids are hidden:
     * profiles are visible to room members only.
     */
    fun memberViews(
        room: ChatRoom,
        members: List<RoomMember>,
        viewerId: Long,
        preloadedUsers: Map<Long, UserSummary>? = null,
        revealNames: Boolean = true,
    ): List<MemberView> {
        val anonymous = room.mode == RoomMode.ANONYMOUS
        val users = when {
            anonymous -> emptyMap()
            preloadedUsers != null -> preloadedUsers
            else -> userDirectory.getSummaries(members.map { it.userId })
        }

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
                // Real-name meetup rooms show the verified name; a 1:1 chat is between friends, who see nicknames.
                val name = when {
                    user == null -> UNKNOWN_NAME
                    room.type == RoomType.DIRECT -> user.publicName()
                    else -> user.displayName
                }
                val visible = revealNames || isMember(member, viewerId) || member.role == MemberRole.HOST
                MemberView(
                    memberId = memberId,
                    userId = if (visible) member.userId else null,
                    displayName = if (visible) name else initialsOf(name),
                    avatarColor = user?.avatarColor ?: 1,
                    role = member.role,
                    isMe = isMe,
                    photoUrl = if (visible) user?.photoUrl else null,
                )
            }
        }
    }

    /** The host's own view for the card ("Host: name" is public, like on the details page). */
    private fun hostView(room: ChatRoom, members: List<RoomMember>, viewerId: Long, users: Map<Long, UserSummary>): MemberView? {
        val host = members.firstOrNull { it.role == MemberRole.HOST } ?: return null
        return memberViews(room, listOf(host), viewerId, users).first()
    }

    /** Host first, then the earliest members. */
    private fun previewOf(members: List<RoomMember>): List<RoomMember> =
        members.sortedWith(compareBy<RoomMember> { it.role != MemberRole.HOST }.thenBy { it.memberId })
            .take(RoomRules.MEMBER_PREVIEW_SIZE)

    private fun isMember(member: RoomMember, viewerId: Long): Boolean = member.userId == viewerId

    private fun summary(
        room: ChatRoom,
        categories: Map<Long, RoomCategory>,
        myStatus: MyRoomStatus,
        host: MemberView?,
        memberPreview: List<MemberView>,
    ): RoomSummaryResponse {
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
            host = host,
            memberPreview = memberPreview,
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

        /** "Jamie Lee" -> "J L": enough for an avatar, not a name. */
        fun initialsOf(name: String): String =
            name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
                .joinToString(" ") { it.substring(0, 1).uppercase() }
    }
}
