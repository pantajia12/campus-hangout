package com.campushangout.server.social.notification.repository

import com.campushangout.server.social.notification.entity.DeviceToken
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional

interface DeviceTokenRepository : JpaRepository<DeviceToken, Long> {

    fun findByToken(token: String): DeviceToken?

    fun findAllByUserIdIn(userIds: Collection<Long>): List<DeviceToken>

    fun deleteAllByUserId(userId: Long)

    /** FCM said these tokens are no longer valid (app removed, data cleared). Runs on its own. */
    @Transactional
    @Modifying
    @Query("delete from DeviceToken d where d.token in :tokens")
    fun deleteAllByTokenIn(@Param("tokens") tokens: Collection<String>)
}
