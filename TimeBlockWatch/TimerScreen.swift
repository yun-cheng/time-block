import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// Starts a timer: whether it counts down or up, a countdown's length, starred or from the wheels, then the activity to
/// time. Picking it starts the timer, so there's no button to look for.
struct TimerScreen: View {
    @Bindable var model: AppModel
    let close: () -> Void
    /// The countdown's length, kept while counting up so counting down goes back to it.
    @State private var length = CountdownLength.standard

    var body: some View {
        let snapshot = model.snapshot
        NavigationStack {
            WatchActivityList(
                snapshot: snapshot, theme: MoodTheme(mood: snapshot.mood, colorScheme: .dark),
                unavailable: (Set(model.timers.map(\.categoryID)), "Has a timer going"),
                toggleFavorite: model.toggleFavorite
            ) { id in
                model.startTimer(id)
                close()
            } header: {
                Section {
                    ChoiceRow(
                        title: "Count", selection: countsDown, options: [("Count Down", true), ("Count Up", false)])
                    if let minutes = model.countdownMinutes {
                        presets(minutes)
                        NavigationLink {
                            CountdownLengthScreen(model: model, minutes: Binding { length } set: { setLength($0) })
                        } label: {
                            ValueLabel(
                                "Length",
                                value: "\(CountdownLength.text(minutes)) · \(CountdownLength.blocks(minutes)) blocks")
                        }
                    }
                } footer: {
                    if model.countdownMinutes == nil { Text("It counts up from zero until you stop it.") }
                }
            }
            .navigationTitle("Start Timer")
        }
        .onAppear {
            // Each time it opens, a countdown starts at the default.
            length = model.countdownDefault
            if model.countdownMinutes != nil { model.countdownMinutes = length }
        }
    }

    /// The starred lengths, to pick in a tap.
    private func presets(_ minutes: Int) -> some View {
        ScrollView(.horizontal) {
            HStack(spacing: 4) {
                ForEach(model.countdownPresets, id: \.self) { preset in
                    Button {
                        setLength(preset)
                    } label: {
                        Label(CountdownLength.text(preset), systemImage: "timer")
                            .font(.system(size: 13, weight: .semibold))
                            .padding(.horizontal, 10)
                            .frame(minHeight: 32)
                            .background(Capsule().fill(.white.opacity(preset == minutes ? 0.3 : 0.12)))
                            .contentShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityAddTraits(preset == minutes ? .isSelected : [])
                }
            }
        }
        .scrollIndicators(.hidden)
        .listRowBackground(Color.clear)
        .listRowInsets(EdgeInsets(top: 2, leading: 0, bottom: 2, trailing: 0))
    }

    private var countsDown: Binding<Bool> {
        Binding { model.countdownMinutes != nil } set: { model.countdownMinutes = $0 ? length : nil }
    }

    /// Sets the countdown's length, from a minute to the longest.
    private func setLength(_ minutes: Int) {
        length = min(max(minutes, 1), CountdownLength.longest)
        model.countdownMinutes = length
    }
}

/// A countdown's length on wheels, which can be starred to pick in a tap, or made what countdowns start at.
private struct CountdownLengthScreen: View {
    @Bindable var model: AppModel
    @Binding var minutes: Int

    var body: some View {
        let isStarred = model.countdownPresets.contains(minutes)
        ScrollView {
            VStack(spacing: 8) {
                Wheels(minutes: $minutes, range: 1...CountdownLength.longest, step: 1)
                Text("\(CountdownLength.blocks(minutes)) blocks")
                    .font(.footnote.monospacedDigit())
                    .foregroundStyle(.secondary)
                Button(isStarred ? "Unstar" : "Star", systemImage: isStarred ? "star.slash" : "star") {
                    if isStarred {
                        model.countdownPresets.removeAll { $0 == minutes }
                    } else {
                        model.countdownPresets = (model.countdownPresets + [minutes]).sorted()
                    }
                }
                if minutes != model.countdownDefault {
                    Button("Set as Default", systemImage: "checkmark.circle") { model.countdownDefault = minutes }
                }
            }
        }
        .navigationTitle("Length")
    }
}
