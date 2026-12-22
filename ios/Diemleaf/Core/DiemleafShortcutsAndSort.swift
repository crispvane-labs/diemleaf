import Foundation

public enum DiemleafSortOption: String, CaseIterable, Identifiable, Sendable {
    case dateTimeAscending = "DATE_TIME_ASCENDING"
    case dateTimeDescending = "DATE_TIME_DESCENDING"
    case oldestToNewest = "OLDEST_TO_NEWEST"
    case newestToOldest = "NEWEST_TO_OLDEST"
    case aToZ = "A_TO_Z"
    case zToA = "Z_TO_A"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .dateTimeAscending: return "Date/Time Ascending"
        case .dateTimeDescending: return "Date/Time Descending"
        case .aToZ: return "A to Z"
        case .zToA: return "Z to A"
        case .newestToOldest: return "Newest to Oldest"
        case .oldestToNewest: return "Oldest to Newest"
        }
    }

    public func sortItems(_ items: [ScheduleItem]) -> [ScheduleItem] {
        switch self {
        case .aToZ:
            return items.sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
        case .zToA:
            return items.sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedDescending }
        case .dateTimeDescending, .newestToOldest:
            return items.sorted { lhs, rhs in
                switch (lhs.startDate, rhs.startDate) {
                case let (l?, r?): return l > r
                case (nil, _?): return false
                case (_?, nil): return true
                case (nil, nil): return lhs.updatedAt > rhs.updatedAt
                }
            }
        case .dateTimeAscending, .oldestToNewest:
            return items.sorted { lhs, rhs in
                switch (lhs.startDate, rhs.startDate) {
                case let (l?, r?): return l < r
                case (nil, _?): return false
                case (_?, nil): return true
                case (nil, nil): return lhs.updatedAt < rhs.updatedAt
                }
            }
        }
    }
}

public struct TagSummary: Identifiable, Equatable, Sendable {
    public var id: String { name }
    public let name: String
    public let count: Int
    public let latestUpdatedAt: Date
}

/// All shortcut-configurable elements/functions of Diemleaf for iPhone.
/// Vanilla installation / first startup default: NO shortcut keys assigned.
public enum DiemleafShortcutAction: String, CaseIterable, Identifiable, Sendable {
    case filterMenu = "filter_menu"
    case filterPinned = "filter_pinned"
    case filterTags = "filter_tags"
    case filterToday = "filter_today"
    case filterUnscheduled = "filter_unscheduled"
    case openHelp = "open_help"
    case openQuickAdd = "open_quick_add"
    case openSearch = "open_search"
    case openSettings = "open_settings"
    case openSort = "open_sort"
    case stopAlarm = "stop_alarm"
    case tabCalendar = "tab_calendar"
    case tabIntegrated = "tab_integrated"
    case tabReminders = "tab_reminders"
    case toggleTheme = "toggle_theme"

    public var id: String { rawValue }

    public var displayName: String {
        switch self {
        case .filterMenu: return "Filter Menu"
        case .filterPinned: return "Filter: Pinned"
        case .filterTags: return "Filter: Tags"
        case .filterToday: return "Filter: Today"
        case .filterUnscheduled: return "Filter: Unscheduled"
        case .openHelp: return "Help"
        case .openQuickAdd: return "Quick Add (+)"
        case .openSearch: return "Search"
        case .openSettings: return "Settings"
        case .openSort: return "Sort Menu"
        case .stopAlarm: return "Stop Alarm"
        case .tabCalendar: return "Tab: Calendar"
        case .tabIntegrated: return "Tab: Integrated"
        case .tabReminders: return "Tab: Reminders"
        case .toggleTheme: return "Toggle Light / Dark Mode"
        }
    }

    public var area: String {
        switch self {
        case .filterMenu, .openSearch, .openSettings, .openSort: return "Toolbar"
        case .filterPinned, .filterTags, .filterToday, .filterUnscheduled: return "Filter"
        case .openHelp: return "Settings & Help"
        case .openQuickAdd: return "Global"
        case .stopAlarm: return "Alarms"
        case .tabCalendar, .tabIntegrated, .tabReminders: return "Navigation"
        case .toggleTheme: return "Appearance"
        }
    }

