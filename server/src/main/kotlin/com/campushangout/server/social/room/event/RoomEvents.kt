package com.campushangout.server.social.room.event

/*
 * Published after membership changes. The chat feature listens to them to add system messages
 * ("Hakon joined") and to push WebSocket events, so the room code does not depend on chat.
 */

data class MemberJoinedEvent(val roomId: Long, val memberId: Long)

data class MemberLeftEvent(val roomId: Long, val memberId: Long)

data class RoomUpdatedEvent(val roomId: Long)

data class RoomCanceledEvent(val roomId: Long)

data class JoinRequestCreatedEvent(val roomId: Long, val requestId: Long, val hostUserId: Long)

data class JoinRequestDecidedEvent(val roomId: Long, val applicantUserId: Long, val accepted: Boolean)
