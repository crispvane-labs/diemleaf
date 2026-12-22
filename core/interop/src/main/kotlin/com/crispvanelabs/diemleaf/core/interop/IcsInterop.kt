package com.crispvanelabs.diemleaf.core.interop

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.RecurrenceRule
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.UUID

data class IcsImportResult(
    val items: List<ScheduleItem>,
    val skippedCount: Int,
)

/**
 * RFC 5545 (.ics) VEVENT + VTODO exporter with zero external dependencies.
 */
object IcsExporter {
    private val UTC_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun export(items: List<ScheduleItem>): String = buildString {
        appendLine("BEGIN:VCALENDAR")
        appendLine("VERSION:2.0")
        appendLine("PRODID:-//Diemleaf//Android//EN")
        appendLine("CALSCALE:GREGORIAN")

        val dtStamp = UTC_FORMAT.format(Instant.now().atOffset(ZoneOffset.UTC))

        for (item in items) {
            val component = if (item.kind == ItemKind.REMINDER) "VTODO" else "VEVENT"
            appendLine("BEGIN:$component")
            appendLine("UID:${escapeText(item.id)}")
            appendLine("DTSTAMP:$dtStamp")
            appendLine("SUMMARY:${escapeText(item.title)}")
            if (item.notes.isNotBlank()) {
                appendLine("DESCRIPTION:${escapeText(item.notes)}")
            }
            if (item.locationText.isNotBlank()) {
                appendLine("LOCATION:${escapeText(item.locationText)}")
            }

            item.startInstant?.let { start ->
                val propName = if (component == "VTODO") "DUE" else "DTSTART"
                if (item.isAllDay) {
                    val dateStr = DATE_FORMAT.format(start.atZone(item.zoneId).toLocalDate())
                    appendLine("$propName;VALUE=DATE:$dateStr")
                } else {
                    appendLine("$propName:${UTC_FORMAT.format(start.atOffset(ZoneOffset.UTC))}")
                }
            }

            if (component == "VEVENT") {
                item.endInstant?.let { end ->
                    if (!item.isAllDay) {
                        appendLine("DTEND:${UTC_FORMAT.format(end.atOffset(ZoneOffset.UTC))}")
                    }
                }
            }

            item.rrule?.takeIf { it.isNotBlank() }?.let { rule ->
                appendLine("RRULE:$rule")
            }

            if (item.priority != Priority.NONE) {
                val icsPriority = when (item.priority) {
                    Priority.HIGH -> 1
                    Priority.MEDIUM -> 5
                    Priority.LOW -> 9
                    Priority.NONE -> 0
                }
                appendLine("PRIORITY:$icsPriority")
            }

            if (component == "VTODO") {
                val statusStr = if (item.status == ItemStatus.COMPLETED) "COMPLETED" else "NEEDS-ACTION"
                appendLine("STATUS:$statusStr")
            }

            appendLine("END:$component")
        }

        appendLine("END:VCALENDAR")
    }

