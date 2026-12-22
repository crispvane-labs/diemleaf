package com.crispvanelabs.diemleaf.core.scheduling

import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.ExceptionType
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceException
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class RecurrenceHorizonPlannerTest {

    @Test
    fun plansMultipleAlertOffsetsAndFiltersPastTriggers() {
        val now = Instant.parse("2026-12-12T08:00:00Z")
        val eventStart = Instant.parse("2026-12-12T09:00:00Z")
        val item = ScheduleItem(
            id = "evt-1",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Dentist",
            startInstant = eventStart,
            endInstant = eventStart.plus(Duration.ofMinutes(45)),
            zoneId = ZoneId.of("UTC"),
            alerts = listOf(
                AlertRule("a-1", -120), // 07:00 -> in the past, should be filtered out
                AlertRule("a-2", -15),  // 08:45 -> future, included
                AlertRule("a-3", 0),    // 09:00 -> future, included
            ),
        )

        val triggers = RecurrenceHorizonPlanner.planTriggers(
            itemsWithExceptions = listOf(item to emptyList()),
            now = now,
        )

        assertEquals(2, triggers.size)
        assertEquals(Instant.parse("2026-12-12T08:45:00Z").toEpochMilli(), triggers[0].fireAtEpochMs)
        assertEquals(Instant.parse("2026-12-12T09:00:00Z").toEpochMilli(), triggers[1].fireAtEpochMs)
    }

    @Test
    fun skippedRecurrenceExceptionProducesZeroAlarmTriggers() {
        val now = Instant.parse("2026-12-12T08:00:00Z")
        val start = Instant.parse("2026-12-12T09:00:00Z")
        val item = ScheduleItem(
            id = "rem-daily",
            collectionId = "personal",
            kind = ItemKind.REMINDER,
            title = "Daily standup",
            startInstant = start,
            zoneId = ZoneId.of("UTC"),
            rrule = "FREQ=DAILY;COUNT=2",
        )
        val skippedFirst = RecurrenceException(
            id = "ex-1",
            itemId = "rem-daily",
            originalOccurrenceInstant = start,
            type = ExceptionType.SKIPPED,
        )

        val triggers = RecurrenceHorizonPlanner.planTriggers(
            itemsWithExceptions = listOf(item to listOf(skippedFirst)),
            now = now,
            horizon = Duration.ofDays(3),
        )

        assertEquals(1, triggers.size)
        assertTrue(triggers.none { it.occurrenceEpochMs == start.toEpochMilli() })
        assertEquals(Instant.parse("2026-12-13T09:00:00Z").toEpochMilli(), triggers[0].fireAtEpochMs)
    }

    @Test
    fun calendarEventWithNoAlertProducesZeroTriggers() {
        val now = Instant.parse("2026-12-12T08:00:00Z")
        val eventStart = Instant.parse("2026-12-12T10:00:00Z")
        val noAlertEvent = ScheduleItem(
            id = "evt-silent",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Focus block",
            startInstant = eventStart,
            zoneId = ZoneId.of("UTC"),
            alerts = emptyList(),
        )

        val triggers = RecurrenceHorizonPlanner.planTriggers(
            itemsWithExceptions = listOf(noAlertEvent to emptyList()),
            now = now,
        )
        assertTrue(triggers.isEmpty())
    }

    @Test
    fun reminderWithExplicitNoneDeliveryModeProducesZeroTriggersWhileAudibleVibratePlansTrigger() {
        val now = Instant.parse("2026-12-12T08:00:00Z")
        val due = Instant.parse("2026-12-12T08:30:00Z")
        val mutedReminder = ScheduleItem(
            id = "rem-muted",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Quiet note",
            startInstant = due,
            zoneId = ZoneId.of("UTC"),
            alerts = listOf(AlertRule("a0", 0, com.crispvanelabs.diemleaf.core.model.DeliveryMode.NONE)),
        )
        val vibrateReminder = ScheduleItem(
            id = "rem-vib",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Exam prep alarm",
            startInstant = due,
            zoneId = ZoneId.of("UTC"),
            alerts = listOf(AlertRule("a1", 0, com.crispvanelabs.diemleaf.core.model.DeliveryMode.AUDIBLE_VIBRATE_ALARM)),
        )

        val triggers = RecurrenceHorizonPlanner.planTriggers(
            itemsWithExceptions = listOf(mutedReminder to emptyList(), vibrateReminder to emptyList()),
            now = now,
        )
        assertEquals(1, triggers.size)
        assertEquals("rem-vib", triggers[0].itemId)
    }

    @Test
    fun preEventAlertInsideHorizonIsPlannedEvenWhenEventStartsAfterHorizon() {
        val now = Instant.parse("2026-12-12T08:00:00Z")
        val eventStart = Instant.parse("2027-01-01T09:00:00Z") // 20 days later
        val item = ScheduleItem(
            id = "evt-lead",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Conference",
            startInstant = eventStart,
            zoneId = ZoneId.of("UTC"),
            alerts = listOf(AlertRule("a-lead", -10080)), // 7 days before -> 25 Dec, inside 14-day horizon
        )

        val triggers = RecurrenceHorizonPlanner.planTriggers(
            itemsWithExceptions = listOf(item to emptyList()),
            now = now,
        )
        assertEquals(1, triggers.size)
        assertEquals(Instant.parse("2026-12-25T09:00:00Z").toEpochMilli(), triggers[0].fireAtEpochMs)
    }
}
