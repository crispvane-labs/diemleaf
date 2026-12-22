import XCTest
@testable import Diemleaf

final class DiemleafCoreTests: XCTestCase {

    func testPlainTextSanitizerStripsEmojisAndEmoticons() {
        let raw = "Math study :) 😀🔥 https://example.org/notes"
        let clean = DiemleafPlainText.sanitize(raw)
        XCTAssertFalse(clean.contains("😀"))
        XCTAssertFalse(clean.contains("🔥"))
        XCTAssertFalse(clean.contains(":)"))
        XCTAssertTrue(clean.contains("Math study"))
    }

    func testEnglishWordTimeAndDurationParsing() {
        let time = DiemleafPlainText.parseTimeOfDay(from: "Meet at two thirty pm")
        XCTAssertEqual(time?.hour, 14)
        XCTAssertEqual(time?.minute, 30)

        XCTAssertEqual(DiemleafPlainText.parseDurationMinutes(from: "forty five minutes"), 45)
        XCTAssertEqual(DiemleafPlainText.parseDurationMinutes(from: "fourty five minutes"), 45)
        XCTAssertEqual(DiemleafPlainText.parseDurationMinutes(from: "two hours"), 120)
    }

    func testQuickAddRoutesUntimedNoteToUnscheduled() {
        let draft = DiemleafPlainText.parseQuickAdd("Buy replacement guitar strings")
        XCTAssertFalse(draft.hasExplicitSchedule)
        XCTAssertNil(draft.startDate)
    }

    func testQuickAddRecognizesThuAndThursday() {
        let thu = DiemleafPlainText.parseQuickAdd("Lab report Thu two thirty pm")
        XCTAssertTrue(thu.hasExplicitSchedule)
        XCTAssertNotNil(thu.startDate)

        let thursday = DiemleafPlainText.parseQuickAdd("Lab report Thursday two thirty pm")
        XCTAssertTrue(thursday.hasExplicitSchedule)
        XCTAssertNotNil(thursday.startDate)
    }

