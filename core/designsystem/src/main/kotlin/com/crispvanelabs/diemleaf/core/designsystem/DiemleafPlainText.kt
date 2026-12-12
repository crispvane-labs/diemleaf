package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer

/**
 * Plain-text-only input options across Diemleaf:
 * - Disables IME auto-correct / emoticon substitution (`autoCorrectEnabled = false`)
 * - Preserves sentence-case capitalization on prose inputs and literal case on search/command inputs
 * - Strips graphical emoji / visual emoticons while keeping ASCII `:)` and literal URLs inert
 */
object DiemleafPlainText {

    fun sentenceKeyboardOptions(imeAction: ImeAction = ImeAction.Default): KeyboardOptions =
        KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = imeAction,
        )

    fun commandKeyboardOptions(imeAction: ImeAction = ImeAction.Search): KeyboardOptions =
        KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = imeAction,
        )

    fun sanitize(raw: String): String = PlainTextSanitizer.sanitize(raw)

    fun sanitizeValue(value: TextFieldValue): TextFieldValue {
        val raw = value.text
        if (raw.isEmpty()) return value
        val normalized = raw
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val keptBefore = IntArray(normalized.length + 1)
        val filtered = PlainTextSanitizer.stripVisualEmojiAndControls(normalized, keptBefore)
        if (filtered == raw) return value
        fun mapIdx(idx: Int): Int = keptBefore[idx.coerceIn(0, normalized.length)]
        return TextFieldValue(
            text = filtered,
            selection = TextRange(mapIdx(value.selection.start), mapIdx(value.selection.end)),
        )
    }
}
