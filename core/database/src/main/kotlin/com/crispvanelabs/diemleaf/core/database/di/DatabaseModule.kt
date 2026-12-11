package com.crispvanelabs.diemleaf.core.database.di

import android.content.Context
import androidx.room.Room
import com.crispvanelabs.diemleaf.core.database.DiemleafDatabase
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDiemleafDatabase(
        @ApplicationContext context: Context,
    ): DiemleafDatabase = Room.databaseBuilder(
        context,
        DiemleafDatabase::class.java,
        DiemleafDatabase.DATABASE_NAME,
    ).build()

    @Provides
    fun provideCollectionDao(db: DiemleafDatabase): CollectionDao = db.collectionDao()

    @Provides
    fun provideScheduleItemDao(db: DiemleafDatabase): ScheduleItemDao = db.scheduleItemDao()

    @Provides
    fun provideAlarmTriggerDao(db: DiemleafDatabase): AlarmTriggerDao = db.alarmTriggerDao()
}
