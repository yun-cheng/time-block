import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The phone's settings, in its order: today's times and notifications here, and a screen each for the grid, sleep
/// shifts, the routine and the activities.
struct SettingsScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        // Today's times, which a sleep shift moves day by day.
        let schedule = model.schedule
        NavigationStack {
            Form {
                Section {
                    WheelsRow("Wake up", time: time(\.wakeMinute))
                    WheelsRow("Bedtime", time: time(\.bedMinute))
                    Picker("Wind down", selection: $model.settings.windDownMinutes) {
                        lengths(none: "None", with: model.settings.windDownMinutes)
                    }
                    ValueLabel(
                        "Usable blocks",
                        value: "\(schedule.awakeBlocks) · \(durationText(blocks: schedule.awakeBlocks))")
                } header: {
                    Text("Schedule")
                } footer: {
                    if isShifting { Text("Today's times, on a sleep shift.") }
                }
                Section("Notifications") {
                    Toggle("Wind down", isOn: $model.settings.notifiesWindDown)
                        .disabled(model.settings.windDownMinutes == 0)
                    Toggle("Bedtime", isOn: $model.settings.notifiesBedtime)
                    Picker("Before bedtime", selection: $model.settings.bedtimeNoticeMinutes) {
                        lengths(none: "At bedtime", with: model.settings.bedtimeNoticeMinutes)
                    }
                    .disabled(!model.settings.notifiesBedtime)
                }
                Section {
                    NavigationLink("Grid") { GridScreen(grid: $model.settings.grid) }
                    NavigationLink {
                        SleepShiftScreen(model: model)
                    } label: {
                        if model.settings.sleepShift == nil {
                            Text("Sleep Shift")
                        } else {
                            ValueLabel(
                                "Sleep Shift", value: "Heading to \(SleepShiftText.times(model.settings.schedule))")
                        }
                    }
                    NavigationLink("Routine") { RoutineScreen(model: model) }
                    NavigationLink("Activities") { ActivitiesScreen(model: model) }
                }
            }
            .navigationTitle("Settings")
        }
    }

    /// Whether a sleep shift has started moving today's times, which it carries on from.
    private var isShifting: Bool {
        model.settings.sleepShift.map { $0.startDay <= model.dayLog.day } ?? false
    }

    /// None to 2 hours, a block at a time, and the length set.
    private func lengths(none: String, with current: Int) -> some View {
        let lengths = Set(Array(stride(from: 0, through: 2 * 60, by: Schedule.blockMinutes)) + [current])
        return ForEach(lengths.sorted(), id: \.self) {
            Text($0 == 0 ? none : CountdownLength.text($0)).tag($0)
        }
    }

    /// One of today's times.
    private func time(_ field: WritableKeyPath<Schedule, Int>) -> Binding<Int> {
        Binding {
            model.schedule[keyPath: field]
        } set: { minute in
            var schedule = model.schedule
            schedule[keyPath: field] = minute
            // Rebuild so the day's rollover point follows the new wake time.
            model.setSchedule(Schedule(wakeMinute: schedule.wakeMinute, bedMinute: schedule.bedMinute))
        }
    }
}

/// How the grid marks the time.
private struct GridScreen: View {
    @Binding var grid: GridMarks

    var body: some View {
        Form {
            Picker("Minute gaps", selection: $grid.gapMinutes) { minutes }
            Picker("Minute numbers", selection: $grid.labelMinutes) { minutes }
            Picker("Hour gaps", selection: $grid.hourGaps) {
                Text("On the clock").tag(GridMarks.HourGaps.clock)
                Text("Dividing the day").tag(GridMarks.HourGaps.divided)
                Text("None").tag(GridMarks.HourGaps.none)
            }
            switch grid.hourGaps {
            case .clock:
                Picker("Every", selection: $grid.gapHours) {
                    ForEach([3, 6, 12], id: \.self) { Text("\($0) hours").tag($0) }
                }
            case .divided:
                Picker("Into", selection: $grid.dayParts) {
                    ForEach(2...6, id: \.self) { Text("\($0) parts").tag($0) }
                }
            case .none:
                EmptyView()
            }
        }
        .navigationTitle("Grid")
    }

    @ViewBuilder private var minutes: some View {
        ForEach([10, 15, 20, 30], id: \.self) { Text("Every \($0) minutes").tag($0) }
        Text("None").tag(0)
    }
}
