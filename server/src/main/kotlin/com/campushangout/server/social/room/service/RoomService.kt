package com.campushangout.server.social.room.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.common.error.ErrorCode
import com.campushangout.server.common.response.PageResponse
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.room.RoomRules
import com.campushangout.server.social.room.dto.CategoryResponse
import com.campushangout.server.social.room.dto.CreateRoomRequest
import com.campushangout.server.social.room.dto.RoomDetailResponse
import com.campushangout.server.social.room.dto.RoomSummaryResponse
import com.campushangout.server.social.room.dto.UpdateRoomRequest
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinRequestStatus
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.event.JoinRequestDecidedEvent
import com.campushangout.server.social.room.event.RoomCanceledEvent
import com.campushangout.server.social.room.event.RoomUpdatedEvent
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomCategoryRepository
import com.campushangout.server.social.room.repository.RoomJoinRequestRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import com.campushangout.server.social.room.repository.RoomQueryRepository
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Creating, finding, editing and canceling meetup rooms. Membership is in [RoomMembershipService]. */
@Service
@Transactional
class RoomService(
    private val chatRoomRepository: ChatRoomRepository,
    private val roomQueryRepository: RoomQueryRepository,
    private val roomMemberRepository: RoomMemberRepository,
    private val joinRequestRepository: RoomJoinRequestRepository,
    private val categoryRepository: RoomCategoryRepository,
    private val roomLoader: RoomLoader,
    private val assembler: RoomViewAssembler,
    private val events: ApplicationEventPublisher,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun categories(): List<CategoryResponse> =
        categoryRepository.findAllByOrderBySortOrderAsc().map(CategoryResponse::from)

    fun create(userId: Long, request: CreateRoomRequest): RoomDetailResponse {
        val now = now()
        val categoryId = request.categoryId!!
        if (!categoryRepository.existsById(categoryId)) {
            throw BusinessException(SocialErrorCode.ROOM_CATEGORY_NOT_FOUND)
        }
        val startsAt = request.startsAt!!
        if (!startsAt.isAfter(now)) {
            throw BusinessException(SocialErrorCode.ROOM_START_IN_PAST)
        }
        val mode = request.mode!!
        val hostNickname = if (mode == RoomMode.ANONYMOUS) requireNickname(request.hostNickname) else null

        val room = chatRoomRepository.save(
            ChatRoom(
                type = RoomType.GROUP,
                categoryId = categoryId,
                title = requireText(request.title, "title"),
                description = request.description?.trim().orEmpty(),
                startsAt = startsAt,
                location = requireText(request.location, "location"),
                maxMembers = request.maxMembers!!,
                mode = mode,
                joinPolicy = request.joinPolicy!!,
                hostUserId = userId,
                memberCount = 1,
                createdAt = now,
                updatedAt = now,
            )
        )
        roomMemberRepository.save(
            RoomMember(
                roomId = room.roomId!!,
                userId = userId,
                role = MemberRole.HOST,
                nickname = hostNickname,
                joinedAt = now,
            )
        )
        return assembler.detail(room, userId)
    }

    @Transactional(readOnly = true)
    fun explore(userId: Long, categoryId: Long?, query: String?, page: Int, size: Int): PageResponse<RoomSummaryResponse> {
        val safePage = clampPage(page)
        val safeSize = clampSize(size)
        val (rooms, hasNext) = roomQueryRepository.explore(now(), categoryId, query, safePage, safeSize)
        return PageResponse(assembler.summaries(rooms, userId), safePage, safeSize, hasNext)
    }

    @Transactional(readOnly = true)
    fun detail(userId: Long, roomId: Long): RoomDetailResponse {
        val room = roomLoader.groupRoom(roomId)
        if (room.canceled && roomLoader.activeMember(roomId, userId) == null) {
            throw BusinessException(SocialErrorCode.ROOM_NOT_FOUND)
        }
        return assembler.detail(room, userId)
    }

    fun update(userId: Long, roomId: Long, request: UpdateRoomRequest): RoomDetailResponse {
        val now = now()
        val room = roomLoader.groupRoom(roomId, lock = true)
        roomLoader.requireHost(room, userId)
        if (room.isClosedAt(now)) {
            throw BusinessException(SocialErrorCode.ROOM_CLOSED)
        }

        request.title?.let { room.title = requireText(it, "title") }
        request.description?.let { room.description = it.trim() }
        request.location?.let { room.location = requireText(it, "location") }
        request.startsAt?.let {
            if (!it.isAfter(now)) throw BusinessException(SocialErrorCode.ROOM_START_IN_PAST)
            room.startsAt = it
        }
        request.maxMembers?.let {
            if (it < room.memberCount) throw BusinessException(SocialErrorCode.ROOM_CAPACITY_TOO_SMALL)
            room.maxMembers = it
        }
        request.joinPolicy?.let { room.joinPolicy = it }
        room.updatedAt = now

        events.publishEvent(RoomUpdatedEvent(roomId))
        return assembler.detail(room, userId)
    }

    /** Cancels the meetup. Data is kept; pending requests are declined. Canceling twice is allowed. */
    fun cancel(userId: Long, roomId: Long) {
        val now = now()
        val room = roomLoader.groupRoom(roomId, lock = true)
        roomLoader.requireHost(room, userId)
        if (room.canceled) return

        room.canceled = true
        room.updatedAt = now
        joinRequestRepository.findAllByRoomIdAndStatusOrderByCreatedAtAsc(roomId, JoinRequestStatus.PENDING)
            .forEach { request ->
                request.status = JoinRequestStatus.DECLINED
                request.decidedAt = now
                events.publishEvent(JoinRequestDecidedEvent(roomId, request.userId, accepted = false))
            }
        events.publishEvent(RoomCanceledEvent(roomId))
    }

    @Transactional(readOnly = true)
    fun myRooms(userId: Long, role: MemberRole?, page: Int, size: Int): PageResponse<RoomSummaryResponse> {
        val pageable = PageRequest.of(clampPage(page), clampSize(size))
        val slice = if (role == null) {
            chatRoomRepository.findJoinedRooms(userId, RoomType.GROUP, pageable)
        } else {
            chatRoomRepository.findJoinedRoomsWithRole(userId, RoomType.GROUP, role, pageable)
        }
        return PageResponse(assembler.summaries(slice.content, userId), pageable.pageNumber, pageable.pageSize, slice.hasNext())
    }

    private fun requireText(value: String?, field: String): String {
        val trimmed = value?.trim()
        if (trimmed.isNullOrEmpty()) {
            throw BusinessException(ErrorCode.INVALID_INPUT, "$field must not be blank.")
        }
        return trimmed
    }

    private fun now(): Instant = clock.instant().truncatedTo(ChronoUnit.MILLIS)

    private fun clampPage(page: Int) = page.coerceIn(0, MAX_PAGE)

    private fun clampSize(size: Int) = size.coerceIn(1, RoomRules.MAX_PAGE_SIZE)

    private companion object {
        const val MAX_PAGE = 10_000
    }
}

/** Trimmed nickname of valid length, or ROOM_NICKNAME_REQUIRED. Shared by room services. */
internal fun requireNickname(raw: String?): String {
    val nickname = raw?.trim()
    if (nickname == null || nickname.length !in RoomRules.NICKNAME_MIN..RoomRules.NICKNAME_MAX) {
        throw BusinessException(SocialErrorCode.ROOM_NICKNAME_REQUIRED)
    }
    return nickname
}
