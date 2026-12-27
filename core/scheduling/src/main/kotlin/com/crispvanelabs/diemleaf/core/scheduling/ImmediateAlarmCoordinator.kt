package com.crispvanelabs.diemleaf.core.scheduling

import android.content.Context
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.Priority
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Synchronously registers and refreshes OS `AlarmManager` triggers immediately on save/edit/delete
 * or timezone/DST shift, eliminating background WorkManager queue latency so even sub-minute
 * Calendar, Reminder, and Integrated alerts fire reliably on time.
 */
@Singleton
class ImmediateAlarmCoordinator @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val scheduleItemDao: ScheduleItemDao,
    private val alarmTriggerDao: AlarmTriggerDao,
    private val alarmScheduler: AlarmScheduler,
) {
    private val mutex = Mutex()

    suspend fun cancelAllForItem(itemId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = alarmTriggerDao.getScheduledForItem(itemId)
            existing.forEach { alarmScheduler.cancelTrigger(it.triggerId) }
            alarmTriggerDao.clearScheduledForItem(itemId)
        }
    }

    companion object {
        const val MAX_REGISTERED_ALARMS = 256
    }

    suspend fun rescheduleAllNow() = withContext(Dispatchers.IO) {
        mutex.withLock {
            NotificationChannels.ensureCreated(appContext)
            val now = Instant.now()
            val graceSeconds = 55L
            val windowStartMs = now.minusSeconds(graceSeconds).toEpochMilli()
            val windowEnd = now.plus(RecurrenceHorizonPlanner.DEFAULT_HORIZON)

            // 1. Cancel existing PendingIntents for pending SCHEDULED rows before rebuilding cleanly
            val previousScheduled = alarmTriggerDao.getAllScheduled()
            previousScheduled.forEach { alarmScheduler.cancelTrigger(it.triggerId) }
            alarmTriggerDao.clearAllScheduled()

            // 2. Collect already-fired / dismissed triggers in the grace window so they never double-fire
            val handledKeys = alarmTriggerDao.getHandledSince(windowStartMs - 120_000L)
                .map { it.itemId to it.fireAtEpochMs }
                .toSet()

            // 3. Heal any recurring items stuck in COMPLETED status, then plan fresh triggers.
            // Load every non-cancelled item so pre-alerts (e.g. "2 days before") still
            // schedule even when the parent event starts after the 14-day fire horizon.
            scheduleItemDao.repairCompletedRecurringItems(now.toEpochMilli())
            val itemsWithDetails = scheduleItemDao.getAllNonCancelledSnapshot()

            val domainPairs = itemsWithDetails.map { details ->
                details.toDomain() to details.exceptions.map { it.toDomain() }
            }

            val planned = RecurrenceHorizonPlanner.planTriggers(
                itemsWithExceptions = domainPairs,
                now = now,
                gracePastSeconds = graceSeconds,
                alreadyHandledKeys = handledKeys,
            )

            if (planned.isNotEmpty()) {
                alarmTriggerDao.upsertAll(planned)
            }

            // 4. Register the nearest upcoming triggers directly with Android AlarmManager
            val upcoming = alarmTriggerDao.getUpcomingScheduled(windowStartMs, limit = MAX_REGISTERED_ALARMS)
            val itemMap = itemsWithDetails.associateBy { it.item.id }
            for (trigger in upcoming) {
                val details = itemMap[trigger.itemId] ?: continue
                val isUrgent = details.item.isFlagged || details.item.priority >= Priority.HIGH.level
                val mode = details.alerts.firstOrNull()
                    ?.let { runCatching { DeliveryMode.valueOf(it.deliveryMode) }.getOrNull() }
                    ?: DeliveryMode.SILENT_POPUP
                if (mode == DeliveryMode.NONE) continue

                val fireAt = maxOf(trigger.fireAtEpochMs, Instant.now().toEpochMilli() + 500L)
                alarmScheduler.scheduleTrigger(
                    triggerId = trigger.triggerId,
                    itemId = trigger.itemId,
                    title = details.item.title,
                    isUrgent = isUrgent,
                    fireAtEpochMs = fireAt,
                    deliveryMode = mode,
                    occurrenceEpochMs = trigger.occurrenceEpochMs,
                )
            }
        }
    }
}
