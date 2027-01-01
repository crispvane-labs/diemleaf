import Foundation

public enum ItemKind: String, Codable, CaseIterable, Sendable {
    case event = "EVENT"
    case reminder = "REMINDER"
}

public enum AlertDeliveryMode: String, Codable, CaseIterable, Identifiable, Sendable {
    case none = "NONE"
    case notifyNoAlarm = "NOTIFY_NO_ALARM"
    case notifyWithAlarm = "NOTIFY_WITH_ALARM"
    case notifyWithAlarmAndVibration = "NOTIFY_WITH_ALARM_AND_VIBRATION"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .none: return "No alert"
        case .notifyNoAlarm: return "Notify with no alarm"
        case .notifyWithAlarm: return "Notify with alarm"
        case .notifyWithAlarmAndVibration: return "Notify with alarm & vibration"
        }
    }
}

public enum ThemeMode: String, Codable, CaseIterable, Identifiable, Sendable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .system: return "Auto mode"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }
}

public enum PrimaryTab: String, CaseIterable, Identifiable, Sendable {
    case calendar = "Calendar"
    case reminders = "Reminders"
    case integrated = "Integrated"

    public var id: String { rawValue }

    public var systemImage: String {
        switch self {
        case .calendar: return "calendar"
        case .reminders: return "checkmark.circle"
        case .integrated: return "list.bullet.rectangle"
        }
    }
}

public enum RepeatFrequency: String, Codable, CaseIterable, Identifiable, Sendable {
    case none = "NONE"
    case daily = "DAILY"
    case weekly = "WEEKLY"
    case monthly = "MONTHLY"
    case yearly = "YEARLY"
    case custom = "CUSTOM"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .none: return "Does not repeat"
        case .daily: return "Repeat everyday"
        case .weekly: return "Repeat every week"
        case .monthly: return "Repeat every month"
        case .yearly: return "Repeat every year"
        case .custom: return "Custom repeat"
        }
    }
}

public enum CustomRepeatUnit: String, Codable, CaseIterable, Identifiable, Sendable {
    case day = "DAY"
    case week = "WEEK"
    case month = "MONTH"
    case year = "YEAR"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .day: return "day"
        case .week: return "week"
        case .month: return "month"
        case .year: return "year"
        }
    }
}

public enum RepeatEndMode: String, Codable, CaseIterable, Identifiable, Sendable {
    case never = "NEVER"
    case onDate = "ON_DATE"
    case afterOccurrences = "AFTER_OCCURRENCES"

    public var id: String { rawValue }
}

public struct RepeatRule: Equatable, Sendable {
    /// Max ceiling: daily over 150 years (matching Android Diemleaf `MAX_USER_OCCURRENCE_COUNT`).
    public static let maxOccurrences: Int = 54_788

    public var frequency: RepeatFrequency
    public var interval: Int
    public var customUnit: CustomRepeatUnit
    /// 1 = Sunday ... 7 = Saturday
    public var weekdays: Set<Int>
    public var endMode: RepeatEndMode
    public var endUntilDate: Date?
    public var endOccurrences: Int?

    public init(
        frequency: RepeatFrequency = .none,
        interval: Int = 1,
        customUnit: CustomRepeatUnit = .day,
        weekdays: Set<Int> = [],
        endMode: RepeatEndMode = .never,
        endUntilDate: Date? = nil,
        endOccurrences: Int? = nil
    ) {
        self.frequency = frequency
        self.interval = max(1, interval)
        self.customUnit = customUnit
        self.weekdays = weekdays
        self.endMode = endMode
        self.endUntilDate = endUntilDate
        self.endOccurrences = endOccurrences
    }

