package com.crispvanelabs.diemleaf.core.nlp

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class DeterministicNaturalLanguageParserTest {

    private val parser = DeterministicNaturalLanguageParser()
    private val sydney = ZoneId.of("Australia/Sydney")
    // Saturday 12 Dec 2026, 08:00 AEDT
    private val fixedNow = ZonedDateTime.of(LocalDate.of(2026, 12, 12), LocalTime.of(8, 0), sydney)

    @Test
    fun parsesComplexEventWithDurationAndAlertOffset() = runTest {
        val draft = parser.parse(
            input = "Dentist next Thu 2:30pm for 45m, remind me 2h before",
            now = fixedNow,
        )

        assertEquals("Dentist", draft.title)
        assertEquals(ItemKind.EVENT, draft.kind)
        assertEquals(ParseProvenance.DETERMINISTIC_LOCAL, draft.provenance)
        assertFalse(draft.isAllDay)

        val expectedStart = ZonedDateTime.of(LocalDate.of(2026, 12, 17), LocalTime.of(14, 30), sydney).toInstant()
        assertEquals(expectedStart, draft.startInstant)
        assertEquals(Duration.ofMinutes(45), Duration.between(draft.startInstant, draft.endInstant))
        assertEquals(listOf(-120), draft.alertOffsetsMinutes)
    }

    @Test
    fun parsesReminderPrefixRecurrenceAndHighPriority() = runTest {
        val draft = parser.parse(
            input = "Remind me to pay rent monthly at 9am !high",
            now = fixedNow,
        )

        assertEquals("pay rent", draft.title)
        assertEquals(ItemKind.REMINDER, draft.kind)
        assertEquals("FREQ=MONTHLY", draft.rrule)
        assertEquals(Priority.HIGH, draft.priority)

        val expectedStart = ZonedDateTime.of(LocalDate.of(2026, 12, 12), LocalTime.of(9, 0), sydney).toInstant()
        assertEquals(expectedStart, draft.startInstant)
    }

    @Test
    fun parsesRelativeTimeOffset() = runTest {
        val draft = parser.parse(
            input = "Call pharmacy in 45m",
            now = fixedNow,
        )

        assertEquals("Call pharmacy", draft.title)
        assertEquals(ItemKind.REMINDER, draft.kind)
        val expectedStart = ZonedDateTime.of(LocalDate.of(2026, 12, 12), LocalTime.of(8, 45), sydney).toInstant()
        assertEquals(expectedStart, draft.startInstant)
    }

    @Test
    fun parsesWeekdayRecurrenceAnd24HourTime() = runTest {
        val draft = parser.parse(
            input = "Standup every weekday at 09:30 for 15 mins",
            now = fixedNow,
        )

        assertEquals("Standup", draft.title)
        assertEquals(ItemKind.EVENT, draft.kind)
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", draft.rrule)
        val expectedStart = ZonedDateTime.of(LocalDate.of(2026, 12, 14), LocalTime.of(9, 30), sydney).toInstant()
        assertEquals(expectedStart, draft.startInstant)
        assertEquals(Duration.ofMinutes(15), Duration.between(draft.startInstant, draft.endInstant))
    }

    @Test
    fun leavesFloatingUnscheduledReminderClean() = runTest {
        val draft = parser.parse(
            input = "Buy groceries",
            now = fixedNow,
        )

        assertEquals("Buy groceries", draft.title)
        assertEquals(ItemKind.REMINDER, draft.kind)
        assertNull(draft.startInstant)
        assertNull(draft.endInstant)
        assertNull(draft.rrule)
        assertEquals(Priority.NONE, draft.priority)
    }

    @Test
    fun clampsOversizedInputTo500Characters() = runTest {
        val huge = "A".repeat(1200)
        val draft = parser.parse(huge, fixedNow)
        assertTrue(draft.rawInput.length <= DeterministicNaturalLanguageParser.MAX_INPUT_LENGTH)
        assertEquals(500, draft.title.length)
    }
}
