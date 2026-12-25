import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The whole day on the first screen, and under it, a turn of the crown away: timers, where the time went, the view,
/// other days, undo and settings. Tapping blocks opens them up close, to log.
struct DayScreen: View {
    @Bindable var model: AppModel
    @Environment(\.isLuminanceReduced) private var isLuminanceReduced
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    /// The watch gives views no undo manager, so the app keeps one.
    @State private var undoManager = UndoManager()
    /// What Undo and Redo would do now ("Undo Move Blocks"), nil when there's nothing to.
    @State private var undoTitle: String?
    @State private var redoTitle: String?
    /// Whether the offer to undo the last change shows, and what will take it away.
    @State private var showsUndoToast = false
    @State private var undoToastHiding: Task<Void, Never>?
    @State private var sheet: Sheet?
    /// The timer tapped, to stop or delete.
    @State private var tappedTimer: LiveTimer?
    /// The timer to delete once that's confirmed.
    @State private var deleting: LiveTimer?

    /// What opens over the day.
    private enum Sheet: String, Identifiable {
        case activities, timer, day, settings
        var id: String { rawValue }
    }

    /// Whether the current block pulses and, past bedtime, the horror moves. Dimmed on the wrist, nothing does.
    private var animates: Bool { !isLuminanceReduced && !reducesMotion }

