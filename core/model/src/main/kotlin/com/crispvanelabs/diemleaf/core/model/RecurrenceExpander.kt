package com.crispvanelabs.diemleaf.core.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class RecurrenceFrequency {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
}

enum class ExceptionType {
    SKIPPED,
    COMPLETED,
    MODIFIED,
}

data class RecurrenceException(
    val id: String,
    val itemId: String,
    val originalOccurrenceInstant: Instant,
    val type: ExceptionType,
    val modifiedStartInstant: Instant? = null,
    val modifiedEndInstant: Instant? = null,
    val modifiedTitle: String? = null,
)

data class RecurrenceRule(
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    val count: Int? = null,
    val until: Instant? = null,
    val byDay: Set<DayOfWeek> = emptySet(),
    val byMonthDay: Int? = null,
) {
    init {
        require(interval >= 1) { "Recurrence interval must be >= 1" }
        if (count != null) {
            require(count >= 1) { "Recurrence count must be >= 1" }
        }
        if (byMonthDay != null) {
            require(byMonthDay in 1..31) { "byMonthDay must be in 1..31" }
        }
    }

    fun toRRuleString(): String = buildList {
        add("FREQ=${frequency.name}")
        if (interval > 1) add("INTERVAL=$interval")
        if (count != null) add("COUNT=$count")
        if (until != null) add("UNTIL=${UTC_BASIC_FORMAT.format(until.atOffset(ZoneOffset.UTC))}")
        if (byDay.isNotEmpty()) {
            val days = byDay.sortedBy { it.value }.joinToString(",") { it.toRRuleCode() }
            add("BYDAY=$days")
        }
        if (byMonthDay != null) add("BYMONTHDAY=$byMonthDay")
    }.joinToString(";")

    companion object {
        private val UTC_BASIC_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        private val DATE_BASIC_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd")

        fun parse(raw: String): RecurrenceRule {
            val cleaned = raw.trim().removePrefix("RRULE:")
            require(cleaned.isNotBlank()) { "RRULE must not be blank" }

            val parts = cleaned.split(";")
                .filter { it.isNotBlank() }
                .associate { token ->
                    val idx = token.indexOf('=')
                    require(idx > 0 && idx < token.lastIndex) { "Malformed RRULE token: $token" }
                    token.substring(0, idx).uppercase() to token.substring(idx + 1).trim()
                }

            val freq = RecurrenceFrequency.valueOf(
                requireNotNull(parts["FREQ"]) { "RRULE missing FREQ" }.uppercase()
            )
            val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val count = parts["COUNT"]?.toIntOrNull()?.also {
                require(it >= 1) { "RRULE COUNT must be >= 1" }
            }
            val until = parts["UNTIL"]?.let { parseUntil(it) }
            val byDay = parts["BYDAY"]
                ?.split(",")
                ?.mapNotNull { parseDayCode(it.trim().uppercase()) }
                ?.toSet()
                ?: emptySet()
            val byMonthDay = parts["BYMONTHDAY"]?.toIntOrNull()

            return RecurrenceRule(
                frequency = freq,
                interval = interval,
                count = count,
                until = until,
                byDay = byDay,
                byMonthDay = byMonthDay,
            )
        }

        private fun parseUntil(value: String): Instant =
            if (value.endsWith("Z")) {
                LocalDateTime.parse(value, UTC_BASIC_FORMAT).toInstant(ZoneOffset.UTC)
            } else {
                LocalDate.parse(value, DATE_BASIC_FORMAT)
                    .atTime(23, 59, 59)
                    .toInstant(ZoneOffset.UTC)
            }

        private fun parseDayCode(code: String): DayOfWeek? = when (code) {
            "MO" -> DayOfWeek.MONDAY
            "TU" -> DayOfWeek.TUESDAY
            "WE" -> DayOfWeek.WEDNESDAY
            "TH" -> DayOfWeek.THURSDAY
            "FR" -> DayOfWeek.FRIDAY
            "SA" -> DayOfWeek.SATURDAY
            "SU" -> DayOfWeek.SUNDAY
            else -> null
        }

        private fun DayOfWeek.toRRuleCode(): String = when (this) {
            DayOfWeek.MONDAY -> "MO"
            DayOfWeek.TUESDAY -> "TU"
            DayOfWeek.WEDNESDAY -> "WE"
            DayOfWeek.THURSDAY -> "TH"
            DayOfWeek.FRIDAY -> "FR"
            DayOfWeek.SATURDAY -> "SA"
            DayOfWeek.SUNDAY -> "SU"
        }
    }
}

