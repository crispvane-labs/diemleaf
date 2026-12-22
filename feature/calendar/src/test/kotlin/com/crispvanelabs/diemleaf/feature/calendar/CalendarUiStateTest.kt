package com.crispvanelabs.diemleaf.feature.calendar

import com.crispvanelabs.diemleaf.core.model.ItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarUiStateTest {

    @Test
    fun defaultUiState_startsInCalendarGridView() {
        val state = CalendarUiState()
        assertFalse(state.isCalendarListView)
    }

    @Test
    fun calendarListView_preservesAllCalendarEventsInGlobalList() {
        val events = listOf(
            CalendarDayEntryUi(
                itemId = "evt-1",
                title = "Dentist",
                kind = ItemKind.EVENT,
                timeLabel = "22 Dec 2026, 9:00 AM",
                sortEpochMs = 1_000L,
                isCompleted = false,
                isPinned = true,
            ),
            CalendarDayEntryUi(
                itemId = "evt-2",
                title = "Deep Work",
                kind = ItemKind.TIME_BLOCK,
                timeLabel = "23 Dec 2026, 2:00 PM",
                sortEpochMs = 2_000L,
                isCompleted = false,
                isPinned = false,
            ),
        )
        val state = CalendarUiState(
            isCalendarListView = true,
            globalSearchMatches = events,
        )
        assertTrue(state.isCalendarListView)
        assertEquals(2, state.globalSearchMatches.size)
        assertEquals("Dentist", state.globalSearchMatches[0].title)
        assertEquals("Deep Work", state.globalSearchMatches[1].title)
    }
}
