package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiemleafTextFieldBoundsRegistryTest {

    @Test
    fun tracksMultipleTextFieldBoundsAndActiveFocusCleanly() {
        val registry = DiemleafTextFieldBoundsRegistry()
        val titleKey = "title"
        val tagKey = "tag"

        assertFalse(registry.hasActiveFocus())
        assertFalse(registry.containsWindowPoint(Offset(50f, 50f)))

        registry.updateBounds(titleKey, Rect(left = 20f, top = 40f, right = 300f, bottom = 120f))
        registry.updateBounds(tagKey, Rect(left = 20f, top = 200f, right = 300f, bottom = 260f))

        registry.setFocused(titleKey, true)
        assertTrue(registry.hasActiveFocus())

        // Inside either textbox -> keep keyboard visible
        assertTrue(registry.containsWindowPoint(Offset(100f, 80f)))
        assertTrue(registry.containsWindowPoint(Offset(150f, 230f)))

        // Outside all textboxes -> dismiss keyboard
        assertFalse(registry.containsWindowPoint(Offset(150f, 160f)))
        assertFalse(registry.containsWindowPoint(Offset(10f, 80f)))

        // Blur and disposal clean up state
        registry.setFocused(titleKey, false)
        assertFalse(registry.hasActiveFocus())

        registry.remove(titleKey)
        assertFalse(registry.containsWindowPoint(Offset(100f, 80f)))
        assertTrue(registry.containsWindowPoint(Offset(150f, 230f)))
    }
}
