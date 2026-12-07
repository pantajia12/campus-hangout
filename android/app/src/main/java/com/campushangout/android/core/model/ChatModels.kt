package com.campushangout.android.core.model

import kotlinx.serialization.Serializable

// Group chat shapes, docs/api/social.md sections 4 and 5. Enums stay String, like the room models.

/** One chat message. SYSTEM messages carry an event code so the app can word them in the phone's language. */
@Serializable
data class ChatMessage(
    val id: Long,
    val roomId: Long,
    val type: String = ChatValues.TYPE_TEXT,
    /** The writer of a TEXT message; null for SYSTEM. */
    val sender: MemberView? = null,
    /** TEXT: the message. SYSTEM: the name of the member involved ("" for room-wide events). */
    val content: String = "",
    val systemEvent: String? = null,
    val createdAt: String,
)

/** Newest first. Older messages: before = the last item's id while [hasNext]. */
@Serializable
data class MessagePage(
    val items: List<ChatMessage>,
    val hasNext: Boolean = false,
    /** First page only: my read marker before this page was loaded (the server then moves it). */
    val lastReadMessageId: Long? = null,
)

/** One row of My chats. */
@Serializable
data class ChatSummary(
    val roomId: Long,
    val type: String = ChatValues.ROOM_GROUP,
    val title: String,
    val avatarColor: Int = 1,
    val categoryCode: String? = null,
    val startsAt: String? = null,
    val status: String = RoomValues.STATUS_OPEN,
    val lastMessage: ChatMessage? = null,
    val unreadCount: Int = 0,
    /** The friend's photo in a 1:1 chat. */
    val photoUrl: String? = null,
)

@Serializable
data class SendMessageBody(val content: String)

@Serializable
data class MarkReadBody(val lastReadMessageId: Long)

/** One event from the WebSocket. Unknown types are ignored. */
@Serializable
data class SocketEvent(
    val type: String,
    val roomId: Long? = null,
    val message: ChatMessage? = null,
    val requestId: Long? = null,
    val accepted: Boolean? = null,
    /** KNOCK_RECEIVED and KNOCK_ACCEPTED. */
    val knockId: Long? = null,
)

object ChatValues {
    const val TYPE_TEXT = "TEXT"
    const val TYPE_SYSTEM = "SYSTEM"
    const val ROOM_GROUP = "GROUP"
    /** A 1:1 chat with a friend, opened by an accepted Knock. */
    const val ROOM_DIRECT = "DIRECT"

    const val EVENT_MEMBER_JOINED = "MEMBER_JOINED"
    const val EVENT_MEMBER_LEFT = "MEMBER_LEFT"
    const val EVENT_ROOM_UPDATED = "ROOM_UPDATED"
    const val EVENT_ROOM_CANCELED = "ROOM_CANCELED"

    const val SOCKET_MESSAGE_CREATED = "MESSAGE_CREATED"
    const val SOCKET_ROOM_UPDATED = "ROOM_UPDATED"
    const val SOCKET_JOIN_REQUEST_CREATED = "JOIN_REQUEST_CREATED"
    const val SOCKET_JOIN_REQUEST_DECIDED = "JOIN_REQUEST_DECIDED"

    /** Server ChatRules. */
    const val BODY_MAX = 1000
    const val PAGE_SIZE = 30
}

val ChatMessage.isSystem: Boolean get() = type == ChatValues.TYPE_SYSTEM
val ChatMessage.isMine: Boolean get() = sender?.isMe == true
