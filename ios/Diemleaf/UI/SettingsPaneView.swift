import SwiftUI
import UniformTypeIdentifiers

private enum SettingsSection: String, CaseIterable, Identifiable {
    case about = "About"
    case alarmHealth = "Alarm & Notification Health"
    case help = "Help"
    case howTo = "How To"
    case lightDarkMode = "Light or Dark Mode"
    case markdownVault = "Markdown Notes Folder & Live Sync"
    case offlinePortability = "Offline Data Portability"
    case privacySecurity = "Privacy & Security"
    case shortcutKeys = "Shortcut Keys"
    case zeroPii = "Zero-PII Local-First Privacy"

    var id: String { rawValue }
}

struct SettingsPaneView: View {
    @Bindable var store: MarkdownVaultStore
    @Environment(\.colorScheme) private var colorScheme

    @State private var searchOpen: Bool = false
    @State private var settingsQuery: String = ""
    @State private var expandedSection: SettingsSection? = nil
    @State private var helpShortcutGuideExpanded: Bool = false
    @State private var editingShortcutAction: DiemleafShortcutAction? = nil
    @State private var notificationStatus: String = "Checking..."
    @State private var showIcsExporter: Bool = false
    @State private var showIcsImporter: Bool = false
    @State private var exportDocument: IcsDocument = IcsDocument(text: "")
    @State private var portabilityStatus: String? = nil

    private var visibleSections: [SettingsSection] {
        let sorted = SettingsSection.allCases.sorted { $0.rawValue.lowercased() < $1.rawValue.lowercased() }
        let q = settingsQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return sorted }
        return sorted.filter { $0.rawValue.lowercased().contains(q) }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Settings")
                    .font(.title2.bold())

                // 1. Search Settings pinned first
                sectionButton(title: "Search Settings", isExpanded: searchOpen) {
                    searchOpen.toggle()
                }
                if searchOpen {
                    TextField("Search Settings, Help & Shortcut Keys", text: $settingsQuery)
                        .textInputAutocapitalization(.never)
                        .padding(12)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                        .onChange(of: settingsQuery) { _, newValue in
                            let clean = DiemleafPlainText.sanitize(newValue)
                            if clean != newValue { settingsQuery = clean }
                        }
                }

