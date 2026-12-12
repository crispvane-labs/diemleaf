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
}
