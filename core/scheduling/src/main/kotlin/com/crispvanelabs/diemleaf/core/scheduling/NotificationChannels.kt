package com.crispvanelabs.diemleaf.core.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat

object NotificationChannels {
    const val CHANNEL_EVENTS = "diemleaf_events"
    const val CHANNEL_EVENTS_SILENT_POPUP = "diemleaf_events_silent_popup"
    const val CHANNEL_EVENTS_AUDIBLE_ALARM = "diemleaf_events_audible_alarm"
    const val CHANNEL_REMINDERS = "diemleaf_reminders"
    const val CHANNEL_URGENT = "diemleaf_urgent"
    const val CHANNEL_DIGEST = "diemleaf_digest"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAudioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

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
                CHANNEL_EVENTS_SILENT_POPUP,
                "Calendar Pop-Up (Non-Audible)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up pop-up notification at event time with no sound"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_EVENTS_AUDIBLE_ALARM,
                "Calendar Pop-Up + Audible Alarm",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up pop-up notification with audible alarm sound"
                setSound(alarmSoundUri, alarmAudioAttrs)
                enableVibration(true)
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

/**
 * Manages simultaneous audible alarm playback when an event configured with
 * `AUDIBLE_ALARM` fires, stopping cleanly on user Dismiss/Complete/Snooze or after 30s.
 */
object AudibleAlarmPlayer {
    private var activeRingtone: Ringtone? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable { stop() }

    @Synchronized
    fun start(context: Context) {
        stop()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            ringtone.play()
            activeRingtone = ringtone
            mainHandler.postDelayed(autoStopRunnable, 30_000L)
        }
    }

    @Synchronized
    fun stop() {
        mainHandler.removeCallbacks(autoStopRunnable)
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
    }
}
