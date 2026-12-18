import XCTest
@testable import Diemleaf

final class DiemleafMacTests: XCTestCase {

    func testPlainTextAndEnglishWordNlpOnMacOS() {
        XCTAssertEqual(DiemleafPlainText.parseTimeOfDay(from: "two thirty pm")?.hour, 14)
        XCTAssertEqual(DiemleafPlainText.parseDurationMinutes(from: "forty five minutes"), 45)
        XCTAssertEqual(DiemleafPlainText.parseDurationMinutes(from: "fourty five minutes"), 45)
        XCTAssertFalse(DiemleafPlainText.sanitize("Notes 😀 :)").contains("😀"))
    }

    func testVanillaShortcutDefaultsAreUnassignedAndAlphabeticalOnMacOS() {
        XCTAssertTrue(DiemleafShortcutAction.vanillaDefaultBindings.isEmpty)
        let names = DiemleafShortcutAction.alphabeticalEntries.map(\.displayName)
        XCTAssertEqual(names, names.sorted { $0.lowercased() < $1.lowercased() })
    }

    func testMarkdownVaultAndIcsRoundTripOnMacOS() async throws {
        let tempRoot = FileManager.default.temporaryDirectory
            .appendingPathComponent("diemleaf_mac_test_\(UUID().uuidString)", isDirectory: true)
        defer { try? FileManager.default.removeItem(at: tempRoot) }

        let store = await MainActor.run { MarkdownVaultStore(rootURL: tempRoot, enableSystemNotifications: false) }
        let evt = ScheduleItem(
            id: "mac-evt-1",
            kind: .event,
            title: "Design Review",
            startDate: Date(timeIntervalSince1970: 1_797_600_000),
            endDate: Date(timeIntervalSince1970: 1_797_603_600),
            isPinned: true,
            tags: ["work"]
        )
        await MainActor.run {
            store.saveItem(evt)
            store.saveUnscheduledNote("Mac quick note")
        }

        let exported = IcsCodec.export([evt])
        let imported = try IcsCodec.importIcs(exported)
        XCTAssertEqual(imported.count, 1)
        XCTAssertEqual(imported.first?.title, "Design Review")

        let topFolders = try FileManager.default.contentsOfDirectory(atPath: tempRoot.path).sorted()
        XCTAssertEqual(
            topFolders,
            ["Calendar_Diemleaf", "Reminders_Diemleaf", "Settings_Diemleaf", "Unscheduled_Diemleaf"]
        )
    }

    func testSwitchRootFolderAndLiveSyncPicksUpExternalMarkdown() async throws {
        let rootA = FileManager.default.temporaryDirectory
            .appendingPathComponent("diemleaf_mac_a_\(UUID().uuidString)", isDirectory: true)
        let rootB = FileManager.default.temporaryDirectory
            .appendingPathComponent("diemleaf_mac_b_\(UUID().uuidString)", isDirectory: true)
        defer {
            try? FileManager.default.removeItem(at: rootA)
            try? FileManager.default.removeItem(at: rootB)
        }

        let store = await MainActor.run { MarkdownVaultStore(rootURL: rootA, enableSystemNotifications: false) }
        await MainActor.run {
            store.switchRootFolder(to: rootB)
        }

        // Write an external Markdown reminder into rootB/Reminders_Diemleaf/
        let extItem = ScheduleItem(id: "ext-rem-1", kind: .reminder, title: "Synced from iCloud")
        let extFile = rootB
            .appendingPathComponent("Reminders_Diemleaf", isDirectory: true)
            .appendingPathComponent("ext-rem-1.md")
        try MarkdownItemCodec.encode(extItem).write(to: extFile, atomically: true, encoding: .utf8)

        await MainActor.run {
            store.syncNow()
        }

        let loaded = await MainActor.run { store.items }
        let pollMicros = await MainActor.run { store.lastPollMicros }
        XCTAssertEqual(loaded.count, 1)
        XCTAssertEqual(loaded.first?.title, "Synced from iCloud")
        XCTAssertGreaterThanOrEqual(pollMicros, 0)
    }
}