    public var description: String {
        switch self {
        case .filterMenu: return "Open the Filter menu on the active tab (Today, Pinned, Tags, Unscheduled)."
        case .filterPinned: return "Show Pinned items scoped to the active tab."
        case .filterTags: return "Open the full-screen Tags pane scoped to the active tab."
        case .filterToday: return "Show Today items scoped to the active tab."
        case .filterUnscheduled: return "Open Unscheduled plain-text notes scoped to the active tab."
        case .openHelp: return "Open the Help menu (including the Shortcut Keys guide)."
        case .openQuickAdd: return "Open the Quick Add pane to create a new Calendar event, Reminder, or Unscheduled note."
        case .openSearch: return "Toggle the Master Search bar on the active tab."
        case .openSettings: return "Open the Settings pane."
        case .openSort: return "Open the Sort menu (Date/Time Ascending, Date/Time Descending, A to Z, Z to A, Newest to Oldest, Oldest to Newest)."
        case .stopAlarm: return "Stop an active ringing alarm immediately."
        case .tabCalendar: return "Switch to the Calendar tab."
        case .tabIntegrated: return "Switch to the Integrated tab (scheduled Calendar events and Reminders)."
        case .tabReminders: return "Switch to the Reminders tab."
        case .toggleTheme: return "Switch between Light Mode and Dark Mode."
        }
    }

    public static let alphabeticalEntries: [DiemleafShortcutAction] =
        allCases.sorted { $0.displayName.lowercased() < $1.displayName.lowercased() }

    /// Vanilla installation / first startup default: zero shortcut keys assigned.
    public static let vanillaDefaultBindings: [DiemleafShortcutAction: String] = [:]
}

public enum ShortcutKeyCodec {
    private static let modifierOrder = ["Ctrl", "Alt", "Shift", "Cmd"]
    private static let modifierAliases: [String: String] = [
        "ctrl": "Ctrl", "control": "Ctrl",
        "alt": "Alt", "option": "Alt", "opt": "Alt",
        "shift": "Shift",
        "cmd": "Cmd", "command": "Cmd", "meta": "Cmd", "super": "Cmd"
    ]
    private static let specialKeys: [String: String] = [
        "esc": "Esc", "escape": "Esc", "enter": "Enter", "return": "Enter",
        "tab": "Tab", "space": "Space", "backspace": "Backspace",
        "delete": "Delete", "del": "Delete", "up": "Up", "down": "Down",
        "left": "Left", "right": "Right"
    ]

    public static func normalize(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        let tokens = trimmed.split(separator: "+")
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
        guard !tokens.isEmpty else { return "" }

        var mods = Set<String>()
        var mainKey: String? = nil

        for token in tokens {
            let lower = token.lowercased()
            if let mod = modifierAliases[lower] {
                mods.insert(mod)
            } else {
                guard mainKey == nil else { return "" }
                if let special = specialKeys[lower] {
                    mainKey = special
                } else if lower.range(of: #"^f([1-9]|1[0-2])$"#, options: .regularExpression) != nil {
                    mainKey = lower.uppercased()
                } else if token.count == 1, let ch = token.first, ch.isLetter || ch.isNumber {
                    mainKey = String(ch).uppercased()
                } else {
                    return ""
                }
            }
        }
        guard let resolvedKey = mainKey else { return "" }
        let orderedMods = modifierOrder.filter { mods.contains($0) }
        return (orderedMods + [resolvedKey]).joined(separator: "+")
    }
}

public enum TimeTravelParser {
    private static let monthMap: [String: Int] = [
        "january": 1, "jan": 1, "one": 1, "1": 1,
        "february": 2, "feb": 2, "two": 2, "2": 2,
        "march": 3, "mar": 3, "three": 3, "3": 3,
        "april": 4, "apr": 4, "four": 4, "4": 4,
        "may": 5, "five": 5, "5": 5,
        "june": 6, "jun": 6, "six": 6, "6": 6,
        "july": 7, "jul": 7, "seven": 7, "7": 7,
        "august": 8, "aug": 8, "eight": 8, "8": 8,
        "september": 9, "sep": 9, "sept": 9, "nine": 9, "9": 9,
        "october": 10, "oct": 10, "ten": 10, "10": 10,
        "november": 11, "nov": 11, "eleven": 11, "11": 11,
        "december": 12, "dec": 12, "twelve": 12, "12": 12
    ]

    public static func parseMonth(_ raw: String) -> Int? {
        let key = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return monthMap[key]
    }

    public static func parseYear(_ raw: String) -> Int? {
        let key = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if let y = Int(key), y >= 1900 && y <= 2300 {
            return y
        }
        return nil
    }
}
