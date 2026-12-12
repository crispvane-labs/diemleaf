package com.crispvanelabs.diemleaf.core.nlp

import java.time.Duration

/**
 * Parses plain-text English natural-language durations (e.g. "one hour",
 * "forty five minutes", "fourty five minutes", "two hours thirty minutes",
 * "half an hour", "one and a half hours", "two days") into a [Duration].
 *
 * Strictly rejects digits so the Calendar Event Editor duration textbox enforces
 * plain-text English words only while auto-updating the end date & end time.
 */
object PlainEnglishDurationParser {

    private val DIGIT_REGEX = Regex("""\d""")
    private val NORMALIZED_CHUNK_REGEX = Regex(
        """(\d+(?:\.\d+)?)\s*(minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w)\b""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Strips any non-letter / non-space / non-hyphen characters so a plain-English
     * duration field accepts plain text English words only.
     */
    fun filterPlainEnglishInput(raw: String): String =
        raw.filter { it.isLetter() || it == ' ' || it == '-' || it == '\'' }

    fun parse(plainEnglishText: String): Duration? {
        val trimmed = plainEnglishText.trim()
        if (trimmed.isBlank()) return null
        if (DIGIT_REGEX.containsMatchIn(trimmed)) return null

        val normalized = EnglishNumberWordNormalizer.normalize(trimmed)
        val matches = NORMALIZED_CHUNK_REGEX.findAll(normalized).toList()
        if (matches.isEmpty()) return null

        var totalMinutes = 0L
        for (match in matches) {
            val amount = match.groupValues[1].toDoubleOrNull() ?: continue
            val unit = match.groupValues[2].lowercase()
            val mins = when {
                unit.startsWith("w") -> (amount * 7 * 1440).toLong()
                unit.startsWith("d") -> (amount * 1440).toLong()
                unit.startsWith("h") -> (amount * 60).toLong()
                else -> amount.toLong()
            }
            totalMinutes += mins
        }

        return if (totalMinutes > 0L) Duration.ofMinutes(totalMinutes) else null
    }
}
