package com.crispvanelabs.diemleaf.core.scheduling

import com.crispvanelabs.diemleaf.core.database.entity.AlarmTriggerEntity
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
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
 * past, explicitly disabled (`DeliveryMode.NONE`), or skipped occurrences.
 */
object RecurrenceHorizonPlanner {

    val DEFAULT_HORIZON: Duration = Duration.ofDays(14)

    fun planTriggers(
        itemsWithExceptions: List<Pair<ScheduleItem, List<RecurrenceException>>>,
        now: Instant,
        horizon: Duration = DEFAULT_HORIZON,
        gracePastSeconds: Long = 0L,
        alreadyHandledKeys: Set<Pair<String, Long>> = emptySet(),
    ): List<AlarmTriggerEntity> {
        val earliestAllowed = now.minusSeconds(gracePastSeconds.coerceAtLeast(0L))
        val windowEnd = now.plus(horizon)
        val triggers = mutableListOf<AlarmTriggerEntity>()

        for ((item, exceptions) in itemsWithExceptions) {
            if (item.status != ItemStatus.ACTIVE) continue
            if (item.startInstant == null) continue

            // Respect explicit "No alert" across both Calendar Events and Reminders
            if (item.alerts.any { it.deliveryMode == DeliveryMode.NONE }) continue
            if (item.kind == ItemKind.EVENT && item.alerts.isEmpty()) continue

            val activeAlerts = item.alerts.filter { it.deliveryMode != DeliveryMode.NONE }
            val offsetsMinutes = activeAlerts
                .map { it.offsetMinutes }
                .ifEmpty { listOf(0) }
                .distinct()

            // Expand far enough past the fire horizon to include occurrences whose
            // pre-alerts (negative offsets, NLP allows hundreds of days) still fire
            // inside the 14-day AlarmManager window.
            val maxLeadMinutes = offsetsMinutes.minOrNull()?.coerceAtMost(0)?.let { -it } ?: 0
            val expansionEnd = windowEnd
                .plus(Duration.ofMinutes(maxLeadMinutes.toLong()))
                .plus(Duration.ofDays(1))
            val occurrences = RecurrenceExpander.expand(
                item = item,
                windowStart = earliestAllowed,
                windowEnd = expansionEnd,
                exceptions = exceptions,
            )

            for (occ in occurrences) {
                if (occ.isCompleted) continue
                for (offsetMinutes in offsetsMinutes) {
                    val fireAt = occ.startInstant.plus(Duration.ofMinutes(offsetMinutes.toLong()))
                    val fireAtMs = fireAt.toEpochMilli()
                    if (!fireAt.isBefore(earliestAllowed) &&
                        !fireAt.isAfter(windowEnd) &&
                        (item.id to fireAtMs) !in alreadyHandledKeys
                    ) {
                        triggers.add(
                            AlarmTriggerEntity(
                                itemId = item.id,
                                occurrenceEpochMs = occ.startInstant.toEpochMilli(),
                                fireAtEpochMs = fireAtMs,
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
