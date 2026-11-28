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

/**
 * A membership. Leaving sets `leftAt` instead of deleting, so old chat messages keep their sender.
 * Re-joining creates a new row.
 */
@Entity
@Table(name = "room_members")
class RoomMember(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    val memberId: Long? = null,

    @Column(name = "room_id", nullable = false)
    val roomId: Long,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 10)
    val role: MemberRole,

    /** Only in anonymous rooms. */
    @Column(name = "nickname", length = RoomRules.NICKNAME_MAX)
    val nickname: String?,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "joined_at", nullable = false)
    val joinedAt: Instant,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "left_at")
    var leftAt: Instant? = null,

    @Column(name = "last_read_message_id")
    var lastReadMessageId: Long? = null,
)
