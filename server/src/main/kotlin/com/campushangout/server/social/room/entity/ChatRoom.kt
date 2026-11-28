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
 * A meetup room (GROUP) or a 1:1 chat (DIRECT).
 * `hostUserId` points into the account area, so it has no foreign key (Team Guide section 5).
 */
@Entity
@Table(name = "chat_rooms")
class ChatRoom(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "room_id")
    val roomId: Long? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10)
    val type: RoomType,

    @Column(name = "category_id")
    val categoryId: Long?,

    @Column(name = "title", length = RoomRules.TITLE_MAX)
    var title: String?,

    @Column(name = "description", nullable = false, length = RoomRules.DESCRIPTION_MAX)
    var description: String,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "starts_at")
    var startsAt: Instant?,

    @Column(name = "location", length = RoomRules.LOCATION_MAX)
    var location: String?,

    @Column(name = "max_members", nullable = false)
    var maxMembers: Int,

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 10)
    val mode: RoomMode,

    @Enumerated(EnumType.STRING)
    @Column(name = "join_policy", nullable = false, length = 10)
    var joinPolicy: JoinPolicy,

    @Column(name = "host_user_id")
    val hostUserId: Long?,

    @Column(name = "member_count", nullable = false)
    var memberCount: Int = 0,

    @Column(name = "canceled", nullable = false)
    var canceled: Boolean = false,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "last_message_at")
    var lastMessageAt: Instant? = null,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant,
) {

    fun statusAt(now: Instant): RoomStatus = when {
        canceled -> RoomStatus.CANCELED
        hasEndedAt(now) -> RoomStatus.ENDED
        memberCount >= maxMembers -> RoomStatus.FULL
        else -> RoomStatus.OPEN
    }

    fun hasEndedAt(now: Instant): Boolean {
        val start = startsAt ?: return false
        return start.plus(RoomRules.ENDED_AFTER).isBefore(now)
    }

    fun isClosedAt(now: Instant): Boolean = canceled || hasEndedAt(now)

    fun hasFreeSeat(): Boolean = memberCount < maxMembers
}
