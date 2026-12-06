package com.campushangout.server.social.chat.socket

import com.campushangout.server.social.chat.dto.SocketEvent
import java.util.concurrent.ConcurrentHashMap
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import tools.jackson.databind.json.JsonMapper

/**
 * Open connections by user, and pushing events to them. A user can be connected from several
 * devices. Sessions are wrapped by the handler, so sending from several threads is safe.
 */
@Component
class ChatSocketHub(private val jsonMapper: JsonMapper) {

    private val log = LoggerFactory.getLogger(javaClass)
    private val sessionsByUser = ConcurrentHashMap<Long, MutableSet<WebSocketSession>>()

    fun register(userId: Long, session: WebSocketSession) {
        sessionsByUser.computeIfAbsent(userId) { ConcurrentHashMap.newKeySet() }.add(session)
    }

    fun unregister(userId: Long, sessionId: String) {
        sessionsByUser[userId]?.removeIf { it.id == sessionId }
    }

    /** The app is open on at least one device (it closes the socket in the background). Online users get no push. */
    fun isOnline(userId: Long): Boolean = sessionsByUser[userId]?.any { it.isOpen } == true

    /**
     * Sends after the current transaction commits, so nobody sees a message that was rolled back.
     * [eventFor] builds the event for one receiver (isMe differs per receiver).
     */
    fun publishAfterCommit(userIds: Collection<Long>, eventFor: (Long) -> SocketEvent) {
        val targets = userIds.toSet()
        val push = { targets.forEach { userId -> deliver(userId, eventFor(userId)) } }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCommit() = push()
            })
        } else {
            push()
        }
    }

    private fun deliver(userId: Long, event: SocketEvent) {
        val sessions = sessionsByUser[userId] ?: return
        if (sessions.isEmpty()) return
        val text = TextMessage(jsonMapper.writeValueAsString(event))
        sessions.forEach { session ->
            runCatching { if (session.isOpen) session.sendMessage(text) }
                .onFailure { log.debug("Could not push to session {}", session.id, it) }
        }
    }
}
