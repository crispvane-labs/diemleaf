package com.crispvanelabs.diemleaf.core.model

import java.time.Instant
import java.time.ZoneId

enum class ItemKind {
    EVENT,
    REMINDER,
    TIME_BLOCK,
}

enum class ItemStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED,
}

enum class Priority(val level: Int) {
    NONE(0),
    LOW(1),
    MEDIUM(2),
    HIGH(3),
}

enum class DeliveryMode {
    /** Option 1: Explicitly no alert / no notification */
    NONE,
    /** Standard / legacy notification */
    NOTIFICATION,
    /** Option 2: Pop-up heads-up notification at time (strictly non-audible) */
    SILENT_POPUP,
    /** Option 3: Pop-up heads-up notification + auto-triggered audible alarm sound (max 5m) */
    AUDIBLE_ALARM,
    /** Option 4: Pop-up heads-up notification + audible alarm sound + phone vibration (max 5m) */
    AUDIBLE_VIBRATE_ALARM,
    /** Legacy alias mapped to AUDIBLE_ALARM */
    HIGH_PRIORITY_ALERT,
}

data class AlertRule(
    val id: String,
    val offsetMinutes: Int,
    val deliveryMode: DeliveryMode = DeliveryMode.SILENT_POPUP,
)

data class Subtask(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
)

data class ScheduleItem(
    val id: String,
    val collectionId: String,
    val kind: ItemKind,
    val title: String,
    val notes: String = "",
    val locationText: String = "",
    val startInstant: Instant? = null,
    val endInstant: Instant? = null,
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val isAllDay: Boolean = false,
    val rrule: String? = null,
    val status: ItemStatus = ItemStatus.ACTIVE,
    val completedAt: Instant? = null,
    val priority: Priority = Priority.NONE,
    val isFlagged: Boolean = false,
    val tags: List<String> = emptyList(),
    val alerts: List<AlertRule> = emptyList(),
    val subtasks: List<Subtask> = emptyList(),
) {
    init {
        require(title.isNotBlank()) { "ScheduleItem title must not be blank" }
        if (startInstant != null && endInstant != null) {
            require(!endInstant.isBefore(startInstant)) {
                "endInstant must not precede startInstant"
            }
        }
    }

    /**
     * Converts a floating or point reminder into a calendar-visible time block
     * without duplicating records.
     */
    fun toTimeBlock(start: Instant, end: Instant, zone: ZoneId = zoneId): ScheduleItem {
        require(!end.isBefore(start)) { "end must not precede start" }
        return copy(
            kind = ItemKind.TIME_BLOCK,
            startInstant = start,
            endInstant = end,
            zoneId = zone,
            isAllDay = false,
        )
    }

    fun markCompleted(at: Instant): ScheduleItem = copy(
        status = ItemStatus.COMPLETED,
        completedAt = at,
    )
}
