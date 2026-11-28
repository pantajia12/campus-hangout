package com.campushangout.android.designsystem

import com.campushangout.android.designsystem.component.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun `initials use the first letters of up to two words`() {
        assertEquals("JL", initialsOf("Jamie Lee"))
        assertEquals("P", initialsOf("ParkJinho"))
        assertEquals("MP", initialsOf("  mina   patel kim "))
        assertEquals("?", initialsOf("   "))
    }
}
