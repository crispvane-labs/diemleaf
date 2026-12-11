package com.crispvanelabs.diemleaf

import android.app.Application
import com.crispvanelabs.diemleaf.core.scheduling.NotificationChannels
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DiemleafApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
        RecurrenceHorizonWorker.enqueuePeriodic(this)
    }
}