    public static func parseOccurrenceCount(from raw: String) -> Int? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if trimmed.isEmpty { return nil }
        if let n = Int(trimmed) { return n }
        let words: [String: Int] = [
            "one": 1, "two": 2, "three": 3, "four": 4, "five": 5,
            "six": 6, "seven": 7, "eight": 8, "nine": 9, "ten": 10,
            "eleven": 11, "twelve": 12, "fifteen": 15, "twenty": 20,
            "thirty": 30, "forty": 40, "fourty": 40, "fifty": 50,
            "sixty": 60, "ninety": 90, "hundred": 100
        ]
        return words[trimmed]
    }

    /// Generates bounded occurrence dates up to `windowLimit` (strictly honoring `afterOccurrences` and `onDate`).
    public func occurrences(
        startingAt start: Date,
        calendar: Calendar = .current,
        windowLimit: Int = 365
    ) -> [Date] {
        guard frequency != .none else { return [start] }
        let hardMax: Int
        if endMode == .afterOccurrences, let count = endOccurrences, count >= 1 {
            hardMax = min(count, min(RepeatRule.maxOccurrences, windowLimit))
        } else {
            hardMax = min(RepeatRule.maxOccurrences, windowLimit)
        }

        let stepUnit: Calendar.Component
        let stepValue: Int
        switch frequency {
        case .none: return [start]
        case .daily:
            stepUnit = .day; stepValue = 1
        case .weekly:
            stepUnit = .day; stepValue = 1
        case .monthly:
            stepUnit = .month; stepValue = 1
        case .yearly:
            stepUnit = .year; stepValue = 1
        case .custom:
            stepValue = max(1, interval)
            switch customUnit {
            case .day: stepUnit = .day
            case .week: stepUnit = .weekOfYear
            case .month: stepUnit = .month
            case .year: stepUnit = .year
            }
        }

        var results: [Date] = []
        var cursor = start
        let weeklyDays: Set<Int> = {
            if frequency == .weekly || (frequency == .custom && customUnit == .week) {
                return weekdays.isEmpty ? [calendar.component(.weekday, from: start)] : weekdays
            }
            return []
        }()
        var safety = 0
        while results.count < hardMax && safety < RepeatRule.maxOccurrences * 8 {
            safety += 1
            if endMode == .onDate, let until = endUntilDate {
                if calendar.startOfDay(for: cursor) > calendar.startOfDay(for: until) {
                    break
                }
            }
            let include: Bool
            if !weeklyDays.isEmpty {
                let startWeek = calendar.dateInterval(of: .weekOfYear, for: start)?.start ?? start
                let cursorWeek = calendar.dateInterval(of: .weekOfYear, for: cursor)?.start ?? cursor
                let weekDelta = calendar.dateComponents([.weekOfYear], from: startWeek, to: cursorWeek).weekOfYear ?? 0
                let weekInterval = (frequency == .custom && customUnit == .week) ? max(1, interval) : 1
                include = weeklyDays.contains(calendar.component(.weekday, from: cursor))
                    && weekDelta >= 0
                    && weekDelta % weekInterval == 0
            } else {
                include = true
            }
            if include {
                results.append(cursor)
            }
            let advanceBy = weeklyDays.isEmpty ? stepValue : 1
            let advanceUnit: Calendar.Component = weeklyDays.isEmpty ? stepUnit : .day
            guard let next = calendar.date(byAdding: advanceUnit, value: advanceBy, to: cursor) else { break }
            cursor = next
        }
        return results
    }
}

public struct ScheduleItem: Identifiable, Equatable, Sendable {
    public let id: String
    public var kind: ItemKind
    public var title: String
    public var startDate: Date?
    public var endDate: Date?
    public var timeZoneIdentifier: String
    public var repeatRule: RepeatRule
    public var isPinned: Bool
    public var isCompleted: Bool
    public var completedOccurrenceDays: Set<String>
    public var alertMode: AlertDeliveryMode
    public var tags: [String]
    public var updatedAt: Date

    public init(
        id: String = UUID().uuidString.lowercased(),
        kind: ItemKind,
        title: String,
        startDate: Date? = nil,
        endDate: Date? = nil,
        timeZoneIdentifier: String = TimeZone.current.identifier,
        repeatRule: RepeatRule = RepeatRule(),
        isPinned: Bool = false,
        isCompleted: Bool = false,
        completedOccurrenceDays: Set<String> = [],
        alertMode: AlertDeliveryMode = .notifyNoAlarm,
        tags: [String] = [],
        updatedAt: Date = Date()
    ) {
        self.id = id
        self.kind = kind
        self.title = DiemleafPlainText.sanitize(title)
        self.startDate = startDate
        self.endDate = endDate
        self.timeZoneIdentifier = timeZoneIdentifier
        self.repeatRule = repeatRule
        self.isPinned = isPinned
        self.isCompleted = isCompleted
        self.completedOccurrenceDays = completedOccurrenceDays
        self.alertMode = alertMode
        self.tags = tags
        self.updatedAt = updatedAt
    }

    public static func dayKey(for date: Date, calendar: Calendar = .current) -> String {
        let comps = calendar.dateComponents([.year, .month, .day], from: date)
        return String(format: "%04d-%02d-%02d", comps.year ?? 0, comps.month ?? 0, comps.day ?? 0)
    }

    public func isCompleted(on date: Date, calendar: Calendar = .current) -> Bool {
        if repeatRule.frequency == .none {
            return isCompleted
        }
        return completedOccurrenceDays.contains(ScheduleItem.dayKey(for: date, calendar: calendar))
    }
}

