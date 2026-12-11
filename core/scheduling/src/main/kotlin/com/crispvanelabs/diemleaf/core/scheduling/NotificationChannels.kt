package com.crispvanelabs.diemleaf.core.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat

object NotificationChannels {
    const val CHANNEL_EVENTS = "diemleaf_events"
    const val CHANNEL_REMINDERS = "diemleaf_reminders"
    const val CHANNEL_URGENT = "diemleaf_urgent"
    const val CHANNEL_DIGEST = "diemleaf_digest"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_EVENTS,
                "Calendar Events",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Timed notifications for scheduled calendar events"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_REMINDERS,
                "Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifications for due reminders and time-blocked tasks"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_URGENT,
                "Urgent Alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "High-priority alerts for flagged reminders"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_DIGEST,
                "Daily Agenda Digest",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Optional morning summary of today's events and reminders"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
        manager.createNotificationChannels(channels)
    }
}
