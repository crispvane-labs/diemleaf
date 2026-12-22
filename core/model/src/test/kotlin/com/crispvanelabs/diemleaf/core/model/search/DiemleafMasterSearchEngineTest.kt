package com.crispvanelabs.diemleaf.core.model.search

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiemleafMasterSearchEngineTest {

    private val biologyDoc = DiemleafSearchDocument(
        id = "1",
        title = "Biology Lab Report Review",
        body = "# Chapter 4 Notes\nComplete microscopy section before Friday exam #school/biology",
        relativePath = "Calendar_Diemleaf/biology-lab-report_1.md",
        tags = setOf("school/biology", "exam"),
        dateIso = "2026-12-15",
        isPinned = true,
        isCloudPrivate = true,
        kind = ItemKind.EVENT,
        isRepeating = true,
        priority = Priority.HIGH,
    )

    private val untaggedDraftDoc = DiemleafSearchDocument(
        id = "2",
        title = "Buy notebook refills",
        body = "Plain stationary reminder draft",
        relativePath = "Reminders_Diemleaf/buy-notebook-refills_2.md",
        tags = emptySet(),
        dateIso = "2026-12-10",
        isPinned = false,
        isCloudPrivate = true,
        kind = ItemKind.REMINDER,
        isCompleted = false,
        priority = Priority.LOW,
    )

    @Test
    fun booleanPrecedenceGroupingNegationAndPhraseWork() {
        assertTrue(DiemleafMasterSearchEngine.matches("(biology OR chemistry) \"lab report\" -draft", biologyDoc))
        assertFalse(DiemleafMasterSearchEngine.matches("(biology OR notebook) -draft", untaggedDraftDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("notebook -(archive OR cancelled)", untaggedDraftDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("NOT draft AND biology", biologyDoc))
    }

    @Test
    fun prefixWildcardAndAroundProximityWork() {
        assertTrue(DiemleafMasterSearchEngine.matches("microscop*", biologyDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("complete AROUND(3) friday", biologyDoc))
        assertFalse(DiemleafMasterSearchEngine.matches("complete AROUND(1) exam", biologyDoc))
    }

    @Test
    fun tagTriageAndScopedOperatorsWork() {
        assertTrue(DiemleafMasterSearchEngine.matches("has:tag tag:school/* -tag:archive", biologyDoc))
        assertFalse(DiemleafMasterSearchEngine.matches("has:tag", untaggedDraftDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("is:untagged", untaggedDraftDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("-has:tag", untaggedDraftDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("intitle:\"lab report\" inheader:chapter", biologyDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("inpath:Calendar_Diemleaf ext:md", biologyDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("after:2026-12-12 before:2026-12-20 is:pinned is:repeating priority:high", biologyDoc))
        assertTrue(DiemleafMasterSearchEngine.matches("search: is:reminder is:open", untaggedDraftDoc))
    }

    @Test
    fun failClosedBoundsRejectOversizedOrDeeplyNestedQueries() {
        val oversized = "a ".repeat(1_100)
        assertFalse(DiemleafMasterSearchEngine.matches(oversized, biologyDoc))

        val tooDeep = "(".repeat(35) + "biology" + ")".repeat(35)
        assertFalse(DiemleafMasterSearchEngine.matches(tooDeep, biologyDoc))
    }

    @Test
    fun sortOptionsOrderAlphabeticallyAndByRecency() {
        val rows = listOf(
            "Zebra" to 200L,
            "Alpha" to 300L,
            "Mango" to 100L,
        )
        assertEquals(DiemleafSortOption.DATE_TIME_ASCENDING, DiemleafSortOption.entries[0])
        assertEquals(DiemleafSortOption.DATE_TIME_DESCENDING, DiemleafSortOption.entries[1])
        assertEquals(
            listOf("Mango", "Zebra", "Alpha"),
            DiemleafSortOption.DATE_TIME_ASCENDING.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Alpha", "Zebra", "Mango"),
            DiemleafSortOption.DATE_TIME_DESCENDING.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Alpha", "Mango", "Zebra"),
            DiemleafSortOption.A_TO_Z.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Zebra", "Mango", "Alpha"),
            DiemleafSortOption.Z_TO_A.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Mango", "Zebra", "Alpha"),
            DiemleafSortOption.OLDEST_TO_NEWEST.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Alpha", "Zebra", "Mango"),
            DiemleafSortOption.NEWEST_TO_OLDEST.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
    }

    @Test
    fun dateTimeSortKeepsUndatedItemsLastInBothDirections() {
        val undated = DiemleafSortOption.UNDATED_SORT_EPOCH_MS
        val rows = listOf(
            "Floating" to undated,
            "Morning" to 100L,
            "Evening" to 300L,
        )
        assertEquals(
            listOf("Morning", "Evening", "Floating"),
            DiemleafSortOption.DATE_TIME_ASCENDING.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
        assertEquals(
            listOf("Evening", "Morning", "Floating"),
            DiemleafSortOption.DATE_TIME_DESCENDING.sortList(rows, { it.first }, { it.second }).map { it.first },
        )
    }

    @Test
    fun plainTextSanitizerStripsVisualEmojiButPreservesAsciiAndUrlsAsLiteralText() {
        val input = "Study https://example.org/notes :) \uD83D\uDE00\uD83D\uDD25 ❤\uFE0F #school"
        val clean = PlainTextSanitizer.sanitize(input)
        assertTrue(clean.contains("https://example.org/notes"))
        assertTrue(clean.contains(":)"))
        assertTrue(clean.contains("#school"))
        assertFalse(clean.contains("\uD83D\uDE00"))
        assertFalse(clean.contains("\uD83D\uDD25"))
        assertFalse(clean.contains("\uFE0F"))
    }

    @Test
    fun howToAndSearchReferenceNestedButtonsSortAlphabetically() {
        val howToTitles = DiemleafSearchHelpCatalog.howToGuideSections.map { it.first }
        assertEquals(howToTitles.sortedBy { it.lowercase() }, howToTitles)

        val categories = DiemleafSearchHelpCatalog.operators
            .map { it.category }
            .distinct()
            .sortedBy { it.lowercase() }
        assertEquals(
            listOf(
                "Core Boolean",
                "Date & Schedule Filters",
                "Scoped Fields",
                "Tags & Triage",
                "Wildcard & Proximity",
            ),
            categories,
        )
    }
}
