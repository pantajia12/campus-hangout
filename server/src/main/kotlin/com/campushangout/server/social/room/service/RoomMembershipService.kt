package com.campushangout.server.social.room.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.room.dto.JoinRequestResponse
import com.campushangout.server.social.room.dto.JoinResultResponse
import com.campushangout.server.social.room.dto.MemberView
import com.campushangout.server.social.room.dto.MyRoomStatus
import com.campushangout.server.social.room.dto.UserSummaryResponse
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinPolicy
import com.campushangout.server.social.room.entity.JoinRequestStatus
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomJoinRequest
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.event.JoinRequestCreatedEvent
import com.campushangout.server.social.room.event.JoinRequestDecidedEvent
import com.campushangout.server.social.room.event.MemberJoinedEvent
import com.campushangout.server.social.room.event.MemberLeftEvent
import com.campushangout.server.social.room.repository.RoomJoinRequestRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Joining, leaving and host approval. Seat changes lock the room row to stay correct under load. */
@Service
@Transactional
class RoomMembershipService(
    private val roomMemberRepository: RoomMemberRepository,
    private val joinRequestRepository: RoomJoinRequestRepository,
    private val roomLoader: RoomLoader,
    private val assembler: RoomViewAssembler,
    private val userDirectory: UserDirectory,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) {

    fun join(userId: Long, roomId: Long, rawNickname: String?): JoinResultResponse {
        val now = now()
        val room = roomLoader.groupRoom(roomId, lock = true)
        if (room.isClosedAt(now)) throw BusinessException(SocialErrorCode.ROOM_CLOSED)
        if (roomLoader.activeMember(roomId, userId) != null) throw BusinessException(SocialErrorCode.ROOM_ALREADY_MEMBER)
        if (joinRequestRepository.findByRoomIdAndUserIdAndStatus(roomId, userId, JoinRequestStatus.PENDING) != null) {
            throw BusinessException(SocialErrorCode.ROOM_REQUEST_ALREADY_PENDING)
        }
        val nickname = nicknameFor(room, rawNickname)
        if (!room.hasFreeSeat()) throw BusinessException(SocialErrorCode.ROOM_FULL)

        return when (room.joinPolicy) {
            JoinPolicy.OPEN -> {
                addMember(room, userId, nickname, now)
                JoinResultResponse(myStatus = MyRoomStatus.MEMBER, requestId = null)
            }
            JoinPolicy.APPROVAL -> {
                val request = joinRequestRepository.save(
                    RoomJoinRequest(roomId = roomId, userId = userId, nickname = nickname, createdAt = now)
                )
                events.publishEvent(JoinRequestCreatedEvent(roomId, request.requestId!!, room.hostUserId!!))
                JoinResultResponse(myStatus = MyRoomStatus.PENDING, requestId = request.requestId)
            }
        }
    }

    fun cancelRequest(userId: Long, roomId: Long) {
        val request = joinRequestRepository.findByRoomIdAndUserIdAndStatus(roomId, userId, JoinRequestStatus.PENDING)
            ?: throw BusinessException(SocialErrorCode.ROOM_REQUEST_NOT_FOUND)
        request.status = JoinRequestStatus.CANCELED
        request.decidedAt = now()
    }

    fun leave(userId: Long, roomId: Long) {
        val room = roomLoader.groupRoom(roomId, lock = true)
        val member = roomLoader.requireMember(roomId, userId)
        if (member.role == MemberRole.HOST) throw BusinessException(SocialErrorCode.ROOM_HOST_CANNOT_LEAVE)

        member.leftAt = now()
        room.memberCount = (room.memberCount - 1).coerceAtLeast(0)
        events.publishEvent(MemberLeftEvent(roomId, member.memberId!!))
    }

    @Transactional(readOnly = true)
    fun members(userId: Long, roomId: Long): List<MemberView> {
        val room = roomLoader.groupRoom(roomId)
        roomLoader.requireMember(roomId, userId)
        val members = roomMemberRepository.findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(roomId)
            .sortedBy { if (it.role == MemberRole.HOST) 0 else 1 }
        return assembler.memberViews(room, members, userId)
    }

    @Transactional(readOnly = true)
    fun pendingRequests(userId: Long, roomId: Long): List<JoinRequestResponse> {
        val room = roomLoader.groupRoom(roomId)
        roomLoader.requireHost(room, userId)
        val requests = joinRequestRepository.findAllByRoomIdAndStatusOrderByCreatedAtAsc(roomId, JoinRequestStatus.PENDING)
        val anonymous = room.mode == RoomMode.ANONYMOUS
        val users = if (anonymous) emptyMap() else userDirectory.getSummaries(requests.map { it.userId })

        return requests.map { request ->
            JoinRequestResponse(
                requestId = request.requestId!!,
                applicant = if (anonymous) null else users[request.userId]?.let(UserSummaryResponse::from),
                nickname = request.nickname,
                requestedAt = request.createdAt,
            )
        }
    }

    fun accept(userId: Long, roomId: Long, requestId: Long) {
        val now = now()
        val room = roomLoader.groupRoom(roomId, lock = true)
        roomLoader.requireHost(room, userId)
        val request = pendingRequest(roomId, requestId)
        if (room.isClosedAt(now)) throw BusinessException(SocialErrorCode.ROOM_CLOSED)
        if (roomLoader.activeMember(roomId, request.userId) != null) {
            throw BusinessException(SocialErrorCode.ROOM_ALREADY_MEMBER)
        }
        if (!room.hasFreeSeat()) throw BusinessException(SocialErrorCode.ROOM_FULL)
        request.nickname?.let { nickname ->
            if (roomMemberRepository.existsByRoomIdAndNicknameIgnoreCaseAndLeftAtIsNull(roomId, nickname)) {
                throw BusinessException(SocialErrorCode.ROOM_NICKNAME_TAKEN)
            }
        }

        addMember(room, request.userId, request.nickname, now)
        request.status = JoinRequestStatus.ACCEPTED
        request.decidedAt = now
        events.publishEvent(JoinRequestDecidedEvent(roomId, request.userId, accepted = true))
    }

    fun decline(userId: Long, roomId: Long, requestId: Long) {
        val room = roomLoader.groupRoom(roomId)
        roomLoader.requireHost(room, userId)
        val request = pendingRequest(roomId, requestId)
        request.status = JoinRequestStatus.DECLINED
        request.decidedAt = now()
        events.publishEvent(JoinRequestDecidedEvent(roomId, request.userId, accepted = false))
    }

    private fun addMember(room: ChatRoom, userId: Long, nickname: String?, now: Instant): RoomMember {
        val member = roomMemberRepository.save(
            RoomMember(
                roomId = room.roomId!!,
                userId = userId,
                role = MemberRole.MEMBER,
                nickname = nickname,
                joinedAt = now,
            )
        )
        room.memberCount += 1
        room.updatedAt = now
        events.publishEvent(MemberJoinedEvent(room.roomId!!, member.memberId!!))
        return member
    }

    /** Anonymous rooms need a unique nickname; real-name rooms ignore it. */
    private fun nicknameFor(room: ChatRoom, raw: String?): String? {
        if (room.mode != RoomMode.ANONYMOUS) return null
        val nickname = requireNickname(raw)
        if (roomMemberRepository.existsByRoomIdAndNicknameIgnoreCaseAndLeftAtIsNull(room.roomId!!, nickname)) {
            throw BusinessException(SocialErrorCode.ROOM_NICKNAME_TAKEN)
        }
        return nickname
    }

    private fun pendingRequest(roomId: Long, requestId: Long): RoomJoinRequest {
        val request = joinRequestRepository.findById(requestId).orElse(null)
        if (request == null || request.roomId != roomId || request.status != JoinRequestStatus.PENDING) {
            throw BusinessException(SocialErrorCode.ROOM_REQUEST_NOT_FOUND)
        }
        return request
    }

    private fun now(): Instant = clock.instant().truncatedTo(ChronoUnit.MILLIS)
}
