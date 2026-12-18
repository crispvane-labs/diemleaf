import SwiftUI

/// Full editor sheet for both 'Edit Calendar Event' and 'Edit Reminder' on iPhone.
/// Feature parity with Android Diemleaf:
/// - Pinned button above title row (turns into yellow star when pinned)
/// - Start Date / Start Time, Plain-English Duration auto-updating End Date / End Time
/// - Region / Time Zone with live DST status & Sync with Device Clock
/// - Repeat (Does not repeat, everyday, every week, every month, every year, Custom with
///   four-rounded-corner spaced weekday cubes and strict Ends: Never / On Date / After N occurrences)
/// - 4 dynamic Black/White Alert buttons
/// - Clean Tags section ('Add tag' with zero unsolicited helper buttons)
/// - Two-step fail-safe Delete -> Confirm Deletion + Save
struct ItemEditorSheet: View {
    @Bindable var store: MarkdownVaultStore
    let originalItem: ScheduleItem
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var title: String
    @State private var isPinned: Bool
    @State private var hasSchedule: Bool
    @State private var startDate: Date
    @State private var endDate: Date
    @State private var durationPlainEnglish: String = ""
    @State private var recognizedDurationMinutes: Int? = nil
    @State private var timeZoneId: String
    @State private var showZonePicker: Bool = false
    @State private var zoneSearch: String = ""

    @State private var repeatFrequency: RepeatFrequency
    @State private var repeatIntervalText: String
    @State private var repeatUnit: CustomRepeatUnit
    @State private var repeatWeekdays: Set<Int>
    @State private var repeatEndMode: RepeatEndMode
    @State private var repeatEndUntilDate: Date
    @State private var repeatEndOccurrencesText: String

    @State private var alertMode: AlertDeliveryMode
    @State private var tags: [String]
    @State private var tagInput: String = ""
    @State private var showConfirmDelete: Bool = false

    private let weekdayCubes: [(Int, String)] = [
        (1, "S"), (2, "M"), (3, "T"), (4, "W"), (5, "T"), (6, "F"), (7, "S")
    ]

    init(store: MarkdownVaultStore, item: ScheduleItem) {
        self.store = store
        self.originalItem = item
        _title = State(initialValue: item.title)
        _isPinned = State(initialValue: item.isPinned)
        _hasSchedule = State(initialValue: item.startDate != nil || item.kind == .event)
        let start = item.startDate ?? Date()
        let end = item.endDate ?? start.addingTimeInterval(3600)
        _startDate = State(initialValue: start)
        _endDate = State(initialValue: end)
        _timeZoneId = State(initialValue: item.timeZoneIdentifier)
        _repeatFrequency = State(initialValue: item.repeatRule.frequency)
        _repeatIntervalText = State(initialValue: "\(item.repeatRule.interval)")
        _repeatUnit = State(initialValue: item.repeatRule.customUnit)
        _repeatWeekdays = State(initialValue: item.repeatRule.weekdays)
        _repeatEndMode = State(initialValue: item.repeatRule.endMode)
        _repeatEndUntilDate = State(initialValue: item.repeatRule.endUntilDate ?? start.addingTimeInterval(86400 * 30))
        _repeatEndOccurrencesText = State(initialValue: item.repeatRule.endOccurrences.map(String.init) ?? "5")
        _alertMode = State(initialValue: item.alertMode)
        _tags = State(initialValue: item.tags)
    }

