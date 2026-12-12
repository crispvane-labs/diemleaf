package com.crispvanelabs.diemleaf.core.model.util

/**
 * Enforces strict plain-text-only input and display across Diemleaf:
 * 1. Denies graphical emoji / visual emoticon insertion or conversion (strips SMP pictographs,
 *    emoticons, skin-tone modifiers, flags, keycaps, dingbats, and U+FE0F Emoji Variation Selector-16)
 *    while preserving literal ASCII sequences like `:)` or `:-)`, English, CJK, digits, and Markdown.
 * 2. Denies hidden control / object-replacement attachment characters (`U+0000`, `U+FFFC`) and Bidi
 *    spoofing overrides (`U+202A..U+202E`, `U+2066..U+2069`).
 * 3. Keeps URLs (`https://...`, `www....`) as inert literal plain text with zero linkification.
 */
object PlainTextSanitizer {

    private const val ZERO_WIDTH_JOINER = 0x200D

    fun sanitize(raw: String): String {
        if (raw.isEmpty()) return raw
        val normalized = raw
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        return stripVisualEmojiAndControls(normalized, keptBefore = null)
    }

    /**
     * Sanitizes [raw] while filling [keptBefore] (size `raw.length + 1`) so cursor/selection
     * offsets in `TextFieldValue` map cleanly without jumping.
     */
    fun stripVisualEmojiAndControls(raw: String, keptBefore: IntArray?): String {
        if (raw.isEmpty()) {
            if (keptBefore != null && keptBefore.isNotEmpty()) keptBefore[0] = 0
            return raw
        }
        val sb = StringBuilder(raw.length)
        var i = 0
        var previousWasStripped = false
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            val charCount = Character.charCount(cp)
            val strip = if (cp == ZERO_WIDTH_JOINER) {
                val next = i + charCount
                previousWasStripped || (next < raw.length && isForbiddenEmojiOrControl(raw.codePointAt(next)))
            } else {
                isForbiddenEmojiOrControl(cp)
            }
            if (keptBefore != null) {
                for (k in 0 until charCount) {
                    if (i + k < keptBefore.size) keptBefore[i + k] = sb.length
                }
            }
            if (!strip) {
                sb.appendCodePoint(cp)
            }
            previousWasStripped = strip
            i += charCount
        }
        if (keptBefore != null && raw.length < keptBefore.size) {
            keptBefore[raw.length] = sb.length
        }
        return sb.toString()
    }

    fun isForbiddenEmojiOrControl(cp: Int): Boolean {
        return cp == 0xFE0F || // Emoji Presentation Variation Selector-16
            cp == 0x20E3 || // Combining Enclosing Keycap
            cp == 0xFFFC || // Object Replacement Character (inline rich attachment)
            cp in 0x202A..0x202E || // Bidi embedding/override spoofing controls
            cp in 0x2066..0x2069 || // Bidi isolate controls
            cp in 0x1F000..0x1FAFF || // SMP Emoticons, Pictographs, Transport, Symbols, Skin Tones, Flags
            cp in 0xE0020..0xE007F || // Subdivision-flag tag characters
            cp in 0x2600..0x26FF || // Miscellaneous Symbols (weather/astrological/emoticon faces)
            (cp in 0x2700..0x27BF && cp != 0x2713) || // Dingbats (preserving plain monochrome UI check U+2713)
            cp in 0x231A..0x231B || // Watch / Hourglass emoji
            cp in 0x23E9..0x23F3 || // Media/Clock emoji
            cp in 0x23F8..0x23FA || // Media controls emoji
            cp in 0x25FD..0x25FE || // Default-emoji medium-small squares
            cp in 0x2B1B..0x2B1C || // Default-emoji large squares
            cp == 0x2B50 || // Graphical star emoji
            cp == 0x2B55 // Heavy large circle emoji
    }
}
