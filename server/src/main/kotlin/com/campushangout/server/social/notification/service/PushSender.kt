package com.campushangout.server.social.notification.service

/** Delivers data pushes to phones. Returns the tokens that are no longer valid, so they can be removed. */
interface PushSender {
    val enabled: Boolean

    fun send(tokens: List<String>, message: PushMessage): List<String>
}
