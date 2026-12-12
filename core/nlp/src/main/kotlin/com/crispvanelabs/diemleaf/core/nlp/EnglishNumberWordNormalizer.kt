package com.crispvanelabs.diemleaf.core.nlp

/**
 * Normalizes spoken / word-only English times, durations, occurrence counts, years, and numeric
 * quantities into canonical numeric forms so users can type in English words and/or numbers.
 *
 * Examples:
 * - "two thirty pm" -> "2:30 pm"
 * - "fourty five minutes" / "forty five minutes" -> "45 minutes"
 * - "two hours" -> "2 hours"
 * - "five occurrences" / "five occurences" -> "5 occurrences"
 * - parseNumberOrWords("five") -> 5, parseNumberOrWords("twenty twenty seven") -> 2027
 */
object EnglishNumberWordNormalizer {

    private val ONES = mapOf(
        "zero" to 0,
        "oh" to 0,
        "o" to 0,
        "one" to 1,
        "two" to 2,
        "three" to 3,
        "four" to 4,
        "five" to 5,
        "six" to 6,
        "seven" to 7,
        "eight" to 8,
        "nine" to 9,
    )

    private val TEENS = mapOf(
        "ten" to 10,
        "eleven" to 11,
        "twelve" to 12,
        "thirteen" to 13,
        "fourteen" to 14,
        "fifteen" to 15,
        "sixteen" to 16,
        "seventeen" to 17,
        "eighteen" to 18,
        "nineteen" to 19,
    )

    private val TENS = mapOf(
        "twenty" to 20,
        "thirty" to 30,
        "forty" to 40,
        "fourty" to 40, // Common spelling variant supported intentionally
        "fifty" to 50,
        "sixty" to 60,
        "seventy" to 70,
        "eighty" to 80,
        "ninety" to 90,
    )

    private val ORDINALS_1_TO_12 = mapOf(
        "first" to 1,
        "1st" to 1,
        "second" to 2,
        "2nd" to 2,
        "third" to 3,
        "3rd" to 3,
        "fourth" to 4,
        "4th" to 4,
        "fifth" to 5,
        "5th" to 5,
        "sixth" to 6,
        "6th" to 6,
        "seventh" to 7,
        "7th" to 7,
        "eighth" to 8,
        "8th" to 8,
        "ninth" to 9,
        "9th" to 9,
        "tenth" to 10,
        "10th" to 10,
        "eleventh" to 11,
        "11th" to 11,
        "twelfth" to 12,
        "twelveth" to 12,
        "12th" to 12,
    )

    private val HOURS_WORDS =
        "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve"

    private val TENS_WORDS =
        "twenty|thirty|forty|fourty|fifty|sixty|seventy|eighty|ninety"

    private val ONES_1_TO_9 =
        "one|two|three|four|five|six|seven|eight|nine"

    private val TEENS_WORDS =
        "ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen"

    private val MINUTE_1_TO_59_PHRASE =
        "(?:(?:twenty|thirty|forty|fourty|fifty)(?:[\\s-]+(?:$ONES_1_TO_9))?|(?:$TEENS_WORDS)|(?:oh|o)[\\s-]+(?:$ONES_1_TO_9))"

    private val NUMBER_1_TO_99_PHRASE =
        "(?:(?:$TENS_WORDS)(?:[\\s-]+(?:$ONES_1_TO_9))?|(?:$TEENS_WORDS)|(?:$ONES_1_TO_9))"

    private val NUMBER_1_TO_999_PHRASE =
        "(?:(?:$ONES_1_TO_9)\\s+hundred(?:\\s+and)?(?:\\s+$NUMBER_1_TO_99_PHRASE)?|$NUMBER_1_TO_99_PHRASE)"

    private val NUMBER_1_TO_99999_PHRASE =
        "(?:$NUMBER_1_TO_99_PHRASE\\s+thousand(?:\\s+and)?(?:\\s+$NUMBER_1_TO_999_PHRASE)?|$NUMBER_1_TO_999_PHRASE)"

