package com.crispvanelabs.diemleaf.core.scheduling

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.Priority
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.concurrent.TimeUnit

class RecurrenceHorizonWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun scheduleItemDao(): ScheduleItemDao
        fun alarmTriggerDao(): AlarmTriggerDao
        fun alarmScheduler(): AlarmScheduler
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java,
        )
        val scheduleItemDao = entryPoint.scheduleItemDao()
        val alarmTriggerDao = entryPoint.alarmTriggerDao()
        val scheduler = entryPoint.alarmScheduler()
        NotificationChannels.ensureCreated(applicationContext)

        val now = Instant.now()
        val windowEnd = now.plus(RecurrenceHorizonPlanner.DEFAULT_HORIZON)
        val itemsWithDetails = scheduleItemDao
            .observeItemsForWindow(now.toEpochMilli(), windowEnd.toEpochMilli())
            .first()

        val domainPairs = itemsWithDetails.map { details ->
            details.toDomain() to details.exceptions.map { it.toDomain() }
        }
        val planned = RecurrenceHorizonPlanner.planTriggers(domainPairs, now)
        if (planned.isNotEmpty()) {
            alarmTriggerDao.upsertAll(planned)
        }

        val upcoming = alarmTriggerDao.getUpcomingScheduled(now.toEpochMilli(), limit = 16)
        val itemMap = itemsWithDetails.associateBy { it.item.id }
        for (trigger in upcoming) {
            val details = itemMap[trigger.itemId] ?: continue
            val isUrgent = details.item.isFlagged || details.item.priority >= Priority.HIGH.level
            val mode = details.alerts.firstOrNull()
                ?.let { runCatching { DeliveryMode.valueOf(it.deliveryMode) }.getOrNull() }
                ?: DeliveryMode.SILENT_POPUP
            scheduler.scheduleTrigger(
                triggerId = trigger.triggerId,
                itemId = trigger.itemId,
                title = details.item.title,
                isUrgent = isUrgent,
                fireAtEpochMs = trigger.fireAtEpochMs,
                deliveryMode = mode,
            )
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "diemleaf_horizon_periodic"
        private const val IMMEDIATE_WORK_NAME = "diemleaf_horizon_immediate"

        fun enqueuePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<RecurrenceHorizonWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<RecurrenceHorizonWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
