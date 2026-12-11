package com.crispvanelabs.diemleaf.core.nlp

/**
 * Normalizes spoken / word-only English times, durations, and numeric quantities
 * into canonical numeric forms so users can type exclusively in English words.
 *
 * Examples:
 * - "two thirty pm" -> "2:30 pm"
 * - "fourty five minutes" / "forty five minutes" -> "45 minutes"
 * - "two hours" -> "2 hours"
 * - "nine oh five am" -> "9:05 am"
 * - "half an hour" -> "30 minutes"
 * - "one and a half hours" -> "1.5 hours"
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
        """\b(?:an?)\s+(minute|min|hour|hr|day|week|wk)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val NUMBER_BEFORE_UNIT_REGEX = Regex(
        """\b($NUMBER_1_TO_99_PHRASE)\s+(minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w)\b""",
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

        // Word numbers before time units ("forty five minutes" / "fourty five minutes" -> "45 minutes", "two hours" -> "2 hours")
        text = NUMBER_BEFORE_UNIT_REGEX.replace(text) { match ->
            val num = parseWordNumber(match.groupValues[1]) ?: return@replace match.value
            val unit = match.groupValues[2]
            "$num $unit"
        }

        return text
    }

    internal fun parseWordNumber(phrase: String): Int? {
        val tokens = phrase.lowercase()
            .trim()
            .split(Regex("""[\s-]+"""))
            .filter { it.isNotBlank() }

        return when (tokens.size) {
            1 -> {
                val t = tokens[0]
                ONES[t] ?: TEENS[t] ?: TENS[t]
            }
            2 -> {
                val first = tokens[0]
                val second = tokens[1]
                when {
                    (first == "oh" || first == "o") && ONES[second] != null -> ONES[second]
                    TENS[first] != null && ONES[second] != null -> TENS[first]!! + ONES[second]!!
                    else -> null
                }
            }
            else -> null
        }
    }
}
