import Foundation
import SwiftUI
import UniformTypeIdentifiers

public enum IcsImportError: Error, LocalizedError, Equatable {
    case exceedsSizeLimit
    case emptyContent
    case invalidEncoding

    public var errorDescription: String? {
        switch self {
        case .exceedsSizeLimit: return "File exceeds 10 MB safety limit."
        case .emptyContent: return "Selected .ics file is empty."
        case .invalidEncoding: return "Selected .ics file is not valid UTF-8."
        }
    }
}

/// Offline RFC 5545 .ics exporter & importer with OWASP MASVS safety bounds:
/// - Strict 10 MB byte cap
/// - Strict 2,000-item ceiling
/// - Plain-text sanitization (strips control chars & graphical emojis)
public enum IcsCodec {
    public static let maxBytes: Int = 10 * 1024 * 1024
    public static let maxItems: Int = 2_000

    private static func formatUtc(_ date: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(secondsFromGMT: 0)
        f.dateFormat = "yyyyMMdd'T'HHmmss'Z'"
        return f.string(from: date)
    }

    private static func parseIcsDate(_ raw: String, parameters: String = "") -> Date? {
        let cleaned = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let tzid = parameters.split(separator: ";").compactMap { parameter -> String? in
            let parts = parameter.split(separator: "=", maxSplits: 1)
            guard parts.count == 2,
                  parts[0].trimmingCharacters(in: .whitespaces).caseInsensitiveCompare("TZID") == .orderedSame
            else {
                return nil
            }
            return String(parts[1]).trimmingCharacters(in: CharacterSet(charactersIn: "\""))
        }.first
        let parameterTimeZone = tzid.flatMap(TimeZone.init(identifier:))
        let formats = ["yyyyMMdd'T'HHmmss'Z'", "yyyyMMdd'T'HHmmss", "yyyyMMdd"]
        for fmt in formats {
            let f = DateFormatter()
            f.locale = Locale(identifier: "en_US_POSIX")
            f.timeZone = cleaned.hasSuffix("Z")
                ? TimeZone(secondsFromGMT: 0)
                : (parameterTimeZone ?? TimeZone.current)
            f.dateFormat = fmt
            if let d = f.date(from: cleaned) { return d }
        }
        return nil
    }

    private static func escapeText(_ text: String) -> String {
        DiemleafPlainText.sanitize(text)
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: ";", with: "\\;")
            .replacingOccurrences(of: ",", with: "\\,")
            .replacingOccurrences(of: "\n", with: "\\n")
    }

    private static func unescapeText(_ text: String) -> String {
        let unescaped = text
            .replacingOccurrences(of: "\\n", with: " ")
            .replacingOccurrences(of: "\\,", with: ",")
            .replacingOccurrences(of: "\\;", with: ";")
            .replacingOccurrences(of: "\\\\", with: "\\")
        let noControl = String(unescaped.unicodeScalars.filter { $0.value >= 0x20 || $0 == "\n" })
        return DiemleafPlainText.sanitize(noControl).trimmingCharacters(in: .whitespacesAndNewlines)
    }

    public static func export(_ items: [ScheduleItem]) -> String {
        var lines: [String] = [
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//CrispVane Labs//Diemleaf iOS//EN",
            "CALSCALE:GREGORIAN"
        ]
        let stamp = formatUtc(Date())

        for item in items.prefix(maxItems) {
            let block = item.kind == .event ? "VEVENT" : "VTODO"
            lines.append("BEGIN:\(block)")
            lines.append("UID:\(item.id)@diemleaf.local")
            lines.append("DTSTAMP:\(stamp)")
            lines.append("SUMMARY:\(escapeText(item.title))")
            if let start = item.startDate {
                lines.append("DTSTART:\(formatUtc(start))")
            }
            if let end = item.endDate {
                lines.append(item.kind == .event ? "DTEND:\(formatUtc(end))" : "DUE:\(formatUtc(end))")
            }
            if !item.tags.isEmpty {
                lines.append("CATEGORIES:\(item.tags.map(escapeText).joined(separator: ","))")
            }
            lines.append("END:\(block)")
        }

        lines.append("END:VCALENDAR")
        return lines.joined(separator: "\r\n") + "\r\n"
    }

    public static func importIcs(_ raw: String) throws -> [ScheduleItem] {
        guard raw.utf8.count <= maxBytes else { throw IcsImportError.exceedsSizeLimit }
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw IcsImportError.emptyContent }

        // Unfold RFC 5545 folded lines (CRLF + space/tab)
        let unfolded = raw
            .replacingOccurrences(of: "\r\n ", with: "")
            .replacingOccurrences(of: "\r\n\t", with: "")
            .replacingOccurrences(of: "\n ", with: "")
            .replacingOccurrences(of: "\n\t", with: "")

        let lines = unfolded.components(separatedBy: .newlines)
        var results: [ScheduleItem] = []

        var currentKind: ItemKind? = nil
        var summary: String? = nil
        var startDate: Date? = nil
        var endDate: Date? = nil
        var tags: [String] = []

        for rawLine in lines {
            let line = rawLine.trimmingCharacters(in: .whitespacesAndNewlines)
            if line == "BEGIN:VEVENT" {
                currentKind = .event
                summary = nil; startDate = nil; endDate = nil; tags = []
            } else if line == "BEGIN:VTODO" {
                currentKind = .reminder
                summary = nil; startDate = nil; endDate = nil; tags = []
            } else if (line == "END:VEVENT" || line == "END:VTODO"), let kind = currentKind {
                if results.count < maxItems, let title = summary, !title.isEmpty {
                    let cleanId = UUID().uuidString.lowercased()
                    results.append(
                        ScheduleItem(
                            id: cleanId,
                            kind: kind,
                            title: title,
                            startDate: startDate,
                            endDate: endDate,
                            tags: tags
                        )
                    )
                }
                currentKind = nil
            } else if currentKind != nil, let colon = line.firstIndex(of: ":") {
                let rawKey = String(line[..<colon]).uppercased()
                let key = rawKey.split(separator: ";").first.map(String.init) ?? rawKey
                let parameters = String(line[..<colon]).split(separator: ";", maxSplits: 1)
                    .dropFirst()
                    .first
                    .map(String.init) ?? ""
                let value = String(line[line.index(after: colon)...])
                switch key {
                case "SUMMARY": summary = unescapeText(value)
                case "DTSTART": startDate = parseIcsDate(value, parameters: parameters)
                case "DTEND", "DUE": endDate = parseIcsDate(value, parameters: parameters)
                case "CATEGORIES":
                    tags = value.split(separator: ",")
                        .map { unescapeText(String($0)).lowercased() }
                        .filter { !$0.isEmpty }
                default: break
                }
            }
        }
        return results
    }

    public static func importIcs(from url: URL) throws -> [ScheduleItem] {
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        let data = try handle.read(upToCount: maxBytes + 1) ?? Data()
        guard data.count <= maxBytes else { throw IcsImportError.exceedsSizeLimit }
        guard let raw = String(data: data, encoding: .utf8) else {
            throw IcsImportError.invalidEncoding
        }
        return try importIcs(raw)
    }
}

public struct IcsDocument: FileDocument {
    public static var readableContentTypes: [UTType] {
        [UTType(filenameExtension: "ics") ?? .plainText]
    }

    public var text: String

    public init(text: String) {
        self.text = text
    }

    public init(configuration: ReadConfiguration) throws {
        if let data = configuration.file.regularFileContents,
           let str = String(data: data, encoding: .utf8) {
            self.text = str
        } else {
            self.text = ""
        }
    }

    public func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}