data class ScheduleOccurrence(
    val itemId: String,
    val title: String,
    val kind: ItemKind,
    val originalStartInstant: Instant,
    val startInstant: Instant,
    val endInstant: Instant?,
    val zoneId: ZoneId,
    val isAllDay: Boolean,
    val isCompleted: Boolean,
    val isModified: Boolean,
)

/**
 * DST-safe RFC 5545 recurrence expander.
 *
 * Computes wall-clock occurrences in the item's original IANA [ZoneId] so recurring
 * events and reminders preserve local time (e.g. 09:00) across Daylight Saving Time
 * transitions, while enforcing a strict [maxOccurrences] bound against malformed RRULE DoS.
 */
object RecurrenceExpander {

    const val DEFAULT_MAX_OCCURRENCES = 366

    fun expand(
        item: ScheduleItem,
        windowStart: Instant,
        windowEnd: Instant,
        exceptions: List<RecurrenceException> = emptyList(),
        maxOccurrences: Int = DEFAULT_MAX_OCCURRENCES,
    ): List<ScheduleOccurrence> {
        require(!windowEnd.isBefore(windowStart)) { "windowEnd must not precede windowStart" }
        require(maxOccurrences in 1..2000) { "maxOccurrences must be in 1..2000" }

        val anchorStart = item.startInstant ?: return emptyList()
        val duration = item.endInstant?.let { Duration.between(anchorStart, it) }
        val exceptionMap = exceptions.associateBy { it.originalOccurrenceInstant }

        val rawRRule = item.rrule
        if (rawRRule.isNullOrBlank()) {
            val single = materializeOccurrence(item, anchorStart, duration, exceptionMap[anchorStart])
                ?: return emptyList()
            return if (overlapsWindow(single, windowStart, windowEnd)) listOf(single) else emptyList()
        }

        val rule = RecurrenceRule.parse(rawRRule)
        val anchorZdt = ZonedDateTime.ofInstant(anchorStart, item.zoneId)
        val wallTime = anchorZdt.toLocalTime()
        val results = mutableListOf<ScheduleOccurrence>()

        var generatedCount = 0
        var safetySteps = 0
        val maxSafetySteps = 10_000

        val effectiveEnd = listOfNotNull(windowEnd, rule.until).minOrNull() ?: windowEnd
        val candidates = candidateDates(anchorZdt.toLocalDate(), rule, effectiveEnd.atZone(item.zoneId).toLocalDate())

        for (candidateDate in candidates) {
            if (++safetySteps > maxSafetySteps || results.size >= maxOccurrences) break

            val occurrenceStart = ZonedDateTime.of(candidateDate, wallTime, item.zoneId).toInstant()
            if (occurrenceStart.isBefore(anchorStart)) continue
            if (rule.until != null && occurrenceStart.isAfter(rule.until)) break

            generatedCount++
            if (rule.count != null && generatedCount > rule.count) break

            val occurrenceEnd = duration?.let { occurrenceStart.plus(it) }
            if (occurrenceStart.isAfter(windowEnd)) break

            val materialized = materializeOccurrence(
                item = item,
                originalStart = occurrenceStart,
                duration = duration,
                exception = exceptionMap[occurrenceStart],
            )
            if (materialized != null && overlapsWindow(materialized, windowStart, windowEnd)) {
                results.add(materialized)
            }
        }

        return results
    }

