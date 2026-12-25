import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The whole day on the first screen, and under it, a turn of the crown away: timers, where the time went, the view,
/// other days, undo and settings. Tapping blocks opens them up close, to log.
struct DayScreen: View {
    @Bindable var model: AppModel
    @Environment(\.isLuminanceReduced) private var isLuminanceReduced
    /// The watch gives views no undo manager, so the app keeps one.
    @State private var undoManager = UndoManager()
    @State private var canUndo = false
    @State private var canRedo = false
    /// Whether the offer to undo the last change shows, and what will take it away.
    @State private var showsUndoToast = false
    @State private var undoToastHiding: Task<Void, Never>?
    @State private var showsActivities = false
    @State private var showsTimerScreen = false
    @State private var showsSettings = false
    /// The timer tapped, to stop or delete.
    @State private var tappedTimer: LiveTimer?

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
            .sheet(isPresented: $showsTimerScreen) { TimerScreen(model: model, isOpen: $showsTimerScreen) }
            .sheet(isPresented: $showsSettings) { SettingsScreen(model: model) }
            .confirmationDialog(
                tappedTimer.map { name(of: $0) } ?? "", isPresented: Binding { tappedTimer != nil } set: { if !$0 { tappedTimer = nil } },
                titleVisibility: .visible, presenting: tappedTimer
            ) { timer in
                Button("Stop and Log") { model.stopTimer(timer.id) }
                Button("Delete", role: .destructive) { model.deleteTimer(timer.id) }
            } message: { _ in
                Text("Deleting it leaves what it ran unlogged.")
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

    private func day(_ snapshot: DaySnapshot) -> some View {
        let theme = MoodTheme(mood: snapshot.mood, colorScheme: .dark)
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                WatchDayView(snapshot: snapshot, theme: theme, animates: !isLuminanceReduced, editor: editor)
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
            // It flickers past bedtime.
            AnimatedBackground(theme: theme, animates: !isLuminanceReduced)
        }
    }

    /// The view shown, or the day when it isn't today.
    private var title: String {
        guard !model.isShowingToday else { return model.settings.track.name }
        return dayTitle
    }

    private var dayTitle: String {
        (DayID.date(model.shownDay) ?? .now).formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated))
    }

    // MARK: Logging

    private var editor: DayEditor {
        DayEditor(
            tool: $model.tool, selection: $model.selection, layer: $model.selectedLayer,
            paint: { model.set($0, to: $1.categoryID, layer: $2) }, toggle: { model.toggle($0, $1) },
            resize: { model.resize($0, to: $1, layer: $2) })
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
                snapshot: snapshot, theme: theme, editor: editor,
                log: {
                    model.tool = .normal
                    showsActivities = true
                },
                cleared: { model.selection = nil })
                .padding(.horizontal, 4)
                .containerBackground(for: .navigation) {
                    AnimatedBackground(theme: theme, animates: !isLuminanceReduced)
                }
        }
        .sheet(isPresented: $showsActivities) { activities }
    }

    /// The activities to log the selection as. Picking one goes back to the day, which offers to undo it.
    private var activities: some View {
        let snapshot = model.shownSnapshot(at: .now)
        let theme = MoodTheme(mood: snapshot.mood, colorScheme: .dark)
        let isLogged = model.selection.map(snapshot.isLogged(anyOf:)) ?? false
        return NavigationStack {
            WatchActivityList(snapshot: snapshot, theme: theme, marked: held(in: snapshot)) { id in
                editor.picked(id)
                showsActivities = false
                model.selection = nil
            } header: {
                if isLogged {
                    Toggle("Add to what's there", isOn: Binding { model.tool == .add } set: { model.tool = $0 ? .add : .normal })
                }
            }
            .navigationTitle("Log")
        }
    }

    /// The activities every selected block holds.
    private func held(in snapshot: DaySnapshot) -> Set<String> {
        guard let range = model.selection else { return [] }
        let cells = snapshot.cells[range.clamped(to: snapshot.cells.indices)]
        guard let first = cells.first else { return [] }
        return cells.dropFirst().reduce(Set(first.categoryIDs)) { $0.intersection($1.categoryIDs) }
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
                showsTimerScreen = true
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
                // The day shown, and the way back to today from another.
                Button {
                    model.showToday()
                } label: {
                    Text(model.isShowingToday ? dayTitle : "Today")
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity)
                }
                .disabled(model.isShowingToday)
                Button {
                    model.showDay(1)
                } label: {
                    Image(systemName: "chevron.right")
                }
                .accessibilityLabel("Next Day")
                .fixedSize()
            }
            HStack(spacing: 6) {
                Button(action: undo) {
                    Image(systemName: "arrow.uturn.backward").frame(maxWidth: .infinity)
                }
                .accessibilityLabel("Undo")
                .disabled(!canUndo)
                Button(action: redo) {
                    Image(systemName: "arrow.uturn.forward").frame(maxWidth: .infinity)
                }
                .accessibilityLabel("Redo")
                .disabled(!canRedo)
                Button {
                    showsSettings = true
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

    /// Offers to take back the last change for a few seconds after it, over the day.
    @ViewBuilder private var undoToast: some View {
        if showsUndoToast {
            Button(action: undo) {
                Label("Undo", systemImage: "arrow.uturn.backward")
                    .font(.system(size: 14, weight: .semibold))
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
        canUndo = undoManager.canUndo
        canRedo = undoManager.canRedo
    }

    private func showUndoToast() {
        undoToastHiding?.cancel()
        let isMade = model.lastChange?.kind == .made
        withAnimation(.snappy) { showsUndoToast = isMade }
        guard isMade else { return }
        undoToastHiding = Task {
            try? await Task.sleep(for: .seconds(5))
            guard !Task.isCancelled else { return }
            withAnimation(.snappy) { showsUndoToast = false }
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
