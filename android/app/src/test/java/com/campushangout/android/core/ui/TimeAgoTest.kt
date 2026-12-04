package com.campushangout.android.core.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeAgoTest {
    private val now = Instant.parse("2026-12-04T12:00:00Z")
    private val seoul = ZoneId.of("Asia/Seoul")

    private fun ago(iso: String) = timeAgo(iso, now, seoul)

    @Test
    fun `under a minute is just now`() {
        assertEquals(TimeAgo.JustNow, ago("2026-12-04T11:59:30Z"))
    }

    @Test
    fun `a time slightly in the future is just now`() {
        assertEquals(TimeAgo.JustNow, ago("2026-12-04T12:00:20Z"))
    }

    @Test
    fun `minutes and hours`() {
        assertEquals(TimeAgo.Minutes(15), ago("2026-12-04T11:45:00Z"))
        assertEquals(TimeAgo.Minutes(59), ago("2026-12-04T11:00:30Z"))
        assertEquals(TimeAgo.Hours(1), ago("2026-12-04T11:00:00Z"))
        assertEquals(TimeAgo.Hours(23), ago("2026-12-03T12:30:00Z"))
    }

    @Test
    fun `a day or more shows the local date`() {
        // 2026-12-02T20:00Z is already Dec 3 in Seoul.
        assertEquals(TimeAgo.OnDay(LocalDate.of(2026, 12, 3)), ago("2026-12-02T20:00:00Z"))
    }

    @Test
    fun `not a time`() {
        assertNull(timeAgo("yesterday", now, seoul))
        assertNull(timeAgo(null, now, seoul))
    }
}
