package com.crispvanelabs.diemleaf.core.scheduling

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Handles inline notification actions (Stop Alarm, Complete, Snooze 15m, Snooze 1h) without
 * cold-starting the UI. Exported=false per OWASP MASVS IPC protection.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ActionEntryPoint {
        fun scheduleItemDao(): ScheduleItemDao
        fun alarmTriggerDao(): AlarmTriggerDao
        fun alarmScheduler(): AlarmScheduler
        fun immediateAlarmCoordinator(): ImmediateAlarmCoordinator
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val triggerId = intent.getLongExtra(EXTRA_TRIGGER_ID, 0L)
        val intentOccurrenceEpochMs = intent.getLongExtra(EXTRA_OCCURRENCE_EPOCH_MS, 0L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, triggerId.toInt())

        AudibleAlarmPlayer.stop()
        if (shouldCancelVisualNotification(action)) {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    ActionEntryPoint::class.java,
                )
                val scheduleItemDao = entryPoint.scheduleItemDao()
                val alarmTriggerDao = entryPoint.alarmTriggerDao()
                val scheduler = entryPoint.alarmScheduler()
                val alarmCoordinator = entryPoint.immediateAlarmCoordinator()
                val nowMs = Instant.now().toEpochMilli()

                when (action) {
                    ACTION_STOP_ALARM, ACTION_DISMISS_ALARM -> {
                        alarmTriggerDao.updateState(triggerId, "DISMISSED")
                    }
                    ACTION_COMPLETE -> {
                        val occurrenceEpochMs = intentOccurrenceEpochMs.takeIf { it > 0L }
                            ?: alarmTriggerDao.getById(triggerId)?.occurrenceEpochMs
                        scheduleItemDao.completeItemOrOccurrence(
                            id = itemId,
                            completedAtMs = nowMs,
                            occurrenceEpochMs = occurrenceEpochMs,
                        )
                        alarmTriggerDao.updateState(triggerId, "DISMISSED")
                        alarmCoordinator.rescheduleAllNow()
                    }
                    ACTION_SNOOZE_15M, ACTION_SNOOZE_1H -> {
                        val offsetMs = if (action == ACTION_SNOOZE_15M) 15L * 60_000L else 60L * 60_000L
                        val snoozeAt = nowMs + offsetMs
                        val snoozeOccurrenceMs = intentOccurrenceEpochMs.takeIf { it > 0L }
                            ?: alarmTriggerDao.getById(triggerId)?.occurrenceEpochMs
                            ?: 0L
                        alarmTriggerDao.updateState(triggerId, "SNOOZED")
                        val details = scheduleItemDao.getById(itemId)
                        if (details != null) {
                            val mode = details.alerts.firstOrNull()
                                ?.let { runCatching { DeliveryMode.valueOf(it.deliveryMode) }.getOrNull() }
                                ?: DeliveryMode.SILENT_POPUP
                            scheduler.scheduleTrigger(
                                triggerId = triggerId,
                                itemId = itemId,
                                title = details.item.title,
                                isUrgent = details.item.isFlagged,
                                fireAtEpochMs = snoozeAt,
                                deliveryMode = mode,
                                occurrenceEpochMs = snoozeOccurrenceMs,
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP_ALARM = "com.crispvanelabs.diemleaf.ACTION_STOP_ALARM"
        const val ACTION_DISMISS_ALARM = "com.crispvanelabs.diemleaf.ACTION_DISMISS_ALARM"
        const val ACTION_COMPLETE = "com.crispvanelabs.diemleaf.ACTION_COMPLETE"
        const val ACTION_SNOOZE_15M = "com.crispvanelabs.diemleaf.ACTION_SNOOZE_15M"
        const val ACTION_SNOOZE_1H = "com.crispvanelabs.diemleaf.ACTION_SNOOZE_1H"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_TRIGGER_ID = "extra_trigger_id"
        const val EXTRA_OCCURRENCE_EPOCH_MS = "extra_occurrence_epoch_ms"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        /**
         * Tapping "Stop Alarm" silences the alarm/vibration only while keeping the visual
         * notification visible on the lock screen / home screen until the user swipes it away
         * or taps "Complete" (or Snooze).
         */
        fun shouldCancelVisualNotification(action: String): Boolean = action != ACTION_STOP_ALARM

        fun createPendingIntent(
            context: Context,
            action: String,
            itemId: String,
            triggerId: Long,
            notificationId: Int,
            requestCode: Int,
            occurrenceEpochMs: Long = 0L,
        ): PendingIntent {
            val intent = Intent(context, NotificationActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_TRIGGER_ID, triggerId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(EXTRA_OCCURRENCE_EPOCH_MS, occurrenceEpochMs)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
