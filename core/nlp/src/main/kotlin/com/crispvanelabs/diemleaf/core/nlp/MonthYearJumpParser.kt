package com.crispvanelabs.diemleaf.core.nlp

import java.time.Month
import java.time.YearMonth

/**
 * Parses plain-text English natural language and/or numbers for the Calendar tab's
 * interactive Month and Year jump buttons.
 */
object MonthYearJumpParser {

    const val MIN_SUPPORTED_YEAR = 1970
    const val MAX_SUPPORTED_YEAR = 2100

    private val MONTH_ALIASES: Map<String, Month> = buildMap {
        put("january", Month.JANUARY)
        put("jan", Month.JANUARY)
        put("february", Month.FEBRUARY)
        put("feb", Month.FEBRUARY)
        put("march", Month.MARCH)
        put("mar", Month.MARCH)
        put("april", Month.APRIL)
        put("apr", Month.APRIL)
        put("may", Month.MAY)
        put("june", Month.JUNE)
        put("jun", Month.JUNE)
        put("july", Month.JULY)
        put("jul", Month.JULY)
        put("august", Month.AUGUST)
        put("aug", Month.AUGUST)
        put("september", Month.SEPTEMBER)
        put("sept", Month.SEPTEMBER)
        put("sep", Month.SEPTEMBER)
        put("october", Month.OCTOBER)
        put("oct", Month.OCTOBER)
        put("november", Month.NOVEMBER)
        put("nov", Month.NOVEMBER)
        put("december", Month.DECEMBER)
        put("dec", Month.DECEMBER)
    }

    /**
     * Resolves a target [YearMonth] when jumping to a month from [currentMonth] & [todayMonth].
     * Accepts:
     * - Full or abbreviated month names ("March", "Mar", "Sept", "December")
     * - Numbers 1..12 ("3", "12", "09")
     * - English number/ordinal words ("three", "third", "twelfth", "month 5")
     * - Relative natural language ("this month", "next month", "last month", "previous month", "in two months")
     */
    fun parseMonthJump(
        rawInput: String,
        currentDisplayed: YearMonth,
        todayMonth: YearMonth = YearMonth.now(),
    ): YearMonth? {
        val cleaned = rawInput.trim().lowercase()
            .removePrefix("jump to ")
            .removePrefix("go to ")
            .removePrefix("month ")
            .removeSuffix(" month")
            .trim()
        if (cleaned.isEmpty()) return null

        val fullLower = rawInput.trim().lowercase()
        when (fullLower) {
            "this month", "current month", "now", "today" -> return todayMonth
            "next month" -> return currentDisplayed.plusMonths(1)
            "last month", "previous month", "prev month" -> return currentDisplayed.minusMonths(1)
        }

        val normalized = EnglishNumberWordNormalizer.normalize(fullLower)
        Regex("""\bin\s+(\d{1,2})\s+months?\b""").find(normalized)?.let { m ->
            val delta = m.groupValues[1].toLongOrNull() ?: return null
            return currentDisplayed.plusMonths(delta)
        }
        Regex("""\b(\d{1,2})\s+months?\s+ago\b""").find(normalized)?.let { m ->
            val delta = m.groupValues[1].toLongOrNull() ?: return null
            return currentDisplayed.minusMonths(delta)
        }

        // Direct month name match (supports optional trailing year e.g. "March 2027" or "March")
        val tokens = cleaned.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (tokens.isNotEmpty()) {
            val matchedMonth = MONTH_ALIASES[tokens[0].trimEnd('.', ',')]
            if (matchedMonth != null) {
                val trailingYear = if (tokens.size > 1) {
                    parseYearJump(tokens.drop(1).joinToString(" "), currentDisplayed.year, todayMonth.year)
                } else {
                    null
                }
                val targetYear = trailingYear ?: currentDisplayed.year
                return YearMonth.of(targetYear, matchedMonth)
            }
        }

        // Numeric or word-number month 1..12
        val monthNumber = EnglishNumberWordNormalizer.parseNumberOrWords(cleaned)
        if (monthNumber != null && monthNumber in 1..12) {
            return YearMonth.of(currentDisplayed.year, Month.of(monthNumber))
        }

        return null
    }

    /**
     * Resolves a target year in [MIN_SUPPORTED_YEAR]..[MAX_SUPPORTED_YEAR].
     * Accepts:
     * - 4-digit years ("2026", "2030")
     * - Spoken English years ("twenty twenty seven", "two thousand and twenty seven", "nineteen ninety nine")
     * - Relative natural language ("this year", "next year", "last year", "previous year", "in two years", "3 years ago")
     */
    fun parseYearJump(
        rawInput: String,
        currentDisplayedYear: Int,
        todayYear: Int = YearMonth.now().year,
    ): Int? {
        val fullLower = rawInput.trim().lowercase()
            .removePrefix("jump to ")
            .removePrefix("go to ")
            .removePrefix("year ")
            .trim()
        if (fullLower.isEmpty()) return null

        when (fullLower) {
            "this year", "current year", "now", "today" -> return todayYear.coerceIn(MIN_SUPPORTED_YEAR, MAX_SUPPORTED_YEAR)
            "next year" -> return (currentDisplayedYear + 1).takeIf { it in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR }
            "last year", "previous year", "prev year" -> return (currentDisplayedYear - 1).takeIf { it in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR }
        }

        val normalized = EnglishNumberWordNormalizer.normalize(fullLower)
        Regex("""\bin\s+(\d{1,2})\s+years?\b""").find(normalized)?.let { m ->
            val delta = m.groupValues[1].toIntOrNull() ?: return null
            return (currentDisplayedYear + delta).takeIf { it in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR }
        }
        Regex("""\b(\d{1,2})\s+years?\s+ago\b""").find(normalized)?.let { m ->
            val delta = m.groupValues[1].toIntOrNull() ?: return null
            return (currentDisplayedYear - delta).takeIf { it in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR }
        }

        val parsed = EnglishNumberWordNormalizer.parseNumberOrWords(fullLower)
        if (parsed != null && parsed in MIN_SUPPORTED_YEAR..MAX_SUPPORTED_YEAR) {
            return parsed
        }
        return null
    }
}
