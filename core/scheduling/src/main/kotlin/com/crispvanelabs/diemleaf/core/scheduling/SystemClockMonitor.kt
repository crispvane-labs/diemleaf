package com.crispvanelabs.diemleaf.core.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class SystemClockSnapshot(
    val zoneId: ZoneId,
    val today: LocalDate,
    val now: Instant,
    val isDaylightSavingsActive: Boolean,
    val utcOffsetLabel: String,
)

/**
 * Live system clock, region/timezone, and Daylight Saving Time (DST) monitor.
 *
 * Automatically listens to Android OS `ACTION_TIMEZONE_CHANGED`, `ACTION_TIME_CHANGED`, and
 * `ACTION_DATE_CHANGED` broadcasts so every screen and alarm recalculates immediately when
 * crossing DST boundaries, midnight, or traveling across timezones.
 */
@Singleton
class SystemClockMonitor @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    private val _clockState = MutableStateFlow(captureNow())
    val clockState: StateFlow<SystemClockSnapshot> = _clockState.asStateFlow()

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                refreshNow()
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    fun refreshNow(): SystemClockSnapshot {
        val snap = captureNow()
        _clockState.value = snap
        return snap
    }

    companion object {
        fun captureNow(): SystemClockSnapshot {
            val zone = ZoneId.systemDefault()
            val now = Instant.now()
            val rules = zone.rules
            val isDst = rules.isDaylightSavings(now)
            val rawOffset = rules.getOffset(now).id
            val offsetLabel = if (rawOffset == "Z") "+00:00" else rawOffset
            return SystemClockSnapshot(
                zoneId = zone,
                today = LocalDate.now(zone),
                now = now,
                isDaylightSavingsActive = isDst,
                utcOffsetLabel = "UTC$offsetLabel",
            )
        }

        /**
         * Formats an IANA [zoneId] at a specific [instant] with its exact DST-adjusted UTC offset
         * and Daylight Saving Time / Standard Time status for that date & time.
         */
        fun describeZoneAt(zoneId: ZoneId, instant: Instant): String {
            val rules = zoneId.rules
            val rawOffset = rules.getOffset(instant).id
            val offsetStr = if (rawOffset == "Z") "+00:00" else rawOffset
            return if (rules.isFixedOffset) {
                "${zoneId.id} (UTC$offsetStr)"
            } else {
                val dstTag = if (rules.isDaylightSavings(instant)) {
                    "Daylight Saving Time"
                } else {
                    "Standard Time"
                }
                "${zoneId.id} (UTC$offsetStr • $dstTag)"
            }
        }
    }
}
