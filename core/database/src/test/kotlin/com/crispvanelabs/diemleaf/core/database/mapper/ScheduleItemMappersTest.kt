package com.crispvanelabs.diemleaf.core.database.mapper

import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemWithDetails
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.model.Subtask
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ScheduleItemMappersTest {

    @Test
    fun roundTripDomainToEntityAndBackPreservesZoneAlertsAndSubtaskOrder() {
        val zone = ZoneId.of("Australia/Sydney")
        val start = Instant.parse("2026-12-12T01:00:00Z")
        val end = Instant.parse("2026-12-12T02:00:00Z")

        val original = ScheduleItem(
            id = "item-1",
            collectionId = "personal",
            kind = ItemKind.TIME_BLOCK,
            title = "Dentist & insurance check",
            notes = "Bring card",
            locationText = "Suite 4",
            startInstant = start,
            endInstant = end,
            zoneId = zone,
            rrule = "FREQ=YEARLY",
            priority = Priority.HIGH,
            isFlagged = true,
            alerts = listOf(AlertRule("a-1", -120, DeliveryMode.HIGH_PRIORITY_ALERT)),
            subtasks = listOf(
                Subtask("s-2", "Second step", isCompleted = false, sortOrder = 2),
                Subtask("s-1", "First step", isCompleted = true, sortOrder = 1),
            ),
        )

        val entity = original.toEntity(createdAtMs = 1000L, updatedAtMs = 2000L)
        val details = ScheduleItemWithDetails(
            item = entity,
            subtasks = original.toSubtaskEntities(),
            alerts = original.toAlertEntities(),
            exceptions = emptyList(),
        )

        val restored = details.toDomain()
        assertEquals(original.id, restored.id)
        assertEquals(original.kind, restored.kind)
        assertEquals(original.zoneId, restored.zoneId)
        assertEquals(original.alerts, restored.alerts)
        assertEquals(listOf("s-1", "s-2"), restored.subtasks.map { it.id })
    }
}
