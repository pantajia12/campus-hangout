package com.campushangout.server.social.friend.entity

import com.campushangout.server.common.persistence.UtcInstantConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant

/** Two friends and their 1:1 chat. The smaller user id is always `userLowId`, so each pair is stored once. */
@Entity
@Table(name = "friendships", uniqueConstraints = [UniqueConstraint(name = "ux_friendships_pair", columnNames = ["user_low_id", "user_high_id"])])
class Friendship(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "friendship_id")
    val friendshipId: Long? = null,

    @Column(name = "user_low_id", nullable = false)
    val userLowId: Long,

    @Column(name = "user_high_id", nullable = false)
    val userHighId: Long,

    @Column(name = "room_id", nullable = false)
    val roomId: Long,

    @Convert(converter = UtcInstantConverter::class)
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
) {

    fun otherThan(userId: Long): Long = if (userLowId == userId) userHighId else userLowId

    companion object {
        fun of(a: Long, b: Long, roomId: Long, at: Instant) =
            Friendship(userLowId = minOf(a, b), userHighId = maxOf(a, b), roomId = roomId, createdAt = at)
    }
}