public struct UnscheduledNote: Identifiable, Equatable, Sendable {
    public let id: String
    public var text: String
    public var createdAt: Date

    public init(id: String = UUID().uuidString.lowercased(), text: String, createdAt: Date = Date()) {
        self.id = id
        self.text = DiemleafPlainText.sanitize(text)
        self.createdAt = createdAt
    }
}

/// Cross-platform Markdown codec matching Android Diemleaf single-instance folder schema:
/// - Calendar_Diemleaf/<slug>-<shortId>.md
/// - Reminders_Diemleaf/<slug>-<shortId>.md
/// - Unscheduled_Diemleaf/<slug>-<id>.md
/// - Settings_Diemleaf/settings.md
public enum MarkdownItemCodec {
    public static let folderCalendar = "Calendar_Diemleaf"
    public static let folderReminders = "Reminders_Diemleaf"
    public static let folderUnscheduled = "Unscheduled_Diemleaf"
    public static let folderSettings = "Settings_Diemleaf"

    public static func fileName(for item: ScheduleItem) -> String {
        let slug = slugify(item.title, fallback: "item")
        let shortId = String(item.id.replacingOccurrences(of: "-", with: "").prefix(8))
        let safeShort = shortId.isEmpty ? "00000000" : shortId
        return "\(slug)-\(safeShort).md"
    }

    public static func fileName(for note: UnscheduledNote) -> String {
        let slug = slugify(note.text, fallback: "unscheduled")
        let cleanId = String(note.id.replacingOccurrences(of: "-", with: "").prefix(10))
        let safeId = cleanId.isEmpty ? "0000000000" : cleanId
        return "\(slug)-\(safeId).md"
    }

    private static func slugify(_ raw: String, fallback: String) -> String {
        let lowered = raw.lowercased()
        let mapped = lowered.map { ch -> Character in
            ch.isLetter || ch.isNumber ? ch : "-"
        }
        let collapsed = String(mapped)
            .split(separator: "-", omittingEmptySubsequences: true)
            .joined(separator: "-")
        let trimmed = String(collapsed.prefix(36))
        return trimmed.isEmpty ? fallback : trimmed
    }

    private static func formatISO(_ date: Date) -> String {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f.string(from: date)
    }

    private static func parseISO(_ raw: String) -> Date? {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f.date(from: raw)
    }

    public static func encode(_ item: ScheduleItem) -> String {
        var lines: [String] = ["---"]
        lines.append("id: \(item.id)")
        lines.append("kind: \(item.kind.rawValue)")
        lines.append("title: \(item.title)")
        if let start = item.startDate {
            lines.append("start: \(formatISO(start))")
        }
        if let end = item.endDate {
            lines.append("end: \(formatISO(end))")
        }
        lines.append("timezone: \(item.timeZoneIdentifier)")
        lines.append("repeat_freq: \(item.repeatRule.frequency.rawValue)")
        if item.repeatRule.frequency != .none {
            lines.append("repeat_interval: \(item.repeatRule.interval)")
            lines.append("repeat_unit: \(item.repeatRule.customUnit.rawValue)")
            if !item.repeatRule.weekdays.isEmpty {
                let w = item.repeatRule.weekdays.sorted().map(String.init).joined(separator: ",")
                lines.append("repeat_weekdays: \(w)")
            }
            lines.append("repeat_end_mode: \(item.repeatRule.endMode.rawValue)")
            if let until = item.repeatRule.endUntilDate {
                lines.append("repeat_end_until: \(formatISO(until))")
            }
            if let count = item.repeatRule.endOccurrences {
                lines.append("repeat_end_count: \(count)")
            }
        }
        lines.append("pinned: \(item.isPinned)")
        lines.append("completed: \(item.isCompleted)")
        if !item.completedOccurrenceDays.isEmpty {
            lines.append("completed_occurrences: \(item.completedOccurrenceDays.sorted().joined(separator: ", "))")
        }
        lines.append("alert_mode: \(item.alertMode.rawValue)")
        if !item.tags.isEmpty {
            lines.append("tags: \(item.tags.joined(separator: ", "))")
        }
        lines.append("updated_at: \(formatISO(item.updatedAt))")
        lines.append("---")
        lines.append("")
        lines.append("# \(item.title)")
        lines.append("")
        return lines.joined(separator: "\n")
    }

