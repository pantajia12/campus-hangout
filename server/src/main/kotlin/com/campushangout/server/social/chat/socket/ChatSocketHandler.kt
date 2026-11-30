package com.campushangout.server.social.chat.socket

import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import org.springframework.web.socket.handler.TextWebSocketHandler

/**
 * `/ws`: one connection per signed-in app. The server only sends (see docs/api/social.md, section 5);
 * messages are sent through the REST API so validation and errors stay in one place.
 */
@Component
class ChatSocketHandler(private val hub: ChatSocketHub) : TextWebSocketHandler() {

    override fun afterConnectionEstablished(session: WebSocketSession) {
        val userId = session.attributes[ChatHandshakeInterceptor.USER_ID] as? Long
        if (userId == null) {
            session.close(CloseStatus(UNAUTHORIZED_CLOSE_CODE, "Sign in again"))
            return
        }
        hub.register(userId, ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT_BYTES))
    }

    /** Clients do not send anything; anything received is ignored. */
    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) = Unit

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        val userId = session.attributes[ChatHandshakeInterceptor.USER_ID] as? Long ?: return
        hub.unregister(userId, session.id)
    }

    private companion object {
        const val UNAUTHORIZED_CLOSE_CODE = 4401
        const val SEND_TIME_LIMIT_MS = 5_000
        const val BUFFER_LIMIT_BYTES = 256 * 1024
    }
}