    private fun candidateDates(
        anchorDate: LocalDate,
        rule: RecurrenceRule,
        horizonDate: LocalDate,
    ): Sequence<LocalDate> = sequence {
        when (rule.frequency) {
            RecurrenceFrequency.DAILY -> {
                var current = anchorDate
                while (!current.isAfter(horizonDate)) {
                    yield(current)
                    current = current.plusDays(rule.interval.toLong())
                }
            }

            RecurrenceFrequency.WEEKLY -> {
                val targetDays = rule.byDay.ifEmpty { setOf(anchorDate.dayOfWeek) }
                    .sortedBy { it.value }
                // Align to Monday of the anchor week for deterministic multi-day weekly iteration
                var weekStart = anchorDate.with(DayOfWeek.MONDAY)
                while (!weekStart.isAfter(horizonDate)) {
                    for (day in targetDays) {
                        val date = weekStart.with(day)
                        if (!date.isBefore(anchorDate) && !date.isAfter(horizonDate)) {
                            yield(date)
                        }
                    }
                    weekStart = weekStart.plusWeeks(rule.interval.toLong())
                }
            }

            RecurrenceFrequency.MONTHLY -> {
                val desiredDay = rule.byMonthDay ?: anchorDate.dayOfMonth
                var monthCursor = anchorDate.withDayOfMonth(1)
                while (!monthCursor.isAfter(horizonDate)) {
                    val clampedDay = desiredDay.coerceAtMost(monthCursor.lengthOfMonth())
                    val date = monthCursor.withDayOfMonth(clampedDay)
                    if (!date.isBefore(anchorDate) && !date.isAfter(horizonDate)) {
                        yield(date)
                    }
                    monthCursor = monthCursor.plusMonths(rule.interval.toLong())
                }
            }

            RecurrenceFrequency.YEARLY -> {
                val desiredMonth = anchorDate.month
                val desiredDay = rule.byMonthDay ?: anchorDate.dayOfMonth
                var year = anchorDate.year
                while (year <= horizonDate.year + 1) {
                    val monthStart = LocalDate.of(year, desiredMonth, 1)
                    val clampedDay = desiredDay.coerceAtMost(monthStart.lengthOfMonth())
                    val date = monthStart.withDayOfMonth(clampedDay)
                    if (date.isAfter(horizonDate)) break
                    if (!date.isBefore(anchorDate)) {
                        yield(date)
                    }
                    year += rule.interval
                }
            }
        }
    }

    private fun materializeOccurrence(
        item: ScheduleItem,
        originalStart: Instant,
        duration: Duration?,
        exception: RecurrenceException?,
    ): ScheduleOccurrence? {
        if (exception?.type == ExceptionType.SKIPPED) return null

        val start = exception?.modifiedStartInstant ?: originalStart
        val end = exception?.modifiedEndInstant ?: duration?.let { start.plus(it) }
        val title = exception?.modifiedTitle?.takeIf { it.isNotBlank() } ?: item.title
        val isCompleted = exception?.type == ExceptionType.COMPLETED || item.status == ItemStatus.COMPLETED
        val isModified = exception?.type == ExceptionType.MODIFIED

        return ScheduleOccurrence(
            itemId = item.id,
            title = title,
            kind = item.kind,
            originalStartInstant = originalStart,
            startInstant = start,
            endInstant = end,
            zoneId = item.zoneId,
            isAllDay = item.isAllDay,
            isCompleted = isCompleted,
            isModified = isModified,
        )
    }

    private fun overlapsWindow(
        occurrence: ScheduleOccurrence,
        windowStart: Instant,
        windowEnd: Instant,
    ): Boolean {
        val effectiveEnd = occurrence.endInstant ?: occurrence.startInstant
        return !effectiveEnd.isBefore(windowStart) && !occurrence.startInstant.isAfter(windowEnd)
    }
}