                // 2. Alphabetical Settings sections
                ForEach(visibleSections) { section in
                    let isExpanded = expandedSection == section
                    sectionButton(title: section.rawValue, isExpanded: isExpanded) {
                        expandedSection = isExpanded ? nil : section
                    }

                    if isExpanded {
                        VStack(alignment: .leading, spacing: 10) {
                            sectionBody(for: section)
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    }
                }
            }
            .padding(16)
        }
        .sheet(item: $editingShortcutAction) { action in
            ChangeShortcutSheet(store: store, action: action)
        }
        .task {
            notificationStatus = await LocalNotificationScheduler.shared.authorizationStatusLabel()
        }
        .fileExporter(
            isPresented: $showIcsExporter,
            document: exportDocument,
            contentType: UTType(filenameExtension: "ics") ?? .plainText,
            defaultFilename: "diemleaf-backup.ics"
        ) { result in
            switch result {
            case .success:
                portabilityStatus = "Exported \(store.items.count) items to .ics"
            case .failure(let err):
                portabilityStatus = "Export failed: \(err.localizedDescription)"
            }
        }
        .fileImporter(
            isPresented: $showIcsImporter,
            allowedContentTypes: [UTType(filenameExtension: "ics") ?? .plainText, .plainText],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .success(let urls):
                guard let url = urls.first else { return }
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                do {
                    let raw = try String(contentsOf: url, encoding: .utf8)
                    let imported = try IcsCodec.importIcs(raw)
                    for item in imported {
                        store.saveItem(item)
                    }
                    portabilityStatus = "Imported \(imported.count) items from .ics"
                } catch {
                    portabilityStatus = "Import failed: \(error.localizedDescription)"
                }
            case .failure(let err):
                portabilityStatus = "Import cancelled: \(err.localizedDescription)"
            }
        }
    }

    private func sectionButton(title: String, isExpanded: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            HStack {
                Text(isExpanded ? "✓ \(title)" : title)
                    .multilineTextAlignment(.leading)
                Spacer()
                Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
            }
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: isExpanded, cornerRadius: 12))
    }

    @ViewBuilder
    private func sectionBody(for section: SettingsSection) -> some View {
        switch section {
        case .about:
            Text("Diemleaf — Integrated Plain-Text Calendar & Reminders (iPhone)\nVersion: 1.0.0 (Build ios-f4)\nBundle: com.crispvanelabs.diemleaf\nStorage: Single-Instance Markdown Vault\nNetwork: None (100% Offline Local-First)")
                .font(.caption)

        case .alarmHealth:
            Text("Local Notification Status: \(notificationStatus)")
                .font(.caption)
            Button {
                Task {
                    _ = await LocalNotificationScheduler.shared.requestAuthorization()
                    notificationStatus = await LocalNotificationScheduler.shared.authorizationStatusLabel()
                }
            } label: {
                Text("Request / Refresh Notification Permission")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(DiemleafTapButtonStyle())

        case .help:
            sectionButton(title: "Shortcut Keys", isExpanded: helpShortcutGuideExpanded) {
                helpShortcutGuideExpanded.toggle()
            }
            if helpShortcutGuideExpanded {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Shortcut Keys Guide (Alphabetical A to Z)")
                        .font(.subheadline.bold())
                    Text("Vanilla installation assigns no shortcut keys to any element. Use Settings -> Shortcut Keys to assign or change shortcut keys.")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    ForEach(Array(DiemleafShortcutAction.alphabeticalEntries.enumerated()), id: \.element.id) { idx, action in
                        if idx > 0 {
                            Divider().background(DiemleafColors.outline(colorScheme))
                        }
                        let assigned = store.shortcuts[action]
                        HStack(alignment: .top, spacing: 8) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(action.displayName)
                                    .font(.subheadline.weight(.semibold))
                                Text("\(action.area) — \(action.description)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)

                            Text(assigned ?? "Not assigned")
                                .font(.caption.monospaced())
                                .fontWeight(assigned != nil ? .bold : .regular)
                        }
                    }

                    Button {
                        expandedSection = .shortcutKeys
                    } label: {
                        Text("Customize in Settings -> Shortcut Keys")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                .padding(12)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
            }

        case .howTo:
            Text("1. Tap the blue + button to add events or reminders using plain English words (e.g. 'two thirty pm', 'forty five minutes', 'Thu').\n2. Leave out date/time to save directly into Unscheduled.\n3. Tap any Calendar event or Reminder to edit start/end, plain-English duration, time zone, repeat rules, alerts, tags, or pin.\n4. Use Filter, Search, Sort, and Settings while your active bottom tab stays highlighted.")
                .font(.caption)

        case .lightDarkMode:
            HStack(spacing: 8) {
                ForEach(ThemeMode.allCases) { mode in
                    let isSelected = store.themeMode == mode
                    Button {
                        store.setThemeMode(mode)
                    } label: {
                        Text(isSelected ? "✓ \(mode.label)" : mode.label)
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                }
            }

        case .markdownVault:
            Text("Single-instance folders: Calendar_Diemleaf/, Reminders_Diemleaf/, Unscheduled_Diemleaf/, Settings_Diemleaf/settings.md.\nChecks and reuses existing folders without duplicating.")
                .font(.caption)

        case .offlinePortability:
            Text("Export or import RFC 5545 .ics calendar & reminder backups completely offline (10 MB / 2,000-item safety bounds).")
                .font(.caption)
                .foregroundStyle(.secondary)
            HStack(spacing: 10) {
                Button {
                    exportDocument = IcsDocument(text: IcsCodec.export(store.items))
                    showIcsExporter = true
                } label: {
                    Text("Export .ics")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    showIcsImporter = true
                } label: {
                    Text("Import .ics")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
            }
            if let status = portabilityStatus {
                Text(status)
                    .font(.caption)
            }

        case .privacySecurity:
            Text("100% offline local-first architecture with zero network calls, zero analytics, zero telemetry, and plain-text-only input hardening (no auto-URL linkification, no emoji/emoticon conversion).")
                .font(.caption)

        case .shortcutKeys:
            let assignedCount = store.shortcuts.count
            let totalCount = DiemleafShortcutAction.alphabeticalEntries.count
            Text("Assigned: \(assignedCount) of \(totalCount) elements. Default vanilla setup leaves all shortcut keys unassigned.")
                .font(.caption)
                .foregroundStyle(.secondary)

            Button {
                store.clearAllShortcuts()
            } label: {
                Text("Clear All Shortcuts (Vanilla Default)")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(DiemleafTapButtonStyle())
            .disabled(assignedCount == 0)

            ForEach(Array(DiemleafShortcutAction.alphabeticalEntries.enumerated()), id: \.element.id) { idx, action in
                if idx > 0 {
                    Divider().background(DiemleafColors.outline(colorScheme))
                }
                let assigned = store.shortcuts[action]
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(action.displayName)
                            .font(.subheadline.weight(.semibold))
                        Text(assigned ?? "Not assigned")
                            .font(.caption.monospaced())
                            .foregroundStyle(assigned != nil ? .primary : .secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    Button("Change") {
                        editingShortcutAction = action
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
            }

        case .zeroPii:
            Text("Zero personal information, schedule entries, search queries, or device identifiers ever leave your iPhone.")
                .font(.caption)
        }
    }
}

private struct ChangeShortcutSheet: View {
    @Bindable var store: MarkdownVaultStore
    let action: DiemleafShortcutAction
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var inputText: String

    init(store: MarkdownVaultStore, action: DiemleafShortcutAction) {
        self.store = store
        self.action = action
        _inputText = State(initialValue: store.shortcuts[action] ?? "")
    }

    var body: some View {
        let normalized = ShortcutKeyCodec.normalize(inputText)
        let isBlank = inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        let isValid = isBlank || !normalized.isEmpty
        let conflict = store.shortcuts.first { $0.key != action && $0.value.caseInsensitiveCompare(normalized) == .orderedSame }?.key

        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Change Shortcut Key")
                    .font(.title3.bold())
                Spacer()
                Button("Cancel") { dismiss() }
                    .buttonStyle(DiemleafTapButtonStyle())
            }

            Text("\(action.displayName) (\(action.area))")
                .font(.headline)
            Text(action.description)
                .font(.caption)
                .foregroundStyle(.secondary)

            TextField("e.g. Cmd+K, Ctrl+1, F2 (blank = Not assigned)", text: $inputText)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled(true)
                .padding(12)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
                .onChange(of: inputText) { _, newValue in
                    let clean = DiemleafPlainText.sanitize(newValue)
                    if clean != newValue { inputText = clean }
                }

            if !isValid {
                Text("Enter a valid key or modifier combo (e.g. Cmd+K, Ctrl+Shift+S, F2), or leave blank to unassign.")
                    .font(.caption)
                    .foregroundStyle(DiemleafColors.deleteRed)
            } else if let conflict {
                Text("Currently assigned to \(conflict.displayName). Saving will reassign \(normalized) here.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } else if !normalized.isEmpty {
                Text("Normalized shortcut: \(normalized)")
                    .font(.caption.monospaced())
            }

            HStack(spacing: 10) {
                if store.shortcuts[action] != nil {
                    Button {
                        store.clearShortcut(action)
                        dismiss()
                    } label: {
                        Text("Clear")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                Button {
                    store.setShortcut(action, raw: normalized)
                    dismiss()
                } label: {
                    Text("Save")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
                .disabled(!isValid)
            }

            Spacer()
        }
        .padding(20)
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }
}