    private var isCalendarEvent: Bool { originalItem.kind == .event }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                // Header
                HStack {
                    Text(isCalendarEvent ? "Edit Calendar Event" : "Edit Reminder")
                        .font(.title2.bold())
                    Spacer()
                    Button {
                        dismiss()
                    } label: {
                        Image(systemName: "xmark")
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }

                // Pinned button above title row (turns into yellow star when pinned)
                Button {
                    isPinned.toggle()
                } label: {
                    if isPinned {
                        Image(systemName: "star.fill")
                            .foregroundStyle(DiemleafColors.starYellow)
                            .font(.title3)
                            .accessibilityLabel("Pinned")
                    } else {
                        Text("Pinned")
                    }
                }
                .buttonStyle(DiemleafTapButtonStyle())

                // Title
                TextField(isCalendarEvent ? "Edit event title" : "Edit reminder title", text: $title)
                    .textInputAutocapitalization(.sentences)
                    .padding(12)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                    .onChange(of: title) { _, newValue in
                        let clean = DiemleafPlainText.sanitize(newValue)
                        if clean != newValue { title = clean }
                    }

                if !isCalendarEvent {
                    Toggle("Schedule date & time", isOn: $hasSchedule)
                        .font(.subheadline.weight(.medium))
                }

                if isCalendarEvent || hasSchedule {
                    // Start Date & Time
                    Text("Start")
                        .font(.headline)
                    DatePicker("Start", selection: $startDate, displayedComponents: [.date, .hourAndMinute])
                        .labelsHidden()
                        .onChange(of: startDate) { _, newStart in
                            if let mins = recognizedDurationMinutes {
                                endDate = newStart.addingTimeInterval(TimeInterval(mins * 60))
                            } else if endDate < newStart {
                                endDate = newStart.addingTimeInterval(3600)
                            }
                        }

                    // Duration (plain English words) -> auto updates End Date/Time
                    if isCalendarEvent {
                        Text("Duration (plain English words)")
                            .font(.headline)
                        TextField("e.g. one hour, forty five minutes", text: $durationPlainEnglish)
                            .textInputAutocapitalization(.sentences)
                            .padding(12)
                            .overlay(
                                RoundedRectangle(cornerRadius: 10, style: .continuous)
                                    .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                            )
                            .onChange(of: durationPlainEnglish) { _, newValue in
                                let clean = DiemleafPlainText.sanitize(newValue)
                                if clean != newValue { durationPlainEnglish = clean }
                                let mins = DiemleafPlainText.parseDurationMinutes(from: clean)
                                recognizedDurationMinutes = mins
                                if let mins {
                                    endDate = startDate.addingTimeInterval(TimeInterval(mins * 60))
                                }
                            }
                        if let mins = recognizedDurationMinutes {
                            Text("Auto-updated end date/time (+\(mins) minutes)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }

                        // End Date & Time
                        Text("End")
                            .font(.headline)
                        DatePicker("End", selection: $endDate, in: startDate..., displayedComponents: [.date, .hourAndMinute])
                            .labelsHidden()
                    }

                    // Region / Time Zone & Daylight Saving Sync
                    Text("Region / Time Zone")
                        .font(.headline)
                    Button {
                        showZonePicker = true
                    } label: {
                        HStack {
                            Image(systemName: "globe")
                            Text(describeTimeZone(timeZoneId, at: startDate))
                                .font(.subheadline)
                                .multilineTextAlignment(.leading)
                            Spacer()
                            Image(systemName: "chevron.down")
                        }
                    }
                    .buttonStyle(DiemleafTapButtonStyle())

                    // Repeat
                    Text("Repeat")
                        .font(.headline)
                    VStack(spacing: 8) {
                        ForEach(RepeatFrequency.allCases) { freq in
                            let isSelected = repeatFrequency == freq
                            Button {
                                repeatFrequency = freq
                            } label: {
                                Text(isSelected ? "✓ \(freq.label)" : freq.label)
                                    .frame(maxWidth: .infinity, alignment: .leading)
                            }
                            .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                        }
                    }

                    if repeatFrequency == .custom {
                        customRepeatSection
                    }
                }

                // Alerts (4 ordered dynamic Black/White buttons)
                Text("Alerts")
                    .font(.headline)
                VStack(spacing: 8) {
                    ForEach(AlertDeliveryMode.allCases) { mode in
                        let isSelected = alertMode == mode
                        Button {
                            alertMode = mode
                        } label: {
                            Text(isSelected ? "✓ \(mode.label)" : mode.label)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                    }
                }

                // Tags (clean 'Add tag' with zero unsolicited helper buttons)
                Text("Tags")
                    .font(.headline)
                HStack(spacing: 8) {
                    TextField("Add tag", text: $tagInput)
                        .textInputAutocapitalization(.never)
                        .padding(12)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                        .onChange(of: tagInput) { _, newValue in
                            let clean = DiemleafPlainText.sanitize(newValue)
                            if clean != newValue { tagInput = clean }
                        }
                    Button("Add") {
                        let clean = tagInput
                            .trimmingCharacters(in: .whitespacesAndNewlines)
                            .replacingOccurrences(of: "#", with: "")
                            .lowercased()
                        if !clean.isEmpty && !tags.contains(clean) {
                            tags.append(clean)
                        }
                        tagInput = ""
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }

                if !tags.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(tags, id: \.self) { tag in
                                Button {
                                    tags.removeAll { $0 == tag }
                                } label: {
                                    Text("✓ #\(tag)")
                                }
                                .buttonStyle(DiemleafTapButtonStyle(isSelected: true))
                            }
                        }
                    }
                }

                Divider()
                    .background(DiemleafColors.outline(colorScheme))

                // Two-step fail-safe Delete + Save
                HStack(spacing: 12) {
                    if showConfirmDelete {
                        Button {
                            store.deleteItem(id: originalItem.id)
                            dismiss()
                        } label: {
                            Text("Confirm Deletion")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isDestructive: true))
                    } else {
                        Button {
                            showConfirmDelete = true
                        } label: {
                            HStack(spacing: 6) {
                                Image(systemName: "trash")
                                Text("Delete")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isDestructive: true))
                    }

                    Button {
                        saveChanges()
                    } label: {
                        Text("Save")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
            .padding(20)
        }
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
        .sheet(isPresented: $showZonePicker) {
            timeZonePickerSheet
        }
    }

    private var customRepeatSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 8) {
                Text("Every")
                    .font(.subheadline)
                TextField("1", text: $repeatIntervalText)
                    .keyboardType(.numberPad)
                    .frame(width: 60)
                    .padding(10)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                ForEach(CustomRepeatUnit.allCases) { unit in
                    let isSelected = repeatUnit == unit
                    Button {
                        repeatUnit = unit
                    } label: {
                        Text(isSelected ? "✓ \(unit.label)" : unit.label)
                            .font(.caption)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                }
            }

            if repeatUnit == .week {
                // Spaced four-rounded-corner weekday cubes
                HStack(spacing: 6) {
                    ForEach(weekdayCubes, id: \.0) { dayNum, label in
                        let isSelected = repeatWeekdays.contains(dayNum)
                        Button {
                            if isSelected {
                                repeatWeekdays.remove(dayNum)
                            } else {
                                repeatWeekdays.insert(dayNum)
                            }
                        } label: {
                            Text(label)
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected, cornerRadius: 8))
                    }
                }
            }

