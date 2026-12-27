package com.crispvanelabs.diemleaf.core.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class AlarmSchedulingMode {
    EXACT_ALARM,
    INEXACT_FALLBACK,
}

data class AlarmHealthStatus(
    val notificationsEnabled: Boolean,
    val exactAlarmsPermitted: Boolean,
    val schedulingMode: AlarmSchedulingMode,
)

interface AlarmScheduler {
    fun getHealthStatus(): AlarmHealthStatus
    fun scheduleTrigger(
        triggerId: Long,
        itemId: String,
        title: String,
        isUrgent: Boolean,
        fireAtEpochMs: Long,
        deliveryMode: DeliveryMode = DeliveryMode.SILENT_POPUP,
        occurrenceEpochMs: Long = 0L,
    ): AlarmSchedulingMode

    fun cancelTrigger(triggerId: Long)
}

@Singleton
class AndroidAlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : AlarmScheduler {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    override fun getHealthStatus(): AlarmHealthStatus {
        val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val exactPermitted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        return AlarmHealthStatus(
            notificationsEnabled = notificationsEnabled,
            exactAlarmsPermitted = exactPermitted,
            schedulingMode = if (exactPermitted) {
                AlarmSchedulingMode.EXACT_ALARM
            } else {
                AlarmSchedulingMode.INEXACT_FALLBACK
            },
        )
    }

    override fun scheduleTrigger(
        triggerId: Long,
        itemId: String,
        title: String,
        isUrgent: Boolean,
        fireAtEpochMs: Long,
        deliveryMode: DeliveryMode,
        occurrenceEpochMs: Long,
    ): AlarmSchedulingMode {
        val pendingIntent = buildTriggerPendingIntent(
            triggerId = triggerId,
            itemId = itemId,
            title = title,
            isUrgent = isUrgent,
            deliveryMode = deliveryMode,
            occurrenceEpochMs = occurrenceEpochMs,
        )
        val health = getHealthStatus()
        val useAlarmClock = isUrgent ||
            deliveryMode == DeliveryMode.AUDIBLE_ALARM ||
            deliveryMode == DeliveryMode.AUDIBLE_VIBRATE_ALARM ||
            deliveryMode == DeliveryMode.HIGH_PRIORITY_ALERT

        return if (health.exactAlarmsPermitted) {
            try {
                if (useAlarmClock) {
                    val info = AlarmManager.AlarmClockInfo(fireAtEpochMs, pendingIntent)
                    alarmManager.setAlarmClock(info, pendingIntent)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        fireAtEpochMs,
                        pendingIntent,
                    )
                }
                AlarmSchedulingMode.EXACT_ALARM
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    fireAtEpochMs,
                    pendingIntent,
                )
                AlarmSchedulingMode.INEXACT_FALLBACK
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                fireAtEpochMs,
                pendingIntent,
            )
            AlarmSchedulingMode.INEXACT_FALLBACK
        }
    }

    override fun cancelTrigger(triggerId: Long) {
        val intent = Intent(context, AlarmFiredReceiver::class.java).apply {
            action = AlarmFiredReceiver.ACTION_ALARM_FIRED
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            triggerId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildTriggerPendingIntent(
        triggerId: Long,
        itemId: String,
        title: String,
        isUrgent: Boolean,
        deliveryMode: DeliveryMode,
        occurrenceEpochMs: Long,
    ): PendingIntent {
        val intent = Intent(context, AlarmFiredReceiver::class.java).apply {
            action = AlarmFiredReceiver.ACTION_ALARM_FIRED
            putExtra(AlarmFiredReceiver.EXTRA_TRIGGER_ID, triggerId)
            putExtra(AlarmFiredReceiver.EXTRA_ITEM_ID, itemId)
            putExtra(AlarmFiredReceiver.EXTRA_TITLE, title)
            putExtra(AlarmFiredReceiver.EXTRA_IS_URGENT, isUrgent)
            putExtra(AlarmFiredReceiver.EXTRA_DELIVERY_MODE, deliveryMode.name)
            putExtra(AlarmFiredReceiver.EXTRA_OCCURRENCE_EPOCH_MS, occurrenceEpochMs)
        }
        return PendingIntent.getBroadcast(
            context,
            triggerId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