    public static func decodeItem(from markdown: String, fallbackKind: ItemKind) -> ScheduleItem? {
        let meta = parseFrontmatter(markdown)
        guard let id = meta["id"], !id.isEmpty else { return nil }
        let kind = meta["kind"].flatMap(ItemKind.init(rawValue:)) ?? fallbackKind
        let title = meta["title"] ?? "Untitled"
        let start = meta["start"].flatMap { parseISO($0) }
        let end = meta["end"].flatMap { parseISO($0) }
        let tzId = meta["timezone"]?.isEmpty == false ? meta["timezone"]! : TimeZone.current.identifier
        let rFreq = meta["repeat_freq"].flatMap(RepeatFrequency.init(rawValue:)) ?? .none
        let rInterval = meta["repeat_interval"].flatMap(Int.init) ?? 1
        let rUnit = meta["repeat_unit"].flatMap(CustomRepeatUnit.init(rawValue:)) ?? .day
        let rWeekdays = Set((meta["repeat_weekdays"] ?? "").split(separator: ",").compactMap { Int($0.trimmingCharacters(in: .whitespaces)) })
        let rEndMode = meta["repeat_end_mode"].flatMap(RepeatEndMode.init(rawValue:)) ?? .never
        let rEndUntil = meta["repeat_end_until"].flatMap { parseISO($0) }
        let rEndCount = meta["repeat_end_count"].flatMap(Int.init)
        let repeatRule = RepeatRule(
            frequency: rFreq,
            interval: rInterval,
            customUnit: rUnit,
            weekdays: rWeekdays,
            endMode: rEndMode,
            endUntilDate: rEndUntil,
            endOccurrences: rEndCount
        )
        let pinned = (meta["pinned"] ?? "false").lowercased() == "true"
        let completed = (meta["completed"] ?? "false").lowercased() == "true"
        let completedOccDays = Set(
            (meta["completed_occurrences"] ?? "")
                .split(separator: ",")
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
        )
        let alert = meta["alert_mode"].flatMap(AlertDeliveryMode.init(rawValue:)) ?? .notifyNoAlarm
        let tags = (meta["tags"] ?? "")
            .split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
            .filter { !$0.isEmpty }
        let updated = meta["updated_at"].flatMap { parseISO($0) } ?? Date()

        return ScheduleItem(
            id: id,
            kind: kind,
            title: title,
            startDate: start,
            endDate: end,
            timeZoneIdentifier: tzId,
            repeatRule: repeatRule,
            isPinned: pinned,
            isCompleted: completed,
            completedOccurrenceDays: completedOccDays,
            alertMode: alert,
            tags: tags,
            updatedAt: updated
        )
    }

    public static func encodeUnscheduled(_ note: UnscheduledNote) -> String {
        """
        ---
        id: \(note.id)
        created_at: \(formatISO(note.createdAt))
        ---

        \(note.text)
        """
    }

    public static func decodeUnscheduled(from markdown: String) -> UnscheduledNote? {
        let meta = parseFrontmatter(markdown)
        guard let id = meta["id"], !id.isEmpty else { return nil }
        let created = meta["created_at"].flatMap { parseISO($0) } ?? Date()
        let body = extractBody(markdown).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !body.isEmpty else { return nil }
        return UnscheduledNote(id: id, text: body, createdAt: created)
    }

    public static func encodeSettings(themeMode: ThemeMode) -> String {
        """
        ---
        theme_mode: \(themeMode.rawValue)
        ---

        # Diemleaf Settings
        """
    }

    public static func decodeThemeMode(from markdown: String) -> ThemeMode {
        let meta = parseFrontmatter(markdown)
        return meta["theme_mode"].flatMap(ThemeMode.init(rawValue:)) ?? .system
    }

    private static func parseFrontmatter(_ markdown: String) -> [String: String] {
        let lines = markdown.components(separatedBy: .newlines)
        guard lines.first?.trimmingCharacters(in: .whitespaces) == "---" else { return [:] }
        var result: [String: String] = [:]
        for line in lines.dropFirst() {
            if line.trimmingCharacters(in: .whitespaces) == "---" { break }
            guard let colon = line.firstIndex(of: ":") else { continue }
            let key = String(line[..<colon]).trimmingCharacters(in: .whitespaces)
            let value = String(line[line.index(after: colon)...]).trimmingCharacters(in: .whitespaces)
            if !key.isEmpty {
                result[key] = value
            }
        }
        return result
    }

    private static func extractBody(_ markdown: String) -> String {
        let lines = markdown.components(separatedBy: .newlines)
        guard lines.first?.trimmingCharacters(in: .whitespaces) == "---" else { return markdown }
        var seenEnd = false
        var bodyLines: [String] = []
        for line in lines.dropFirst() {
            if !seenEnd {
                if line.trimmingCharacters(in: .whitespaces) == "---" {
                    seenEnd = true
                }
            } else {
                bodyLines.append(line)
            }
        }
        return bodyLines.joined(separator: "\n")
    }
}
