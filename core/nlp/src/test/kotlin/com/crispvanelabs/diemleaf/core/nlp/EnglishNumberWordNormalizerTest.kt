package com.crispvanelabs.diemleaf.core.nlp

import org.junit.Assert.assertEquals
import org.junit.Test

class EnglishNumberWordNormalizerTest {

    @Test
    fun normalizesSpokenClockTimes() {
        assertEquals("2:30 pm", EnglishNumberWordNormalizer.normalize("two thirty pm"))
        assertEquals("2:30 pm", EnglishNumberWordNormalizer.normalize("two-thirty p.m."))
        assertEquals("9:05 am", EnglishNumberWordNormalizer.normalize("nine oh five am"))
        assertEquals("10 am", EnglishNumberWordNormalizer.normalize("ten o'clock am"))
        assertEquals("2:30 pm", EnglishNumberWordNormalizer.normalize("half past two pm"))
        assertEquals("3:15 pm", EnglishNumberWordNormalizer.normalize("quarter past three pm"))
        assertEquals("3:45 pm", EnglishNumberWordNormalizer.normalize("quarter to four pm"))
    }

    @Test
    fun normalizesFortyAndFourtyMinuteVariantsAndHours() {
        assertEquals("45 minutes", EnglishNumberWordNormalizer.normalize("forty five minutes"))
        assertEquals("45 minutes", EnglishNumberWordNormalizer.normalize("fourty five minutes"))
        assertEquals("45 minutes", EnglishNumberWordNormalizer.normalize("forty-five minutes"))
        assertEquals("2 hours", EnglishNumberWordNormalizer.normalize("two hours"))
        assertEquals("30 minutes", EnglishNumberWordNormalizer.normalize("half an hour"))
        assertEquals("1.5 hours", EnglishNumberWordNormalizer.normalize("one and a half hours"))
        assertEquals("1 hour", EnglishNumberWordNormalizer.normalize("an hour"))
    }

    @Test
    fun normalizesFullWordOnlySentence() {
        val raw = "Dentist next Thursday two thirty pm for fourty five minutes, remind me two hours before"
        val expected = "Dentist next Thursday 2:30 pm for 45 minutes, remind me 2 hours before"
        assertEquals(expected, EnglishNumberWordNormalizer.normalize(raw))
    }

    @Test
    fun plainEnglishDurationParserCalculatesCompoundWordDurations() {
        assertEquals(java.time.Duration.ofMinutes(60), PlainEnglishDurationParser.parse("one hour"))
        assertEquals(java.time.Duration.ofMinutes(45), PlainEnglishDurationParser.parse("forty five minutes"))
        assertEquals(java.time.Duration.ofMinutes(45), PlainEnglishDurationParser.parse("fourty five minutes"))
        assertEquals(java.time.Duration.ofMinutes(150), PlainEnglishDurationParser.parse("two hours thirty minutes"))
        assertEquals(java.time.Duration.ofMinutes(90), PlainEnglishDurationParser.parse("one and a half hours"))
        assertEquals(null, PlainEnglishDurationParser.parse("60 minutes"))
    }

    @Test
    fun parsesWordNumbersOccurrencesAndMonthYearNaturalLanguageJumps() {
        assertEquals("repeat daily for 5 occurrences", EnglishNumberWordNormalizer.normalize("repeat daily for five occurences"))
        assertEquals(5, EnglishNumberWordNormalizer.parseNumberOrWords("five"))
        assertEquals(2027, EnglishNumberWordNormalizer.parseNumberOrWords("twenty twenty seven"))
        assertEquals(2027, EnglishNumberWordNormalizer.parseNumberOrWords("two thousand and twenty seven"))

        val baseMonth = java.time.YearMonth.of(2026, 12)
        assertEquals(java.time.YearMonth.of(2026, 3), MonthYearJumpParser.parseMonthJump("March", baseMonth, baseMonth))
        assertEquals(java.time.YearMonth.of(2026, 3), MonthYearJumpParser.parseMonthJump("three", baseMonth, baseMonth))
        assertEquals(java.time.YearMonth.of(2026, 3), MonthYearJumpParser.parseMonthJump("3", baseMonth, baseMonth))
        assertEquals(java.time.YearMonth.of(2027, 1), MonthYearJumpParser.parseMonthJump("next month", baseMonth, baseMonth))
        assertEquals(2028, MonthYearJumpParser.parseYearJump("twenty twenty eight", 2026, 2026))
        assertEquals(2030, MonthYearJumpParser.parseYearJump("2030", 2026, 2026))
        assertEquals(2027, MonthYearJumpParser.parseYearJump("next year", 2026, 2026))
    }

    @Test
    fun normalizesSpokenCardinalAndOrdinalNamedMonthDatesAndFutureYears() {
        assertEquals(
            "Pick up Ethan from school on 27 January 2027 at 2:55 pm",
            EnglishNumberWordNormalizer.normalize(
                "Pick up Ethan from school on twenty seven January 2027 at two fifty five pm",
            ),
        )
        assertEquals(
            "Pick up Ethan from school on 27 January 2027 at 2:55 pm",
            EnglishNumberWordNormalizer.normalize(
                "Pick up Ethan from school on twenty seventh January 2027 at two fifty five pm",
            ),
        )
        assertEquals(
            "Meeting on 27 January 2027",
            EnglishNumberWordNormalizer.normalize("Meeting on the twenty-seventh of January twenty twenty seven"),
        )
        assertEquals(
            "Dentist on January 27 2027 at 9 am",
            EnglishNumberWordNormalizer.normalize("Dentist on January twenty seventh 2027 at nine am"),
        )
        assertEquals(27, EnglishNumberWordNormalizer.parseNumberOrWords("twenty seventh"))
        assertEquals(31, EnglishNumberWordNormalizer.parseNumberOrWords("thirty first"))
        assertEquals(20, EnglishNumberWordNormalizer.parseNumberOrWords("twentieth"))
    }
}
