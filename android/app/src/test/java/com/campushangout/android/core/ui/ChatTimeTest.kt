package com.campushangout.android.core.ui

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ChatTimeTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun `server time is shown on the phone clock`() {
        val local = chatLocalDateTime("2026-11-20T05:07:00Z", ZoneId.of("Asia/Seoul"))
        assertEquals(LocalDateTime.of(2026, 11, 20, 14, 7), local)
        assertEquals("14:07", formatChatClock(local!!))
        assertNull(chatLocalDateTime("not a time"))
    }

    @Test
    fun `day divider adds the year only for other years`() {
        val today = LocalDate.of(2026, 11, 29)
        assertEquals("Friday, November 6", formatChatDay(LocalDate.of(2026, 11, 6), today))
        assertEquals("Thursday, November 6, 2025", formatChatDay(LocalDate.of(2025, 11, 6), today))
    }

    @Test
    fun `chat list date is short`() {
        val today = LocalDate.of(2026, 11, 29)
        assertEquals("Nov 6", formatChatShortDate(LocalDate.of(2026, 11, 6), today))
        assertEquals("Nov 6, 2025", formatChatShortDate(LocalDate.of(2025, 11, 6), today))
    }
}
