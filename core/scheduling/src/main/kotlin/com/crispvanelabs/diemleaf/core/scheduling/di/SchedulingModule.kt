package com.crispvanelabs.diemleaf.core.scheduling.di

import com.crispvanelabs.diemleaf.core.scheduling.AlarmScheduler
import com.crispvanelabs.diemleaf.core.scheduling.AndroidAlarmScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SchedulingModule {

    @Binds
    @Singleton
    abstract fun bindAlarmScheduler(impl: AndroidAlarmScheduler): AlarmScheduler
}
