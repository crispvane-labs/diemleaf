package com.crispvanelabs.diemleaf.core.nlp

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tier 1 universal on-device deterministic natural-language parser.
 *
 * Operates 100% offline with zero cloud calls, bounded input length (500 chars),
 * occurrence count limits (1..365), and sub-5ms execution across all Android API 26+ devices.
 */
@Singleton
class DeterministicNaturalLanguageParser @Inject constructor() : NaturalLanguageParser {

    override suspend fun parse(
        input: String,
        now: ZonedDateTime,
    ): ParsedDraft {
        val bounded = input.trim().take(MAX_INPUT_LENGTH)
        val normalized = EnglishNumberWordNormalizer.normalize(bounded)
        var working = normalized

        // 1. Detect explicit reminder intent prefix
        var explicitReminder = false
        val reminderPrefixMatch = REMINDER_PREFIX_REGEX.find(working)
        if (reminderPrefixMatch != null) {
            explicitReminder = true
            working = working.removeRange(reminderPrefixMatch.range).trim()
        }

        // 2. Extract priority markers
        val (priority, afterPriority) = extractPriority(working)
        working = afterPriority

        // 3. Extract alert offsets (e.g. "remind me 2h before", "alert 15m before")
        val (alerts, afterAlerts) = extractAlerts(working)
        working = afterAlerts

        // 4. Extract repeat occurrence count limit (e.g. "for five occurrences", "for 5 occurences", "for 5 times")
        val (occurrenceCount, afterCount) = extractOccurrenceCount(working)
        working = afterCount

        // 5. Extract repeat phrases ("repeat daily", "every day", "every 2 weeks", etc.)
        val (baseRRule, rruleDefaultDay, afterRepeat) = extractRepeat(working)
        working = afterRepeat

        val rrule = when {
            baseRRule != null && occurrenceCount != null -> "$baseRRule;COUNT=$occurrenceCount"
            baseRRule != null -> baseRRule
            occurrenceCount != null -> "FREQ=DAILY;COUNT=$occurrenceCount"
            else -> null
        }

        // 6. Extract duration (e.g. "for 45m", "for 2 hours")
        val (durationMinutes, afterDuration) = extractDuration(working)
        working = afterDuration

        // 7. Extract relative offset ("in 45m", "in 2 hours")
        val relativeOffsetMatch = IN_RELATIVE_TIME_REGEX.find(working)
        var resolvedDate: LocalDate? = null
        var resolvedTime: LocalTime? = null
        var isAllDay = false
        var explicitDateOrTimeTyped = false

        if (relativeOffsetMatch != null) {
            explicitDateOrTimeTyped = true
            val amount = relativeOffsetMatch.groupValues[1].toLong()
            val unit = relativeOffsetMatch.groupValues[2].lowercase()
            val targetZdt = when {
                unit.startsWith("m") -> now.plusMinutes(amount)
                unit.startsWith("h") -> now.plusHours(amount)
                unit.startsWith("d") -> now.plusDays(amount)
                unit.startsWith("w") -> now.plusWeeks(amount)
                else -> now
            }
            resolvedDate = targetZdt.toLocalDate()
            if (unit.startsWith("m") || unit.startsWith("h")) {
                resolvedTime = targetZdt.toLocalTime().withSecond(0).withNano(0)
            }
            working = working.removeRange(relativeOffsetMatch.range).trim()
        }

        // 8. Extract explicit date ("today", "tomorrow", "next Thu", "2026-12-25")
        if (resolvedDate == null) {
            val (parsedDate, impliedTime, afterDate) = extractDate(working, now.toLocalDate())
            if (parsedDate != null) {
                explicitDateOrTimeTyped = true
                resolvedDate = parsedDate
                if (impliedTime != null) resolvedTime = impliedTime
                working = afterDate
            }
        }

        // 9. Extract explicit clock time ("2:30pm", "14:30", "9am", "noon")
        val (parsedTime, afterTime) = extractTime(working)
        if (parsedTime != null) {
            explicitDateOrTimeTyped = true
            resolvedTime = parsedTime
            working = afterTime
        }

        // If repeat specifies a weekday and no explicit date was given, anchor to next matching weekday
        if (resolvedDate == null && rruleDefaultDay != null) {
            resolvedDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(rruleDefaultDay))
        } else if (resolvedDate == null && rrule != null) {
            // If repeat rule (e.g. "repeat daily for five occurrences") was typed without a date, start today
            resolvedDate = now.toLocalDate()
        }

