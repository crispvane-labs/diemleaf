package com.crispvanelabs.diemleaf.core.model.shortcut

/**
 * All shortcut-configurable elements and functions across Diemleaf.
 *
 * Vanilla installation / first startup default: NO shortcut keys are assigned to any action.
 * Users can view the alphabetical Shortcut Keys guide under Help and assign/change/clear
 * any shortcut key in Settings -> Shortcut Keys.
 */
enum class DiemleafShortcutAction(
    val id: String,
    val displayName: String,
    val area: String,
    val description: String,
) {
    FILTER_MENU(
        id = "filter_menu",
        displayName = "Filter Menu",
        area = "Toolbar",
        description = "Open the Filter menu on the active tab (Today, Pinned, Tags, Unscheduled).",
    ),
    FILTER_PINNED(
        id = "filter_pinned",
        displayName = "Filter: Pinned",
        area = "Filter",
        description = "Show Pinned items scoped to the active tab.",
    ),
    FILTER_TAGS(
        id = "filter_tags",
        displayName = "Filter: Tags",
        area = "Filter",
        description = "Open the full-screen Tags pane scoped to the active tab.",
    ),
    FILTER_TODAY(
        id = "filter_today",
        displayName = "Filter: Today",
        area = "Filter",
        description = "Show Today items scoped to the active tab.",
    ),
    FILTER_UNSCHEDULED(
        id = "filter_unscheduled",
        displayName = "Filter: Unscheduled",
        area = "Filter",
        description = "Open Unscheduled plain-text notes scoped to the active tab.",
    ),
    OPEN_HELP(
        id = "open_help",
        displayName = "Help",
        area = "Settings & Help",
        description = "Open the Help menu (including the Shortcut Keys guide).",
    ),
    OPEN_QUICK_ADD(
        id = "open_quick_add",
        displayName = "Quick Add (+)",
        area = "Global",
        description = "Open the Quick Add pane to create a new Calendar event, Reminder, or Unscheduled note.",
    ),
    OPEN_SEARCH(
        id = "open_search",
        displayName = "Search",
        area = "Toolbar",
        description = "Toggle the Master Search bar on the active tab.",
    ),
    OPEN_SETTINGS(
        id = "open_settings",
        displayName = "Settings",
        area = "Toolbar",
        description = "Open the Settings pane.",
    ),
    OPEN_SORT(
        id = "open_sort",
        displayName = "Sort Menu",
        area = "Toolbar",
        description = "Open the Sort menu (A to Z, Z to A, Newest to Oldest, Oldest to Newest).",
    ),
    STOP_ALARM(
        id = "stop_alarm",
        displayName = "Stop Alarm",
        area = "Alarms",
        description = "Stop an active ringing audible alarm immediately.",
    ),
    TAB_CALENDAR(
        id = "tab_calendar",
        displayName = "Tab: Calendar",
        area = "Navigation",
        description = "Switch to the Calendar tab.",
    ),
    TAB_INTEGRATED(
        id = "tab_integrated",
        displayName = "Tab: Integrated",
        area = "Navigation",
        description = "Switch to the Integrated tab (scheduled Calendar events and Reminders).",
    ),
    TAB_REMINDERS(
        id = "tab_reminders",
        displayName = "Tab: Reminders",
        area = "Navigation",
        description = "Switch to the Reminders tab.",
    ),
    TOGGLE_THEME(
        id = "toggle_theme",
        displayName = "Toggle Light / Dark Mode",
        area = "Appearance",
        description = "Switch between Light Mode and Dark Mode.",
    );

    companion object {
        /**
         * Canonical alphabetical ordering (A to Z by display name) used across the
         * Help -> Shortcut Keys guide and Settings -> Shortcut Keys editor.
         */
        val alphabeticalEntries: List<DiemleafShortcutAction> =
            entries.sortedBy { it.displayName.lowercase() }

        /**
         * Vanilla installation default: zero shortcut keys assigned.
         */
        val vanillaDefaultBindings: Map<DiemleafShortcutAction, String> = emptyMap()

        fun fromId(id: String): DiemleafShortcutAction? =
            entries.firstOrNull { it.id == id }
    }
}

/**
 * Pure-Kotlin plain-text normalizer and parser for hardware keyboard shortcut strings
 * (e.g., "Ctrl+K", "Alt+Shift+Q", "Ctrl+1", "F2").
 */
object ShortcutKeyCodec {
    private val MODIFIER_ORDER = listOf("Ctrl", "Alt", "Shift", "Meta")

    private val MODIFIER_ALIASES = mapOf(
        "ctrl" to "Ctrl",
        "control" to "Ctrl",
        "alt" to "Alt",
        "option" to "Alt",
        "opt" to "Alt",
        "shift" to "Shift",
        "meta" to "Meta",
        "cmd" to "Meta",
        "command" to "Meta",
        "super" to "Meta",
    )

    private val SPECIAL_KEYS = mapOf(
        "esc" to "Esc",
        "escape" to "Esc",
        "enter" to "Enter",
        "return" to "Enter",
        "tab" to "Tab",
        "space" to "Space",
        "backspace" to "Backspace",
        "delete" to "Delete",
        "del" to "Delete",
        "up" to "Up",
        "down" to "Down",
        "left" to "Left",
        "right" to "Right",
        "plus" to "+",
        "minus" to "-",
        "slash" to "/",
    )

    data class ParsedShortcut(
        val ctrl: Boolean,
        val alt: Boolean,
        val shift: Boolean,
        val meta: Boolean,
        val key: String,
    ) {
        fun canonical(): String {
            val parts = mutableListOf<String>()
            if (ctrl) parts += "Ctrl"
            if (alt) parts += "Alt"
            if (shift) parts += "Shift"
            if (meta) parts += "Meta"
            parts += key
            return parts.joinToString("+")
        }
    }

    /**
     * Normalizes user-entered shortcut text into canonical form (e.g. "ctrl + shift + k" -> "Ctrl+Shift+K").
     * Returns empty string ("") if blank or invalid.
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val tokens = trimmed.split("+")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return ""

        val modifiers = linkedSetOf<String>()
        var mainKey: String? = null

        for (token in tokens) {
            val lower = token.lowercase()
            val mod = MODIFIER_ALIASES[lower]
            if (mod != null) {
                modifiers += mod
            } else {
                if (mainKey != null) return "" // Only one primary key allowed
                mainKey = normalizePrimaryKey(token) ?: return ""
            }
        }
        val resolvedKey = mainKey ?: return ""
        val orderedMods = MODIFIER_ORDER.filter { it in modifiers }
        return (orderedMods + resolvedKey).joinToString("+")
    }

    fun parse(canonicalOrRaw: String): ParsedShortcut? {
        val norm = normalize(canonicalOrRaw)
        if (norm.isEmpty()) return null
        val parts = norm.split("+")
        val key = parts.last()
        val mods = parts.dropLast(1).toSet()
        return ParsedShortcut(
            ctrl = "Ctrl" in mods,
            alt = "Alt" in mods,
            shift = "Shift" in mods,
            meta = "Meta" in mods,
            key = key,
        )
    }

    private fun normalizePrimaryKey(token: String): String? {
        val lower = token.lowercase()
        SPECIAL_KEYS[lower]?.let { return it }
        if (lower.matches(Regex("^f([1-9]|1[0-2])$"))) {
            return lower.uppercase()
        }
        if (token.length == 1) {
            val ch = token[0]
            if (ch.isLetterOrDigit() || ch in charArrayOf('/', '-', '=', '[', ']', ';', ',', '.')) {
                return ch.uppercaseChar().toString()
            }
        }
        return null
    }
}
