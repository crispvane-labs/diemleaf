package com.crispvanelabs.diemleaf.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

    @Test
    fun monthlyNextToLastWeekdayAndYearlyMultiMonthOrdinalExpandCorrectly() {
        val utc = ZoneId.of("UTC")
        // Dec 2026: Thu Dec 31 is last weekday (-1), Wed Dec 30 is next-to-last weekday (-2)
        val start = ZonedDateTime.of(LocalDate.of(2026, 12, 1), LocalTime.of(9, 0), utc).toInstant()
        val monthlyItem = ScheduleItem(
            id = "m-ord",
            collectionId = "work",
            kind = ItemKind.EVENT,
            title = "Payroll review",
            startInstant = start,
            zoneId = utc,
            rrule = "FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-2",
        )
        val decEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 31), LocalTime.MAX, utc).toInstant()
        val monthlyOccs = RecurrenceExpander.expand(monthlyItem, start, decEnd)
        assertEquals(1, monthlyOccs.size)
        assertEquals(LocalDate.of(2026, 12, 30), monthlyOccs[0].startInstant.atZone(utc).toLocalDate())

        // Yearly in Jun & Dec on the first Monday
        val yearlyItem = ScheduleItem(
            id = "y-multi",
            collectionId = "work",
            kind = ItemKind.EVENT,
            title = "Semi-annual board sync",
            startInstant = ZonedDateTime.of(LocalDate.of(2027, 1, 1), LocalTime.of(10, 0), utc).toInstant(),
            zoneId = utc,
            rrule = "FREQ=YEARLY;BYMONTH=6,12;BYDAY=MO;BYSETPOS=1",
        )
        val yEnd = ZonedDateTime.of(LocalDate.of(2027, 12, 31), LocalTime.MAX, utc).toInstant()
        val yearlyOccs = RecurrenceExpander.expand(yearlyItem, yearlyItem.startInstant!!, yEnd)
        assertEquals(
            listOf(LocalDate.of(2027, 6, 7), LocalDate.of(2027, 12, 6)),
            yearlyOccs.map { it.startInstant.atZone(utc).toLocalDate() },
        )
    }

    @Test
    fun repeatDailyCountFiveStopsStrictlyAtFiveOccurrencesAndNeverRepeatsIntoLaterMonths() {
        val sydney = ZoneId.of("Australia/Sydney")
        val start = ZonedDateTime.of(LocalDate.of(2026, 12, 12), LocalTime.of(16, 0), sydney).toInstant()
        val item = ScheduleItem(
            id = "daily-5",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Math revision",
            startInstant = start,
            endInstant = start.plusSeconds(3600),
            zoneId = sydney,
            rrule = "FREQ=DAILY;COUNT=5",
        )

        val decStart = ZonedDateTime.of(LocalDate.of(2026, 12, 1), LocalTime.MIN, sydney).toInstant()
        val decEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 31), LocalTime.MAX, sydney).toInstant()
        val decOccs = RecurrenceExpander.expand(item, decStart, decEnd)
        assertEquals(5, decOccs.size)
        assertEquals(
            listOf(12, 13, 14, 15, 16),
            decOccs.map { it.startInstant.atZone(sydney).dayOfMonth },
        )

        // Next month window must yield ZERO occurrences
        val janStart = ZonedDateTime.of(LocalDate.of(2027, 1, 1), LocalTime.MIN, sydney).toInstant()
        val janEnd = ZonedDateTime.of(LocalDate.of(2027, 1, 31), LocalTime.MAX, sydney).toInstant()
        val janOccs = RecurrenceExpander.expand(item, janStart, janEnd)
        assertTrue(janOccs.isEmpty())
    }

    @Test
    fun supportsDailyOccurrencesOver150YearsCeilingAndStopsAtExactCount() {
        val utc = ZoneId.of("UTC")
        val startDate = LocalDate.of(2026, 1, 1)
        val start = ZonedDateTime.of(startDate, LocalTime.of(9, 0), utc).toInstant()
        val max150YrCount = RecurrenceRule.MAX_USER_OCCURRENCE_COUNT // 54,788 daily occurrences (~150 years)
        val item = ScheduleItem(
            id = "daily-150y",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Century milestone",
            startInstant = start,
            zoneId = utc,
            rrule = "FREQ=DAILY;COUNT=$max150YrCount",
        )

        // Last valid date is startDate + (54_788 - 1) days
        val finalDate = startDate.plusDays((max150YrCount - 1).toLong())
        val finalWindowStart = ZonedDateTime.of(finalDate, LocalTime.MIN, utc).toInstant()
        val finalWindowEnd = ZonedDateTime.of(finalDate.plusDays(3), LocalTime.MAX, utc).toInstant()

        val tailOccurrences = RecurrenceExpander.expand(item, finalWindowStart, finalWindowEnd)
        assertEquals(1, tailOccurrences.size)
        assertEquals(finalDate, tailOccurrences[0].startInstant.atZone(utc).toLocalDate())
    }

    @Test
    fun recurringReminderDueTodayIsNotCrossedOutWhenParentStatusCompletedOrYesterdayCompleted() {
        val sydney = ZoneId.of("Australia/Sydney")
        val dec26At5pm = ZonedDateTime.of(LocalDate.of(2026, 12, 26), LocalTime.of(17, 0), sydney).toInstant()
        val dec27At5pm = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.of(17, 0), sydney).toInstant()
        val dec28At5pm = ZonedDateTime.of(LocalDate.of(2026, 12, 28), LocalTime.of(17, 0), sydney).toInstant()

        // Even if a legacy recurring row has parent status == COMPLETED, uncompleted occurrences must stay open
        val legacyCompletedRecurring = ScheduleItem(
            id = "evening-review-daily",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Daily evening review",
            startInstant = dec26At5pm,
            zoneId = sydney,
            rrule = "FREQ=DAILY",
            status = ItemStatus.COMPLETED,
            completedAt = dec26At5pm,
        )

        val todayStart = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.MIN, sydney).toInstant()
        val todayEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.MAX, sydney).toInstant()

        val todayOccs = RecurrenceExpander.expand(
            item = legacyCompletedRecurring,
            windowStart = todayStart,
            windowEnd = todayEnd,
            exceptions = listOf(
                RecurrenceException(
                    id = "evening-review-daily-completed-${dec26At5pm.toEpochMilli()}",
                    itemId = "evening-review-daily",
                    originalOccurrenceInstant = dec26At5pm,
                    type = ExceptionType.COMPLETED,
                ),
            ),
        )
        assertEquals(1, todayOccs.size)
        assertEquals(dec27At5pm, todayOccs[0].originalStartInstant)
        assertFalse("Today's recurring occurrence must NOT be crossed out", todayOccs[0].isCompleted)

        // Completing today's specific occurrence marks ONLY today completed; tomorrow stays open
        val threeDayStart = ZonedDateTime.of(LocalDate.of(2026, 12, 26), LocalTime.MIN, sydney).toInstant()
        val threeDayEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 28), LocalTime.MAX, sydney).toInstant()
        val threeDayOccs = RecurrenceExpander.expand(
            item = legacyCompletedRecurring.copy(status = ItemStatus.ACTIVE, completedAt = null),
            windowStart = threeDayStart,
            windowEnd = threeDayEnd,
            exceptions = listOf(
                RecurrenceException("ex-26", "evening-review-daily", dec26At5pm, ExceptionType.COMPLETED),
                RecurrenceException("ex-27", "evening-review-daily", dec27At5pm, ExceptionType.COMPLETED),
            ),
        )
        assertEquals(3, threeDayOccs.size)
        assertTrue(threeDayOccs[0].isCompleted)
        assertTrue(threeDayOccs[1].isCompleted)
        assertFalse(threeDayOccs[2].isCompleted)

        // nextUncompletedOccurrence advances cleanly to Dec 28 at 5:00 pm
        val nextOcc = RecurrenceExpander.nextUncompletedOccurrence(
            item = legacyCompletedRecurring.copy(status = ItemStatus.ACTIVE, completedAt = null),
            referenceInstant = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.of(9, 28), sydney).toInstant(),
            exceptions = listOf(
                RecurrenceException("ex-26", "evening-review-daily", dec26At5pm, ExceptionType.COMPLETED),
                RecurrenceException("ex-27", "evening-review-daily", dec27At5pm, ExceptionType.COMPLETED),
            ),
        )
        assertNotNull(nextOcc)
        assertEquals(dec28At5pm, nextOcc!!.originalStartInstant)
    }

    @Test
    fun nonRecurringCompletedReminderStillReportsCompleted() {
        val sydney = ZoneId.of("Australia/Sydney")
        val dueToday = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.of(17, 0), sydney).toInstant()
        val oneOff = ScheduleItem(
            id = "one-off-done",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Pay electricity bill",
            startInstant = dueToday,
            zoneId = sydney,
            rrule = null,
            status = ItemStatus.COMPLETED,
            completedAt = dueToday,
        )
        val todayStart = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.MIN, sydney).toInstant()
        val todayEnd = ZonedDateTime.of(LocalDate.of(2026, 12, 27), LocalTime.MAX, sydney).toInstant()
        val occs = RecurrenceExpander.expand(oneOff, todayStart, todayEnd)
        assertEquals(1, occs.size)
        assertTrue(occs[0].isCompleted)
    }
}
