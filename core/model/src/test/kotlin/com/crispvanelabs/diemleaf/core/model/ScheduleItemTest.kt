package com.crispvanelabs.diemleaf.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ScheduleItemTest {

    @Test
    fun reminderPromotesToTimeBlockWithoutDuplicatingId() {
        val zone = ZoneId.of("Australia/Sydney")
        val reminder = ScheduleItem(
            id = "rem-1",
            collectionId = "inbox",
            kind = ItemKind.REMINDER,
            title = "Pay rent",
            zoneId = zone,
            priority = Priority.HIGH,
        )

        val start = Instant.parse("2026-12-12T00:00:00Z")
        val end = Instant.parse("2026-12-12T00:30:00Z")
        val blocked = reminder.toTimeBlock(start, end)

        assertEquals("rem-1", blocked.id)
        assertEquals(ItemKind.TIME_BLOCK, blocked.kind)
        assertEquals(start, blocked.startInstant)
        assertEquals(end, blocked.endInstant)
        assertEquals(zone, blocked.zoneId)
    }

    @Test
    fun endInstantBeforeStartThrowsIllegalArgument() {
        val start = Instant.parse("2026-12-12T02:00:00Z")
        val end = Instant.parse("2026-12-12T01:00:00Z")
        assertThrows(IllegalArgumentException::class.java) {
            ScheduleItem(
                id = "evt-1",
                collectionId = "personal",
                kind = ItemKind.EVENT,
                title = "Invalid interval",
                startInstant = start,
                endInstant = end,
            )
        }
    }
}
