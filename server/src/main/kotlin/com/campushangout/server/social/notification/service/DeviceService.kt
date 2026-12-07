package com.campushangout.server.social.notification.service

import com.campushangout.server.social.notification.entity.DeviceToken
import com.campushangout.server.social.notification.repository.DeviceTokenRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

/** Phones registered for push. A token belongs to whoever registered it last (a shared phone changes hands). */
@Service
@Transactional
class DeviceService(
    private val repository: DeviceTokenRepository,
    private val clock: Clock,
) {

    fun register(userId: Long, token: String) {
        val now = clock.instant()
        val existing = repository.findByToken(token)
        if (existing == null) {
            repository.save(DeviceToken(userId = userId, token = token, updatedAt = now))
        } else {
            existing.userId = userId
            existing.updatedAt = now
        }
    }

    /** Signing out: this phone stops getting pushes for this account. */
    fun unregister(userId: Long, token: String) {
        repository.findByToken(token)?.takeIf { it.userId == userId }?.let(repository::delete)
    }
}
