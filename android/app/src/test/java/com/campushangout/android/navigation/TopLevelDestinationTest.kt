package com.campushangout.android.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class TopLevelDestinationTest {

    @Test
    fun `bottom tabs are explore, chats, friends and my campus in that order`() {
        assertEquals(
            listOf(
                TopLevelDestination.HOME,
                TopLevelDestination.CHATS,
                TopLevelDestination.FRIENDS,
                TopLevelDestination.MY,
            ),
            TopLevelDestination.entries,
        )
    }

    @Test
    fun `every tab has its own route`() {
        val routes = TopLevelDestination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }
}
