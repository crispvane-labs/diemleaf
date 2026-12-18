import Foundation

/// Zero-PII, plain-text-only sanitizer and deterministic English-word NLP parser for Diemleaf iOS.
/// Parity with Android `PlainTextSanitizer` & English natural-language parser:
/// - Strips graphical emoji/emoticons (plain text only)
/// - Never auto-linkifies URLs
/// - Parses English words for time ("two thirty pm" -> 2:30 pm),
///   duration ("forty five minutes" / "fourty five minutes" -> 45 min, "two hours" -> 120 min),
///   and weekdays ("Thursday" / "Thu").
public enum DiemleafPlainText {

    private static let emoticonPatterns: [String] = [
        ":-)", ":)", ":-D", ":D", ":-(", ":(", ";-)", ";)", ":-P", ":P", ":-p", ":p", "<3", ":/", ":-/"
    ]

    /// Strips graphical emojis and common ASCII emoticons, preserving plain text.
    public static func sanitize(_ input: String) -> String {
        var cleaned = input
        for emo in emoticonPatterns {
            cleaned = cleaned.replacingOccurrences(of: emo, with: "")
        }
        let scalars = cleaned.unicodeScalars.filter { scalar in
            let v = scalar.value
            if (0x1F300...0x1FAFF).contains(v) { return false }
            if (0x2600...0x27BF).contains(v) { return false }
            if v == 0xFE0F || v == 0x200D { return false }
            return true
        }
        return String(String.UnicodeScalarView(scalars))
            .replacingOccurrences(of: "  ", with: " ")
    }

    private static let numberWords: [String: Int] = [
        "zero": 0, "one": 1, "two": 2, "three": 3, "four": 4, "five": 5,
        "six": 6, "seven": 7, "eight": 8, "nine": 9, "ten": 10,
        "eleven": 11, "twelve": 12, "thirteen": 13, "fourteen": 14, "fifteen": 15,
        "sixteen": 16, "seventeen": 17, "eighteen": 18, "nineteen": 19,
        "twenty": 20, "thirty": 30, "forty": 40, "fourty": 40, "fifty": 50,
        "sixty": 60, "seventy": 70, "eighty": 80, "ninety": 90
    ]

    private static let weekdayMap: [String: Int] = [
        "sunday": 1, "sun": 1,
        "monday": 2, "mon": 2,
        "tuesday": 3, "tue": 3, "tues": 3,
        "wednesday": 4, "wed": 4,
        "thursday": 5, "thu": 5, "thur": 5, "thurs": 5,
        "friday": 6, "fri": 6,
        "saturday": 7, "sat": 7
    ]

    public struct QuickAddDraft: Equatable, Sendable {
        public let title: String
        public let startDate: Date?
        public let durationMinutes: Int?
        public let hasExplicitSchedule: Bool

        public var endDate: Date? {
            guard let start = startDate else { return nil }
            let mins = durationMinutes ?? 60
            return start.addingTimeInterval(TimeInterval(mins * 60))
        }
    }

    /// Parses English word durations such as "forty five minutes", "fourty five minutes",
    /// "two hours", "one hour thirty minutes", or numeric "45 minutes" / "2 hours".
    public static func parseDurationMinutes(from text: String) -> Int? {
        let tokens = tokenize(text)
        var totalMinutes = 0
        var matched = false
        var i = 0

        while i < tokens.count {
            if let (value, nextIdx) = parseNumberAt(tokens, index: i), nextIdx < tokens.count {
                let unit = tokens[nextIdx]
                if unit == "hour" || unit == "hours" || unit == "hr" || unit == "hrs" {
                    totalMinutes += value * 60
                    matched = true
                    i = nextIdx + 1
                    continue
                } else if unit == "minute" || unit == "minutes" || unit == "min" || unit == "mins" {
                    totalMinutes += value
                    matched = true
                    i = nextIdx + 1
                    continue
                }
            }
            i += 1
        }

        return matched && totalMinutes > 0 ? totalMinutes : nil
    }

