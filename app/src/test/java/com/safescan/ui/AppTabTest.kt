package com.safescan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTabTest {
    @Test
    fun navigationContainsExactlyThreeDestinations() {
        assertEquals(3, AppTab.entries.size)
    }

    @Test
    fun navigationLabelsAreStable() {
        assertEquals(
            listOf("Home", "History", "Settings"),
            AppTab.entries.map(AppTab::title)
        )
    }
}
