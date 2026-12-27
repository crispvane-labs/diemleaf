package com.crispvanelabs.diemleaf.core.interop.markdown

import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledDraftNote
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.model.Subtask
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Pure-Kotlin Markdown (+ YAML frontmatter) codec for single-file-per-item persistence.
 *
 * Folder mapping (strictly one instance per folder, one file per item, zero Integrated folder):
 * - Calendar_Diemleaf/    -> ItemKind.EVENT and ItemKind.TIME_BLOCK
 * - Reminders_Diemleaf/   -> ItemKind.REMINDER
 * - Unscheduled_Diemleaf/ -> Unscheduled Quick-Add notes (one .md file per unscheduled note)
 * - Settings_Diemleaf/settings.md -> App settings (theme_mode, etc.)
 */
object MarkdownItemCodec {

    const val FOLDER_CALENDAR = "Calendar_Diemleaf"
    const val FOLDER_REMINDERS = "Reminders_Diemleaf"
    const val FOLDER_UNSCHEDULED = "Unscheduled_Diemleaf"
    const val FOLDER_SETTINGS = "Settings_Diemleaf"

    // Legacy folder names migrated automatically into *_Diemleaf if encountered
    const val LEGACY_FOLDER_CALENDAR = "Calendar"
    const val LEGACY_FOLDER_REMINDERS = "Reminders"
    const val LEGACY_FOLDER_SETTINGS = "Settings"

    const val SETTINGS_FILENAME = "settings.md"
    const val LEGACY_UNSCHEDULED_FILENAME = "unscheduled.md"

    private val NON_SLUG_REGEX = Regex("""[^a-z0-9]+""")
    private val SAFE_ID_REGEX = Regex("""[A-Za-z0-9_-]{1,128}""")
    private val SUBTASK_REGEX = Regex("""^-\s+\[([ xX])\]\s+(.+)$""")
    private val UNSCHEDULED_LINE_REGEX = Regex("""^-\s+\[id:([a-zA-Z0-9_-]+)\|ts:(\d+)\]\s+(.+)$""")

    fun targetFolderFor(kind: ItemKind): String = when (kind) {
        ItemKind.EVENT, ItemKind.TIME_BLOCK -> FOLDER_CALENDAR
        ItemKind.REMINDER -> FOLDER_REMINDERS
    }

    /**
     * Generates a deterministic, human-readable, collision-free Markdown filename
     * for a single item: `<slug>-<shortId>.md`.
     */
    fun fileNameFor(item: ScheduleItem): String {
        val slug = item.title.lowercase()
            .replace(NON_SLUG_REGEX, "-")
            .trim('-')
            .take(36)
            .ifBlank { "item" }
        val shortId = safeShortId(item.id)
        return "$slug-$shortId.md"
    }

    fun unscheduledFileNameFor(note: UnscheduledDraftNote): String {
        val slug = note.text.lowercase()
            .replace(NON_SLUG_REGEX, "-")
            .trim('-')
            .take(36)
            .ifBlank { "unscheduled" }
        val cleanId = safeShortId(note.id, length = 10)
        return "$slug-$cleanId.md"
    }

    private fun safeShortId(id: String, length: Int = 8): String {
        val normalized = if (SAFE_ID_REGEX.matches(id)) id else {
            UUID.nameUUIDFromBytes(id.toByteArray(Charsets.UTF_8)).toString()
        }
        return normalized.replace("-", "").take(length).ifBlank { "00000000".take(length) }
    }

    fun serializeSingleUnscheduledNote(note: UnscheduledDraftNote): String = buildString {
        appendLine("---")
        appendLine("id: ${note.id}")
        appendLine("kind: UNSCHEDULED")
        appendLine("target_kind: ${if (note.targetKind.equals("EVENT", ignoreCase = true)) "EVENT" else "REMINDER"}")
        appendLine("text: ${escapeYaml(note.text)}")
        appendLine("created_at: ${Instant.ofEpochMilli(note.createdAtMs)}")
        appendLine("---")
        appendLine()
        appendLine("# ${note.text}")
    }

