package com.crispvanelabs.diemleaf.core.scheduling

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object NotificationChannels {
    /** High-importance heads-up pop-up channel with zero sound & zero vibration */
    const val CHANNEL_POPUP_SILENT = "diemleaf_popup_silent_v2"
    /** High-importance heads-up pop-up channel paired with AudibleAlarmPlayer (max 5m) */
    const val CHANNEL_POPUP_AUDIBLE = "diemleaf_popup_audible_v2"
    /** High-importance heads-up pop-up channel paired with AudibleAlarmPlayer + vibration (max 5m) */
    const val CHANNEL_POPUP_AUDIBLE_VIBRATE = "diemleaf_popup_audible_vibrate_v2"
    const val CHANNEL_DIGEST = "diemleaf_digest"

    // Legacy aliases pointing to the upgraded IMPORTANCE_HIGH channels
    const val CHANNEL_EVENTS = CHANNEL_POPUP_SILENT
    const val CHANNEL_EVENTS_SILENT_POPUP = CHANNEL_POPUP_SILENT
    const val CHANNEL_EVENTS_AUDIBLE_ALARM = CHANNEL_POPUP_AUDIBLE
    const val CHANNEL_REMINDERS = CHANNEL_POPUP_SILENT
    const val CHANNEL_URGENT = CHANNEL_POPUP_AUDIBLE_VIBRATE

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_POPUP_SILENT,
                "Pop-Up Notifications (Non-Audible)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up pop-up notification on screen with no sound or vibration"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_POPUP_AUDIBLE,
                "Pop-Up + Audible Alarm (Max 5 Min)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up pop-up notification with volume-adjustable audible alarm"
                // Channel sound is null because AudibleAlarmPlayer loops STREAM_ALARM up to 5 minutes
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                CHANNEL_POPUP_AUDIBLE_VIBRATE,
                "Pop-Up + Audible Alarm + Vibration (Max 5 Min)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Heads-up pop-up notification with audible alarm and phone vibration"
                setSound(null, null)
                enableVibration(true)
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
 * Manages simultaneous volume-adjustable audible alarm playback (`STREAM_ALARM` / `USAGE_ALARM`)
 * and optional continuous phone vibration, auto-stopping after a maximum of 5 minutes (300,000 ms)
 * or immediately upon user Stop Alarm / Complete / Snooze / Dismiss.
 */
object AudibleAlarmPlayer {
    const val MAX_ALARM_DURATION_MS = 5L * 60L * 1_000L // 5 minutes maximum, then auto stop

    private var activeMediaPlayer: MediaPlayer? = null
    private var activeFallbackRingtone: Ringtone? = null
    private var activeVibrator: Vibrator? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable { stop() }

    private val _isPlayingFlow = MutableStateFlow(false)
    val isPlayingFlow: StateFlow<Boolean> = _isPlayingFlow.asStateFlow()

    @Synchronized
    fun start(context: Context, withVibration: Boolean = false) {
        stop()
        val appCtx = context.applicationContext
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        var audioStarted = false
        if (uri != null) {
            runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(alarmAttrs)
                    setDataSource(appCtx, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                activeMediaPlayer = mp
                audioStarted = true
            }.onFailure {
                runCatching {
                    val ringtone = RingtoneManager.getRingtone(appCtx, uri)
                    if (ringtone != null) {
                        ringtone.audioAttributes = alarmAttrs
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            ringtone.isLooping = true
                        }
                        ringtone.play()
                        activeFallbackRingtone = ringtone
                        audioStarted = true
                    }
                }
            }
        }

        if (withVibration) {
            runCatching {
                val vibrator = resolveVibrator(appCtx)
                if (vibrator != null && vibrator.hasVibrator()) {
                    val waveform = VibrationEffect.createWaveform(longArrayOf(0L, 650L, 450L), 0)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val vibAttrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_ALARM)
                            .build()
                        vibrator.vibrate(waveform, vibAttrs)
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(waveform, alarmAttrs)
                    }
                    activeVibrator = vibrator
                }
            }
        }

        if (audioStarted || activeVibrator != null) {
            _isPlayingFlow.value = true
            mainHandler.postDelayed(autoStopRunnable, MAX_ALARM_DURATION_MS)
        }
    }

    @Synchronized
    fun stop() {
        mainHandler.removeCallbacks(autoStopRunnable)
        runCatching {
            activeMediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        activeMediaPlayer = null
        runCatching { activeFallbackRingtone?.stop() }
        activeFallbackRingtone = null
        runCatching { activeVibrator?.cancel() }
        activeVibrator = null
        _isPlayingFlow.value = false
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
