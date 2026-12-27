package com.crispvanelabs.diemleaf.core.scheduling

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Internal-only receiver (android:exported="false") that posts heads-up pop-up notifications
 * for Calendar events, Reminders, and Time-Blocks across all 4 alert modes:
 * - `NONE` (suppressed)
 * - `SILENT_POPUP` (IMPORTANCE_HIGH heads-up pop-up with zero sound/vibration)
 * - `AUDIBLE_ALARM` (IMPORTANCE_HIGH heads-up pop-up + volume-adjustable alarm up to 5 minutes)
 * - `AUDIBLE_VIBRATE_ALARM` (IMPORTANCE_HIGH heads-up pop-up + alarm + phone vibration up to 5 minutes)
 */
class AlarmFiredReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface FiredEntryPoint {
        fun alarmTriggerDao(): AlarmTriggerDao
        fun immediateAlarmCoordinator(): ImmediateAlarmCoordinator
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_FIRED) return

        NotificationChannels.ensureCreated(context)
        val triggerId = intent.getLongExtra(EXTRA_TRIGGER_ID, 0L)
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val occurrenceEpochMs = intent.getLongExtra(EXTRA_OCCURRENCE_EPOCH_MS, 0L)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Upcoming event" }
        val rawMode = intent.getStringExtra(EXTRA_DELIVERY_MODE)
        val deliveryMode = runCatching {
            if (rawMode != null) DeliveryMode.valueOf(rawMode) else DeliveryMode.SILENT_POPUP
        }.getOrDefault(DeliveryMode.SILENT_POPUP)

        if (deliveryMode == DeliveryMode.NONE) return

        // Mark trigger as FIRED so immediate grace-window reschedules never double-fire it
        if (triggerId > 0L) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val ep = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        FiredEntryPoint::class.java,
                    )
                    ep.alarmTriggerDao().updateState(triggerId, "FIRED")
                    ep.immediateAlarmCoordinator().rescheduleAllNow()
                } finally {
                    pending.finish()
                }
            }
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val withVibration = deliveryMode == DeliveryMode.AUDIBLE_VIBRATE_ALARM
        val isAudible = deliveryMode == DeliveryMode.AUDIBLE_ALARM ||
            deliveryMode == DeliveryMode.AUDIBLE_VIBRATE_ALARM ||
            deliveryMode == DeliveryMode.HIGH_PRIORITY_ALERT

        if (isAudible) {
            AudibleAlarmPlayer.start(context, withVibration = withVibration)
        }

        val channelId = when {
            withVibration -> NotificationChannels.CHANNEL_POPUP_AUDIBLE_VIBRATE
            isAudible -> NotificationChannels.CHANNEL_POPUP_AUDIBLE
            else -> NotificationChannels.CHANNEL_POPUP_SILENT
        }

        val notificationId = if (triggerId != 0L) triggerId.toInt() else itemId.hashCode()
        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Diemleaf")
            .setContentText("Scheduled event or reminder")
            .build()

        val launchAppIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_STOP_ACTIVE_ALARM, true)
            }
        val contentPendingIntent = launchAppIntent?.let {
            PendingIntent.getActivity(
                context,
                notificationId * 10 + 9,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val stopAlarmIntent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_STOP_ALARM,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 5,
        )
        val dismissIntent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_DISMISS_ALARM,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 4,
        )
        val completeIntent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_COMPLETE,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 1,
            occurrenceEpochMs = occurrenceEpochMs,
        )
        val snooze15Intent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_SNOOZE_15M,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 2,
            occurrenceEpochMs = occurrenceEpochMs,
        )
        val snooze1hIntent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_SNOOZE_1H,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 3,
            occurrenceEpochMs = occurrenceEpochMs,
        )

        val subtitle = when {
            withVibration -> "Diemleaf • Audible alarm & vibration (max 5m)"
            isAudible -> "Diemleaf • Audible alarm (max 5m)"
            else -> "Diemleaf • Scheduled alert"
        }

        // NOTE: Never call builder.setSilent(true) here — Android SystemUI suppresses heads-up
        // pop-up banners whenever Notification.isSilent() is true. Non-audible mode achieves
        // silent heads-up peeking via CHANNEL_POPUP_SILENT (IMPORTANCE_HIGH, sound=null, vibrate=false).
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isAudible) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setDeleteIntent(dismissIntent)
            .setAutoCancel(false)

        if (contentPendingIntent != null) {
            builder.setContentIntent(contentPendingIntent)
        }
        if (isAudible) {
            builder.addAction(0, "Stop Alarm", stopAlarmIntent)
            builder.addAction(0, "Complete", completeIntent)
            builder.addAction(0, "Snooze 15m", snooze15Intent)
        } else {
            builder.addAction(0, "Complete", completeIntent)
            builder.addAction(0, "Snooze 15m", snooze15Intent)
            builder.addAction(0, "Snooze 1h", snooze1hIntent)
        }

        val notification = builder.build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    companion object {
        const val ACTION_ALARM_FIRED = "com.crispvanelabs.diemleaf.ACTION_ALARM_FIRED"
        const val EXTRA_TRIGGER_ID = "extra_trigger_id"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_URGENT = "extra_is_urgent"
        const val EXTRA_DELIVERY_MODE = "extra_delivery_mode"
        const val EXTRA_OCCURRENCE_EPOCH_MS = "extra_occurrence_epoch_ms"
        const val EXTRA_STOP_ACTIVE_ALARM = "extra_stop_active_alarm"
    }
}
