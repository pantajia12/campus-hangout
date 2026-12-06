package com.campushangout.server.social.notification.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/** A phone that receives push notifications (an FCM registration token) for [userId]. */
@Entity
@Table(name = "device_tokens")
class DeviceToken(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "device_token_id")
    val deviceTokenId: Long? = null,

    @Column(name = "user_id", nullable = false)
    var userId: Long,

    @Column(name = "token", nullable = false, unique = true, length = 512)
    val token: String,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant,
)
