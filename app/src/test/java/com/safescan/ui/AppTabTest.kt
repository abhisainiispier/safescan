package com.safescan.ui

import com.safescan.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AppTabTest {
    @Test
    fun navigationContainsExactlyFourDestinations() {
        assertEquals(4, AppTab.entries.size)
    }

    @Test
    fun navigationLabelResourcesAreStable() {
        assertEquals(
            listOf(R.string.home_tab, R.string.scan_tab, R.string.history_tab, R.string.settings_tab),
            AppTab.entries.map(AppTab::titleRes)
        )
    }
}
