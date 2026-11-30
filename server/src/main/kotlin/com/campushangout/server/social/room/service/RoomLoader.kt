package com.campushangout.server.social.room.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.stereotype.Component

/** Loading rooms and checking roles, shared by the room services. */
@Component
class RoomLoader(
    private val chatRoomRepository: ChatRoomRepository,
    private val roomMemberRepository: RoomMemberRepository,
) {

    /** A meetup room. With [lock], the row stays locked until the transaction ends. */
    fun groupRoom(roomId: Long, lock: Boolean = false): ChatRoom {
        val room = if (lock) {
            chatRoomRepository.findByIdForUpdate(roomId)
        } else {
            chatRoomRepository.findById(roomId).orElse(null)
        }
        if (room == null || room.type != RoomType.GROUP) {
            throw BusinessException(SocialErrorCode.ROOM_NOT_FOUND)
        }
        return room
    }

    /** A meetup room or a 1:1 chat, for the chat endpoints that work on both. */
    fun chatRoom(roomId: Long): ChatRoom =
        chatRoomRepository.findById(roomId).orElse(null) ?: throw BusinessException(SocialErrorCode.ROOM_NOT_FOUND)

    fun activeMember(roomId: Long, userId: Long): RoomMember? =
        roomMemberRepository.findByRoomIdAndUserIdAndLeftAtIsNull(roomId, userId)

    fun requireMember(roomId: Long, userId: Long): RoomMember =
        activeMember(roomId, userId) ?: throw BusinessException(SocialErrorCode.ROOM_NOT_MEMBER)

    fun requireHost(room: ChatRoom, userId: Long) {
        if (room.hostUserId != userId) {
            throw BusinessException(SocialErrorCode.ROOM_NOT_HOST)
        }
    }
}
