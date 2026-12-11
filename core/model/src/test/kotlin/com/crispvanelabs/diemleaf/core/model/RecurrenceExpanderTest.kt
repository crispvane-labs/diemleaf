package com.crispvanelabs.diemleaf.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceExpanderTest {

    @Test
    fun dailyReminderPreservesLocalWallClockAcrossSydneySpringForwardDst() {
        // Australia/Sydney springs forward on Sunday 4 Oct 2026 (UTC+10 -> UTC+11)
        val sydney = ZoneId.of("Australia/Sydney")
        val startZdt = ZonedDateTime.of(LocalDate.of(2026, 10, 3), LocalTime.of(9, 0), sydney)
        val item = ScheduleItem(
            id = "dst-spring",
            collectionId = "personal",
            kind = ItemKind.REMINDER,
            title = "Morning medication",
            startInstant = startZdt.toInstant(),
            zoneId = sydney,
            rrule = "FREQ=DAILY",
        )

        val windowStart = ZonedDateTime.of(LocalDate.of(2026, 10, 3), LocalTime.MIN, sydney).toInstant()
        val windowEnd = ZonedDateTime.of(LocalDate.of(2026, 10, 5), LocalTime.MAX, sydney).toInstant()

        val occurrences = RecurrenceExpander.expand(item, windowStart, windowEnd)
        assertEquals(3, occurrences.size)

        occurrences.forEach { occ ->
            val local = occ.startInstant.atZone(sydney)
            assertEquals(LocalTime.of(9, 0), local.toLocalTime())
        }
        // Verify UTC offset actually shifted across DST
        assertEquals("+10:00", occurrences[0].startInstant.atZone(sydney).offset.id)
        assertEquals("+11:00", occurrences[1].startInstant.atZone(sydney).offset.id)
    }

    @Test
    fun monthly31stClampsSafelyForShortMonthsAndLeapYear() {
        val utc = ZoneId.of("UTC")
        val start = ZonedDateTime.of(LocalDate.of(2028, 1, 31), LocalTime.of(10, 0), utc).toInstant()
        val item = ScheduleItem(
            id = "rent-31",
            collectionId = "finance",
            kind = ItemKind.REMINDER,
            title = "Monthly statement check",
            startInstant = start,
            zoneId = utc,
            rrule = "FREQ=MONTHLY;BYMONTHDAY=31",
        )

        val windowEnd = ZonedDateTime.of(LocalDate.of(2028, 4, 30), LocalTime.MAX, utc).toInstant()
        val occurrences = RecurrenceExpander.expand(item, start, windowEnd)

        assertEquals(
            listOf(
                LocalDate.of(2028, 1, 31),
                LocalDate.of(2028, 2, 29), // 2028 is a leap year
                LocalDate.of(2028, 3, 31),
                LocalDate.of(2028, 4, 30),
            ),
            occurrences.map { it.startInstant.atZone(utc).toLocalDate() },
        )
    }

    @Test
    fun weeklyByDayAndExceptionsSkipAndModifySingleOccurrences() {
        val utc = ZoneId.of("UTC")
        val start = ZonedDateTime.of(LocalDate.of(2026, 12, 14), LocalTime.of(9, 0), utc).toInstant() // Monday
        val wed = ZonedDateTime.of(LocalDate.of(2026, 12, 16), LocalTime.of(9, 0), utc).toInstant()
        val fri = ZonedDateTime.of(LocalDate.of(2026, 12, 18), LocalTime.of(9, 0), utc).toInstant()
        val friMoved = ZonedDateTime.of(LocalDate.of(2026, 12, 18), LocalTime.of(11, 0), utc).toInstant()

        val item = ScheduleItem(
            id = "standup",
            collectionId = "work",
            kind = ItemKind.EVENT,
            title = "Team Standup",
            startInstant = start,
            endInstant = start.plusSeconds(1800),
            zoneId = utc,
            rrule = "FREQ=WEEKLY;BYDAY=MO,WE,FR",
        )

        val exceptions = listOf(
            RecurrenceException("ex-1", "standup", wed, ExceptionType.SKIPPED),
            RecurrenceException("ex-2", "standup", fri, ExceptionType.MODIFIED, modifiedStartInstant = friMoved, modifiedTitle = "Late Standup"),
        )

        val windowEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 20), LocalTime.MAX, utc).toInstant()
        val occurrences = RecurrenceExpander.expand(item, start, windowEnd, exceptions)

        assertEquals(2, occurrences.size)
        assertEquals(start, occurrences[0].startInstant)
        assertEquals(friMoved, occurrences[1].startInstant)
        assertEquals("Late Standup", occurrences[1].title)
        assertTrue(occurrences[1].isModified)
    }

    @Test
    fun enforcesMaxOccurrencesDosProtectionCap() {
        val utc = ZoneId.of("UTC")
        val start = Instant.parse("2026-01-01T09:00:00Z")
        val item = ScheduleItem(
            id = "dos-guard",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Daily check",
            startInstant = start,
            zoneId = utc,
            rrule = "FREQ=DAILY",
        )
        val farFuture = Instant.parse("2036-01-01T09:00:00Z")
        val occurrences = RecurrenceExpander.expand(item, start, farFuture, maxOccurrences = 50)
        assertEquals(50, occurrences.size)
    }
}
