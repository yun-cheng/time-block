import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// What the selected blocks can be logged as: the tools, their note, and the activities. Picking one goes back to the
/// day, which offers to undo it.
struct LogScreen: View {
    @Bindable var model: AppModel
    let editor: DayEditor
    let close: () -> Void

    var body: some View {
        let snapshot = model.shownSnapshot(at: .now)
        let isLogged = model.selection.map(snapshot.isLogged(anyOf:)) ?? false
        NavigationStack {
            WatchActivityList(
                snapshot: snapshot, theme: MoodTheme(mood: snapshot.mood, colorScheme: .dark),
                marked: picked(in: snapshot), toggleFavorite: model.toggleFavorite
            ) { id in
                editor.picked(id)
                close()
            } header: {
                // Empty blocks have nothing to add to, or to note.
                if isLogged {
                    Section {
                        ChoiceRow(title: "Tool", selection: $model.tool, options: Tool.allCases.map { ($0.name, $0) })
                        WatchNoteField(snapshot: snapshot, editor: editor)
                    } header: {
                        if let hint = hint(in: snapshot) { Text(hint).monospacedDigit() }
                    }
                }
            }
            .navigationTitle(isLogged ? "Edit Blocks" : "Log Blocks")
        }
        .onAppear { model.tool = .normal }
    }

    /// The activities to show as picked: the one picked out of a stack, or else those every selected block holds.
    private func picked(in snapshot: DaySnapshot) -> Set<String> {
        guard let range = model.selection else { return [] }
        if let layer = model.selectedLayer { return [layer] }
        let cells = snapshot.cells[range.clamped(to: snapshot.cells.indices)]
        guard let first = cells.first else { return [] }
        return cells.dropFirst().reduce(Set(first.categoryIDs)) { $0.intersection($1.categoryIDs) }
    }

    /// The times selected, and the activity picked out of them: "08:00–08:30 Lunch".
    private func hint(in snapshot: DaySnapshot) -> String? {
        guard let range = model.selection else { return nil }
        let clock = { (block: Int) in Schedule.clockText(snapshot.status.schedule.clockMinute(ofBlock: block)) }
        let name = model.selectedLayer.flatMap { snapshot.categories[$0] }.map { " \($0.name)" } ?? ""
        return "\(clock(range.lowerBound))–\(clock(range.upperBound))\(name)"
    }
}
