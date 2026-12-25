import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// Starts a timer: whether it counts down, a countdown's length from the wheel, then the activity to time. Picking it
/// starts the timer, so there's no button to look for.
struct TimerScreen: View {
    @Bindable var model: AppModel
    @Binding var isOpen: Bool

    var body: some View {
        let snapshot = model.snapshot
        NavigationStack {
            WatchActivityList(
                snapshot: snapshot, theme: MoodTheme(mood: snapshot.mood, colorScheme: .dark),
                marked: Set(model.timers.map(\.categoryID))
            ) { id in
                model.startTimer(id)
                isOpen = false
            } header: {
                Section {
                    Toggle("Count Down", isOn: countsDown)
                    if model.countdownMinutes != nil {
                        Picker("Length", selection: length) {
                            ForEach(lengths, id: \.self) { minutes in
                                Text(CountdownLength.text(minutes)).tag(minutes)
                            }
                        }
                        .pickerStyle(.navigationLink)
                    }
                }
            }
            .navigationTitle("Start Timer")
        }
        .onAppear {
            // Each time it opens, a countdown starts at the default.
            if model.countdownMinutes != nil { model.countdownMinutes = model.countdownDefault }
        }
    }

    private var countsDown: Binding<Bool> {
        Binding { model.countdownMinutes != nil } set: { model.countdownMinutes = $0 ? model.countdownDefault : nil }
    }

    private var length: Binding<Int> {
        Binding { model.countdownMinutes ?? model.countdownDefault } set: { model.countdownMinutes = $0 }
    }

    /// Up to 3 hours, a block at a time, then by the half hour to 12, and the length set.
    private var lengths: [Int] {
        let short = Array(stride(from: Schedule.blockMinutes, through: 3 * 60, by: Schedule.blockMinutes))
        let long = Array(stride(from: 3 * 60 + 30, through: 12 * 60, by: 30))
        return Set(short + long + [length.wrappedValue]).sorted()
    }
}