    private val MERIDIEM_REGEX = Regex("""\b([ap])\.?\s*m\.?(?![A-Za-z])""", RegexOption.IGNORE_CASE)

    private val HALF_PAST_REGEX = Regex(
        """\bhalf\s+past\s+($HOURS_WORDS)\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val QUARTER_PAST_REGEX = Regex(
        """\bquarter\s+past\s+($HOURS_WORDS)\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val QUARTER_TO_REGEX = Regex(
        """\bquarter\s+to\s+($HOURS_WORDS)\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SPOKEN_HOUR_MINUTE_MERIDIEM_REGEX = Regex(
        """\b($HOURS_WORDS)[\s-]+($MINUTE_1_TO_59_PHRASE)\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SPOKEN_HOUR_OCLOCK_MERIDIEM_REGEX = Regex(
        """\b($HOURS_WORDS)(?:\s+o['’]?clock)?\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val HALF_AN_HOUR_REGEX = Regex(
        """\bhalf\s+an\s+hour\b""",
        RegexOption.IGNORE_CASE,
    )

    private val ONE_AND_A_HALF_HOURS_REGEX = Regex(
        """\b($NUMBER_1_TO_99_PHRASE)\s+and\s+a\s+half\s+(hours?|hrs?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val ARTICLE_UNIT_REGEX = Regex(
        """\b(?:an?)\s+(minute|min|hour|hr|day|week|wk|month|year|occurrence|occurence|time)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val NUMBER_BEFORE_UNIT_REGEX = Regex(
        """\b($NUMBER_1_TO_99999_PHRASE)\s+(minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w|months?|years?|occurrences?|occurences?|times?)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val ONCE_TWICE_THRICE_REGEX = Regex(
        """\b(once|twice|thrice)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun normalize(input: String): String {
        var text = input

        // Normalize "p.m." / "a.m." -> "pm" / "am"
        text = MERIDIEM_REGEX.replace(text) { match ->
            "${match.groupValues[1].lowercase()}m"
        }

        // Half/quarter past/to hour (e.g., "half past two pm" -> "2:30 pm")
        text = HALF_PAST_REGEX.replace(text) { match ->
            val hour = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            val mer = match.groupValues[2].lowercase()
            "$hour:30 $mer"
        }
        text = QUARTER_PAST_REGEX.replace(text) { match ->
            val hour = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            val mer = match.groupValues[2].lowercase()
            "$hour:15 $mer"
        }
        text = QUARTER_TO_REGEX.replace(text) { match ->
            val targetHour = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            val prevHour = if (targetHour == 1) 12 else targetHour - 1
            val mer = match.groupValues[2].lowercase()
            "$prevHour:45 $mer"
        }

        // Spoken hour + minute + am/pm (e.g., "two thirty pm" -> "2:30 pm", "nine oh five am" -> "9:05 am")
        text = SPOKEN_HOUR_MINUTE_MERIDIEM_REGEX.replace(text) { match ->
            val hour = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            val minute = parseWordNumber(match.groupValues[2]) ?: return@replace match.value
            if (hour !in 1..12 || minute !in 0..59) return@replace match.value
            val mer = match.groupValues[3].lowercase()
            val minPadded = minute.toString().padStart(2, '0')
            "$hour:$minPadded $mer"
        }

        // Spoken hour (+ optional o'clock) + am/pm (e.g., "two pm" -> "2 pm", "nine o'clock am" -> "9 am")
        text = SPOKEN_HOUR_OCLOCK_MERIDIEM_REGEX.replace(text) { match ->
            val hour = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            if (hour !in 1..12) return@replace match.value
            val mer = match.groupValues[2].lowercase()
            "$hour $mer"
        }

        // Special duration phrases
        text = HALF_AN_HOUR_REGEX.replace(text, "30 minutes")
        text = ONE_AND_A_HALF_HOURS_REGEX.replace(text) { match ->
            val base = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            "${base}.5 hours"
        }

        // "an hour" / "a day" -> "1 hour" / "1 day"
        text = ARTICLE_UNIT_REGEX.replace(text) { match ->
            "1 ${match.groupValues[1]}"
        }

        // Word numbers before units ("forty five minutes", "five occurrences", "five occurences", "three times")
        text = NUMBER_BEFORE_UNIT_REGEX.replace(text) { match ->
            val num = parseNumberOrWords(match.groupValues[1]) ?: return@replace match.value
            val rawUnit = match.groupValues[2]
            val normalizedUnit = if (rawUnit.lowercase().startsWith("occurence")) {
                "occurrences"
            } else {
                rawUnit
            }
            "$num $normalizedUnit"
        }

        text = ONCE_TWICE_THRICE_REGEX.replace(text) { match ->
            when (match.groupValues[1].lowercase()) {
                "once" -> "1 time"
                "twice" -> "2 times"
                "thrice" -> "3 times"
                else -> match.value
            }
        }

        return text
    }

    /**
     * Parses digits OR English number words (0..9999, ordinals 1st..12th, and spoken years like
     * "twenty twenty six", "two thousand and twenty seven", "nineteen ninety nine").
     */
    fun parseNumberOrWords(raw: String): Int? {
        val cleaned = raw.lowercase()
            .trim()
            .replace(",", "")
        if (cleaned.isEmpty()) return null

        cleaned.toIntOrNull()?.let { return it }
        ORDINALS_1_TO_12[cleaned]?.let { return it }

        val tokens = cleaned
            .split(Regex("""[\s-]+"""))
            .filter { it.isNotBlank() && it != "and" }
        if (tokens.isEmpty()) return null

        // Single token
        if (tokens.size == 1) {
            val t = tokens[0]
            return ONES[t] ?: TEENS[t] ?: TENS[t] ?: ORDINALS_1_TO_12[t]
        }

        // Standard cardinal evaluation (supports thousands + hundreds + tens + ones)
        parseStandardCardinalTokens(tokens)?.let { return it }

        // Spoken year pair pattern (e.g. "twenty twenty six" -> 2026, "nineteen ninety nine" -> 1999,
        // "twenty oh five" -> 2005, "twenty thirty" -> 2030)
        val century = when {
            TEENS[tokens[0]] != null -> TEENS[tokens[0]]!! // 19
            TENS[tokens[0]] != null -> TENS[tokens[0]]!!   // 20
            else -> null
        }
        if (century != null && century in 19..21) {
            val rest = tokens.drop(1)
            val tail = parseTwoPartSubHundred(rest)
            if (tail != null && tail in 0..99) {
                return century * 100 + tail
            }
        }

        return null
    }

    private fun parseStandardCardinalTokens(tokens: List<String>): Int? {
        var total = 0
        var current = 0
        for (token in tokens) {
            when {
                ONES[token] != null -> {
                    if (current % 10 != 0) return null
                    current += ONES[token]!!
                }
                TEENS[token] != null -> {
                    if (current % 100 != 0) return null
                    current += TEENS[token]!!
                }
                TENS[token] != null -> {
                    if (current % 100 != 0) return null
                    current += TENS[token]!!
                }
                token == "hundred" -> {
                    if (current == 0) current = 1
                    current *= 100
                }
                token == "thousand" -> {
                    if (current == 0) current = 1
                    total += current * 1000
                    current = 0
                }
                else -> return null
            }
        }
        return total + current
    }

    private fun parseTwoPartSubHundred(tokens: List<String>): Int? = when (tokens.size) {
        1 -> {
            val t = tokens[0]
            ONES[t] ?: TEENS[t] ?: TENS[t]
        }
        2 -> {
            val first = tokens[0]
            val second = tokens[1]
            when {
                (first == "oh" || first == "o" || first == "zero") && ONES[second] != null -> ONES[second]
                TENS[first] != null && ONES[second] != null -> TENS[first]!! + ONES[second]!!
                else -> null
            }
        }
        else -> null
    }

    internal fun parseWordNumber(phrase: String): Int? = parseNumberOrWords(phrase)
}