    func testMarkdownRoundTripAndSingleInstanceFolders() async throws {
        let tempRoot = FileManager.default.temporaryDirectory
            .appendingPathComponent("diemleaf_ios_test_\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempRoot) }

        let store = await MainActor.run { MarkdownVaultStore(rootURL: tempRoot, enableSystemNotifications: false) }
        await MainActor.run {
            store.ensureSingleInstanceFolders()
            store.ensureSingleInstanceFolders()
            store.saveItem(
                ScheduleItem(
                    id: "evt-1",
                    kind: .event,
                    title: "Physics Seminar",
                    startDate: Date(timeIntervalSince1970: 1_797_600_000),
                    endDate: Date(timeIntervalSince1970: 1_797_603_600),
                    isPinned: true,
                    alertMode: .notifyWithAlarmAndVibration,
                    tags: ["school"]
                )
            )
            store.saveUnscheduledNote("Pack charger")
            store.setThemeMode(.dark)
        }

        let reloaded = await MainActor.run { MarkdownVaultStore(rootURL: tempRoot, enableSystemNotifications: false) }
        let items = await MainActor.run { reloaded.items }
        let unscheduled = await MainActor.run { reloaded.unscheduledNotes }
        let theme = await MainActor.run { reloaded.themeMode }

        XCTAssertEqual(items.count, 1)
        XCTAssertEqual(items.first?.title, "Physics Seminar")
        XCTAssertEqual(items.first?.isPinned, true)
        XCTAssertEqual(items.first?.alertMode, .notifyWithAlarmAndVibration)
        XCTAssertEqual(unscheduled.count, 1)
        XCTAssertEqual(unscheduled.first?.text, "Pack charger")
        XCTAssertEqual(theme, .dark)

        let topEntries = try FileManager.default.contentsOfDirectory(atPath: tempRoot.path).sorted()
        XCTAssertEqual(
            topEntries,
            ["Calendar_Diemleaf", "Reminders_Diemleaf", "Settings_Diemleaf", "Unscheduled_Diemleaf"]
        )
    }

    func testRepeatRuleStopsStrictlyAtFiveOccurrencesAndParsesEnglishWords() {
        XCTAssertEqual(RepeatRule.parseOccurrenceCount(from: "five"), 5)
        XCTAssertEqual(RepeatRule.parseOccurrenceCount(from: "5"), 5)
        XCTAssertEqual(RepeatRule.maxOccurrences, 54_788)

        let rule = RepeatRule(
            frequency: .daily,
            endMode: .afterOccurrences,
            endOccurrences: 5
        )
        let start = Date(timeIntervalSince1970: 1_797_600_000)
        let dates = rule.occurrences(startingAt: start)
        XCTAssertEqual(dates.count, 5)
    }

    func testMarkdownRoundTripPreservesTimeZoneAndRepeatRule() {
        let rule = RepeatRule(
            frequency: .custom,
            interval: 2,
            customUnit: .week,
            weekdays: [2, 4, 6],
            endMode: .afterOccurrences,
            endOccurrences: 10
        )
        let item = ScheduleItem(
            id: "evt-repeat-1",
            kind: .event,
            title: "Chemistry Lab",
            startDate: Date(timeIntervalSince1970: 1_797_600_000),
            endDate: Date(timeIntervalSince1970: 1_797_603_600),
            timeZoneIdentifier: "Australia/Sydney",
            repeatRule: rule,
            isPinned: true,
            alertMode: .notifyWithAlarm,
            tags: ["chemistry"]
        )
        let md = MarkdownItemCodec.encode(item)
        let decoded = MarkdownItemCodec.decodeItem(from: md, fallbackKind: .event)
        XCTAssertEqual(decoded?.timeZoneIdentifier, "Australia/Sydney")
        XCTAssertEqual(decoded?.repeatRule.frequency, .custom)
        XCTAssertEqual(decoded?.repeatRule.interval, 2)
        XCTAssertEqual(decoded?.repeatRule.customUnit, .week)
        XCTAssertEqual(decoded?.repeatRule.weekdays, [2, 4, 6])
        XCTAssertEqual(decoded?.repeatRule.endMode, .afterOccurrences)
        XCTAssertEqual(decoded?.repeatRule.endOccurrences, 10)
    }

    func testVanillaShortcutDefaultsAreUnassignedAndAlphabetical() {
        XCTAssertTrue(DiemleafShortcutAction.vanillaDefaultBindings.isEmpty)
        let names = DiemleafShortcutAction.alphabeticalEntries.map(\.displayName)
        XCTAssertEqual(names, names.sorted { $0.lowercased() < $1.lowercased() })
        XCTAssertEqual(ShortcutKeyCodec.normalize("shift + command + k"), "Shift+Cmd+K")
        XCTAssertEqual(ShortcutKeyCodec.normalize("ctrl + 1"), "Ctrl+1")
        XCTAssertEqual(ShortcutKeyCodec.normalize("Ctrl+Shift"), "")
    }

    func testTimeTravelParserAndSortOptions() {
        XCTAssertEqual(TimeTravelParser.parseMonth("March"), 3)
        XCTAssertEqual(TimeTravelParser.parseMonth("mar"), 3)
        XCTAssertEqual(TimeTravelParser.parseMonth("twelve"), 12)
        XCTAssertEqual(TimeTravelParser.parseYear("2027"), 2027)
        XCTAssertNil(TimeTravelParser.parseYear("9999"))

        let a = ScheduleItem(kind: .reminder, title: "Alpha", startDate: Date(timeIntervalSince1970: 1000))
        let z = ScheduleItem(kind: .reminder, title: "Zeta", startDate: Date(timeIntervalSince1970: 2000))
        XCTAssertEqual(DiemleafSortOption.aToZ.sortItems([z, a]).map(\.title), ["Alpha", "Zeta"])
        XCTAssertEqual(DiemleafSortOption.zToA.sortItems([a, z]).map(\.title), ["Zeta", "Alpha"])
        XCTAssertEqual(DiemleafSortOption.newestToOldest.sortItems([a, z]).map(\.title), ["Zeta", "Alpha"])
        XCTAssertEqual(DiemleafSortOption.oldestToNewest.sortItems([z, a]).map(\.title), ["Alpha", "Zeta"])
        XCTAssertEqual(DiemleafSortOption.dateTimeAscending.sortItems([z, a]).map(\.title), ["Alpha", "Zeta"])
        XCTAssertEqual(DiemleafSortOption.dateTimeDescending.sortItems([a, z]).map(\.title), ["Zeta", "Alpha"])
        let undated = ScheduleItem(kind: .reminder, title: "Floating")
        XCTAssertEqual(
            DiemleafSortOption.dateTimeDescending.sortItems([undated, a, z]).map(\.title),
            ["Zeta", "Alpha", "Floating"]
        )
    }

    func testWeeklyRepeatHonorsSelectedWeekdays() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        // 2026-12-14 is a Monday (weekday 2 in Gregorian).
        let start = Date(timeIntervalSince1970: 1_797_206_400)
        let rule = RepeatRule(
            frequency: .weekly,
            weekdays: [2, 4],
            endMode: .afterOccurrences,
            endOccurrences: 4
        )
        let dates = rule.occurrences(startingAt: start, calendar: calendar)
        XCTAssertEqual(dates.count, 4)
        XCTAssertEqual(dates.map { calendar.component(.weekday, from: $0) }, [2, 4, 2, 4])
    }

    func testMarkdownFileNamesMatchAndroidSlugShortIdSchema() {
        let item = ScheduleItem(id: "evt-1abc-def0", kind: .event, title: "Physics Seminar")
        XCTAssertEqual(MarkdownItemCodec.fileName(for: item), "physics-seminar-evt1abcd.md")
    }

    func testIcsExportAndImportRoundTripWithSanitization() throws {
        let evt = ScheduleItem(
            id: "ics-evt-1",
            kind: .event,
            title: "Chemistry Lecture 😀",
            startDate: Date(timeIntervalSince1970: 1_797_600_000),
            endDate: Date(timeIntervalSince1970: 1_797_603_600),
            tags: ["science"]
        )
        let rem = ScheduleItem(
            id: "ics-rem-1",
            kind: .reminder,
            title: "Submit worksheet",
            startDate: Date(timeIntervalSince1970: 1_797_610_000),
            tags: ["homework"]
        )
        let exported = IcsCodec.export([evt, rem])
        XCTAssertTrue(exported.contains("BEGIN:VEVENT"))
        XCTAssertTrue(exported.contains("BEGIN:VTODO"))
        XCTAssertFalse(exported.contains("😀"))

        let imported = try IcsCodec.importIcs(exported)
        XCTAssertEqual(imported.count, 2)
        XCTAssertEqual(imported[0].kind, .event)
        XCTAssertEqual(imported[0].title, "Chemistry Lecture")
        XCTAssertEqual(imported[1].kind, .reminder)
        XCTAssertEqual(imported[1].title, "Submit worksheet")

        XCTAssertThrowsError(try IcsCodec.importIcs("   "))
    }

    func testWidgetDeepLinksRoundTripAllSixDestinations() {
        for link in DiemleafDeepLink.allCases {
            XCTAssertEqual(DiemleafDeepLink.parse(link.url), link)
        }
        XCTAssertNil(DiemleafDeepLink.parse(URL(string: "https://example.com")!))
    }
}
