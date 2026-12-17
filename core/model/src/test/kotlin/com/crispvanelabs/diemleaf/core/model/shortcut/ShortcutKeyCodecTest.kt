package com.crispvanelabs.diemleaf.core.model.shortcut

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutKeyCodecTest {

    @Test
    fun `vanilla default has zero shortcut keys assigned`() {
        assertTrue(DiemleafShortcutAction.vanillaDefaultBindings.isEmpty())
    }

    @Test
    fun `alphabeticalEntries is strictly sorted A to Z by displayName`() {
        val names = DiemleafShortcutAction.alphabeticalEntries.map { it.displayName }
        assertEquals(names.sortedBy { it.lowercase() }, names)
        assertEquals(DiemleafShortcutAction.entries.size, names.size)
    }

    @Test
    fun `normalize canonicalizes modifiers and primary key`() {
        assertEquals("Ctrl+Shift+K", ShortcutKeyCodec.normalize("shift + ctrl + k"))
        assertEquals("Alt+1", ShortcutKeyCodec.normalize("option+1"))
        assertEquals("Ctrl+Alt+Meta+Q", ShortcutKeyCodec.normalize("cmd+alt+control+q"))
        assertEquals("F2", ShortcutKeyCodec.normalize("f2"))
        assertEquals("Esc", ShortcutKeyCodec.normalize("escape"))
        assertEquals("", ShortcutKeyCodec.normalize(""))
        assertEquals("", ShortcutKeyCodec.normalize("Ctrl+Shift"))
        assertEquals("", ShortcutKeyCodec.normalize("Ctrl+A+B"))
    }

    @Test
    fun `parse extracts modifier flags and key`() {
        val parsed = ShortcutKeyCodec.parse("ctrl+alt+s")
        assertEquals(
            ShortcutKeyCodec.ParsedShortcut(
                ctrl = true,
                alt = true,
                shift = false,
                meta = false,
                key = "S",
            ),
            parsed,
        )
        assertNull(ShortcutKeyCodec.parse("   "))
    }
}
