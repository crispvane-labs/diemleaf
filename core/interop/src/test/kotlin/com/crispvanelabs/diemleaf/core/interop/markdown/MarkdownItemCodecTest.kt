package com.crispvanelabs.diemleaf.core.interop.markdown

import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledDraftNote
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.model.Subtask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class MarkdownItemCodecTest {

    @Test
    fun roundTripsCalendarEventAndSubtasksViaMarkdown() {
        val zone = ZoneId.of("Australia/Sydney")
        val item = ScheduleItem(
            id = "a1b2c3d4-0000-0000-0000-000000000001",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Dentist: Checkup",
            notes = "Bring insurance card.",
            locationText = "Suite 4",
            startInstant = Instant.parse("2026-12-17T03:30:00Z"),
            endInstant = Instant.parse("2026-12-17T04:15:00Z"),
            zoneId = zone,
            rrule = "FREQ=YEARLY",
            priority = Priority.HIGH,
            isFlagged = true,
            tags = listOf("health", "work"),
            alerts = listOf(AlertRule("a1", -120, DeliveryMode.AUDIBLE_VIBRATE_ALARM)),
            subtasks = listOf(
                Subtask("s0", "Pack card", isCompleted = true, sortOrder = 0),
                Subtask("s1", "Confirm time", isCompleted = false, sortOrder = 1),
            ),
        )

        val updatedMs = Instant.parse("2026-12-12T01:35:00Z").toEpochMilli()
        val md = MarkdownItemCodec.serializeItem(item, updatedMs)
        val parsed = MarkdownItemCodec.parseItem(
            markdown = md,
            folderName = MarkdownItemCodec.FOLDER_CALENDAR,
            fallbackFileName = MarkdownItemCodec.fileNameFor(item),
            fallbackModifiedMs = updatedMs,
        )

        assertNotNull(parsed)
        val restored = parsed!!.item
        assertEquals(item.id, restored.id)
        assertEquals(item.title, restored.title)
        assertEquals(item.kind, restored.kind)
        assertEquals(item.notes, restored.notes)
        assertEquals(item.locationText, restored.locationText)
        assertEquals(item.startInstant, restored.startInstant)
        assertEquals(item.endInstant, restored.endInstant)
        assertEquals(item.zoneId, restored.zoneId)
        assertEquals(item.rrule, restored.rrule)
        assertEquals(item.priority, restored.priority)
        assertTrue(restored.isFlagged)
        assertEquals(listOf("health", "work"), restored.tags)
        assertEquals(listOf(-120), restored.alerts.map { it.offsetMinutes })
        assertEquals(DeliveryMode.AUDIBLE_VIBRATE_ALARM, restored.alerts.first().deliveryMode)
        assertEquals(2, restored.subtasks.size)
        assertTrue(restored.subtasks[0].isCompleted)
        assertEquals(updatedMs, parsed.updatedAtMs)
    }

    @Test
    fun mapsFoldersStrictlyToDiemleafSuffixedNamesIncludingUnscheduled() {
        assertEquals("Calendar_Diemleaf", MarkdownItemCodec.targetFolderFor(ItemKind.EVENT))
        assertEquals("Calendar_Diemleaf", MarkdownItemCodec.targetFolderFor(ItemKind.TIME_BLOCK))
        assertEquals("Reminders_Diemleaf", MarkdownItemCodec.targetFolderFor(ItemKind.REMINDER))
        assertEquals("Unscheduled_Diemleaf", MarkdownItemCodec.FOLDER_UNSCHEDULED)
        assertEquals("Settings_Diemleaf", MarkdownItemCodec.FOLDER_SETTINGS)
    }

    @Test
    fun filenamesRemainSingleSafePathComponentsForUntrustedIds() {
        val item = ScheduleItem(
            id = "../../outside",
            collectionId = "personal",
            kind = ItemKind.EVENT,
            title = "Appointment",
            zoneId = ZoneId.of("UTC"),
        )

        val fileName = MarkdownItemCodec.fileNameFor(item)

        assertTrue('/' !in fileName)
        assertTrue('\\' !in fileName)
        assertTrue(fileName.endsWith(".md"))
    }

    @Test
    fun roundTripsSettingsAndDedicatedUnscheduledDiemleafNoteFile() {
        val ts = Instant.parse("2026-12-12T02:00:00Z").toEpochMilli()
        val md = MarkdownItemCodec.serializeSettings(ThemeMode.DARK, ts)
        val parsed = MarkdownItemCodec.parseSettings(md, ts)
        assertNotNull(parsed)
        assertEquals(ThemeMode.DARK, parsed!!.themeMode)
        assertEquals(ts, parsed.updatedAtMs)

        val note = UnscheduledDraftNote("n123456789", "Study biology chapter 4", ts)
        val fileName = MarkdownItemCodec.unscheduledFileNameFor(note)
        val noteMd = MarkdownItemCodec.serializeSingleUnscheduledNote(note)
        val parsedNote = MarkdownItemCodec.parseSingleUnscheduledNote(noteMd, fileName, ts)
        assertNotNull(parsedNote)
        assertEquals("n123456789", parsedNote!!.id)
        assertEquals("Study biology chapter 4", parsedNote.text)
        assertEquals(ts, parsedNote.createdAtMs)
    }

    @Test
    fun normalizesLegacyCompletedRecurringReminderMarkdownBackToActive() {
        val recurringCompletedMd = """
            ---
            id: rem-daily-1
            kind: REMINDER
            title: Daily stretch routine
            collection: inbox
            start: 2026-12-26T10:00:00Z
            zone: Australia/Sydney
            all_day: false
            rrule: FREQ=DAILY
            status: COMPLETED
            completed_at: 2026-12-26T10:05:00Z
            updated_at: 2026-12-26T10:05:00Z
            ---

            # Daily stretch routine
        """.trimIndent()

        val parsedRecurring = MarkdownItemCodec.parseItem(
            markdown = recurringCompletedMd,
            folderName = MarkdownItemCodec.FOLDER_REMINDERS,
            fallbackFileName = "daily-stretch-routine-remdaily.md",
            fallbackModifiedMs = 1L,
        )
        assertNotNull(parsedRecurring)
        assertEquals(ItemStatus.ACTIVE, parsedRecurring!!.item.status)
        assertNull(parsedRecurring.item.completedAt)

        val oneOffCompletedMd = recurringCompletedMd.replace("rrule: FREQ=DAILY\n", "")
        val parsedOneOff = MarkdownItemCodec.parseItem(
            markdown = oneOffCompletedMd,
            folderName = MarkdownItemCodec.FOLDER_REMINDERS,
            fallbackFileName = "daily-stretch-routine-remdaily.md",
            fallbackModifiedMs = 1L,
        )
        assertNotNull(parsedOneOff)
        assertEquals(ItemStatus.COMPLETED, parsedOneOff!!.item.status)
        assertNotNull(parsedOneOff.item.completedAt)
    }
}