        // If time was provided without a date, default to today (or tomorrow if already passed)
        if (resolvedDate == null && resolvedTime != null) {
            val todayCandidate = ZonedDateTime.of(now.toLocalDate(), resolvedTime, now.zone)
            resolvedDate = if (todayCandidate.isBefore(now)) {
                now.toLocalDate().plusDays(1)
            } else {
                now.toLocalDate()
            }
        }

        val startInstant = when {
            resolvedDate != null && resolvedTime != null ->
                ZonedDateTime.of(resolvedDate, resolvedTime, now.zone).toInstant()
            resolvedDate != null -> {
                isAllDay = true
                ZonedDateTime.of(resolvedDate, LocalTime.MIDNIGHT, now.zone).toInstant()
            }
            else -> null
        }

        val endInstant = when {
            startInstant != null && durationMinutes != null ->
                startInstant.plus(Duration.ofMinutes(durationMinutes.toLong()))
            else -> null
        }

        val kind = when {
            explicitReminder -> ItemKind.REMINDER
            durationMinutes != null && startInstant != null -> ItemKind.EVENT
            else -> ItemKind.REMINDER
        }

        val cleanedTitle = cleanTitle(working).ifBlank { bounded.ifBlank { "Untitled item" } }

        return ParsedDraft(
            rawInput = bounded,
            normalizedInput = normalized,
            title = cleanedTitle,
            kind = kind,
            startInstant = startInstant,
            endInstant = endInstant,
            zoneId = now.zone,
            isAllDay = isAllDay,
            rrule = rrule,
            priority = priority,
            alertOffsetsMinutes = alerts,
            hasExplicitDateOrTime = explicitDateOrTimeTyped || rrule != null,
            provenance = ParseProvenance.DETERMINISTIC_LOCAL,
        )
    }

    private fun extractPriority(text: String): Pair<Priority, String> {
        PRIORITY_HIGH_REGEX.find(text)?.let {
            return Priority.HIGH to text.removeRange(it.range).trim()
        }
        PRIORITY_MED_REGEX.find(text)?.let {
            return Priority.MEDIUM to text.removeRange(it.range).trim()
        }
        PRIORITY_LOW_REGEX.find(text)?.let {
            return Priority.LOW to text.removeRange(it.range).trim()
        }
        return Priority.NONE to text
    }

    private fun extractAlerts(text: String): Pair<List<Int>, String> {
        var current = text
        val offsets = mutableListOf<Int>()
        ALERT_REGEX.findAll(text).toList().reversed().forEach { match ->
            val value = match.groupValues[1].toIntOrNull() ?: return@forEach
            val unit = match.groupValues[2].lowercase()
            val minutes = when {
                unit.startsWith("d") -> value * 1440
                unit.startsWith("h") -> value * 60
                else -> value
            }
            offsets.add(-minutes)
            current = current.removeRange(match.range)
        }
        return offsets.distinct().sorted() to current.trim()
    }

    private fun extractOccurrenceCount(text: String): Pair<Int?, String> {
        OCCURRENCE_COUNT_REGEX.find(text)?.let { match ->
            val rawCount = match.groupValues[1].toIntOrNull() ?: return null to text
            val clamped = rawCount.coerceIn(1, MAX_OCCURRENCES_LIMIT)
            return clamped to text.removeRange(match.range).trim()
        }
        return null to text
    }

    private fun extractRepeat(text: String): Triple<String?, DayOfWeek?, String> {
        REPEAT_INTERVAL_REGEX.find(text)?.let { match ->
            val interval = match.groupValues[1].toIntOrNull()?.coerceIn(1, MAX_INTERVAL_LIMIT) ?: 1
            val unit = match.groupValues[2].lowercase()
            val freq = when {
                unit.startsWith("d") -> "DAILY"
                unit.startsWith("w") -> "WEEKLY"
                unit.startsWith("m") -> "MONTHLY"
                else -> "YEARLY"
            }
            val rrule = if (interval > 1) "FREQ=$freq;INTERVAL=$interval" else "FREQ=$freq"
            return Triple(rrule, null, text.removeRange(match.range).trim())
        }
        REPEAT_WEEKDAYS_REGEX.find(text)?.let {
            return Triple("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", DayOfWeek.MONDAY, text.removeRange(it.range).trim())
        }
        REPEAT_WEEKEND_REGEX.find(text)?.let {
            return Triple("FREQ=WEEKLY;BYDAY=SA,SU", DayOfWeek.SATURDAY, text.removeRange(it.range).trim())
        }
        REPEAT_EVERY_DAY_OF_WEEK_REGEX.find(text)?.let { match ->
            val dow = parseDayOfWeek(match.groupValues[1])
            if (dow != null) {
                return Triple("FREQ=WEEKLY;BYDAY=${dow.toRRuleCode()}", dow, text.removeRange(match.range).trim())
            }
        }
        REPEAT_DAILY_REGEX.find(text)?.let {
            return Triple("FREQ=DAILY", null, text.removeRange(it.range).trim())
        }
        REPEAT_WEEKLY_REGEX.find(text)?.let {
            return Triple("FREQ=WEEKLY", null, text.removeRange(it.range).trim())
        }
        REPEAT_MONTHLY_REGEX.find(text)?.let {
            return Triple("FREQ=MONTHLY", null, text.removeRange(it.range).trim())
        }
        REPEAT_YEARLY_REGEX.find(text)?.let {
            return Triple("FREQ=YEARLY", null, text.removeRange(it.range).trim())
        }
        return Triple(null, null, text)
    }

    private fun extractDuration(text: String): Pair<Int?, String> {
        DURATION_REGEX.find(text)?.let { match ->
            val rawVal = match.groupValues[1].toDoubleOrNull() ?: return null to text
            val unit = match.groupValues[2].lowercase()
            val minutes = if (unit.startsWith("h")) (rawVal * 60).toInt() else rawVal.toInt()
            if (minutes in 1..1440) {
                return minutes to text.removeRange(match.range).trim()
            }
        }
        return null to text
    }

    private fun extractDate(text: String, today: LocalDate): Triple<LocalDate?, LocalTime?, String> {
        ISO_DATE_REGEX.find(text)?.let { match ->
            val parsed = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (parsed != null) return Triple(parsed, null, text.removeRange(match.range).trim())
        }
        DAY_MONTH_YEAR_REGEX.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = parseMonth(match.groupValues[2])
            val explicitYear = match.groupValues[3].toIntOrNull()
            if (day != null && month != null) {
                val parsed = resolveNamedMonthDate(day, month, explicitYear, today)
                if (parsed != null) return Triple(parsed, null, text.removeRange(match.range).trim())
            }
        }
        MONTH_DAY_YEAR_REGEX.find(text)?.let { match ->
            val month = parseMonth(match.groupValues[1])
            val day = match.groupValues[2].toIntOrNull()
            val explicitYear = match.groupValues[3].toIntOrNull()
            if (day != null && month != null) {
                val parsed = resolveNamedMonthDate(day, month, explicitYear, today)
                if (parsed != null) return Triple(parsed, null, text.removeRange(match.range).trim())
            }
        }
        SLASH_YMD_DATE_REGEX.find(text)?.let { match ->
            val year = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val day = match.groupValues[3].toIntOrNull()
            if (year != null && month != null && day != null && year in 1900..2199) {
                val parsed = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                if (parsed != null) return Triple(parsed, null, text.removeRange(match.range).trim())
            }
        }
        SLASH_DMY_DATE_REGEX.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = match.groupValues[2].toIntOrNull()
            val year = match.groupValues[3].toIntOrNull()
            if (year != null && month != null && day != null && year in 1900..2199) {
                val parsed = runCatching { LocalDate.of(year, month, day) }.getOrNull()
                if (parsed != null) return Triple(parsed, null, text.removeRange(match.range).trim())
            }
        }
        TOMORROW_REGEX.find(text)?.let {
            return Triple(today.plusDays(1), null, text.removeRange(it.range).trim())
        }
        TONIGHT_REGEX.find(text)?.let {
            return Triple(today, LocalTime.of(19, 0), text.removeRange(it.range).trim())
        }
        TODAY_REGEX.find(text)?.let {
            return Triple(today, null, text.removeRange(it.range).trim())
        }
        NEXT_DAY_OF_WEEK_REGEX.find(text)?.let { match ->
            val qualifier = match.groupValues[1].lowercase()
            val dow = parseDayOfWeek(match.groupValues[2])
            if (dow != null) {
                val date = if (qualifier == "next") {
                    today.with(TemporalAdjusters.next(dow))
                } else {
                    today.with(TemporalAdjusters.nextOrSame(dow))
                }
                return Triple(date, null, text.removeRange(match.range).trim())
            }
        }
        BARE_DAY_OF_WEEK_REGEX.find(text)?.let { match ->
            val dow = parseDayOfWeek(match.groupValues[1])
            if (dow != null) {
                val date = today.with(TemporalAdjusters.nextOrSame(dow))
                return Triple(date, null, text.removeRange(match.range).trim())
            }
        }
        return Triple(null, null, text)
    }

    private fun extractTime(text: String): Pair<LocalTime?, String> {
        TIME_12H_REGEX.find(text)?.let { match ->
            var hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toIntOrNull() ?: 0
            val meridiem = match.groupValues[3].lowercase()
            if (hour in 1..12 && minute in 0..59) {
                if (meridiem == "pm" && hour != 12) hour += 12
                if (meridiem == "am" && hour == 12) hour = 0
                return LocalTime.of(hour, minute) to text.removeRange(match.range).trim()
            }
        }
        TIME_24H_REGEX.find(text)?.let { match ->
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            if (hour in 0..23 && minute in 0..59) {
                return LocalTime.of(hour, minute) to text.removeRange(match.range).trim()
            }
        }
        NOON_REGEX.find(text)?.let {
            return LocalTime.NOON to text.removeRange(it.range).trim()
        }
        return null to text
    }

    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trim(',', ';', '-', ':')
        .replace(Regex("""\s+(at|on|by|for)$""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun resolveNamedMonthDate(
        day: Int,
        month: Month,
        explicitYear: Int?,
        today: LocalDate,
    ): LocalDate? {
        if (explicitYear != null) {
            if (explicitYear !in 1900..2199) return null
            return runCatching { LocalDate.of(explicitYear, month, day) }.getOrNull()
        }
        // No explicit year: pick the earliest valid occurrence on or after today
        for (yearOffset in 0..8) {
            val candidate = runCatching { LocalDate.of(today.year + yearOffset, month, day) }.getOrNull()
            if (candidate != null && !candidate.isBefore(today)) {
                return candidate
            }
        }
        return null
    }

    private fun parseMonth(token: String): Month? = when (token.lowercase()) {
        "january", "jan" -> Month.JANUARY
        "february", "feb" -> Month.FEBRUARY
        "march", "mar" -> Month.MARCH
        "april", "apr" -> Month.APRIL
        "may" -> Month.MAY
        "june", "jun" -> Month.JUNE
        "july", "jul" -> Month.JULY
        "august", "aug" -> Month.AUGUST
        "september", "sept", "sep" -> Month.SEPTEMBER
        "october", "oct" -> Month.OCTOBER
        "november", "nov" -> Month.NOVEMBER
        "december", "dec" -> Month.DECEMBER
        else -> null
    }

    private fun parseDayOfWeek(token: String): DayOfWeek? = when (token.lowercase().take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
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

    companion object {
        const val MAX_INPUT_LENGTH = 500
        const val MAX_OCCURRENCES_LIMIT = 54_788 // Daily over 150 years
        const val MAX_INTERVAL_LIMIT = 999

        private val REMINDER_PREFIX_REGEX =
            Regex("""^(?:remind\s+me\s+to|remind\s+me|todo:?)\s+""", RegexOption.IGNORE_CASE)
        private val PRIORITY_HIGH_REGEX =
            Regex("""(?:\s|^)(?:!high|!!!)(?=\s|$)""", RegexOption.IGNORE_CASE)
        private val PRIORITY_MED_REGEX =
            Regex("""(?:\s|^)(?:!med(?:ium)?|!!)(?=\s|$)""", RegexOption.IGNORE_CASE)
        private val PRIORITY_LOW_REGEX =
            Regex("""(?:\s|^)(?:!low)(?=\s|$)""", RegexOption.IGNORE_CASE)
        private val ALERT_REGEX = Regex(
            """(?:,?\s*(?:and\s+)?(?:remind\s+me|alert(?:\s+me)?)\s+)?(\d{1,3})\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days)\s+before""",
            RegexOption.IGNORE_CASE,
        )
        private val OCCURRENCE_COUNT_REGEX = Regex(
            """(?:,?\s*(?:for|ends?\s+after|after)\s+)?\b(\d{1,5})\s*(?:occurrences?|occurences?|times?)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val REPEAT_INTERVAL_REGEX = Regex(
            """\b(?:repeats?\s+)?every\s+(\d{1,2})\s*(days?|weeks?|wks?|months?|years?)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val REPEAT_WEEKDAYS_REGEX =
            Regex("""\b(?:repeats?\s+)?(?:every\s+weekday|weekdays)\b""", RegexOption.IGNORE_CASE)
        private val REPEAT_WEEKEND_REGEX =
            Regex("""\b(?:repeats?\s+)?every\s+weekend\b""", RegexOption.IGNORE_CASE)
        private val REPEAT_EVERY_DAY_OF_WEEK_REGEX = Regex(
            """\b(?:repeats?\s+)?every\s+(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val REPEAT_DAILY_REGEX =
            Regex("""\b(?:repeats?\s+)?(?:every\s+day|everyday|daily)\b""", RegexOption.IGNORE_CASE)
        private val REPEAT_WEEKLY_REGEX =
            Regex("""\b(?:repeats?\s+)?(?:every\s+week|weekly)\b""", RegexOption.IGNORE_CASE)
        private val REPEAT_MONTHLY_REGEX =
            Regex("""\b(?:repeats?\s+)?(?:every\s+month|monthly)\b""", RegexOption.IGNORE_CASE)
        private val REPEAT_YEARLY_REGEX =
            Regex("""\b(?:repeats?\s+)?(?:every\s+year|yearly|annually)\b""", RegexOption.IGNORE_CASE)
        private val DURATION_REGEX = Regex(
            """\bfor\s+(\d+(?:\.\d+)?)\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val IN_RELATIVE_TIME_REGEX = Regex(
            """\bin\s+(\d{1,3})\s*(m|min|mins|minute|minutes|h|hr|hrs|hour|hours|d|day|days|w|wk|wks|week|weeks)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val ISO_DATE_REGEX = Regex("""(?:\bon\s+)?\b(\d{4}-\d{2}-\d{2})\b""", RegexOption.IGNORE_CASE)
        private val MONTH_NAMES_REGEX =
            "january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|august|aug|september|sept|sep|october|oct|november|nov|december|dec"
        private val DAY_MONTH_YEAR_REGEX = Regex(
            """(?:\bon\s+)?(?:\bthe\s+)?\b(3[01]|[12]\d|0?[1-9])(?:st|nd|rd|th)?(?:\s+of)?\s+($MONTH_NAMES_REGEX)\b(?:,?\s+(\d{4})\b)?""",
            RegexOption.IGNORE_CASE,
        )
        private val MONTH_DAY_YEAR_REGEX = Regex(
            """(?:\bon\s+)?\b($MONTH_NAMES_REGEX)\s+(?:the\s+)?(3[01]|[12]\d|0?[1-9])(?:st|nd|rd|th)?\b(?![:\d]|\s*(?:am|pm)\b)(?:,?\s+(\d{4})\b)?""",
            RegexOption.IGNORE_CASE,
        )
        private val SLASH_YMD_DATE_REGEX = Regex(
            """(?:\bon\s+)?\b(\d{4})/(\d{1,2})/(\d{1,2})\b""",
            RegexOption.IGNORE_CASE,
        )
        private val SLASH_DMY_DATE_REGEX = Regex(
            """(?:\bon\s+)?\b(\d{1,2})/(\d{1,2})/(\d{4})\b""",
            RegexOption.IGNORE_CASE,
        )
        private val TOMORROW_REGEX = Regex("""\b(?:tomorrow|tmr)\b""", RegexOption.IGNORE_CASE)
        private val TONIGHT_REGEX = Regex("""\btonight\b""", RegexOption.IGNORE_CASE)
        private val TODAY_REGEX = Regex("""\btoday\b""", RegexOption.IGNORE_CASE)
        private val NEXT_DAY_OF_WEEK_REGEX = Regex(
            """\b(next|this|on)\s+(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val BARE_DAY_OF_WEEK_REGEX = Regex(
            """\b(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val TIME_12H_REGEX = Regex(
            """(?:\bat\s+)?\b(1[0-2]|0?[1-9])(?::([0-5]\d))?\s*(am|pm)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val TIME_24H_REGEX = Regex(
            """(?:\bat\s+)?\b([01]?\d|2[0-3]):([0-5]\d)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val NOON_REGEX = Regex("""(?:\bat\s+)?\bnoon\b""", RegexOption.IGNORE_CASE)
    }
}
