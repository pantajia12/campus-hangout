package com.campushangout.server.social.friend.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import com.campushangout.server.social.friend.FriendRules
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

enum class KnockStatus { PENDING, ACCEPTED, DECLINED, CANCELED }

/**
 * A friend request with a short message. User ids point into the account area, so they have no foreign keys.
 *
 * `pendingPair` ("12:34", smaller id first) is set only while the knock is pending. Its unique constraint keeps
 * one pending knock per pair of users in either direction, even when both knock at the same moment.
 */
@Entity
@Table(name = "knocks", uniqueConstraints = [UniqueConstraint(name = "ux_knocks_pending_pair", columnNames = ["pending_pair"])])
class Knock(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "knock_id")
    val knockId: Long? = null,

    @Column(name = "from_user_id", nullable = false)
    val fromUserId: Long,

    @Column(name = "to_user_id", nullable = false)
    val toUserId: Long,

    @Column(name = "message", nullable = false, length = FriendRules.KNOCK_MESSAGE_MAX)
    val message: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    var status: KnockStatus = KnockStatus.PENDING,

    @Column(name = "pending_pair", length = 41)
    var pendingPair: String? = pairKey(fromUserId, toUserId),

    /** The 1:1 chat, once accepted. */
    @Column(name = "room_id")
    var roomId: Long? = null,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "decided_at")
    var decidedAt: Instant? = null,
) {

    fun close(status: KnockStatus, at: Instant) {
        this.status = status
        this.pendingPair = null
        this.decidedAt = at
    }

    companion object {
        fun pairKey(a: Long, b: Long): String = "${minOf(a, b)}:${maxOf(a, b)}"
    }
}
