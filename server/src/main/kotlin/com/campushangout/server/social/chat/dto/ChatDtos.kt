package com.campushangout.server.social.chat.dto

import com.campushangout.server.social.chat.ChatRules
import com.fasterxml.jackson.annotation.JsonInclude
import com.campushangout.server.social.room.dto.MemberView
import com.campushangout.server.social.room.entity.RoomStatus
import com.campushangout.server.social.room.entity.RoomType
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

// Shapes follow docs/api/social.md, sections 4 and 5.

data class SendMessageRequest(
    @field:NotBlank
    @field:Size(max = ChatRules.BODY_MAX)
    val content: String?,
)

data class MarkReadRequest(val lastReadMessageId: Long)

data class MessageResponse(
    val id: Long,
    val roomId: Long,
    /** "TEXT" or "SYSTEM". */
    val type: String,
    /** The writer of a TEXT message; null for SYSTEM. */
    val sender: MemberView?,
    /** TEXT: the message. SYSTEM: the name of the member involved (empty for room-wide events). */
    val content: String,
    /** SYSTEM only: MEMBER_JOINED, MEMBER_LEFT, ROOM_UPDATED or ROOM_CANCELED. */
    val systemEvent: String?,
    val createdAt: Instant,
)

/** Newest first. Ask for older messages with before = the last item's id while hasNext is true. */
data class MessagePageResponse(
    val items: List<MessageResponse>,
    val hasNext: Boolean,
    /**
     * First page only: my read marker before this request (null on older pages). The app draws
     * "read up to here" above the first newer message from someone else; the marker then moves to the newest.
     */
    val lastReadMessageId: Long? = null,
)

data class ChatSummaryResponse(
    val roomId: Long,
    val type: RoomType,
    /** GROUP: the room title. DIRECT: the other person's name. */
    val title: String,
    /** GROUP: a color index derived from the category, 1..4. DIRECT: the other person's color. */
    val avatarColor: Int,
    val categoryCode: String?,
    val startsAt: Instant?,
    val status: RoomStatus,
    val lastMessage: MessageResponse?,
    val unreadCount: Int,
    /** DIRECT: the other person's photo URL, or null. GROUP: null. */
    val photoUrl: String? = null,
)

/**
 * One WebSocket event. Unknown types must be ignored by clients. Fields that do not apply to a type
 * are left out of the JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class SocketEvent(
    val type: String,
    /** Every type except KNOCK_RECEIVED. */
    val roomId: Long? = null,
    val message: MessageResponse? = null,
    val requestId: Long? = null,
    val accepted: Boolean? = null,
    val knockId: Long? = null,
) {
    companion object {
        const val MESSAGE_CREATED = "MESSAGE_CREATED"
        const val ROOM_UPDATED = "ROOM_UPDATED"
        const val JOIN_REQUEST_CREATED = "JOIN_REQUEST_CREATED"
        const val JOIN_REQUEST_DECIDED = "JOIN_REQUEST_DECIDED"
        const val KNOCK_RECEIVED = "KNOCK_RECEIVED"
        const val KNOCK_ACCEPTED = "KNOCK_ACCEPTED"
    }
}
