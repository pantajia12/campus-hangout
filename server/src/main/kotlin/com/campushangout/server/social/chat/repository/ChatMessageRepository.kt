package com.campushangout.server.social.chat.repository

import com.campushangout.server.social.chat.entity.ChatMessage
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository

interface ChatMessageRepository : JpaRepository<ChatMessage, Long> {

    /** Newest first. */
    fun findByRoomIdOrderByMessageIdDesc(roomId: Long, pageable: Pageable): List<ChatMessage>

    /** Newest first, older than [before]. */
    fun findByRoomIdAndMessageIdLessThanOrderByMessageIdDesc(roomId: Long, before: Long, pageable: Pageable): List<ChatMessage>

    fun findFirstByRoomIdOrderByMessageIdDesc(roomId: Long): ChatMessage?

    fun countByRoomIdAndMessageIdGreaterThan(roomId: Long, messageId: Long): Long
}
