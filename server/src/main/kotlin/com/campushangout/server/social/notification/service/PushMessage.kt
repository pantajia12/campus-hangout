package com.campushangout.server.social.notification.service

/**
 * What a push says, as data only: the app builds the notification in the phone's language and skips it
 * when that chat is already on screen. Keys are documented in docs/api/social.md section 9.
 */
data class PushMessage(val data: Map<String, String>) {
    companion object {
        const val TYPE_MESSAGE = "MESSAGE"
        const val TYPE_KNOCK_RECEIVED = "KNOCK_RECEIVED"
        const val TYPE_KNOCK_ACCEPTED = "KNOCK_ACCEPTED"
        private const val PREVIEW_MAX = 120

        /** [sender] is null in a 1:1 chat (the title already is the friend's name). */
        fun chatMessage(roomId: Long, title: String, sender: String?, text: String) = PushMessage(
            buildMap {
                put("type", TYPE_MESSAGE)
                put("roomId", roomId.toString())
                put("title", title)
                if (sender != null) put("sender", sender)
                put("text", text.take(PREVIEW_MAX))
            },
        )

        fun knockReceived(knockId: Long, from: String, text: String) = PushMessage(
            mapOf("type" to TYPE_KNOCK_RECEIVED, "knockId" to knockId.toString(), "name" to from, "text" to text.take(PREVIEW_MAX)),
        )

        fun knockAccepted(roomId: Long, by: String) = PushMessage(
            mapOf("type" to TYPE_KNOCK_ACCEPTED, "roomId" to roomId.toString(), "name" to by),
        )
    }
}
