package com.crispvanelabs.diemleaf.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import com.crispvanelabs.diemleaf.core.database.entity.AlarmTriggerEntity
import com.crispvanelabs.diemleaf.core.database.entity.AlertRuleEntity
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.entity.RecurrenceExceptionEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemTagCrossRef
import com.crispvanelabs.diemleaf.core.database.entity.SubtaskEntity
import com.crispvanelabs.diemleaf.core.database.entity.TagEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class ScheduleItemWithDetails(
    @Embedded val item: ScheduleItemEntity,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val subtasks: List<SubtaskEntity>,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val alerts: List<AlertRuleEntity>,
    @Relation(parentColumn = "id", entityColumn = "item_id")
    val exceptions: List<RecurrenceExceptionEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ScheduleItemTagCrossRef::class,
            parentColumn = "item_id",
            entityColumn = "tag_id",
        ),
    )
    val tags: List<TagEntity> = emptyList(),
)

data class TagSummaryRow(
    val name: String,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    @ColumnInfo(name = "latest_updated_at_ms") val latestUpdatedAtMs: Long,
)

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY sort_order ASC, name ASC")
    fun observeAll(): Flow<List<CollectionEntity>>

    @Upsert
    suspend fun upsert(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDefaultsIfAbsent(collections: List<CollectionEntity>)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ScheduleItemDao {

    @Transaction
    @Query(
        """
        SELECT * FROM schedule_items
        WHERE status != 'CANCELLED'
          AND (
            rrule IS NOT NULL
            OR (start_epoch_ms IS NOT NULL AND start_epoch_ms <= :windowEndMs AND COALESCE(end_epoch_ms, start_epoch_ms) >= :windowStartMs)
          )
        ORDER BY start_epoch_ms ASC
        """
    )
    fun observeItemsForWindow(
        windowStartMs: Long,
        windowEndMs: Long,
    ): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM schedule_items
        WHERE kind IN ('REMINDER', 'TIME_BLOCK')
          AND status = 'ACTIVE'
        ORDER BY is_flagged DESC, priority DESC, start_epoch_ms ASC
        """
    )
    fun observeActiveReminders(): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM schedule_items
        WHERE kind = 'REMINDER'
          AND start_epoch_ms IS NULL
          AND status = 'ACTIVE'
        ORDER BY priority DESC, created_at_ms DESC
        """
    )
    fun observeFloatingInboxReminders(): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT schedule_items.* FROM schedule_items
        JOIN schedule_items_fts ON schedule_items.rowid = schedule_items_fts.rowid
        WHERE schedule_items_fts MATCH :ftsQuery
          AND schedule_items.status != 'CANCELLED'
        ORDER BY schedule_items.updated_at_ms DESC
        LIMIT 100
        """
    )
    fun searchItems(ftsQuery: String): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM schedule_items
        WHERE status != 'CANCELLED'
          AND (start_epoch_ms IS NOT NULL OR rrule IS NOT NULL)
        ORDER BY start_epoch_ms ASC, updated_at_ms DESC
        """
    )
    fun observeAllScheduledItems(): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query(
        """
        SELECT * FROM schedule_items
        WHERE is_flagged = 1
          AND status != 'CANCELLED'
        ORDER BY CASE WHEN start_epoch_ms IS NULL THEN 1 ELSE 0 END ASC,
                 start_epoch_ms ASC,
                 updated_at_ms DESC
        """
    )
    fun observePinnedItems(): Flow<List<ScheduleItemWithDetails>>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE status != 'CANCELLED'")
    suspend fun getAllNonCancelledSnapshot(): List<ScheduleItemWithDetails>

    @Transaction
    @Query("SELECT * FROM schedule_items WHERE id = :id")
    suspend fun getById(id: String): ScheduleItemWithDetails?

    @Upsert
    suspend fun upsertItem(item: ScheduleItemEntity)

    @Upsert
    suspend fun upsertSubtasks(subtasks: List<SubtaskEntity>)

    @Upsert
    suspend fun upsertAlerts(alerts: List<AlertRuleEntity>)

    @Upsert
    suspend fun upsertException(exception: RecurrenceExceptionEntity)

    @Query(
        """
        SELECT DISTINCT t.name
        FROM tags t
        INNER JOIN schedule_item_tags ref ON t.id = ref.tag_id
        INNER JOIN schedule_items s ON ref.item_id = s.id
        WHERE s.status != 'CANCELLED'
        ORDER BY t.name ASC
        """
    )
    fun observeAllTagNames(): Flow<List<String>>

    @Query(
        """
        SELECT t.name AS name,
               COUNT(s.id) AS item_count,
               COALESCE(MAX(s.updated_at_ms), 0) AS latest_updated_at_ms
        FROM tags t
        INNER JOIN schedule_item_tags ref ON t.id = ref.tag_id
        INNER JOIN schedule_items s ON ref.item_id = s.id
        WHERE s.status != 'CANCELLED'
        GROUP BY t.name
        ORDER BY t.name ASC
        """
    )
    fun observeAllTagSummaries(): Flow<List<TagSummaryRow>>

    @Query(
        """
        SELECT t.name AS name,
               COUNT(s.id) AS item_count,
               COALESCE(MAX(s.updated_at_ms), 0) AS latest_updated_at_ms
        FROM tags t
        INNER JOIN schedule_item_tags ref ON t.id = ref.tag_id
        INNER JOIN schedule_items s ON ref.item_id = s.id
        WHERE s.status != 'CANCELLED' AND s.kind IN ('EVENT', 'TIME_BLOCK')
        GROUP BY t.name
        ORDER BY t.name ASC
        """
    )
    fun observeCalendarTagSummaries(): Flow<List<TagSummaryRow>>

    @Query(
        """
        SELECT t.name AS name,
               COUNT(s.id) AS item_count,
               COALESCE(MAX(s.updated_at_ms), 0) AS latest_updated_at_ms
        FROM tags t
        INNER JOIN schedule_item_tags ref ON t.id = ref.tag_id
        INNER JOIN schedule_items s ON ref.item_id = s.id
        WHERE s.status != 'CANCELLED' AND s.kind = 'REMINDER'
        GROUP BY t.name
        ORDER BY t.name ASC
        """
    )
    fun observeReminderTagSummaries(): Flow<List<TagSummaryRow>>

    @Upsert
    suspend fun upsertTags(tags: List<TagEntity>)

    @Upsert
    suspend fun upsertTagRefs(refs: List<ScheduleItemTagCrossRef>)

    @Query("DELETE FROM schedule_item_tags WHERE item_id = :itemId")
    suspend fun deleteTagRefsForItem(itemId: String)

    @Query("DELETE FROM tags WHERE id NOT IN (SELECT DISTINCT tag_id FROM schedule_item_tags)")
    suspend fun pruneOrphanedTags()

    @Query("DELETE FROM subtasks WHERE item_id = :itemId")
    suspend fun deleteSubtasksForItem(itemId: String)

    @Query("DELETE FROM alert_rules WHERE item_id = :itemId")
    suspend fun deleteAlertsForItem(itemId: String)

    @Transaction
    suspend fun upsertItemWithDetails(
        item: ScheduleItemEntity,
        subtasks: List<SubtaskEntity>,
        alerts: List<AlertRuleEntity>,
        tags: List<String> = emptyList(),
    ) {
        upsertItem(item)
        deleteSubtasksForItem(item.id)
        if (subtasks.isNotEmpty()) upsertSubtasks(subtasks)
        deleteAlertsForItem(item.id)
        if (alerts.isNotEmpty()) upsertAlerts(alerts)
        deleteTagRefsForItem(item.id)
        val cleanTags = tags
            .map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
        if (cleanTags.isNotEmpty()) {
            upsertTags(cleanTags.map { TagEntity(id = it, name = it) })
            upsertTagRefs(cleanTags.map { ScheduleItemTagCrossRef(itemId = item.id, tagId = it) })
        }
        pruneOrphanedTags()
    }

    @Query(
        """
        UPDATE schedule_items
        SET status = 'COMPLETED', completed_at_ms = :completedAtMs, updated_at_ms = :completedAtMs
        WHERE id = :id
        """
    )
    suspend fun markCompleted(id: String, completedAtMs: Long)

    @Query(
        """
        UPDATE schedule_items
        SET status = 'ACTIVE', completed_at_ms = NULL, updated_at_ms = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun markActive(id: String, updatedAtMs: Long)

    @Query(
        """
        UPDATE schedule_items
        SET status = 'ACTIVE', completed_at_ms = NULL, updated_at_ms = :updatedAtMs
        WHERE rrule IS NOT NULL
          AND TRIM(rrule) != ''
          AND status = 'COMPLETED'
        """
    )
    suspend fun repairCompletedRecurringItems(updatedAtMs: Long): Int

    @Query(
        """
        DELETE FROM recurrence_exceptions
        WHERE item_id = :itemId
          AND original_occurrence_epoch_ms = :originalOccurrenceEpochMs
          AND exception_type = 'COMPLETED'
        """
    )
    suspend fun deleteCompletedException(itemId: String, originalOccurrenceEpochMs: Long)

    @Query(
        """
        UPDATE schedule_items
        SET updated_at_ms = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun touchUpdatedAt(id: String, updatedAtMs: Long)

    /**
     * Completes or reopens a non-recurring item, or records/removes a COMPLETED exception
     * for a single occurrence of a recurring series. Never marks a recurring parent row
     * as COMPLETED so future occurrences remain active, uncrossed, and scheduled.
     */
    @Transaction
    suspend fun setItemOrOccurrenceCompleted(
        id: String,
        completed: Boolean,
        atMs: Long,
        occurrenceEpochMs: Long? = null,
    ) {
        val details = getById(id) ?: return
        val rrule = details.item.rrule
        if (!rrule.isNullOrBlank()) {
            if (details.item.status == "COMPLETED") {
                markActive(id, atMs)
            }
            val resolvedOccurrenceMs = occurrenceEpochMs ?: run {
                val domain = details.toDomain().copy(
                    status = ItemStatus.ACTIVE,
                    completedAt = null,
                )
                val exceptions = details.exceptions.map { it.toDomain() }
                RecurrenceExpander.nextUncompletedOccurrence(
                    item = domain,
                    referenceInstant = Instant.ofEpochMilli(atMs),
                    exceptions = exceptions,
                )?.originalStartInstant?.toEpochMilli()
            }
            if (resolvedOccurrenceMs != null) {
                if (completed) {
                    upsertException(
                        RecurrenceExceptionEntity(
                            id = "$id-completed-$resolvedOccurrenceMs",
                            itemId = id,
                            originalOccurrenceEpochMs = resolvedOccurrenceMs,
                            exceptionType = "COMPLETED",
                        ),
                    )
                } else {
                    deleteCompletedException(id, resolvedOccurrenceMs)
                }
            }
            touchUpdatedAt(id, atMs)
        } else {
            if (completed) {
                markCompleted(id, atMs)
            } else {
                markActive(id, atMs)
            }
        }
    }

    /**
     * Completes a non-recurring item, or records a COMPLETED exception for one
     * occurrence of a recurring series so later occurrences keep firing.
     */
    @Transaction
    suspend fun completeItemOrOccurrence(
        id: String,
        completedAtMs: Long,
        occurrenceEpochMs: Long? = null,
    ) {
        setItemOrOccurrenceCompleted(
            id = id,
            completed = true,
            atMs = completedAtMs,
            occurrenceEpochMs = occurrenceEpochMs,
        )
    }

    @Query(
        """
        UPDATE schedule_items
        SET is_flagged = :isPinned, updated_at_ms = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun setPinned(id: String, isPinned: Boolean, updatedAtMs: Long)

    @Query(
        """
        UPDATE schedule_items
        SET kind = 'TIME_BLOCK', start_epoch_ms = :startEpochMs, end_epoch_ms = :endEpochMs,
            zone_id = :zoneId, is_all_day = 0, updated_at_ms = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun convertToTimeBlock(
        id: String,
        startEpochMs: Long,
        endEpochMs: Long,
        zoneId: String,
        updatedAtMs: Long,
    )

    @Query("DELETE FROM schedule_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AlarmTriggerDao {
    @Query(
        """
        SELECT * FROM alarm_triggers
        WHERE state = 'SCHEDULED' AND fire_at_epoch_ms >= :fromEpochMs
        ORDER BY fire_at_epoch_ms ASC
        LIMIT :limit
        """
    )
    suspend fun getUpcomingScheduled(fromEpochMs: Long, limit: Int = 32): List<AlarmTriggerEntity>

    @Query("SELECT * FROM alarm_triggers WHERE state = 'SCHEDULED'")
    suspend fun getAllScheduled(): List<AlarmTriggerEntity>

    @Query("SELECT * FROM alarm_triggers WHERE item_id = :itemId AND state = 'SCHEDULED'")
    suspend fun getScheduledForItem(itemId: String): List<AlarmTriggerEntity>

    @Query("SELECT * FROM alarm_triggers WHERE trigger_id = :triggerId LIMIT 1")
    suspend fun getById(triggerId: Long): AlarmTriggerEntity?

    @Query("SELECT * FROM alarm_triggers WHERE state != 'SCHEDULED' AND fire_at_epoch_ms >= :sinceEpochMs")
    suspend fun getHandledSince(sinceEpochMs: Long): List<AlarmTriggerEntity>

    @Upsert
    suspend fun upsertAll(triggers: List<AlarmTriggerEntity>)

    @Query("UPDATE alarm_triggers SET state = :state WHERE trigger_id = :triggerId")
    suspend fun updateState(triggerId: Long, state: String)

    @Query("DELETE FROM alarm_triggers WHERE item_id = :itemId AND state = 'SCHEDULED'")
    suspend fun clearScheduledForItem(itemId: String)

    @Query("DELETE FROM alarm_triggers WHERE state = 'SCHEDULED'")
    suspend fun clearAllScheduled()
}
