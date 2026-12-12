package com.crispvanelabs.diemleaf.core.database.mapper

import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemWithDetails
import com.crispvanelabs.diemleaf.core.database.entity.AlertRuleEntity
import com.crispvanelabs.diemleaf.core.database.entity.RecurrenceExceptionEntity
import com.crispvanelabs.diemleaf.core.database.entity.ScheduleItemEntity
import com.crispvanelabs.diemleaf.core.database.entity.SubtaskEntity
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ExceptionType
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.RecurrenceException
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.model.Subtask
import java.time.Instant
import java.time.ZoneId

fun ScheduleItemWithDetails.toDomain(): ScheduleItem = ScheduleItem(
    id = item.id,
    collectionId = item.collectionId,
    kind = runCatching { ItemKind.valueOf(item.kind) }.getOrDefault(ItemKind.REMINDER),
    title = item.title,
    notes = item.notes,
    locationText = item.locationText,
    startInstant = item.startEpochMs?.let(Instant::ofEpochMilli),
    endInstant = item.endEpochMs?.let(Instant::ofEpochMilli),
    zoneId = runCatching { ZoneId.of(item.zoneId) }.getOrElse { ZoneId.systemDefault() },
    isAllDay = item.isAllDay,
    rrule = item.rrule,
    status = runCatching { ItemStatus.valueOf(item.status) }.getOrDefault(ItemStatus.ACTIVE),
    completedAt = item.completedAtMs?.let(Instant::ofEpochMilli),
    priority = Priority.entries.firstOrNull { it.level == item.priority } ?: Priority.NONE,
    isFlagged = item.isFlagged,
    tags = tags.map { it.name }.sorted(),
    alerts = alerts.map { it.toDomain() },
    subtasks = subtasks.sortedBy { it.sortOrder }.map { it.toDomain() },
)

fun AlertRuleEntity.toDomain(): AlertRule = AlertRule(
    id = id,
    offsetMinutes = offsetMinutes,
    deliveryMode = runCatching { DeliveryMode.valueOf(deliveryMode) }.getOrDefault(DeliveryMode.NOTIFICATION),
)

fun SubtaskEntity.toDomain(): Subtask = Subtask(
    id = id,
    title = title,
    isCompleted = isCompleted,
    sortOrder = sortOrder,
)

fun RecurrenceExceptionEntity.toDomain(): RecurrenceException = RecurrenceException(
    id = id,
    itemId = itemId,
    originalOccurrenceInstant = Instant.ofEpochMilli(originalOccurrenceEpochMs),
    type = runCatching { ExceptionType.valueOf(exceptionType) }.getOrDefault(ExceptionType.SKIPPED),
    modifiedStartInstant = modifiedStartEpochMs?.let(Instant::ofEpochMilli),
    modifiedEndInstant = modifiedEndEpochMs?.let(Instant::ofEpochMilli),
    modifiedTitle = modifiedTitle,
)

fun ScheduleItem.toEntity(
    createdAtMs: Long,
    updatedAtMs: Long,
): ScheduleItemEntity = ScheduleItemEntity(
    id = id,
    collectionId = collectionId,
    kind = kind.name,
    title = title,
    notes = notes,
    locationText = locationText,
    startEpochMs = startInstant?.toEpochMilli(),
    endEpochMs = endInstant?.toEpochMilli(),
    zoneId = zoneId.id,
    isAllDay = isAllDay,
    rrule = rrule,
    status = status.name,
    completedAtMs = completedAt?.toEpochMilli(),
    priority = priority.level,
    isFlagged = isFlagged,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
)

fun ScheduleItem.toSubtaskEntities(): List<SubtaskEntity> = subtasks.map { subtask ->
    SubtaskEntity(
        id = subtask.id,
        itemId = id,
        title = subtask.title,
        isCompleted = subtask.isCompleted,
        sortOrder = subtask.sortOrder,
    )
}

fun ScheduleItem.toAlertEntities(): List<AlertRuleEntity> = alerts.map { alert ->
    AlertRuleEntity(
        id = alert.id,
        itemId = id,
        offsetMinutes = alert.offsetMinutes,
        deliveryMode = alert.deliveryMode.name,
    )
}
