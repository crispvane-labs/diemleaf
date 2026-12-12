package com.crispvanelabs.diemleaf.core.scheduling

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * Handles inline notification actions (Complete, Snooze 15m, Snooze 1h) without
 * cold-starting the UI. Exported=false per OWASP MASVS IPC protection.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ActionEntryPoint {
        fun scheduleItemDao(): ScheduleItemDao
        fun alarmTriggerDao(): AlarmTriggerDao
        fun alarmScheduler(): AlarmScheduler
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val triggerId = intent.getLongExtra(EXTRA_TRIGGER_ID, 0L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, triggerId.toInt())

        AudibleAlarmPlayer.stop()
        NotificationManagerCompat.from(context).cancel(notificationId)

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
                val nowMs = Instant.now().toEpochMilli()

                when (action) {
                    ACTION_DISMISS_ALARM -> {
                        alarmTriggerDao.updateState(triggerId, "DISMISSED")
                    }
                    ACTION_COMPLETE -> {
                        scheduleItemDao.markCompleted(itemId, nowMs)
                        alarmTriggerDao.updateState(triggerId, "DISMISSED")
                    }
                    ACTION_SNOOZE_15M -> {
                        val snoozeAt = nowMs + 15L * 60_000L
                        alarmTriggerDao.updateState(triggerId, "SNOOZED")
                        val item = scheduleItemDao.getById(itemId)
                        if (item != null) {
                            scheduler.scheduleTrigger(
                                triggerId = triggerId,
                                itemId = itemId,
                                title = item.item.title,
                                isUrgent = item.item.isFlagged,
                                fireAtEpochMs = snoozeAt,
                            )
                        }
                    }
                    ACTION_SNOOZE_1H -> {
                        val snoozeAt = nowMs + 60L * 60_000L
                        alarmTriggerDao.updateState(triggerId, "SNOOZED")
                        val item = scheduleItemDao.getById(itemId)
                        if (item != null) {
                            scheduler.scheduleTrigger(
                                triggerId = triggerId,
                                itemId = itemId,
                                title = item.item.title,
                                isUrgent = item.item.isFlagged,
                                fireAtEpochMs = snoozeAt,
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
        const val ACTION_DISMISS_ALARM = "com.crispvanelabs.diemleaf.ACTION_DISMISS_ALARM"
        const val ACTION_COMPLETE = "com.crispvanelabs.diemleaf.ACTION_COMPLETE"
        const val ACTION_SNOOZE_15M = "com.crispvanelabs.diemleaf.ACTION_SNOOZE_15M"
        const val ACTION_SNOOZE_1H = "com.crispvanelabs.diemleaf.ACTION_SNOOZE_1H"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_TRIGGER_ID = "extra_trigger_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun createPendingIntent(
            context: Context,
            action: String,
            itemId: String,
            triggerId: Long,
            notificationId: Int,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, NotificationActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_TRIGGER_ID, triggerId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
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
