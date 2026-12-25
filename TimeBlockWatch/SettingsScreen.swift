import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The settings that make sense on the wrist: today's times, winding down, and notifications. Routines, activities,
/// the grid and sleep shifts are for larger screens.
struct SettingsScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        // Today's times, which a sleep shift moves day by day.
        let schedule = model.schedule
        NavigationStack {
            Form {
                Section("Schedule") {
                    DatePicker("Wake up", selection: time(\.wakeMinute), displayedComponents: .hourAndMinute)
                    DatePicker("Bedtime", selection: time(\.bedMinute), displayedComponents: .hourAndMinute)
                    Picker("Wind down", selection: $model.settings.windDownMinutes) {
                        lengths(none: "None", with: model.settings.windDownMinutes)
                    }
                    LabeledContent("Usable blocks") {
                        Text("\(schedule.awakeBlocks) · \(durationText(blocks: schedule.awakeBlocks))")
                            .monospacedDigit()
                    }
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
            }
            .navigationTitle("Settings")
        }
    }

    /// None to 2 hours, a block at a time, and the length set.
    private func lengths(none: String, with current: Int) -> some View {
        ForEach(Set(Array(stride(from: 0, through: 2 * 60, by: Schedule.blockMinutes)) + [current]).sorted(), id: \.self) {
            Text($0 == 0 ? none : CountdownLength.text($0)).tag($0)
        }
    }

    /// One of today's times, as the clock time a picker takes. A minute between blocks goes to the nearest.
    private func time(_ field: WritableKeyPath<Schedule, Int>) -> Binding<Date> {
        Binding {
            DayID.date(of: model.schedule[keyPath: field], on: model.dayLog.day) ?? .now
        } set: { date in
            let parts = Calendar.current.dateComponents([.hour, .minute], from: date)
            let minute = (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
            var schedule = model.schedule
            schedule[keyPath: field] = (minute + 2) / Schedule.blockMinutes * Schedule.blockMinutes % (24 * 60)
            // Rebuild so the day's rollover point follows the new wake time.
            model.setSchedule(Schedule(wakeMinute: schedule.wakeMinute, bedMinute: schedule.bedMinute))
        }
    }
}
