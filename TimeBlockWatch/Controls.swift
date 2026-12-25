import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// Two or three choices side by side on a row of their own, the one picked filled in, like the phone's tools and
/// counts.
struct ChoiceRow<Value: Hashable>: View {
    let title: String
    @Binding var selection: Value
    /// Each choice's name and value, in order.
    let options: [(name: String, value: Value)]

    var body: some View {
        HStack(spacing: 4) {
            ForEach(options, id: \.value) { option in
                let isPicked = option.value == selection
                Button {
                    selection = option.value
                } label: {
                    Text(option.name)
                        .font(.system(size: 14, weight: .semibold))
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .padding(.horizontal, 4)
                        .frame(maxWidth: .infinity, minHeight: 34)
                        .foregroundStyle(isPicked ? Color.black : Color.primary)
                        .background(Capsule().fill(.white.opacity(isPicked ? 1 : 0.14)))
                        .contentShape(Capsule())
                }
                // Each takes its own taps, rather than the row.
                .buttonStyle(.plain)
                .accessibilityAddTraits(isPicked ? .isSelected : [])
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(title)
        .listRowBackground(Color.clear)
        .listRowInsets(EdgeInsets(top: 2, leading: 0, bottom: 2, trailing: 0))
    }
}

/// What a row that opens a screen is set to, under its name.
struct ValueLabel: View {
    let title: String
    let value: String

    init(_ title: String, value: String) {
        self.title = title
        self.value = value
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(title)
            Text(value)
                .font(.footnote.monospacedDigit())
                .foregroundStyle(.secondary)
        }
    }
}

/// Hours and minutes, each on a wheel of its own for the Digital Crown.
struct Wheels: View {
    @Binding var minutes: Int
    let range: ClosedRange<Int>
    /// Whether it's a time of day, "07 : 30", rather than a length, "1 h 30 min".
    var isTime = false
    /// Minutes between the ones to pick.
    var step = Schedule.blockMinutes

    var body: some View {
        HStack(spacing: 4) {
            Picker("Hours", selection: Binding { minutes / 60 } set: { set($0 * 60 + minutes % 60) }) {
                ForEach(0...(range.upperBound / 60), id: \.self) { hours in
                    Text(isTime ? String(format: "%02d", hours) : "\(hours) h").tag(hours)
                }
            }
            if isTime { Text(":") }
            Picker("Minutes", selection: Binding { minutes % 60 } set: { set(minutes / 60 * 60 + $0) }) {
                ForEach(choices, id: \.self) { Text(isTime ? String(format: "%02d", $0) : "\($0) min").tag($0) }
            }
        }
        .pickerStyle(.wheel)
        .labelsHidden()
        .font(.system(size: isTime ? 20 : 17, weight: .semibold, design: .rounded).monospacedDigit())
        .frame(height: 76)
    }

    /// The minutes to pick from, and the ones set.
    private var choices: [Int] {
        Set(Array(stride(from: 0, to: 60, by: step)) + [minutes % 60]).sorted()
    }

    private func set(_ new: Int) {
        minutes = min(max(new, range.lowerBound), range.upperBound)
    }
}

/// A row for a time or a length, which opens its wheels. It goes in once they're closed, not at every number they turn
/// past: each would lay the day out again.
struct WheelsRow: View {
    let title: String
    @Binding var minutes: Int
    let range: ClosedRange<Int>
    let isTime: Bool

    /// A length.
    init(_ title: String, length minutes: Binding<Int>, range: ClosedRange<Int>) {
        self.title = title
        _minutes = minutes
        self.range = range
        isTime = false
    }

    /// A time of day, in minutes since midnight.
    init(_ title: String, time minutes: Binding<Int>) {
        self.title = title
        _minutes = minutes
        range = 0...(24 * 60 - Schedule.blockMinutes)
        isTime = true
    }

    var body: some View {
        NavigationLink {
            Screen(row: self)
        } label: {
            ValueLabel(title, value: isTime ? Schedule.clockText(minutes) : CountdownLength.text(minutes))
        }
    }

    private struct Screen: View {
        let row: WheelsRow
        /// What they opened on. Left at that they change nothing, though it may have changed since, as a sleep shift's
        /// times do overnight.
        @State private var opened: Int
        @State private var value: Int

        init(row: WheelsRow) {
            self.row = row
            _opened = State(initialValue: row.minutes)
            _value = State(initialValue: row.minutes)
        }

        var body: some View {
            Wheels(minutes: $value, range: row.range, isTime: row.isTime)
                .navigationTitle(row.title)
                .onDisappear {
                    if value != opened { row.minutes = value }
                }
        }
    }
}

extension AppModel {
    /// The day shown as moving `range` `offset` blocks along would leave it, without moving it.
    func shownSnapshot(at date: Date, moving range: Range<Int>, by offset: Int, layer: String?) -> DaySnapshot {
        var log = otherLog ?? dayLog
        log.move(
            range, by: offset, in: settings.track, schedule: shownSnapshot(at: date).status.schedule,
            categories: settings.categories, layer: layer)
        return isShowingToday
            ? settings.snapshot(at: date, log: log, timers: timers) : settings.snapshot(of: log, today: dayLog.day)
    }

    /// A day as shown: "Sat 24 Oct", with the year when it isn't this one.
    func title(of day: String) -> String {
        let format = Date.FormatStyle.dateTime.weekday(.abbreviated).day().month(.abbreviated)
        return (DayID.date(day) ?? .now).formatted(day.prefix(4) == dayLog.day.prefix(4) ? format : format.year())
    }
}