    /// Parses time-of-day in numeric or English word form:
    /// e.g. "two thirty pm" -> (14, 30), "2:30 pm" -> (14, 30), "nine am" -> (9, 0).
    public static func parseTimeOfDay(from text: String) -> (hour: Int, minute: Int)? {
        let lower = text.lowercased()

        // 1. Numeric "2:30 pm" or "14:30" or "9 am"
        if let regex = try? NSRegularExpression(pattern: #"\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b"#) {
            let ns = lower as NSString
            let matches = regex.matches(in: lower, range: NSRange(location: 0, length: ns.length))
            for m in matches {
                let hasColon = m.range(at: 2).location != NSNotFound
                let hasMeridiem = m.range(at: 3).location != NSNotFound
                guard hasColon || hasMeridiem else { continue }
                guard let rawHour = Int(ns.substring(with: m.range(at: 1))) else { continue }
                let minute = hasColon ? (Int(ns.substring(with: m.range(at: 2))) ?? 0) : 0
                let meridiem = hasMeridiem ? ns.substring(with: m.range(at: 3)) : ""
                if let normalized = normalizeHour(rawHour, minute: minute, meridiem: meridiem) {
                    return normalized
                }
            }
        }

        // 2. English words: "<hourWord> [<minuteWords>] am|pm"
        let tokens = tokenize(lower)
        for i in 0..<tokens.count {
            guard let (hourVal, afterHour) = parseNumberAt(tokens, index: i),
                  hourVal >= 1 && hourVal <= 12 else { continue }

            if afterHour < tokens.count, (tokens[afterHour] == "am" || tokens[afterHour] == "pm") {
                if let normalized = normalizeHour(hourVal, minute: 0, meridiem: tokens[afterHour]) {
                    return normalized
                }
            }

            if afterHour < tokens.count,
               let (minVal, afterMin) = parseNumberAt(tokens, index: afterHour),
               minVal >= 0 && minVal <= 59,
               afterMin < tokens.count,
               (tokens[afterMin] == "am" || tokens[afterMin] == "pm") {
                if let normalized = normalizeHour(hourVal, minute: minVal, meridiem: tokens[afterMin]) {
                    return normalized
                }
            }
        }
        return nil
    }

    /// Parses a Quick Add natural-language string into a structured draft.
    /// If neither date nor time is detected, `hasExplicitSchedule` is `false` so the app
    /// routes it to `Unscheduled_Diemleaf/`.
    public static func parseQuickAdd(
        _ rawInput: String,
        referenceDate: Date = Date(),
        calendar: Calendar = .current
    ) -> QuickAddDraft {
        let clean = sanitize(rawInput).trimmingCharacters(in: .whitespacesAndNewlines)
        let tokens = tokenize(clean.lowercased())
        let duration = parseDurationMinutes(from: clean)
        let timeOfDay = parseTimeOfDay(from: clean)

        var targetDay: Date? = nil
        if tokens.contains("today") {
            targetDay = calendar.startOfDay(for: referenceDate)
        } else if tokens.contains("tomorrow") {
            targetDay = calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: referenceDate))
        } else {
            for token in tokens {
                if let desiredWeekday = weekdayMap[token] {
                    let currentWeekday = calendar.component(.weekday, from: referenceDate)
                    var delta = desiredWeekday - currentWeekday
                    if delta <= 0 { delta += 7 }
                    targetDay = calendar.date(byAdding: .day, value: delta, to: calendar.startOfDay(for: referenceDate))
                    break
                }
            }
        }

        let hasSchedule = targetDay != nil || timeOfDay != nil
        let resolvedStart: Date?
        if hasSchedule {
            let baseDay = targetDay ?? calendar.startOfDay(for: referenceDate)
            let hour = timeOfDay?.hour ?? 9
            let minute = timeOfDay?.minute ?? 0
            resolvedStart = calendar.date(bySettingHour: hour, minute: minute, second: 0, of: baseDay)
        } else {
            resolvedStart = nil
        }

        return QuickAddDraft(
            title: clean,
            startDate: resolvedStart,
            durationMinutes: duration,
            hasExplicitSchedule: hasSchedule
        )
    }

    private static func tokenize(_ text: String) -> [String] {
        text.lowercased()
            .components(separatedBy: CharacterSet.alphanumerics.inverted)
            .filter { !$0.isEmpty }
    }

    private static func parseNumberAt(_ tokens: [String], index: Int) -> (Int, Int)? {
        guard index < tokens.count else { return nil }
        if let numeric = Int(tokens[index]) {
            return (numeric, index + 1)
        }
        guard let first = numberWords[tokens[index]] else { return nil }
        if first >= 20 && first % 10 == 0 && index + 1 < tokens.count,
           let second = numberWords[tokens[index + 1]], second >= 1 && second <= 9 {
            return (first + second, index + 2)
        }
        return (first, index + 1)
    }

    private static func normalizeHour(_ rawHour: Int, minute: Int, meridiem: String) -> (Int, Int)? {
        guard minute >= 0 && minute <= 59 else { return nil }
        var hour = rawHour
        if meridiem == "pm" {
            guard hour >= 1 && hour <= 12 else { return nil }
            if hour < 12 { hour += 12 }
        } else if meridiem == "am" {
            guard hour >= 1 && hour <= 12 else { return nil }
            if hour == 12 { hour = 0 }
        } else {
            guard hour >= 0 && hour <= 23 else { return nil }
        }
        return (hour, minute)
    }
}
