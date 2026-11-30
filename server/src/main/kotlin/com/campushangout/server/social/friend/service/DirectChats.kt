package com.campushangout.server.social.friend.service

import com.campushangout.server.social.chat.entity.ChatMessage
import com.campushangout.server.social.chat.entity.ChatMessageType
import com.campushangout.server.social.chat.repository.ChatMessageRepository
import com.campushangout.server.social.friend.entity.Knock
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinPolicy
import com.campushangout.server.social.room.entity.MemberRole
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.stereotype.Component
import java.time.Instant

/** Opens 1:1 chats (rooms of type DIRECT). They use the same chat endpoints as meetup rooms. */
@Component
class DirectChats(
    private val roomRepository: ChatRoomRepository,
    private val memberRepository: RoomMemberRepository,
    private val messageRepository: ChatMessageRepository,
) {

    /**
     * A new 1:1 chat for an accepted knock. The knock message becomes the first message, written by the sender
     * at the time of the knock, and both sides start with it read.
     */
    fun open(knock: Knock, now: Instant): Long {
        val room = roomRepository.save(
            ChatRoom(
                type = RoomType.DIRECT,
                categoryId = null,
                title = null,
                description = "",
                startsAt = null,
                location = null,
                maxMembers = 2,
                mode = RoomMode.REAL_NAME,
                joinPolicy = JoinPolicy.OPEN,
                hostUserId = null,
                memberCount = 2,
                lastMessageAt = knock.createdAt,
                createdAt = now,
                updatedAt = now,
            ),
        )
        val roomId = room.roomId!!
        val sender = memberRepository.save(
            RoomMember(roomId = roomId, userId = knock.fromUserId, role = MemberRole.MEMBER, nickname = null, joinedAt = knock.createdAt),
        )
        val receiver = memberRepository.save(
            RoomMember(roomId = roomId, userId = knock.toUserId, role = MemberRole.MEMBER, nickname = null, joinedAt = now),
        )
        val first = messageRepository.save(
            ChatMessage(roomId = roomId, memberId = sender.memberId, type = ChatMessageType.TEXT, body = knock.message, createdAt = knock.createdAt),
        )
        sender.lastReadMessageId = first.messageId
        receiver.lastReadMessageId = first.messageId
        return roomId
    }
}