    fun parseSingleUnscheduledNote(
        markdown: String,
        fallbackFileName: String,
        fallbackModifiedMs: Long,
    ): UnscheduledDraftNote? {
        val (frontmatter, body) = splitFrontmatter(markdown)
        val headingText = body.lines().firstOrNull { it.trimStart().startsWith("# ") }
            ?.trimStart()
            ?.removePrefix("# ")
            ?.trim()
        val bodyPlain = body.trim().takeIf { it.isNotBlank() }
        val text = frontmatter["text"]?.takeIf { it.isNotBlank() }
            ?: headingText?.takeIf { it.isNotBlank() }
            ?: bodyPlain
            ?: fallbackFileName.removeSuffix(".md").replace('-', ' ').trim()
        if (text.isBlank()) return null

        val id = frontmatter["id"]?.takeIf { it.isNotBlank() }
            ?: UUID.nameUUIDFromBytes("$FOLDER_UNSCHEDULED/$fallbackFileName".toByteArray())
                .toString()
                .replace("-", "")
                .take(10)
        val createdAtMs = frontmatter["created_at"]
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: fallbackModifiedMs

        val targetKind = frontmatter["target_kind"]
            ?.trim()
            ?.uppercase()
            ?.takeIf { it == "EVENT" || it == "REMINDER" }
            ?: "REMINDER"

        return UnscheduledDraftNote(
            id = id,
            text = text,
            createdAtMs = createdAtMs,
            targetKind = targetKind,
        )
    }

    fun serializeItem(item: ScheduleItem, updatedAtMs: Long): String = buildString {
        appendLine("---")
        appendLine("id: ${item.id}")
        appendLine("kind: ${item.kind.name}")
        appendLine("title: ${escapeYaml(item.title)}")
        appendLine("collection: ${item.collectionId}")
        item.startInstant?.let { appendLine("start: $it") }
        item.endInstant?.let { appendLine("end: $it") }
        appendLine("zone: ${item.zoneId.id}")
        appendLine("all_day: ${item.isAllDay}")
        item.rrule?.takeIf { it.isNotBlank() }?.let { appendLine("rrule: $it") }
        appendLine("status: ${item.status.name}")
        item.completedAt?.let { appendLine("completed_at: $it") }
        appendLine("priority: ${item.priority.name}")
        appendLine("pinned: ${item.isFlagged}")
        if (item.tags.isNotEmpty()) {
            val clean = item.tags.map { it.trim().removePrefix("#").lowercase() }.filter { it.isNotBlank() }
            if (clean.isNotEmpty()) {
                appendLine("tags: [${clean.joinToString(", ")}]")
            }
        }
        if (item.locationText.isNotBlank()) {
            appendLine("location: ${escapeYaml(item.locationText)}")
        }
        val activeAlerts = item.alerts.filter { it.deliveryMode != DeliveryMode.NONE }
        if (activeAlerts.isNotEmpty()) {
            val offsets = activeAlerts.joinToString(", ") { it.offsetMinutes.toString() }
            appendLine("alerts: [$offsets]")
            appendLine("alert_mode: ${activeAlerts.first().deliveryMode.name}")
        } else {
            appendLine("alert_mode: ${DeliveryMode.NONE.name}")
        }
        appendLine("updated_at: ${Instant.ofEpochMilli(updatedAtMs)}")
        appendLine("---")
        appendLine()
        appendLine("# ${item.title}")
        if (item.notes.isNotBlank()) {
            appendLine()
            appendLine(item.notes.trim())
        }
        if (item.subtasks.isNotEmpty()) {
            appendLine()
            item.subtasks.sortedBy { it.sortOrder }.forEach { sub ->
                val mark = if (sub.isCompleted) "x" else " "
                appendLine("- [$mark] ${sub.title}")
            }
        }
    }

    data class ParsedMarkdownItem(
        val item: ScheduleItem,
        val updatedAtMs: Long,
    )