    private fun escapeText(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\r\n", "\\n")
        .replace("\n", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")
}

/**
 * Security-hardened RFC 5545 (.ics) importer.
 *
 * Enforces a strict 10 MB byte cap, 2,000-item limit, HTML/script tag stripping,
 * and RRULE syntax validation to prevent DoS or content injection from untrusted files.
 */
object IcsImporter {
    const val MAX_ICS_BYTES = 10 * 1024 * 1024 // 10 MB
    const val MAX_IMPORT_ITEMS = 2_000

    private val UTC_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private val LOCAL_DT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val HTML_TAG_REGEX = Regex("""<[^>]*>""")
    private val CONTROL_CHARS_REGEX = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F]""")

    fun import(
        rawContent: String,
        defaultCollectionId: String = "personal",
        zoneId: ZoneId = ZoneId.systemDefault(),
        maxItems: Int = MAX_IMPORT_ITEMS,
    ): IcsImportResult {
        val byteSize = rawContent.toByteArray(Charsets.UTF_8).size
        require(byteSize <= MAX_ICS_BYTES) {
            "ICS file exceeds maximum safe size of ${MAX_ICS_BYTES / (1024 * 1024)} MB"
        }

        val unfolded = unfoldLines(rawContent)
        val items = mutableListOf<ScheduleItem>()
        var skipped = 0

        var activeComponent: String? = null
        val props = mutableMapOf<String, Pair<String, String>>() // key -> (params, value)

        for (line in unfolded) {
            when (line.uppercase()) {
                "BEGIN:VEVENT" -> {
                    activeComponent = "VEVENT"
                    props.clear()
                }
                "BEGIN:VTODO" -> {
                    activeComponent = "VTODO"
                    props.clear()
                }
                "END:VEVENT", "END:VTODO" -> {
                    if (activeComponent != null) {
                        if (items.size >= maxItems) {
                            skipped++
                        } else {
                            val parsed = buildItem(activeComponent, props, defaultCollectionId, zoneId)
                            if (parsed != null) items.add(parsed) else skipped++
                        }
                    }
                    activeComponent = null
                    props.clear()
                }
                else -> {
                    if (activeComponent != null) {
                        val colonIdx = line.indexOf(':')
                        if (colonIdx > 0) {
                            val header = line.substring(0, colonIdx)
                            val value = line.substring(colonIdx + 1)
                            val semiIdx = header.indexOf(';')
                            val key = (if (semiIdx > 0) header.substring(0, semiIdx) else header).uppercase()
                            val params = if (semiIdx > 0) header.substring(semiIdx + 1) else ""
                            props[key] = params to value
                        }
                    }
                }
            }
        }

        return IcsImportResult(items = items, skippedCount = skipped)
    }

    private fun buildItem(
        component: String,
        props: Map<String, Pair<String, String>>,
        collectionId: String,
        defaultZone: ZoneId,
    ): ScheduleItem? {
        val summary = sanitizeText(unescapeText(props["SUMMARY"]?.second.orEmpty())).take(200)
        if (summary.isBlank()) return null

        val sourceUid = props["UID"]?.second.orEmpty().trim()
        val uid = if (sourceUid.isBlank()) {
            UUID.randomUUID().toString()
        } else {
            UUID.nameUUIDFromBytes("diemleaf-ics:$sourceUid".toByteArray(Charsets.UTF_8)).toString()
        }
        val notes = sanitizeText(unescapeText(props["DESCRIPTION"]?.second.orEmpty())).take(4000)
        val location = sanitizeText(unescapeText(props["LOCATION"]?.second.orEmpty())).take(300)

        val startProp = props["DTSTART"] ?: props["DUE"]
        val (startInstant, isAllDay) = startProp?.let { parseIcsDateTime(it.first, it.second, defaultZone) }
            ?: (null to false)
        val endInstant = props["DTEND"]
            ?.let { parseIcsDateTime(it.first, it.second, defaultZone).first }
            ?.takeIf { end -> startInstant == null || !end.isBefore(startInstant) }

        val validatedRRule = props["RRULE"]?.second?.let { rawRule ->
            runCatching { RecurrenceRule.parse(rawRule).toRRuleString() }.getOrNull()
        }

        val priority = props["PRIORITY"]?.second?.toIntOrNull()?.let { p ->
            when (p) {
                in 1..4 -> Priority.HIGH
                5 -> Priority.MEDIUM
                in 6..9 -> Priority.LOW
                else -> Priority.NONE
            }
        } ?: Priority.NONE

        val status = if (props["STATUS"]?.second?.uppercase() == "COMPLETED") {
            ItemStatus.COMPLETED
        } else {
            ItemStatus.ACTIVE
        }

        val kind = if (component == "VTODO") ItemKind.REMINDER else ItemKind.EVENT

        return ScheduleItem(
            id = uid,
            collectionId = collectionId,
            kind = kind,
            title = summary,
            notes = notes,
            locationText = location,
            startInstant = startInstant,
            endInstant = endInstant,
            zoneId = defaultZone,
            isAllDay = isAllDay,
            rrule = validatedRRule,
            status = status,
            priority = priority,
        )
    }

    private fun parseIcsDateTime(
        params: String,
        raw: String,
        zoneId: ZoneId,
    ): Pair<Instant?, Boolean> {
        val value = raw.trim()
        return runCatching {
            when {
                params.contains("VALUE=DATE", ignoreCase = true) || value.length == 8 -> {
                    val date = LocalDate.parse(value.take(8), DATE_FORMAT)
                    ZonedDateTime.of(date, LocalTime.MIDNIGHT, zoneForParams(params, zoneId)).toInstant() to true
                }
                value.endsWith("Z") -> {
                    LocalDateTime.parse(value, UTC_FORMAT).toInstant(ZoneOffset.UTC) to false
                }
                else -> {
                    LocalDateTime.parse(value, LOCAL_DT_FORMAT).atZone(zoneForParams(params, zoneId)).toInstant() to false
                }
            }
        }.getOrElse { null to false }
    }

    private fun zoneForParams(params: String, defaultZone: ZoneId): ZoneId {
        val zoneName = params.split(';')
            .firstNotNullOfOrNull { parameter ->
                parameter.takeIf { it.startsWith("TZID=", ignoreCase = true) }
                    ?.substringAfter('=')
                    ?.trim()
                    ?.removeSurrounding("\"")
                    ?.takeIf { it.isNotBlank() }
            }
        return zoneName?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: defaultZone
    }

    private fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val result = mutableListOf<String>()
        for (line in normalized.split("\n")) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && result.isNotEmpty()) {
                result[result.lastIndex] = result.last() + line.drop(1)
            } else if (line.isNotBlank()) {
                result.add(line)
            }
        }
        return result
    }

    private fun unescapeText(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    private fun sanitizeText(value: String): String = value
        .replace(HTML_TAG_REGEX, "")
        .replace(CONTROL_CHARS_REGEX, "")
        .trim()

    fun readBounded(input: InputStream, maxBytes: Int = MAX_ICS_BYTES): ByteArray {
        require(maxBytes >= 0) { "Maximum byte count must not be negative" }
        val output = ByteArrayOutputStream(minOf(maxBytes, 8_192))
        val buffer = ByteArray(8_192)
        var total = 0
        while (true) {
            val remainingWithSentinel = maxBytes - total + 1
            val read = input.read(buffer, 0, minOf(buffer.size, remainingWithSentinel))
            if (read < 0) break
            total += read
            require(total <= maxBytes) {
                "Input exceeds maximum safe size of $maxBytes bytes"
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
