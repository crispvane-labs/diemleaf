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

/**
 * Internal-only receiver (android:exported="false") that posts a lockscreen-private
 * notification with inline Complete and Snooze actions when an alarm fires.
 */
class AlarmFiredReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ALARM_FIRED) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        NotificationChannels.ensureCreated(context)
        val triggerId = intent.getLongExtra(EXTRA_TRIGGER_ID, 0L)
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Upcoming reminder" }
        val isUrgent = intent.getBooleanExtra(EXTRA_IS_URGENT, false)

        val channelId = if (isUrgent) {
            NotificationChannels.CHANNEL_URGENT
        } else {
            NotificationChannels.CHANNEL_REMINDERS
        }

        val notificationId = triggerId.toInt()
        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Diemleaf")
            .setContentText("Upcoming event or reminder")
            .build()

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
        val snooze60Intent = NotificationActionReceiver.createPendingIntent(
            context = context,
            action = NotificationActionReceiver.ACTION_SNOOZE_1H,
            itemId = itemId,
            triggerId = triggerId,
            notificationId = notificationId,
            requestCode = notificationId * 10 + 3,
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("Diemleaf")
            .setPriority(if (isUrgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .addAction(0, "Complete", completeIntent)
            .addAction(0, "Snooze 15m", snooze15Intent)
            .addAction(0, "Snooze 1h", snooze60Intent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    companion object {
        const val ACTION_ALARM_FIRED = "com.crispvanelabs.diemleaf.ACTION_ALARM_FIRED"
        const val EXTRA_TRIGGER_ID = "extra_trigger_id"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_URGENT = "extra_is_urgent"
    }
}