    fun parseItem(
        markdown: String,
        folderName: String,
        fallbackFileName: String,
        fallbackModifiedMs: Long,
    ): ParsedMarkdownItem? {
        val (frontmatter, body) = splitFrontmatter(markdown)
        val lines = body.lines()

        val headingTitle = lines.firstOrNull { it.trimStart().startsWith("# ") }
            ?.trimStart()
            ?.removePrefix("# ")
            ?.trim()
        val fileFallbackTitle = fallbackFileName.removeSuffix(".md").replace('-', ' ').trim()

        val title = frontmatter["title"]?.takeIf { it.isNotBlank() }
            ?: headingTitle?.takeIf { it.isNotBlank() }
            ?: fileFallbackTitle.ifBlank { return null }

        val id = frontmatter["id"]?.takeIf { it.isNotBlank() }
            ?: UUID.nameUUIDFromBytes("$folderName/$fallbackFileName".toByteArray()).toString()

        val isCalendarFolder = folderName.equals(FOLDER_CALENDAR, ignoreCase = true) ||
            folderName.equals(LEGACY_FOLDER_CALENDAR, ignoreCase = true)
        val defaultKind = if (isCalendarFolder) ItemKind.EVENT else ItemKind.REMINDER

        val kind = frontmatter["kind"]
            ?.let { runCatching { ItemKind.valueOf(it.uppercase()) }.getOrNull() }
            ?: defaultKind

        val collectionId = frontmatter["collection"]?.takeIf { it.isNotBlank() }
            ?: if (kind == ItemKind.EVENT) "personal" else "inbox"

        val startInstant = frontmatter["start"]?.let { runCatching { Instant.parse(it) }.getOrNull() }
        val endInstant = frontmatter["end"]
            ?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?.takeIf { end -> startInstant == null || !end.isBefore(startInstant) }

        val zoneId = frontmatter["zone"]
            ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: ZoneId.systemDefault()

        val isAllDay = frontmatter["all_day"]?.equals("true", ignoreCase = true) ?: false
        val rrule = frontmatter["rrule"]?.takeIf { it.isNotBlank() }
        val rawStatus = frontmatter["status"]
            ?.let { runCatching { ItemStatus.valueOf(it.uppercase()) }.getOrNull() }
            ?: ItemStatus.ACTIVE
        // Recurring series stay ACTIVE at the parent level; per-day completion is tracked per occurrence.
        val status = if (!rrule.isNullOrBlank() && rawStatus == ItemStatus.COMPLETED) {
            ItemStatus.ACTIVE
        } else {
            rawStatus
        }
        val completedAt = if (status == ItemStatus.COMPLETED) {
            frontmatter["completed_at"]?.let { runCatching { Instant.parse(it) }.getOrNull() }
        } else {
            null
        }
        val priority = frontmatter["priority"]
            ?.let { runCatching { Priority.valueOf(it.uppercase()) }.getOrNull() }
            ?: Priority.NONE
        val isPinned = frontmatter["pinned"]?.equals("true", ignoreCase = true) ?: false
        val location = frontmatter["location"].orEmpty()
        val tags = frontmatter["tags"]
            ?.removePrefix("[")
            ?.removeSuffix("]")
            ?.split(",")
            ?.map { it.trim().removePrefix("#").lowercase() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?: emptyList()

        val parsedDeliveryMode = frontmatter["alert_mode"]
            ?.let { runCatching { DeliveryMode.valueOf(it.uppercase()) }.getOrNull() }

        val alerts = if (parsedDeliveryMode == DeliveryMode.NONE) {
            emptyList()
        } else {
            val mode = parsedDeliveryMode ?: DeliveryMode.SILENT_POPUP
            val offsets = frontmatter["alerts"]
                ?.removePrefix("[")
                ?.removeSuffix("]")
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
            when {
                !offsets.isNullOrEmpty() -> offsets.mapIndexed { idx, offset ->
                    AlertRule(
                        id = "$id-alert-$idx",
                        offsetMinutes = offset,
                        deliveryMode = mode,
                    )
                }
                parsedDeliveryMode != null -> listOf(
                    AlertRule(
                        id = "$id-alert-0",
                        offsetMinutes = 0,
                        deliveryMode = mode,
                    )
                )
                else -> emptyList()
            }
        }

        val updatedAtMs = frontmatter["updated_at"]
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: fallbackModifiedMs

        val subtasks = mutableListOf<Subtask>()
        val noteLines = mutableListOf<String>()
        var skippedHeading = false
        for (line in lines) {
            val trimmed = line.trim()
            if (!skippedHeading && trimmed.startsWith("# ")) {
                skippedHeading = true
                continue
            }
            val subMatch = SUBTASK_REGEX.matchEntire(trimmed)
            if (subMatch != null) {
                val done = subMatch.groupValues[1].equals("x", ignoreCase = true)
                val subTitle = subMatch.groupValues[2].trim()
                if (subTitle.isNotBlank()) {
                    subtasks.add(
                        Subtask(
                            id = "$id-sub-${subtasks.size}",
                            title = subTitle,
                            isCompleted = done,
                            sortOrder = subtasks.size,
                        )
                    )
                }
            } else {
                noteLines.add(line)
            }
        }
        val notes = noteLines.joinToString("\n").trim()

        val item = ScheduleItem(
            id = id,
            collectionId = collectionId,
            kind = kind,
            title = title,
            notes = notes,
            locationText = location,
            startInstant = startInstant,
            endInstant = endInstant,
            zoneId = zoneId,
            isAllDay = isAllDay,
            rrule = rrule,
            status = status,
            completedAt = completedAt,
            priority = priority,
            isFlagged = isPinned,
            tags = tags,
            alerts = alerts,
            subtasks = subtasks,
        )
        return ParsedMarkdownItem(item = item, updatedAtMs = updatedAtMs)
    }

    fun serializeSettings(themeMode: ThemeMode, updatedAtMs: Long): String = buildString {
        appendLine("---")
        appendLine("theme_mode: ${themeMode.name}")
        appendLine("updated_at: ${Instant.ofEpochMilli(updatedAtMs)}")
        appendLine("---")
        appendLine()
        appendLine("# Diemleaf Settings")
        appendLine()
        appendLine("Edit `theme_mode` above (`LIGHT`, `DARK`, or `SYSTEM`) to sync appearance across devices.")
    }

    data class ParsedSettings(
        val themeMode: ThemeMode,
        val updatedAtMs: Long,
    )

    fun parseSettings(markdown: String, fallbackModifiedMs: Long): ParsedSettings? {
        val (frontmatter, _) = splitFrontmatter(markdown)
        val rawTheme = frontmatter["theme_mode"] ?: return null
        val mode = runCatching { ThemeMode.valueOf(rawTheme.uppercase()) }.getOrNull() ?: return null
        val updatedAtMs = frontmatter["updated_at"]
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: fallbackModifiedMs
        return ParsedSettings(themeMode = mode, updatedAtMs = updatedAtMs)
    }

    data class ParsedLegacyUnscheduledNotes(
        val notes: List<UnscheduledDraftNote>,
        val updatedAtMs: Long,
    )

    fun parseLegacyUnscheduledNotes(markdown: String, fallbackModifiedMs: Long): ParsedLegacyUnscheduledNotes? {
        val (frontmatter, body) = splitFrontmatter(markdown)
        val updatedAtMs = frontmatter["updated_at"]
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: fallbackModifiedMs
        val notes = body.lines().mapNotNull { line ->
            val match = UNSCHEDULED_LINE_REGEX.matchEntire(line.trim()) ?: return@mapNotNull null
            val id = match.groupValues[1]
            val ts = match.groupValues[2].toLongOrNull() ?: updatedAtMs
            val text = match.groupValues[3].trim()
            if (text.isEmpty()) null else UnscheduledDraftNote(id = id, text = text, createdAtMs = ts)
        }
        return ParsedLegacyUnscheduledNotes(notes = notes, updatedAtMs = updatedAtMs)
    }

    private fun splitFrontmatter(raw: String): Pair<Map<String, String>, String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        if (!normalized.startsWith("---\n")) {
            return emptyMap<String, String>() to normalized
        }
        val endIdx = normalized.indexOf("\n---", startIndex = 4)
        if (endIdx < 0) {
            return emptyMap<String, String>() to normalized
        }
        val fmBlock = normalized.substring(4, endIdx)
        val bodyStart = (endIdx + 4).coerceAtMost(normalized.length)
        val body = normalized.substring(bodyStart).trimStart('\n')

        val map = mutableMapOf<String, String>()
        for (line in fmBlock.lines()) {
            val colonIdx = line.indexOf(':')
            if (colonIdx > 0) {
                val key = line.substring(0, colonIdx).trim().lowercase()
                val value = unescapeYaml(line.substring(colonIdx + 1).trim())
                map[key] = value
            }
        }
        return map to body
    }

    private fun escapeYaml(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ").trim()
        return if (cleaned.any { it == ':' || it == '#' || it == '"' || it == '\'' }) {
            "\"${cleaned.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        } else {
            cleaned
        }
    }

    private fun unescapeYaml(value: String): String {
        if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length - 1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
        }
        return value
    }
}
