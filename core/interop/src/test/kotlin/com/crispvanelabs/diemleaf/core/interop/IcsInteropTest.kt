package com.crispvanelabs.diemleaf.core.interop

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.io.ByteArrayInputStream

class IcsInteropTest {

    @Test
    fun roundTripExportsAndImportsVEventAndVTodo() {
        val utc = ZoneId.of("UTC")
        val items = listOf(
            ScheduleItem(
                id = "evt-1",
                collectionId = "personal",
                kind = ItemKind.EVENT,
                title = "Dentist, Suite 4",
                notes = "Bring insurance card",
                locationText = "Sydney CBD",
                startInstant = Instant.parse("2026-12-17T03:30:00Z"),
                endInstant = Instant.parse("2026-12-17T04:15:00Z"),
                zoneId = utc,
                rrule = "FREQ=YEARLY",
            ),
            ScheduleItem(
                id = "rem-1",
                collectionId = "personal",
                kind = ItemKind.REMINDER,
                title = "Pay rent",
                startInstant = Instant.parse("2026-12-20T09:00:00Z"),
                zoneId = utc,
                priority = Priority.HIGH,
            ),
        )

        val ics = IcsExporter.export(items)
        val imported = IcsImporter.import(ics, defaultCollectionId = "personal", zoneId = utc)

        assertEquals(0, imported.skippedCount)
        assertEquals(2, imported.items.size)
        assertEquals("Dentist, Suite 4", imported.items[0].title)
        assertEquals(ItemKind.EVENT, imported.items[0].kind)
        assertEquals("FREQ=YEARLY", imported.items[0].rrule)
        assertEquals("Pay rent", imported.items[1].title)
        assertEquals(ItemKind.REMINDER, imported.items[1].kind)
        assertEquals(Priority.HIGH, imported.items[1].priority)
    }

    @Test
    fun stripsHtmlAndScriptTagsFromUntrustedIcsInput() {
        val maliciousIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:evil-1
            SUMMARY:<script>alert(1)</script>Team Sync
            DESCRIPTION:<b>Agenda</b>: review plan
            DTSTART:20261215T090000Z
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val result = IcsImporter.import(maliciousIcs)
        assertEquals(1, result.items.size)
        assertFalse(result.items[0].title.contains("<script>"))
        assertEquals("alert(1)Team Sync", result.items[0].title)
        assertEquals("Agenda: review plan", result.items[0].notes)
    }

    @Test
    fun importedUidCannotBecomeAPathAndTzidPreservesItsLocalTime() {
        val result = IcsImporter.import(
            """
                BEGIN:VCALENDAR
                BEGIN:VEVENT
                UID:../../outside@evil
                SUMMARY:Appointment
                DTSTART;TZID=America/Los_Angeles:20261215T090000
                END:VEVENT
                END:VCALENDAR
            """.trimIndent(),
            zoneId = ZoneId.of("UTC"),
        )

        val item = result.items.single()
        assertEquals(true, item.id.matches(Regex("""[0-9a-f-]{36}""")))
        assertEquals(
            Instant.parse("2026-12-15T17:00:00Z"),
            item.startInstant,
        )
    }

    @Test
    fun boundedReaderAcceptsTheLimitAndRejectsOneExtraByte() {
        assertEquals(
            "1234",
            IcsImporter.readBounded(ByteArrayInputStream("1234".toByteArray()), maxBytes = 4)
                .toString(Charsets.UTF_8),
        )
        assertThrows(IllegalArgumentException::class.java) {
            IcsImporter.readBounded(ByteArrayInputStream("12345".toByteArray()), maxBytes = 4)
        }
    }

    @Test
    fun rejectsOversizedIcsPayloadAbove10Mb() {
        val oversized = "A".repeat(IcsImporter.MAX_ICS_BYTES + 10)
        assertThrows(IllegalArgumentException::class.java) {
            IcsImporter.import(oversized)
        }
    }
}
