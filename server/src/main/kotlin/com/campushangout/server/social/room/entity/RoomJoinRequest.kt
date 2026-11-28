package com.campushangout.server.social.room.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import com.campushangout.server.social.room.RoomRules
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/** A request to join an APPROVAL room, decided by the host. */
@Entity
@Table(name = "room_join_requests")
class RoomJoinRequest(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    val requestId: Long? = null,

    @Column(name = "room_id", nullable = false)
    val roomId: Long,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    /** Nickname to use once accepted (anonymous rooms only). */
    @Column(name = "nickname", length = RoomRules.NICKNAME_MAX)
    val nickname: String?,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    var status: JoinRequestStatus = JoinRequestStatus.PENDING,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "decided_at")
    var decidedAt: Instant? = null,
)
