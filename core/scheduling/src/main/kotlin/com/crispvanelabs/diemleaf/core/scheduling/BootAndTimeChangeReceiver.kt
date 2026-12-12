package com.crispvanelabs.diemleaf.core.scheduling

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Re-materializes and reschedules upcoming alarms immediately after device reboot, app update,
 * Daylight Saving Time / timezone travel, system clock change, or exact-alarm permission changes.
 */
class BootAndTimeChangeReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface BootEntryPoint {
        fun immediateAlarmCoordinator(): ImmediateAlarmCoordinator
        fun systemClockMonitor(): SystemClockMonitor
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action in ALLOWED_ACTIONS) {
            val appCtx = context.applicationContext
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val ep = EntryPointAccessors.fromApplication(appCtx, BootEntryPoint::class.java)
                    ep.systemClockMonitor().refreshNow()
                    ep.immediateAlarmCoordinator().rescheduleAllNow()
                } finally {
                    pending.finish()
                }
            }
            RecurrenceHorizonWorker.enqueueImmediate(appCtx)
        }
    }

    companion object {
        private val ALLOWED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
