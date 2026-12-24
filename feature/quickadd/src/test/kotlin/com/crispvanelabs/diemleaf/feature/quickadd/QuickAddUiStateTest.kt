package com.crispvanelabs.diemleaf.feature.quickadd

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.nlp.ParseProvenance
import com.crispvanelabs.diemleaf.core.nlp.ParsedDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class QuickAddUiStateTest {

    private val sydney = ZoneId.of("Australia/Sydney")

    @Test
    fun manualDateAndTimeOverrideParsedDraftAndPreserveDuration() {
        val parsedStart = ZonedDateTime.of(LocalDate.of(2026, 12, 24), LocalTime.of(10, 0), sydney).toInstant()
        val parsedEnd = parsedStart.plus(Duration.ofMinutes(45))
        val draft = ParsedDraft(
            rawInput = "Dentist 10am for 45m",
            normalizedInput = "Dentist 10am for 45m",
            title = "Dentist",
            kind = ItemKind.EVENT,
            startInstant = parsedStart,
            endInstant = parsedEnd,
            zoneId = sydney,
            isAllDay = false,
            rrule = null,
            priority = Priority.NONE,
            alertOffsetsMinutes = emptyList(),
            hasExplicitDateOrTime = true,
            provenance = ParseProvenance.DETERMINISTIC_LOCAL,
        )

        val state = QuickAddUiState(
            input = draft.rawInput,
            draft = draft,
            manualDate = LocalDate.of(2027, 1, 27),
            manualTime = LocalTime.of(14, 55),
            selectedKind = ItemKind.EVENT,
        )

        val expectedStart = ZonedDateTime.of(LocalDate.of(2027, 1, 27), LocalTime.of(14, 55), sydney).toInstant()
        assertTrue(state.hasEffectiveDateOrTime)
        assertFalse(state.effectiveIsAllDay())
        assertEquals(expectedStart, state.effectiveStartInstant(sydney))
        assertEquals(expectedStart.plus(Duration.ofMinutes(45)), state.effectiveEndInstant(sydney))
    }

    @Test
    fun manualDateAndTimeScheduleUnscheduledTextInput() {
        val draft = ParsedDraft(
            rawInput = "Buy milk",
            normalizedInput = "Buy milk",
            title = "Buy milk",
            kind = ItemKind.REMINDER,
            startInstant = null,
            endInstant = null,
            zoneId = sydney,
            isAllDay = false,
            rrule = null,
            priority = Priority.NONE,
            alertOffsetsMinutes = emptyList(),
            hasExplicitDateOrTime = false,
            provenance = ParseProvenance.DETERMINISTIC_LOCAL,
        )

        val unscheduled = QuickAddUiState(input = "Buy milk", draft = draft)
        assertFalse(unscheduled.hasEffectiveDateOrTime)

        val scheduled = unscheduled.copy(
            manualDate = LocalDate.of(2027, 2, 10),
            manualTime = LocalTime.of(8, 30),
        )
        assertTrue(scheduled.hasEffectiveDateOrTime)
        assertEquals(
            ZonedDateTime.of(LocalDate.of(2027, 2, 10), LocalTime.of(8, 30), sydney).toInstant(),
            scheduled.effectiveStartInstant(sydney),
        )
    }
}
