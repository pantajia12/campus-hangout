package com.campushangout.server.social.chat.service

import com.campushangout.server.common.error.BusinessException
import com.campushangout.server.contract.user.UserDirectory
import com.campushangout.server.social.chat.ChatRules
import com.campushangout.server.social.chat.dto.ChatSummaryResponse
import com.campushangout.server.social.chat.dto.MessagePageResponse
import com.campushangout.server.social.chat.dto.MessageResponse
import com.campushangout.server.social.chat.dto.SocketEvent
import com.campushangout.server.social.chat.entity.ChatMessage
import com.campushangout.server.social.chat.entity.ChatMessageType
import com.campushangout.server.social.chat.repository.ChatMessageRepository
import com.campushangout.server.social.chat.socket.ChatSocketHub
import com.campushangout.server.social.common.SocialErrorCode
import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.RoomMember
import com.campushangout.server.social.room.entity.RoomStatus
import com.campushangout.server.social.room.entity.RoomType
import com.campushangout.server.social.room.repository.ChatRoomRepository
import com.campushangout.server.social.room.repository.RoomMemberRepository
import com.campushangout.server.social.room.service.RoomLoader
import com.campushangout.server.social.room.service.RoomService
import com.campushangout.server.social.room.service.RoomViewAssembler
import java.time.Clock
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Chat of a meetup room or a 1:1 chat (DIRECT): history, sending, read position and My chats. */
@Service
@Transactional
class ChatService(
    private val messageRepository: ChatMessageRepository,
    private val memberRepository: RoomMemberRepository,
    private val chatRoomRepository: ChatRoomRepository,
    private val userDirectory: UserDirectory,
    private val roomLoader: RoomLoader,
    private val roomService: RoomService,
    private val assembler: RoomViewAssembler,
    private val hub: ChatSocketHub,
    private val clock: Clock,
) {

    /** Newest first. The first page (no [before]) also marks the newest message as read. */
    fun messages(roomId: Long, userId: Long, before: Long?, size: Int): MessagePageResponse {
        val room = roomLoader.chatRoom(roomId)
        val me = roomLoader.requireMember(roomId, userId)
        val pageSize = size.coerceIn(1, ChatRules.MAX_PAGE_SIZE)
        // One extra row tells whether older messages exist.
        val pageable = PageRequest.of(0, pageSize + 1)
        val rows = if (before == null) {
            messageRepository.findByRoomIdOrderByMessageIdDesc(roomId, pageable)
        } else {
            messageRepository.findByRoomIdAndMessageIdLessThanOrderByMessageIdDesc(roomId, before, pageable)
        }
        val page = rows.take(pageSize)
        if (before == null) page.firstOrNull()?.let { markRead(me, it.messageId!!) }
        return MessagePageResponse(items = views(room, page, userId), hasNext = rows.size > pageSize)
    }

    fun send(roomId: Long, userId: Long, content: String): MessageResponse {
        val room = roomLoader.chatRoom(roomId)
        val me = roomLoader.requireMember(roomId, userId)
        if (room.statusAt(clock.instant()) == RoomStatus.CANCELED) {
            throw BusinessException(SocialErrorCode.CHAT_ROOM_READ_ONLY)
        }
        val saved = messageRepository.save(
            ChatMessage(
                roomId = roomId,
                memberId = me.memberId,
                type = ChatMessageType.TEXT,
                body = content.trim().take(ChatRules.BODY_MAX),
                createdAt = clock.instant(),
            ),
        )
        markRead(me, saved.messageId!!)
        val mine = views(room, listOf(saved), userId).first()
        publish(room, saved, senderUserId = userId, forSender = mine)
        return mine
    }

    fun markRead(roomId: Long, userId: Long, messageId: Long) {
        markRead(roomLoader.requireMember(roomId, userId), messageId)
    }

    /** My meetup rooms and 1:1 chats with their last message and unread count, most recent activity first. */
    @Transactional(readOnly = true)
    fun chats(userId: Long): List<ChatSummaryResponse> =
        (groupChats(userId) + directChats(userId)).sortedByDescending { it.lastMessage?.createdAt ?: it.startsAt }

    private fun groupChats(userId: Long): List<ChatSummaryResponse> =
        roomService.myRooms(userId, null, 0, ChatRules.MAX_PAGE_SIZE).items.map { summary ->
            val room = roomLoader.groupRoom(summary.id)
            val me = roomLoader.activeMember(summary.id, userId)
            val last = messageRepository.findFirstByRoomIdOrderByMessageIdDesc(summary.id)
            val unread = me?.let { messageRepository.countByRoomIdAndMessageIdGreaterThan(summary.id, it.lastReadMessageId ?: 0L) } ?: 0L
            ChatSummaryResponse(
                roomId = summary.id,
                type = RoomType.GROUP,
                title = summary.title,
                avatarColor = (((summary.category.id - 1) % AVATAR_COLORS + AVATAR_COLORS) % AVATAR_COLORS + 1).toInt(),
                categoryCode = summary.category.code,
                startsAt = summary.startsAt,
                status = summary.status,
                lastMessage = last?.let { views(room, listOf(it), userId).first() },
                unreadCount = unread.toInt(),
            )
        }

    /** 1:1 chats show the other person's name and color. One query for the members and one for the people. */
    private fun directChats(userId: Long): List<ChatSummaryResponse> {
        val rooms = chatRoomRepository.findJoinedRooms(userId, RoomType.DIRECT, PageRequest.of(0, ChatRules.MAX_PAGE_SIZE)).content
        if (rooms.isEmpty()) return emptyList()
        val members = memberRepository.findAllByRoomIdInAndLeftAtIsNullOrderByMemberIdAsc(rooms.map { it.roomId!! })
        val mine = members.filter { it.userId == userId }.associateBy { it.roomId }
        val others = members.filter { it.userId != userId }.associateBy { it.roomId }
        val people = userDirectory.getSummaries(others.values.map { it.userId })
        return rooms.map { room ->
            val roomId = room.roomId!!
            val other = others[roomId]?.let { people[it.userId] }
            val last = messageRepository.findFirstByRoomIdOrderByMessageIdDesc(roomId)
            val unread = mine[roomId]?.let { messageRepository.countByRoomIdAndMessageIdGreaterThan(roomId, it.lastReadMessageId ?: 0L) } ?: 0L
            ChatSummaryResponse(
                roomId = roomId,
                type = RoomType.DIRECT,
                title = other?.displayName ?: UNKNOWN_NAME,
                avatarColor = other?.avatarColor ?: 1,
                categoryCode = null,
                startsAt = null,
                // A 1:1 chat has no meetup time or capacity, so it is always open.
                status = RoomStatus.OPEN,
                lastMessage = last?.let { views(room, listOf(it), userId).first() },
                unreadCount = unread.toInt(),
            )
        }
    }

    /** Saves a system message ("Mina joined"), pushes it to the members after commit and returns its id. */
    fun addSystemMessage(roomId: Long, type: ChatMessageType, member: RoomMember?, content: String): Long {
        val room = roomLoader.groupRoom(roomId)
        val saved = messageRepository.save(
            ChatMessage(roomId = roomId, memberId = member?.memberId, type = type, body = content, createdAt = clock.instant()),
        )
        publish(room, saved, senderUserId = null, forSender = null)
        return saved.messageId!!
    }

    /**
     * MESSAGE_CREATED to every active member. isMe is per receiver, so the writer gets their own view
     * and everyone else gets a view where nobody is "me" (and anonymous ids stay hidden).
     */
    private fun publish(room: ChatRoom, message: ChatMessage, senderUserId: Long?, forSender: MessageResponse?) {
        val roomId = room.roomId!!
        val recipients = memberRepository.findAllByRoomIdAndLeftAtIsNullOrderByMemberIdAsc(roomId).map { it.userId }
        val forOthers = SocketEvent(SocketEvent.MESSAGE_CREATED, roomId, views(room, listOf(message), NOBODY).first())
        val senderEvent = forSender?.let { SocketEvent(SocketEvent.MESSAGE_CREATED, roomId, it) }
        hub.publishAfterCommit(recipients) { receiver ->
            if (senderEvent != null && receiver == senderUserId) senderEvent else forOthers
        }
    }

    private fun markRead(member: RoomMember, messageId: Long) {
        if (messageId > (member.lastReadMessageId ?: 0L)) member.lastReadMessageId = messageId
    }

    /** Messages in the documented shape; one query for all writers on the page. */
    private fun views(room: ChatRoom, messages: List<ChatMessage>, viewerId: Long): List<MessageResponse> {
        val writerIds = messages.filter { it.type == ChatMessageType.TEXT }.mapNotNull { it.memberId }.toSet()
        val writers = if (writerIds.isEmpty()) {
            emptyMap()
        } else {
            assembler.memberViews(room, memberRepository.findAllById(writerIds), viewerId).associateBy { it.memberId }
        }
        return messages.map { message ->
            val system = message.type != ChatMessageType.TEXT
            MessageResponse(
                id = message.messageId!!,
                roomId = message.roomId,
                type = if (system) "SYSTEM" else "TEXT",
                sender = if (system) null else message.memberId?.let { writers[it] },
                content = message.body,
                systemEvent = if (system) message.type.name else null,
                createdAt = message.createdAt,
            )
        }
    }

    private companion object {
        const val NOBODY = -1L
        const val AVATAR_COLORS = 4
        const val UNKNOWN_NAME = "Unknown"
    }
}
