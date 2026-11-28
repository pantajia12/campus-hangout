package com.campushangout.server.social.room

import com.campushangout.server.social.room.entity.ChatRoom
import com.campushangout.server.social.room.entity.JoinPolicy
import com.campushangout.server.social.room.entity.RoomMode
import com.campushangout.server.social.room.entity.RoomStatus
import com.campushangout.server.social.room.entity.RoomType
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals

class ChatRoomStatusTest {

    private val now: Instant = Instant.parse("2026-12-03T09:00:00Z")

    private fun room(startsAt: Instant, memberCount: Int = 1, maxMembers: Int = 4, canceled: Boolean = false) = ChatRoom(
        type = RoomType.GROUP,
        categoryId = 1,
        title = "t",
        description = "",
        startsAt = startsAt,
        location = "loc",
        maxMembers = maxMembers,
        mode = RoomMode.REAL_NAME,
        joinPolicy = JoinPolicy.OPEN,
        hostUserId = 1,
        memberCount = memberCount,
        canceled = canceled,
        createdAt = now,
        updatedAt = now,
    )

    @Test
    fun `upcoming room with free seats is OPEN`() {
        assertEquals(RoomStatus.OPEN, room(now.plus(Duration.ofDays(1))).statusAt(now))
    }

    @Test
    fun `room without free seats is FULL`() {
        assertEquals(RoomStatus.FULL, room(now.plus(Duration.ofDays(1)), memberCount = 4, maxMembers = 4).statusAt(now))
    }

    @Test
    fun `room is still OPEN shortly after it starts and ENDED after the grace period`() {
        val startedOneHourAgo = room(now.minus(Duration.ofHours(1)))
        val startedLongAgo = room(now.minus(RoomRules.ENDED_AFTER).minusSeconds(1))

        assertEquals(RoomStatus.OPEN, startedOneHourAgo.statusAt(now))
        assertEquals(RoomStatus.ENDED, startedLongAgo.statusAt(now))
    }

    @Test
    fun `canceled wins over every other state`() {
        assertEquals(RoomStatus.CANCELED, room(now.minus(Duration.ofDays(3)), memberCount = 4, maxMembers = 4, canceled = true).statusAt(now))
    }
}
