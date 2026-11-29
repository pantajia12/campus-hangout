package com.campushangout.server.social.chat.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import com.campushangout.server.social.chat.ChatRules
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/** TEXT is written by a member; the others are system messages the app shows in the middle of the chat. */
enum class ChatMessageType { TEXT, MEMBER_JOINED, MEMBER_LEFT, ROOM_UPDATED, ROOM_CANCELED }

@Entity
@Table(name = "chat_messages")
class ChatMessage(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "message_id")
    val messageId: Long? = null,

    @Column(name = "room_id", nullable = false)
    val roomId: Long,

    /** The writer, or for joined/left messages the member who joined or left. */
    @Column(name = "member_id")
    val memberId: Long?,

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20)
    val type: ChatMessageType,

    /** The text, or for joined/left messages the member's name at that moment. */
    @Column(name = "body", nullable = false, length = ChatRules.BODY_MAX)
    val body: String,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
)
