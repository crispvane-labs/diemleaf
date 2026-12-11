package com.crispvanelabs.diemleaf.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.crispvanelabs.diemleaf.core.database.dao.AlarmTriggerDao
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.AlarmTriggerEntity
import com.crispvanelabs.diemleaf.core.database.entity.AlertRuleEntity
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.entity.RecurrenceExceptionEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemFtsEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemTagCrossRef
import com.crispvanelabs.diemleaf.core.database.entity.SubtaskEntity
import com.crispvanelabs.diemleaf.core.database.entity.TagEntity

@Database(
    entities = [
        CollectionEntity::class,
        ScheduleItemEntity::class,
        ScheduleItemFtsEntity::class,
        SubtaskEntity::class,
        AlertRuleEntity::class,
        RecurrenceExceptionEntity::class,
        AlarmTriggerEntity::class,
        TagEntity::class,
        ScheduleItemTagCrossRef::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class DiemleafDatabase : RoomDatabase() {
    abstract fun collectionDao(): CollectionDao
    abstract fun scheduleItemDao(): ScheduleItemDao
    abstract fun alarmTriggerDao(): AlarmTriggerDao

    companion object {
        const val DATABASE_NAME = "diemleaf_local.db"
    }
}
