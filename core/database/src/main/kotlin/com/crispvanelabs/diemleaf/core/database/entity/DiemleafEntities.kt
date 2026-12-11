package com.crispvanelabs.diemleaf.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "color_token") val colorToken: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_visible") val isVisible: Boolean = true,
)

@Entity(
    tableName = "schedule_items",
    foreignKeys = [
        ForeignKey(
            entity = CollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collection_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("collection_id"),
        Index("start_epoch_ms"),
        Index("status"),
        Index("kind"),
    ],
)
data class ScheduleItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "collection_id") val collectionId: String,
    val kind: String, // EVENT | REMINDER | TIME_BLOCK
    val title: String,
    val notes: String = "",
    @ColumnInfo(name = "location_text") val locationText: String = "",
    @ColumnInfo(name = "start_epoch_ms") val startEpochMs: Long? = null,
    @ColumnInfo(name = "end_epoch_ms") val endEpochMs: Long? = null,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "is_all_day") val isAllDay: Boolean = false,
    val rrule: String? = null,
    val status: String = "ACTIVE", // ACTIVE | COMPLETED | CANCELLED
    @ColumnInfo(name = "completed_at_ms") val completedAtMs: Long? = null,
    val priority: Int = 0,
    @ColumnInfo(name = "is_flagged") val isFlagged: Boolean = false,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
)

@Fts4(contentEntity = ScheduleItemEntity::class)
@Entity(tableName = "schedule_items_fts")
data class ScheduleItemFtsEntity(
    val title: String,
    val notes: String,
    @ColumnInfo(name = "location_text") val locationText: String,
)

@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id")],
)
data class SubtaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    val title: String,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(
    tableName = "alert_rules",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id")],
)
data class AlertRuleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "offset_minutes") val offsetMinutes: Int,
    @ColumnInfo(name = "delivery_mode") val deliveryMode: String = "NOTIFICATION",
)

@Entity(
    tableName = "recurrence_exceptions",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id"), Index("original_occurrence_epoch_ms")],
)
data class RecurrenceExceptionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "original_occurrence_epoch_ms") val originalOccurrenceEpochMs: Long,
    @ColumnInfo(name = "exception_type") val exceptionType: String, // SKIPPED | COMPLETED | MODIFIED
    @ColumnInfo(name = "modified_start_epoch_ms") val modifiedStartEpochMs: Long? = null,
    @ColumnInfo(name = "modified_end_epoch_ms") val modifiedEndEpochMs: Long? = null,
    @ColumnInfo(name = "modified_title") val modifiedTitle: String? = null,
)

@Entity(
    tableName = "alarm_triggers",
    foreignKeys = [
        ForeignKey(
            entity = ScheduleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id"), Index("fire_at_epoch_ms"), Index("state")],
)
data class AlarmTriggerEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "trigger_id") val triggerId: Long = 0,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "occurrence_epoch_ms") val occurrenceEpochMs: Long,
    @ColumnInfo(name = "fire_at_epoch_ms") val fireAtEpochMs: Long,
    @ColumnInfo(name = "snooze_count") val snoozeCount: Int = 0,
    val state: String = "SCHEDULED", // SCHEDULED | FIRED | SNOOZED | DISMISSED
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
)

@Entity(
    tableName = "schedule_item_tags",
    primaryKeys = ["item_id", "tag_id"],
    foreignKeys = [
        ForeignKey(
            entity = ScheduleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tag_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("tag_id")],
)
data class ScheduleItemTagCrossRef(
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "tag_id") val tagId: String,
)
