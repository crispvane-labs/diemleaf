package com.crispvanelabs.diemleaf.core.datastore

import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DiemleafUiPreferencesTest {

    @Test
    fun defaults_areIndependentPerTab() {
        val prefs = DiemleafUiPreferences()
        assertEquals(DiemleafTabId.CALENDAR, prefs.activeTab)
        assertFalse(prefs.isCalendarListView)
        assertEquals(DiemleafSortOption.OLDEST_TO_NEWEST, prefs.forTab(DiemleafTabId.CALENDAR).sortOption)
        assertEquals(DiemleafSortOption.OLDEST_TO_NEWEST, prefs.forTab(DiemleafTabId.REMINDERS).sortOption)
        assertEquals(DiemleafSortOption.OLDEST_TO_NEWEST, prefs.forTab(DiemleafTabId.INTEGRATED).sortOption)
        assertEquals(DiemleafSortOption.A_TO_Z, prefs.tagsSortOption)
    }

    @Test
    fun forTab_returnsEachTabsOwnSettings() {
        val prefs = DiemleafUiPreferences(
            activeTab = DiemleafTabId.INTEGRATED,
            isCalendarListView = true,
            calendar = TabUiPreferences(
                sortOption = DiemleafSortOption.NEWEST_TO_OLDEST,
                selectedTagFilter = "work",
                filterOverlay = PersistedTabFilterOverlay.PINNED,
            ),
            reminders = TabUiPreferences(
                sortOption = DiemleafSortOption.A_TO_Z,
                selectedTagFilter = "home",
                filterOverlay = PersistedTabFilterOverlay.UNSCHEDULED,
            ),
            integrated = TabUiPreferences(
                sortOption = DiemleafSortOption.Z_TO_A,
                selectedTagFilter = null,
                filterOverlay = PersistedTabFilterOverlay.TODAY,
            ),
        )

        assertEquals(DiemleafSortOption.NEWEST_TO_OLDEST, prefs.forTab(DiemleafTabId.CALENDAR).sortOption)
        assertEquals("work", prefs.forTab(DiemleafTabId.CALENDAR).selectedTagFilter)
        assertEquals(PersistedTabFilterOverlay.PINNED, prefs.forTab(DiemleafTabId.CALENDAR).filterOverlay)

        assertEquals(DiemleafSortOption.A_TO_Z, prefs.forTab(DiemleafTabId.REMINDERS).sortOption)
        assertEquals("home", prefs.forTab(DiemleafTabId.REMINDERS).selectedTagFilter)
        assertEquals(PersistedTabFilterOverlay.UNSCHEDULED, prefs.forTab(DiemleafTabId.REMINDERS).filterOverlay)

        assertEquals(DiemleafSortOption.Z_TO_A, prefs.forTab(DiemleafTabId.INTEGRATED).sortOption)
        assertNull(prefs.forTab(DiemleafTabId.INTEGRATED).selectedTagFilter)
        assertEquals(PersistedTabFilterOverlay.TODAY, prefs.forTab(DiemleafTabId.INTEGRATED).filterOverlay)
    }

    @Test
    fun parser_fallsBackSafelyOnUnknownValues() {
        assertEquals(DiemleafTabId.CALENDAR, DiemleafUiPreferenceParser.parseTab("UNKNOWN"))
        assertEquals(
            DiemleafSortOption.A_TO_Z,
            DiemleafUiPreferenceParser.parseSort("BAD", DiemleafSortOption.A_TO_Z),
        )
        assertEquals(PersistedTabFilterOverlay.NONE, DiemleafUiPreferenceParser.parseOverlay("BOGUS"))
        assertNull(DiemleafUiPreferenceParser.normalizeTag("   "))
        assertEquals("urgent", DiemleafUiPreferenceParser.normalizeTag(" urgent "))
    }
}
