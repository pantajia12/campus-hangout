package com.campushangout.server.social.chat.service

import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.chat.entity.ChatMessageType
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.event.MemberJoinedEvent
import com.campushangout.server.social.room.event.MemberLeftEvent
import com.campushangout.server.social.room.event.RoomCanceledEvent
import com.campushangout.server.social.room.event.RoomUpdatedEvent
import com.campushangout.server.social.room.repository.RoomMemberRepository
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * Turns room events into system messages ("Mina joined"). Runs inside the room's transaction,
 * so the message is saved together with the membership change.
 */
@Component
class ChatSystemMessages(
    private val chatService: ChatService,
    private val memberRepository: RoomMemberRepository,
    private val userDirectory: UserDirectory,
) {

    @EventListener
    fun onJoined(event: MemberJoinedEvent) {
        val member = memberRepository.findById(event.memberId).orElse(null) ?: return
        val messageId = chatService.addSystemMessage(event.roomId, ChatMessageType.MEMBER_JOINED, member, nameOf(member))
        // The newcomer's own "joined" line is not news to them, so it does not count as unread.
        member.lastReadMessageId = messageId
    }

    @EventListener
    fun onLeft(event: MemberLeftEvent) {
        val member = memberRepository.findById(event.memberId).orElse(null) ?: return
        chatService.addSystemMessage(event.roomId, ChatMessageType.MEMBER_LEFT, member, nameOf(member))
    }

    @EventListener
    fun onUpdated(event: RoomUpdatedEvent) {
        chatService.addSystemMessage(event.roomId, ChatMessageType.ROOM_UPDATED, null, "")
    }

    @EventListener
    fun onCanceled(event: RoomCanceledEvent) {
        chatService.addSystemMessage(event.roomId, ChatMessageType.ROOM_CANCELED, null, "")
    }

    /** The nickname in anonymous rooms, otherwise the profile name. */
    private fun nameOf(member: RoomMember): String =
        member.nickname ?: userDirectory.getSummaries(listOf(member.userId))[member.userId]?.displayName ?: "Someone"
}