            Text("Ends")
                .font(.subheadline.bold())

            HStack(spacing: 8) {
                Button {
                    repeatEndMode = .never
                } label: {
                    Text(repeatEndMode == .never ? "✓ Never" : "Never")
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: repeatEndMode == .never))

                Button {
                    repeatEndMode = .onDate
                } label: {
                    Text(repeatEndMode == .onDate ? "✓ On Date" : "On Date")
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: repeatEndMode == .onDate))

                Button {
                    repeatEndMode = .afterOccurrences
                } label: {
                    Text(repeatEndMode == .afterOccurrences ? "✓ After" : "After")
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: repeatEndMode == .afterOccurrences))
            }

            if repeatEndMode == .onDate {
                DatePicker("Ends on", selection: $repeatEndUntilDate, displayedComponents: [.date])
                    .labelsHidden()
            } else if repeatEndMode == .afterOccurrences {
                HStack(spacing: 8) {
                    TextField("5 or five", text: $repeatEndOccurrencesText)
                        .padding(10)
                        .frame(width: 120)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    Text("occurrences (max \(RepeatRule.maxOccurrences))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
        }
        .padding(12)
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
        )
    }

    private var timeZonePickerSheet: some View {
        let allZones = TimeZone.knownTimeZoneIdentifiers
        let filtered = zoneSearch.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? allZones
            : allZones.filter { $0.localizedCaseInsensitiveContains(zoneSearch) }

        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("Select Region / Time Zone")
                    .font(.headline)
                Spacer()
                Button("Close") { showZonePicker = false }
                    .buttonStyle(DiemleafTapButtonStyle())
            }

            Button {
                timeZoneId = TimeZone.current.identifier
                showZonePicker = false
            } label: {
                Text("Sync with Device Clock (\(TimeZone.current.identifier))")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(DiemleafTapButtonStyle())

            TextField("Search city or region", text: $zoneSearch)
                .padding(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )

            List(filtered, id: \.self) { zone in
                Button {
                    timeZoneId = zone
                    showZonePicker = false
                } label: {
                    Text(zone == timeZoneId ? "✓ \(zone)" : zone)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(.plain)
            }
            .listStyle(.plain)
        }
        .padding(16)
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }

    private func describeTimeZone(_ identifier: String, at date: Date) -> String {
        let tz = TimeZone(identifier: identifier) ?? .current
        let seconds = tz.secondsFromGMT(for: date)
        let hours = seconds / 3600
        let mins = abs(seconds % 3600) / 60
        let sign = hours >= 0 ? "+" : "-"
        let offset = String(format: "UTC%@%02d:%02d", sign, abs(hours), mins)
        let dst = tz.isDaylightSavingTime(for: date) ? "Daylight Saving Time" : "Standard Time"
        return "\(tz.identifier) (\(offset) • \(dst))"
    }

    private func saveChanges() {
        let parsedInterval = max(1, Int(repeatIntervalText.trimmingCharacters(in: .whitespaces)) ?? 1)
        let parsedOccurrences = RepeatRule.parseOccurrenceCount(from: repeatEndOccurrencesText)
            .map { min(max(1, $0), RepeatRule.maxOccurrences) }

        let rule = RepeatRule(
            frequency: repeatFrequency,
            interval: parsedInterval,
            customUnit: repeatUnit,
            weekdays: repeatWeekdays,
            endMode: repeatEndMode,
            endUntilDate: repeatEndMode == .onDate ? repeatEndUntilDate : nil,
            endOccurrences: repeatEndMode == .afterOccurrences ? (parsedOccurrences ?? 5) : nil
        )

        var updated = originalItem
        updated.title = DiemleafPlainText.sanitize(title).trimmingCharacters(in: .whitespacesAndNewlines)
        updated.isPinned = isPinned
        updated.startDate = (isCalendarEvent || hasSchedule) ? startDate : nil
        updated.endDate = isCalendarEvent ? max(startDate, endDate) : nil
        updated.timeZoneIdentifier = timeZoneId
        updated.repeatRule = (isCalendarEvent || hasSchedule) ? rule : RepeatRule()
        updated.alertMode = alertMode
        updated.tags = tags
        store.saveItem(updated)
        dismiss()
    }
}
