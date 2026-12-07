package com.campushangout.android.feature.chat

import com.campushangout.android.core.model.ChatMessage
import com.campushangout.android.core.model.ChatValues
import com.campushangout.android.core.model.MemberView
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTimelineTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val mina = MemberView(memberId = 1, displayName = "Mina")
    private val hakon = MemberView(memberId = 2, displayName = "Hakon")

    private fun text(id: Long, sender: MemberView, at: String) =
        ChatMessage(id = id, roomId = 7, type = ChatValues.TYPE_TEXT, sender = sender, content = "m$id", createdAt = at)

    private fun joined(id: Long, at: String) = ChatMessage(
        id = id, roomId = 7, type = ChatValues.TYPE_SYSTEM, content = "Mina",
        systemEvent = ChatValues.EVENT_MEMBER_JOINED, createdAt = at,
    )

    @Test
    fun `a day divider starts each new day in local time`() {
        // 23:30 and 00:10 in Seoul are on different days even though both are Nov 20 in UTC.
        val rows = buildChatRows(
            listOf(text(1, mina, "2026-11-20T14:30:00Z"), text(2, mina, "2026-11-20T15:10:00Z")),
            emptyList(),
            seoul,
        )
        val days = rows.filterIsInstance<ChatRow.Day>().map { it.date }
        assertEquals(listOf(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 21)), days)
    }

    @Test
    fun `messages from one person within five minutes form one run`() {
        val rows = buildChatRows(
            listOf(
                text(1, mina, "2026-11-20T05:00:00Z"),
                text(2, mina, "2026-11-20T05:03:00Z"),
                text(3, hakon, "2026-11-20T05:04:00Z"),
                text(4, hakon, "2026-11-20T05:20:00Z"),
            ),
            emptyList(),
            seoul,
        ).filterIsInstance<ChatRow.Message>()

        assertTrue(rows[0].first)
        assertFalse(rows[0].last)
        assertFalse(rows[1].first)
        assertTrue(rows[1].last)
        // Another person starts a new run, and a long pause starts one too.
        assertTrue(rows[2].first)
        assertTrue(rows[2].last)
        assertTrue(rows[3].first)
    }

    @Test
    fun `system messages break runs and pending messages come last`() {
        val rows = buildChatRows(
            listOf(text(1, mina, "2026-11-20T05:00:00Z"), joined(2, "2026-11-20T05:01:00Z"), text(3, mina, "2026-11-20T05:02:00Z")),
            listOf(PendingMessage(localId = -1, content = "on my way")),
            seoul,
        )
        val messages = rows.filterIsInstance<ChatRow.Message>()
        assertTrue(messages[0].last)
        assertTrue(messages[2].first)
        assertTrue(rows.last() is ChatRow.Pending)
    }

    @Test
    fun `the read line sits above the first unread message and splits the run`() {
        val rows = buildChatRows(
            listOf(text(1, mina, "2026-11-20T05:00:00Z"), text(2, mina, "2026-11-20T05:01:00Z"), text(3, mina, "2026-11-20T05:02:00Z")),
            emptyList(),
            seoul,
            firstUnreadId = 2,
        )
        val unreadAt = rows.indexOf(ChatRow.Unread)
        assertEquals(2L, (rows[unreadAt + 1] as ChatRow.Message).message.id)
        assertEquals(1, rows.count { it is ChatRow.Unread })
        val messages = rows.filterIsInstance<ChatRow.Message>()
        // Message 1 ends its run before the line, message 2 starts a new one with the name shown again.
        assertTrue(messages[0].last)
        assertTrue(messages[1].first)
    }

    @Test
    fun `no read line without unread messages`() {
        val rows = buildChatRows(listOf(text(1, mina, "2026-11-20T05:00:00Z")), emptyList(), seoul)
        assertFalse(rows.any { it is ChatRow.Unread })
    }

    @Test
    fun `merging keeps one copy of each message in server order`() {
        val merged = mergeMessages(
            listOf(text(1, mina, "2026-11-20T05:00:00Z"), text(3, mina, "2026-11-20T05:02:00Z")),
            listOf(text(3, mina, "2026-11-20T05:02:00Z"), text(2, hakon, "2026-11-20T05:01:00Z")),
        )
        assertEquals(listOf(1L, 2L, 3L), merged.map { it.id })
    }
}
