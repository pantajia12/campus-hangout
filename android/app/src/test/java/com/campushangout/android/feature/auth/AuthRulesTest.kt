package com.campushangout.android.feature.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRulesTest {
    @Test
    fun `password needs 8 characters and a number`() {
        assertTrue(isValidPassword("campus2026"))
        assertFalse(isValidPassword("short1"))
        assertFalse(isValidPassword("nonumbers"))
    }

    @Test
    fun `email needs a name, an at sign and a domain`() {
        assertTrue(isValidEmail(" you@university.ac.kr "))
        assertFalse(isValidEmail("you@university"))
        assertFalse(isValidEmail("you university.ac.kr"))
    }
}
