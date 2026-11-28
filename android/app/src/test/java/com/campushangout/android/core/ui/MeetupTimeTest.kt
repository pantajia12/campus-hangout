package com.campushangout.android.core.ui

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Meetup times are Korea time on screen and UTC on the wire. */
class MeetupTimeTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun `korea time becomes the right utc instant`() {
        assertEquals("2026-11-21T05:00:00Z", meetupInstant(LocalDate.of(2026, 11, 21), LocalTime.of(14, 0)))
    }

    @Test
    fun `utc instant comes back as korea date and time`() {
        assertEquals(LocalDate.of(2026, 11, 21) to LocalTime.of(14, 0), meetupDateTime("2026-11-21T05:00:00Z"))
        assertNull(meetupDateTime("not a time"))
    }

    @Test
    fun `card time is shown in korea time like figma`() {
        assertEquals("Sat, Nov 21 · 14:00", formatMeetupTime("2026-11-21T05:00:00Z"))
        assertEquals("", formatMeetupTime(null))
    }
}
