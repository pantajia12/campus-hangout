package com.campushangout.server.social.block.service

import com.campushangout.server.social.block.repository.UserBlockRepository
import org.springframework.stereotype.Component

/**
 * Who is blocked, for the rest of the social area.
 * - Content (messages) is hidden one way: from the person who blocked.
 * - Contact (Knocks, recommendations, pushes) stops both ways.
 */
@Component
class Blocks(private val repository: UserBlockRepository) {

    /** People [userId] blocked: their messages are hidden from [userId]. */
    fun blockedBy(userId: Long): Set<Long> =
        repository.findAllByBlockerIdOrderByBlockIdDesc(userId).map { it.blockedId }.toSet()

    /** People who blocked [userId]: they get no pushes or socket events from [userId]. */
    fun blockersOf(userId: Long): Set<Long> =
        repository.findAllByBlockedId(userId).map { it.blockerId }.toSet()

    /** Blocked either way: no Knocks and no recommendations between them. */
    fun eitherWay(userId: Long): Set<Long> = blockedBy(userId) + blockersOf(userId)

    fun between(a: Long, b: Long): Boolean =
        repository.existsByBlockerIdAndBlockedId(a, b) || repository.existsByBlockerIdAndBlockedId(b, a)
}
