package com.crispvanelabs.diemleaf.core.scheduling

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.crispvanelabs.diemleaf.core.model.DeliveryMode

/**
 * Internal-only receiver (android:exported="false") that posts either:
 * - A non-audible heads-up pop-up notification (`DeliveryMode.SILENT_POPUP`), or
 * - A heads-up pop-up notification + auto-triggered audible alarm (`DeliveryMode.AUDIBLE_ALARM`).
 */
class AlarmFiredReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_FIRED) return

        NotificationChannels.ensureCreated(context)
        val triggerId = intent.getLongExtra(EXTRA_TRIGGER_ID, 0L)
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Upcoming event" }
        val isUrgent = intent.getBooleanExtra(EXTRA_IS_URGENT, false)
        val rawMode = intent.getStringExtra(EXTRA_DELIVERY_MODE)
        val deliveryMode = runCatching {
            if (rawMode != null) DeliveryMode.valueOf(rawMode) else DeliveryMode.SILENT_POPUP
        }.getOrDefault(DeliveryMode.SILENT_POPUP)

        val isAudible = deliveryMode == DeliveryMode.AUDIBLE_ALARM ||
            deliveryMode == DeliveryMode.HIGH_PRIORITY_ALERT

        if (isAudible) {
            AudibleAlarmPlayer.start(context)
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val channelId = when {
            isAudible -> NotificationChannels.CHANNEL_EVENTS_AUDIBLE_ALARM
            deliveryMode == DeliveryMode.SILENT_POPUP -> NotificationChannels.CHANNEL_EVENTS_SILENT_POPUP
            isUrgent -> NotificationChannels.CHANNEL_URGENT
            else -> NotificationChannels.CHANNEL_REMINDERS
        }

        val notificationId = triggerId.toInt()
        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Diemleaf")
            .setContentText("Upcoming event or reminder")
            .build()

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
        )
        val snooze15Intent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_SNOOZE_15M,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 2,
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(if (isAudible) "Diemleaf • Audible alarm" else "Diemleaf")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isAudible) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setDeleteIntent(dismissIntent)
            .setAutoCancel(true)

        if (!isAudible) {
            builder.setSilent(true)
        } else {
            builder.addAction(0, "Stop Alarm", dismissIntent)
        }

        val notification = builder
            .addAction(0, "Complete", completeIntent)
            .addAction(0, "Snooze 15m", snooze15Intent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    companion object {
        const val ACTION_ALARM_FIRED = "com.crispvanelabs.diemleaf.ACTION_ALARM_FIRED"
        const val EXTRA_TRIGGER_ID = "extra_trigger_id"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_URGENT = "extra_is_urgent"
        const val EXTRA_DELIVERY_MODE = "extra_delivery_mode"
    }
}