    var body: some View {
        NavigationStack {
            // The day moves on a minute at a time; what animates in it has clocks of its own.
            TimelineView(.everyMinute) { context in
                day(model.shownSnapshot(at: context.date))
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(isPresented: isSelecting) {
                selection
            }
            .confirmationDialog(
                tappedTimer.map { name(of: $0) } ?? "", isPresented: isPresented($tappedTimer), titleVisibility: .visible,
                presenting: tappedTimer
            ) { timer in
                Button("Stop") { model.stopTimer(timer.id) }
                Button("Delete", role: .destructive) { deleting = timer }
            }
        }
        .alert(
            "Delete the \(deleting.map { name(of: $0) } ?? "") timer?", isPresented: isPresented($deleting),
            presenting: deleting
        ) { timer in
            Button("Delete", role: .destructive) { model.deleteTimer(timer.id) }
            Button("Cancel", role: .cancel) {}
        } message: { timer in
            Text("The \(WatchTimerRow.clock(timer.elapsed(at: .now))) it has run won't be logged.")
        }
        .sheet(item: $sheet) { sheet in
            switch sheet {
            case .activities:
                LogScreen(model: model, editor: editor) {
                    self.sheet = nil
                    model.selection = nil
                }
            case .timer: TimerScreen(model: model) { self.sheet = nil }
            case .day: DayPickerScreen(model: model) { self.sheet = nil }
            case .settings: SettingsScreen(model: model)
            }
        }
        // Dimmed on the wrist, nothing moves.
        .environment(\.pausesAnimation, isLuminanceReduced)
        .onAppear { model.undoManager = undoManager }
        .onChange(of: model.lastChange) {
            updateUndo()
            showUndoToast()
        }
        // Changing the routines or schedule drops what could be undone.
        .onChange(of: model.settings) { updateUndo() }
    }

    private func isPresented<Item>(_ item: Binding<Item?>) -> Binding<Bool> {
        Binding { item.wrappedValue != nil } set: { if !$0 { item.wrappedValue = nil } }
    }

    private func day(_ snapshot: DaySnapshot) -> some View {
        let theme = MoodTheme(mood: snapshot.mood, colorScheme: .dark)
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                WatchDayView(snapshot: snapshot, theme: theme, animates: animates, editor: editor)
                    .containerRelativeFrame(.vertical)
                if model.isShowingToday {
                    timers(theme: theme)
                }
                WatchDayTotals(snapshot: snapshot, theme: theme)
                controls(theme: theme)
            }
            .padding(.horizontal, 4)
        }
        .overlay(alignment: .bottom) { undoToast }
        .containerBackground(for: .navigation) {
            background(theme)
        }
    }

    /// The view shown, or the day when it isn't today.
    private var title: String {
        model.isShowingToday ? model.settings.track.name : dayTitle
    }

    private var dayTitle: String { model.title(of: model.shownDay) }

    /// The day's background, which flickers past bedtime. Dimmed on the wrist, it's black.
    @ViewBuilder private func background(_ theme: MoodTheme) -> some View {
        if isLuminanceReduced {
            Color.black
        } else {
            AnimatedBackground(theme: theme, animates: animates)
        }
    }

    // MARK: Logging

    private var editor: DayEditor {
        DayEditor(
            tool: $model.tool, selection: $model.selection, layer: $model.selectedLayer,
            paint: { model.set($0, to: $1.categoryID, layer: $2) }, toggle: { model.toggle($0, $1) },
            annotate: { model.setNote($1, for: $0, layer: $2) }, toggleFavorite: model.toggleFavorite,
            resize: { model.resize($0, to: $1, layer: $2) }, move: { model.move($0, by: $1, layer: $2) })
    }

    /// The blocks up close show as long as some are selected; going back drops the selection.
    private var isSelecting: Binding<Bool> {
        Binding { model.selection != nil } set: { if !$0 { model.selection = nil } }
    }

    private var selection: some View {
        TimelineView(.everyMinute) { context in
            let snapshot = model.shownSnapshot(at: context.date)
            let theme = MoodTheme(mood: snapshot.mood, colorScheme: .dark)
            WatchSelectionView(
                snapshot: snapshot, theme: theme, animates: animates, editor: editor,
                moved: { offset in
                    guard let range = model.selection else { return snapshot }
                    return model.shownSnapshot(at: context.date, moving: range, by: offset, layer: model.selectedLayer)
                },
                log: { sheet = .activities }, cleared: { model.selection = nil })
                .padding(.horizontal, 4)
                // Over the blocks, clear of what's under them to tap.
                .overlay(alignment: .bottom) { undoToast.padding(.bottom, 38) }
                .containerBackground(for: .navigation) { background(theme) }
        }
    }

    // MARK: Timers

    private func timers(theme: MoodTheme) -> some View {
        VStack(spacing: 6) {
            ForEach(model.timers) { timer in
                Button {
                    tappedTimer = timer
                } label: {
                    WatchTimerRow(timer: timer, category: category(of: timer), theme: theme)
                }
            }
            Button {
                sheet = .timer
            } label: {
                Label("Start Timer", systemImage: "stopwatch")
                    .font(.system(size: 14, weight: .semibold))
                    .frame(maxWidth: .infinity)
            }
        }
        .controlSize(.small)
    }

    private func category(of timer: LiveTimer) -> BlockCategory? {
        model.settings.categories.first { $0.id == timer.categoryID }
    }

    private func name(of timer: LiveTimer) -> String {
        category(of: timer)?.name ?? timer.categoryID
    }

    // MARK: The view, other days, undo and settings

    private func controls(theme: MoodTheme) -> some View {
        VStack(spacing: 6) {
            HStack(spacing: 6) {
                ForEach(Track.allCases, id: \.self) { track in
                    Button {
                        model.selection = nil
                        model.settings.track = track
                    } label: {
                        Label(track.name, systemImage: track.symbol)
                            .labelStyle(.titleOnly)
                            .frame(maxWidth: .infinity)
                    }
                    .tint(track == model.settings.track ? theme.text : nil)
                    .accessibilityAddTraits(track == model.settings.track ? .isSelected : [])
                }
            }
            HStack(spacing: 6) {
                Button {
                    model.showDay(-1)
                } label: {
                    Image(systemName: "chevron.left")
                }
                .accessibilityLabel("Previous Day")
                .fixedSize()
                Button {
                    sheet = .day
                } label: {
                    Text(dayTitle)
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity)
                }
                .accessibilityLabel("Go to a Day")
                .accessibilityValue(dayTitle)
                Button {
                    model.showDay(1)
                } label: {
                    Image(systemName: "chevron.right")
                }
                .accessibilityLabel("Next Day")
                .fixedSize()
            }
            if !model.isShowingToday {
                Button {
                    model.showToday()
                } label: {
                    Text("Today").frame(maxWidth: .infinity)
                }
                .accessibilityLabel("Go to Today")
            }
            HStack(spacing: 6) {
                Button(action: undo) {
                    Image(systemName: "arrow.uturn.backward").frame(maxWidth: .infinity)
                }
                .accessibilityLabel(undoTitle ?? "Undo")
                .disabled(undoTitle == nil)
                Button(action: redo) {
                    Image(systemName: "arrow.uturn.forward").frame(maxWidth: .infinity)
                }
                .accessibilityLabel(redoTitle ?? "Redo")
                .disabled(redoTitle == nil)
                Button {
                    sheet = .settings
                } label: {
                    Image(systemName: "gearshape").frame(maxWidth: .infinity)
                }
                .accessibilityLabel("Settings")
            }
        }
        .font(.system(size: 13, weight: .semibold))
        .lineLimit(1)
        .controlSize(.small)
        .buttonBorderShape(.capsule)
    }

    /// Offers to take back the last change for a few seconds after it, or put back the one just undone.
    @ViewBuilder private var undoToast: some View {
        let isRedo = model.lastChange?.kind == .undone
        if showsUndoToast, let title = isRedo ? redoTitle : undoTitle {
            Button {
                if isRedo { redo() } else { undo() }
            } label: {
                Label(title, systemImage: isRedo ? "arrow.uturn.forward" : "arrow.uturn.backward")
                    .font(.system(size: 14, weight: .semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(.regularMaterial, in: Capsule())
            }
            .buttonStyle(.plain)
            .transition(.move(edge: .bottom).combined(with: .opacity))
        }
    }

    private func undo() {
        if undoManager.canUndo { undoManager.undo() }
    }

    private func redo() {
        if undoManager.canRedo { undoManager.redo() }
    }

    private func updateUndo() {
        undoTitle = undoManager.canUndo ? undoManager.undoMenuItemTitle : nil
        redoTitle = undoManager.canRedo ? undoManager.redoMenuItemTitle : nil
    }

    private func showUndoToast() {
        undoToastHiding?.cancel()
        withAnimation(reducesMotion ? nil : .snappy) { showsUndoToast = true }
        undoToastHiding = Task {
            try? await Task.sleep(for: .seconds(5))
            guard !Task.isCancelled else { return }
            withAnimation(reducesMotion ? nil : .snappy) { showsUndoToast = false }
        }
    }
}

/// The day's background, which flickers past bedtime.
private struct AnimatedBackground: View {
    let theme: MoodTheme
    let animates: Bool

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 15, paused: !animates || theme.mood < .dread)) { context in
            MoodBackground(
                theme: theme,
                time: animates && theme.mood >= .dread
                    ? context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: 10_000) : 0)
        }
    }
}
