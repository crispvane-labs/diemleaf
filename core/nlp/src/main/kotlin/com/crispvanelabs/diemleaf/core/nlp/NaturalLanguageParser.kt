package com.crispvanelabs.diemleaf.core.nlp

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

enum class ParseProvenance {
    DETERMINISTIC_LOCAL,
    ON_DEVICE_AI,
}

data class ParsedDraft(
    val rawInput: String,
    val normalizedInput: String = rawInput,
    val title: String,
    val kind: ItemKind,
    val startInstant: Instant?,
    val endInstant: Instant?,
    val zoneId: ZoneId,
    val isAllDay: Boolean,
    val rrule: String?,
    val priority: Priority,
    val alertOffsetsMinutes: List<Int>,
    val hasExplicitDateOrTime: Boolean = startInstant != null || rrule != null,
    val provenance: ParseProvenance = ParseProvenance.DETERMINISTIC_LOCAL,
)

interface NaturalLanguageParser {
    suspend fun parse(
        input: String,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): ParsedDraft
}
