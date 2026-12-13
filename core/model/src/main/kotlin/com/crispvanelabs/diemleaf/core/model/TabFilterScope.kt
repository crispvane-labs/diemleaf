package com.crispvanelabs.diemleaf.core.model

/**
 * Per-tab filter scope for the nested Filter menu (Today, Pinned, Tags, Unscheduled):
 * - [CALENDAR_ONLY]: Calendar tab — Calendar events only ([ItemKind.EVENT], [ItemKind.TIME_BLOCK])
 * - [REMINDERS_ONLY]: Reminders tab — Reminders only ([ItemKind.REMINDER])
 * - [INTEGRATED_ALL]: Integrated tab — Both Calendar events and Reminders
 */
enum class TabFilterScope {
    CALENDAR_ONLY,
    REMINDERS_ONLY,
    INTEGRATED_ALL;

    fun matches(kind: ItemKind): Boolean = when (this) {
        CALENDAR_ONLY -> kind == ItemKind.EVENT || kind == ItemKind.TIME_BLOCK
        REMINDERS_ONLY -> kind == ItemKind.REMINDER
        INTEGRATED_ALL -> true
    }

    fun matchesUnscheduledTargetKind(targetKind: String): Boolean = when (this) {
        CALENDAR_ONLY -> targetKind.equals("EVENT", ignoreCase = true)
        REMINDERS_ONLY -> !targetKind.equals("EVENT", ignoreCase = true)
        INTEGRATED_ALL -> true
    }
}
