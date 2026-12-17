package com.crispvanelabs.diemleaf.core.designsystem

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import com.crispvanelabs.diemleaf.core.model.shortcut.DiemleafShortcutAction
import com.crispvanelabs.diemleaf.core.model.shortcut.ShortcutKeyCodec

/**
 * Shared Android KeyEvent <-> canonical ShortcutKeyCodec helper used for:
 * 1. Live hardware keyboard capture in Settings -> Shortcut Keys -> Change.
 * 2. Global shortcut key dispatch in MainActivity.
 */
object DiemleafShortcutKeyMatcher {

    /**
     * Converts a KeyDown hardware keyboard event into a canonical shortcut string (e.g. "Ctrl+K"),
     * or returns null if the key is a bare modifier key or unsupported.
     */
    fun toCanonicalShortcut(event: KeyEvent): String? {
        if (event.type != KeyEventType.KeyDown) return null
        val keyName = keyCodeToName(event.nativeKeyEvent.keyCode) ?: return null
        val parts = mutableListOf<String>()
        if (event.isCtrlPressed) parts += "Ctrl"
        if (event.isAltPressed) parts += "Alt"
        if (event.isShiftPressed) parts += "Shift"
        if (event.isMetaPressed) parts += "Meta"
        parts += keyName
        return ShortcutKeyCodec.normalize(parts.joinToString("+")).ifEmpty { null }
    }

    /**
     * Finds the first [DiemleafShortcutAction] whose assigned binding matches [event],
     * or null if no shortcut is assigned or matched.
     */
    fun findMatchingAction(
        bindings: Map<DiemleafShortcutAction, String>,
        event: KeyEvent,
    ): DiemleafShortcutAction? {
        if (bindings.isEmpty() || event.type != KeyEventType.KeyDown) return null
        val pressed = toCanonicalShortcut(event) ?: return null
        return bindings.entries.firstOrNull { (_, bound) ->
            bound.equals(pressed, ignoreCase = true)
        }?.key
    }

    private fun keyCodeToName(keyCode: Int): String? = when (keyCode) {
        in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z ->
            ('A' + (keyCode - AndroidKeyEvent.KEYCODE_A)).toString()
        in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 ->
            ('0' + (keyCode - AndroidKeyEvent.KEYCODE_0)).toString()
        in AndroidKeyEvent.KEYCODE_F1..AndroidKeyEvent.KEYCODE_F12 ->
            "F${1 + (keyCode - AndroidKeyEvent.KEYCODE_F1)}"
        AndroidKeyEvent.KEYCODE_ESCAPE -> "Esc"
        AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> "Enter"
        AndroidKeyEvent.KEYCODE_TAB -> "Tab"
        AndroidKeyEvent.KEYCODE_SPACE -> "Space"
        AndroidKeyEvent.KEYCODE_DEL -> "Backspace"
        AndroidKeyEvent.KEYCODE_FORWARD_DEL -> "Delete"
        AndroidKeyEvent.KEYCODE_DPAD_UP -> "Up"
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> "Down"
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> "Left"
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> "Right"
        AndroidKeyEvent.KEYCODE_SLASH -> "/"
        AndroidKeyEvent.KEYCODE_MINUS -> "-"
        AndroidKeyEvent.KEYCODE_EQUALS -> "="
        AndroidKeyEvent.KEYCODE_LEFT_BRACKET -> "["
        AndroidKeyEvent.KEYCODE_RIGHT_BRACKET -> "]"
        AndroidKeyEvent.KEYCODE_SEMICOLON -> ";"
        AndroidKeyEvent.KEYCODE_COMMA -> ","
        AndroidKeyEvent.KEYCODE_PERIOD -> "."
        else -> null
    }
}
