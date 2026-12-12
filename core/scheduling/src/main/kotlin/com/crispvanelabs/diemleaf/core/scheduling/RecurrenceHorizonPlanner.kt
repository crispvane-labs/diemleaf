package com.crispvanelabs.diemleaf.core.scheduling

import com.crispvanelabs.diemleaf.core.database.entity.AlarmTriggerEntity
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.RecurrenceException
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import java.time.Duration
import java.time.Instant

/**
 * Expands active scheduled items over a rolling 14-day horizon into concrete
 * [AlarmTriggerEntity] rows, applying each item's alert offsets and filtering out
 * past or skipped occurrences.
 */
object RecurrenceHorizonPlanner {

    val DEFAULT_HORIZON: Duration = Duration.ofDays(14)

    fun planTriggers(
        itemsWithExceptions: List<Pair<ScheduleItem, List<RecurrenceException>>>,
        now: Instant,
        horizon: Duration = DEFAULT_HORIZON,
    ): List<AlarmTriggerEntity> {
        val windowEnd = now.plus(horizon)
        val triggers = mutableListOf<AlarmTriggerEntity>()

        for ((item, exceptions) in itemsWithExceptions) {
            if (item.status != ItemStatus.ACTIVE) continue
            if (item.startInstant == null) continue

            // Expand slightly beyond windowEnd so pre-event alerts (e.g. -24h) firing inside
            // the 14-day window are captured cleanly.
            val expansionEnd = windowEnd.plus(Duration.ofDays(2))
            val occurrences = RecurrenceExpander.expand(
                item = item,
                windowStart = now,
                windowEnd = expansionEnd,
                exceptions = exceptions,
            )

            // Calendar events with empty alerts explicitly chose "No alert"; reminders default to 0m.
            if (item.kind == ItemKind.EVENT && item.alerts.isEmpty()) continue
            val offsetsMinutes = item.alerts
                .map { it.offsetMinutes }
                .ifEmpty { listOf(0) }
                .distinct()

            for (occ in occurrences) {
                if (occ.isCompleted) continue
                for (offsetMinutes in offsetsMinutes) {
                    val fireAt = occ.startInstant.plus(Duration.ofMinutes(offsetMinutes.toLong()))
                    if (!fireAt.isBefore(now) && !fireAt.isAfter(windowEnd)) {
                        triggers.add(
                            AlarmTriggerEntity(
                                itemId = item.id,
                                occurrenceEpochMs = occ.startInstant.toEpochMilli(),
                                fireAtEpochMs = fireAt.toEpochMilli(),
                                snoozeCount = 0,
                                state = "SCHEDULED",
                            )
                        )
                    }
                }
            }
        }

        return triggers
            .distinctBy { Triple(it.itemId, it.occurrenceEpochMs, it.fireAtEpochMs) }
            .sortedBy { it.fireAtEpochMs }
    }
}
