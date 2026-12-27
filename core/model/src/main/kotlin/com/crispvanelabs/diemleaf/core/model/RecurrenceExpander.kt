package com.crispvanelabs.diemleaf.core.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.YearMonth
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

/**
 * Full RFC 5545 RRULE model supporting:
 * - Presets & custom intervals (`INTERVAL=X`)
 * - Ends: Never, On date (`UNTIL=...`), or After Z occurrences (`COUNT=Z`)
 * - Weekly multi-day (`BYDAY=SU,MO,...`)
 * - Monthly multi-day (`BYMONTHDAY=1,12,31`) OR relative ordinal (`BYDAY=...;BYSETPOS=1..5|-2|-1`)
 * - Yearly multi-month (`BYMONTH=1..12`) + optional relative ordinal (`BYDAY=...;BYSETPOS=...`)
 */
data class RecurrenceRule(
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    val count: Int? = null,
    val until: Instant? = null,
    val byDay: Set<DayOfWeek> = emptySet(),
    val byMonthDays: Set<Int> = emptySet(),
    val byMonths: Set<Int> = emptySet(),
    val bySetPos: Int? = null,
) {
    // Backward-compatible single-day constructor helper
    constructor(
        frequency: RecurrenceFrequency,
        interval: Int = 1,
        count: Int? = null,
        until: Instant? = null,
        byDay: Set<DayOfWeek> = emptySet(),
        byMonthDay: Int?,
    ) : this(
        frequency = frequency,
        interval = interval,
        count = count,
        until = until,
        byDay = byDay,
        byMonthDays = if (byMonthDay != null) setOf(byMonthDay) else emptySet(),
    )

    val byMonthDay: Int?
        get() = byMonthDays.firstOrNull()

    init {
        require(interval >= 1) { "Recurrence interval must be >= 1" }
        if (count != null) {
            require(count >= 1) { "Recurrence count must be >= 1" }
        }
        byMonthDays.forEach { d ->
            require(d in 1..31 || d in -31..-1) { "Invalid byMonthDay: $d" }
        }
        byMonths.forEach { m ->
            require(m in 1..12) { "Invalid byMonth: $m" }
        }
        if (bySetPos != null) {
            require(bySetPos in -31..31 && bySetPos != 0) { "Invalid bySetPos: $bySetPos" }
        }
    }

    fun toRRuleString(): String = buildList {
        add("FREQ=${frequency.name}")
        if (interval > 1) add("INTERVAL=$interval")
        if (count != null) add("COUNT=$count")
        if (until != null) add("UNTIL=${UTC_BASIC_FORMAT.format(until.atOffset(ZoneOffset.UTC))}")
        if (byMonths.isNotEmpty()) {
            add("BYMONTH=${byMonths.sorted().joinToString(",")}")
        }
        if (byMonthDays.isNotEmpty()) {
            add("BYMONTHDAY=${byMonthDays.sorted().joinToString(",")}")
        }
        if (byDay.isNotEmpty()) {
            val days = byDay.sortedBy { it.value }.joinToString(",") { it.toRRuleCode() }
            add("BYDAY=$days")
        }
        if (bySetPos != null) {
            add("BYSETPOS=$bySetPos")
        }
    }.joinToString(";")

    companion object {
        const val MAX_USER_OCCURRENCE_COUNT = 54_788 // Daily over 150 years (including leap years)
        const val MAX_USER_INTERVAL = 999
        private const val MAX_PARSED_COUNT_CAP = 54_788
        private val UTC_BASIC_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        private val DATE_BASIC_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd")
        private val PREFIXED_BYDAY_REGEX = Regex("""^([+-]?\d+)?(MO|TU|WE|TH|FR|SA|SU)$""")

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
            val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceIn(1, MAX_USER_INTERVAL) ?: 1
            val count = parts["COUNT"]?.toIntOrNull()?.let { rawCount ->
                require(rawCount >= 1) { "RRULE COUNT must be >= 1" }
                rawCount.coerceAtMost(MAX_PARSED_COUNT_CAP)
            }
            val until = parts["UNTIL"]?.let { parseUntil(it) }

            var inferredSetPos: Int? = null
            val byDay = parts["BYDAY"]
                ?.split(",")
                ?.mapNotNull { rawCode ->
                    val match = PREFIXED_BYDAY_REGEX.matchEntire(rawCode.trim().uppercase())
                    if (match != null) {
                        val prefix = match.groupValues[1].takeIf { it.isNotBlank() }?.toIntOrNull()
                        if (prefix != null && inferredSetPos == null) {
                            inferredSetPos = prefix
                        }
                        parseDayCode(match.groupValues[2])
                    } else {
                        null
                    }
                }
                ?.toSet()
                ?: emptySet()

            val byMonthDays = parts["BYMONTHDAY"]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.toSet()
                ?: emptySet()

            val byMonths = parts["BYMONTH"]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it in 1..12 }
                ?.toSet()
                ?: emptySet()

            val bySetPos = parts["BYSETPOS"]?.toIntOrNull() ?: inferredSetPos

            return RecurrenceRule(
                frequency = freq,
                interval = interval,
                count = count,
                until = until,
                byDay = byDay,
                byMonthDays = byMonthDays,
                byMonths = byMonths,
                bySetPos = bySetPos,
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

        fun DayOfWeek.toRRuleCode(): String = when (this) {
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
        require(maxOccurrences in 1..60_000) { "maxOccurrences must be in 1..60000" }

        val anchorStart = item.startInstant ?: return emptyList()
        val duration = item.endInstant?.let { Duration.between(anchorStart, it) }
        val exceptionMap = exceptions.associateBy { it.originalOccurrenceInstant }

        val rawRRule = item.rrule
        if (rawRRule.isNullOrBlank()) {
            val single = materializeOccurrence(item, anchorStart, duration, exceptionMap[anchorStart])
                ?: return emptyList()
            return if (overlapsWindow(single, windowStart, windowEnd)) listOf(single) else emptyList()
        }

        val rule = runCatching { RecurrenceRule.parse(rawRRule) }.getOrNull() ?: return emptyList()
        val anchorZdt = ZonedDateTime.ofInstant(anchorStart, item.zoneId)
        val wallTime = anchorZdt.toLocalTime()
        val results = mutableListOf<ScheduleOccurrence>()

        var generatedCount = 0
        var safetySteps = 0
        val maxSafetySteps = 70_000

        val effectiveEnd = listOfNotNull(windowEnd, rule.until).minOrNull() ?: windowEnd
        val candidates = candidateDates(anchorZdt.toLocalDate(), rule, effectiveEnd.atZone(item.zoneId).toLocalDate())

        for (candidateDate in candidates) {
            if (++safetySteps > maxSafetySteps || results.size >= maxOccurrences) break

            val occurrenceStart = ZonedDateTime.of(candidateDate, wallTime, item.zoneId).toInstant()
            if (occurrenceStart.isBefore(anchorStart)) continue
            if (rule.until != null && occurrenceStart.isAfter(rule.until)) break

            generatedCount++
            if (rule.count != null && generatedCount > rule.count) break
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

    /**
     * Resolves the current or next uncompleted occurrence for a recurring item around [referenceInstant].
     * Searches from the start of [referenceInstant]'s local day (in [item.zoneId]) through [horizonDays] ahead,
     * falling back to the most recent uncompleted occurrence in the preceding 30 days if none remain ahead.
     */
    fun nextUncompletedOccurrence(
        item: ScheduleItem,
        referenceInstant: Instant,
        exceptions: List<RecurrenceException> = emptyList(),
        horizonDays: Long = 400L,
    ): ScheduleOccurrence? {
        val anchorStart = item.startInstant ?: return null
        if (item.rrule.isNullOrBlank()) {
            val single = expand(item, anchorStart, anchorStart, exceptions).firstOrNull()
            return single?.takeUnless { it.isCompleted }
        }
        val refDate = referenceInstant.atZone(item.zoneId).toLocalDate()
        val todayStart = ZonedDateTime.of(refDate, LocalTime.MIN, item.zoneId).toInstant()
        val windowEnd = ZonedDateTime.of(refDate.plusDays(horizonDays), LocalTime.MAX, item.zoneId).toInstant()

        val upcoming = expand(
            item = item,
            windowStart = todayStart,
            windowEnd = windowEnd,
            exceptions = exceptions,
            maxOccurrences = 512,
        ).firstOrNull { !it.isCompleted }
        if (upcoming != null) return upcoming

        val pastStart = ZonedDateTime.of(refDate.minusDays(30), LocalTime.MIN, item.zoneId).toInstant()
        return expand(
            item = item,
            windowStart = pastStart,
            windowEnd = todayStart,
            exceptions = exceptions,
            maxOccurrences = 128,
        ).lastOrNull { !it.isCompleted }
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
                var ym = YearMonth.from(anchorDate)
                val endYm = YearMonth.from(horizonDate)
                while (!ym.isAfter(endYm)) {
                    for (date in resolveDatesInMonth(ym, anchorDate.dayOfMonth, rule)) {
                        if (!date.isBefore(anchorDate) && !date.isAfter(horizonDate)) {
                            yield(date)
                        }
                    }
                    ym = ym.plusMonths(rule.interval.toLong())
                }
            }

            RecurrenceFrequency.YEARLY -> {
                val targetMonths = rule.byMonths.ifEmpty { setOf(anchorDate.monthValue) }.sorted()
                var year = anchorDate.year
                while (year <= horizonDate.year + 1) {
                    for (monthNum in targetMonths) {
                        val ym = YearMonth.of(year, Month.of(monthNum))
                        for (date in resolveDatesInMonth(ym, anchorDate.dayOfMonth, rule)) {
                            if (date.isAfter(horizonDate)) return@sequence
                            if (!date.isBefore(anchorDate)) {
                                yield(date)
                            }
                        }
                    }
                    year += rule.interval
                }
            }
        }
    }

    private fun resolveDatesInMonth(
        ym: YearMonth,
        defaultDayOfMonth: Int,
        rule: RecurrenceRule,
    ): List<LocalDate> {
        val len = ym.lengthOfMonth()

        // 1. Relative ordinal pattern ("On the first/second/.../next to last/last <day-set>")
        if (rule.byDay.isNotEmpty() && rule.bySetPos != null) {
            val matchingDays = (1..len)
                .map { ym.atDay(it) }
                .filter { it.dayOfWeek in rule.byDay }
            if (matchingDays.isEmpty()) return emptyList()
            val pos = rule.bySetPos
            val picked = if (pos > 0) {
                matchingDays.getOrNull(pos - 1)
            } else {
                matchingDays.getOrNull(matchingDays.size + pos)
            }
            return listOfNotNull(picked)
        }

        // 2. Explicit multi-day of month ("Each 1, 12, 31" or negative offsets -1, -2)
        if (rule.byMonthDays.isNotEmpty()) {
            return rule.byMonthDays.mapNotNull { rawDay ->
                when {
                    rawDay > 0 -> ym.atDay(rawDay.coerceAtMost(len))
                    rawDay < 0 -> {
                        val resolved = len + 1 + rawDay
                        if (resolved in 1..len) ym.atDay(resolved) else null
                    }
                    else -> null
                }
            }.distinct().sorted()
        }

        // 3. Default anchor day clamped safely (e.g. Jan 31 -> Feb 28/29)
        return listOf(ym.atDay(defaultDayOfMonth.coerceAtMost(len)))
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
        val isRecurring = !item.rrule.isNullOrBlank()
        val isCompleted = if (isRecurring) {
            exception?.type == ExceptionType.COMPLETED
        } else {
            exception?.type == ExceptionType.COMPLETED || item.status == ItemStatus.COMPLETED
        }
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
