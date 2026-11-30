package com.campushangout.android.feature.room

import com.campushangout.android.core.model.Category
import com.campushangout.android.core.model.RoomSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class RoomCardActionTest {
    private val room = RoomSummary(
        id = 1, title = "Picnic", category = Category(1, "CAMPUS_LIFE", "Campus Life", "캠퍼스 생활"),
        startsAt = null, location = "Gate", maxMembers = 8, memberCount = 3, mode = "REAL_NAME",
        joinPolicy = "OPEN", status = "OPEN", myStatus = "NONE",
    )

    @Test
    fun `open room can be joined`() = assertEquals(RoomCardAction.Join, room.cardAction())

    @Test
    fun `members and hosts open the chat even when the room is full`() {
        assertEquals(RoomCardAction.OpenChat, room.copy(myStatus = "MEMBER", status = "FULL").cardAction())
        assertEquals(RoomCardAction.OpenChat, room.copy(myStatus = "HOST").cardAction())
    }

    @Test
    fun `full, ended, canceled and requested rooms cannot be joined`() {
        assertEquals(RoomCardAction.Full, room.copy(status = "FULL").cardAction())
        assertEquals(RoomCardAction.Ended, room.copy(status = "ENDED").cardAction())
        assertEquals(RoomCardAction.Canceled, room.copy(status = "CANCELED").cardAction())
        assertEquals(RoomCardAction.Requested, room.copy(myStatus = "PENDING").cardAction())
    }

    @Test
    fun `approval rooms ask the host`() = assertEquals(RoomCardAction.AskToJoin, room.copy(joinPolicy = "APPROVAL").cardAction())
}
