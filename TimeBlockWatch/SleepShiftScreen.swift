import SwiftUI
import TimeBlockKit

/// Moves your schedule to new times a step at a time: the shift under way, to hold, step, edit or stop, or the way to
/// start one.
struct SleepShiftScreen: View {
    @Bindable var model: AppModel

    var body: some View {
        let target = model.settings.schedule
        let today = model.dayLog.day
        List {
            if let shift = model.settings.sleepShift {
                Section {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Heading to \(SleepShiftText.times(target))")
                        Text(SleepShiftText.summary(of: shift, target: target, today: model.schedule))
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                        if let steps = SleepShiftText.steps(of: shift, target: target, after: today) {
                            Text(steps)
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .monospacedDigit()
                }
                if shift.movesOnNight(of: today, target: target) {
                    Button("Hold Tonight") { model.resumeSleepShift(nextStepOn: DayID.adding(1, to: today) ?? today) }
                } else {
                    Button("Step Tonight") { model.resumeSleepShift(nextStepOn: today) }
                }
                NavigationLink("Edit…") { SleepShiftEditor(model: model) }
                Button("Stop Shift") { model.stopSleepShift() }
            } else {
                NavigationLink {
                    SleepShiftEditor(model: model)
                } label: {
                    Label("Shift Gradually…", systemImage: "moon.zzz")
                }
            }
        }
        .navigationTitle("Sleep Shift")
    }
}

/// Sets up a shift, or changes the one under way from tonight on: the bedtime or wake time to get to, how big and how
/// often the steps are, and the night they start or the day to be there by.
private struct SleepShiftEditor: View {
    let model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var end = Schedule.End.bed
    @State private var minute: Int
    @State private var keepsSleep = true
    @State private var stepMinutes = 30
    @State private var everyDays = 1
    @State private var isByFinishDay = false
    @State private var date: Date

    init(model: AppModel) {
        self.model = model
        let today = model.dayLog.day
        guard let shift = model.settings.sleepShift else {
            // An hour earlier, from tonight.
            _minute = State(initialValue: (model.schedule.bedMinute + 23 * 60) % (24 * 60))
            _date = State(initialValue: DayID.date(today) ?? .now)
            return
        }
        // The shift as you set it, from where it's got to.
        let from = model.shiftPosition
        let target = model.settings.schedule
        _end = State(initialValue: shift.leads)
        _minute = State(initialValue: shift.leads == .bed ? target.bedMinute : target.wakeMinute)
        _keepsSleep = State(initialValue: SleepShift.distance(from: from.bedMinute, to: target.bedMinute)
            == SleepShift.distance(from: from.wakeMinute, to: target.wakeMinute))
        _stepMinutes = State(initialValue: shift.stepMinutes)
        _everyDays = State(initialValue: shift.everyDays)
        _isByFinishDay = State(initialValue: shift.isByFinishDay)
        let day = shift.isByFinishDay ? shift.finishDay(target: target) : shift.nextStepDay(from: today)
        _date = State(initialValue: DayID.date(day) ?? .now)
    }

    var body: some View {
        let from = model.shiftPosition
        let target = from.moving(end, to: minute, keepsSleep: keepsSleep)
        let shift = shift(from: from, target: target, isByFinishDay: isByFinishDay)
        let today = model.dayLog.day
        let isLate = SleepShiftText.isLate(shift, today: today)
        Form {
            Section("Move") {
                ChoiceRow(
                    title: "Move",
                    selection: Binding { end } set: {
                        guard $0 != end else { return }
                        end = $0
                        // An hour earlier than now.
                        minute = (($0 == .bed ? from.bedMinute : from.wakeMinute) + 23 * 60) % (24 * 60)
                    },
                    options: [("Bedtime", .bed), ("Wake time", .wake)])
                WheelsRow("To", time: $minute)
                Toggle(isOn: $keepsSleep) {
                    let other = end == .bed ? (from.wakeMinute, target.wakeMinute) : (from.bedMinute, target.bedMinute)
                    ValueLabel(
                        end == .bed ? "Wake time moves too" : "Bedtime moves too",
                        value: keepsSleep
                            ? "To \(Schedule.clockText(other.1)), so you sleep as long"
                            : "Stays at \(Schedule.clockText(other.0))")
                }
                Picker("Step", selection: $stepMinutes) {
                    ForEach([10, 15, 20, 30, 45, 60], id: \.self) { Text("\($0) min").tag($0) }
                }
                Picker("Every", selection: $everyDays) {
                    ForEach(1...7, id: \.self) { Text($0 == 1 ? "day" : "\($0) days").tag($0) }
                }
            }
            Section("Set") {
                ChoiceRow(
                    title: "Set",
                    selection: Binding { isByFinishDay } set: {
                        guard $0 != isByFinishDay else { return }
                        // The same shift, by its other end.
                        date = DayID.date($0 ? shift.finishDay(target: target) : shift.startDay) ?? date
                        isByFinishDay = $0
                    },
                    options: [("Start day", false), ("Finish day", true)])
                DatePicker(
                    isByFinishDay ? "There by" : "Starts", selection: $date, in: (DayID.date(today) ?? .now)...,
                    displayedComponents: .date)
            }
            Section {
                Text(SleepShiftText.preview(shift, target: target, today: today))
                    .font(.footnote.monospacedDigit())
                    .foregroundStyle(isLate ? AnyShapeStyle(.red) : AnyShapeStyle(.secondary))
                Button(model.settings.sleepShift == nil ? "Start Shift" : "Save") {
                    model.startSleepShift(shift, to: target)
                    dismiss()
                }
                .disabled(shift.stepCount(to: target) == 0 || isLate)
            }
        }
        .navigationTitle("Sleep Shift")
    }

    /// The shift as set: starting on the chosen day, or starting as late as gets you there by it.
    private func shift(from: Schedule, target: Schedule, isByFinishDay: Bool) -> SleepShift {
        let day = DayID.string(from: date)
        return isByFinishDay
            ? SleepShift(
                from: from, finishingOn: day, target: target, stepMinutes: stepMinutes, everyDays: everyDays,
                leads: end)
            : SleepShift(from: from, startDay: day, stepMinutes: stepMinutes, everyDays: everyDays, leads: end)
    }
}
