package com.campushangout.server.social.chat.socket

import com.campushangout.server.social.chat.dto.SocketEvent
import com.campushangout.server.social.room.event.JoinRequestCreatedEvent
import com.campushangout.server.social.room.event.JoinRequestDecidedEvent
import com.campushangout.server.social.room.event.RoomCanceledEvent
import com.campushangout.server.social.room.event.RoomUpdatedEvent
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * Pushes room changes that are not chat messages, so open screens refresh without polling:
 * the room's members re-fetch the room, the host sees a new request, the applicant sees the decision.
 * Everything is sent after the room's transaction commits.
 */
@Component
class RoomSocketEvents(
    private val hub: ChatSocketHub,
    private val memberRepository: RoomMemberRepository,
) {

    @EventListener
    fun onUpdated(event: RoomUpdatedEvent) = toMembers(event.roomId)

    @EventListener
    fun onCanceled(event: RoomCanceledEvent) = toMembers(event.roomId)

    @EventListener
    fun onRequestCreated(event: JoinRequestCreatedEvent) {
        val update = SocketEvent(SocketEvent.JOIN_REQUEST_CREATED, event.roomId, requestId = event.requestId)
        hub.publishAfterCommit(listOf(event.hostUserId)) { update }
    }

    @EventListener
    fun onRequestDecided(event: JoinRequestDecidedEvent) {
        val update = SocketEvent(SocketEvent.JOIN_REQUEST_DECIDED, event.roomId, accepted = event.accepted)
        hub.publishAfterCommit(listOf(event.applicantUserId)) { update }
    }

    private fun toMembers(roomId: Long) {
        val members = memberRepository.findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(roomId).map { it.userId }
        val update = SocketEvent(SocketEvent.ROOM_UPDATED, roomId)
        hub.publishAfterCommit(members) { update }
    }
}
