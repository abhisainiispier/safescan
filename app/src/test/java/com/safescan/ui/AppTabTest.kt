package com.safescan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTabTest {
    @Test
    fun navigationContainsExactlyFourDestinations() {
        assertEquals(4, AppTab.entries.size)
    }

    @Test
    fun navigationLabelsAreStable() {
        assertEquals(
            listOf("Home", "Scan", "History", "Settings"),
            AppTab.entries.map(AppTab::title)
        )
    }
}
