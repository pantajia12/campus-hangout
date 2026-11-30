package com.campushangout.server.social.chat.socket

import org.springframework.context.annotation.Configuration
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry
import org.springframework.web.socket.server.HandshakeInterceptor

@Configuration
@EnableWebSocket
class ChatSocketConfig(
    private val handler: ChatSocketHandler,
    private val handshakeInterceptor: ChatHandshakeInterceptor,
) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        // The app is not a browser, so origins are not checked; the JWT is.
        registry.addHandler(handler, "/ws")
            .addInterceptors(handshakeInterceptor)
            .setAllowedOriginPatterns("*")
    }
}

/**
 * The upgrade request passes the normal security filters: the app sends `Authorization: Bearer <token>`
 * on it (OkHttp supports headers on WebSocket requests), so a bad token is rejected with 401 before
 * the upgrade. The token is not put in the URL because URLs end up in server and proxy logs.
 * This keeps the user id for the connection.
 */
@Component
class ChatHandshakeInterceptor : HandshakeInterceptor {

    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: MutableMap<String, Any>,
    ): Boolean {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || authentication is AnonymousAuthenticationToken) return false
        val userId = when (val principal = authentication.principal) {
            is Long -> principal
            is Number -> principal.toLong()
            is String -> principal.toLongOrNull()
            else -> null
        } ?: return false
        attributes[USER_ID] = userId
        return true
    }

    override fun afterHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        exception: Exception?,
    ) = Unit

    companion object {
        const val USER_ID = "userId"
    }
}
