import SwiftUI
import TimeBlockKit

/// The grid is one drawing, so what a screen reader finds in it is laid over it here: an element for each stretch of the
/// day, over its blocks, and one for the selection, whose end moves as its value is adjusted.
extension BlockGridView {
    /// The day's runs of blocks holding the same, and the gaps between them, of those in the rows shown.
    private var stretches: [Range<Int>] {
        let offset = snapshot.status.schedule.gridOffset
        let shown = resolvedRows.lowerBound * Schedule.blocksPerHour - offset
            ..< resolvedRows.upperBound * Schedule.blocksPerHour - offset
        var stretches: [Range<Int>] = []
        var index = 0
        while index < snapshot.cells.count {
            let stretch = snapshot.run(around: index)
            if stretch.overlaps(shown) { stretches.append(stretch.clamped(to: shown)) }
            index = stretch.upperBound
        }
        return stretches
    }

    /// The stretches, each selected with a double tap as with a click, and logged or cleared from its actions.
    var stretchElements: some View {
        GeometryReader { proxy in
            let layout = layout(size: proxy.size)
            ForEach(stretches, id: \.lowerBound) { stretch in
                let blocks = BlocksShape(frames: stretch.map(layout.frame))
                let bounds = blocks.bounds
                let isCurrent = stretch.contains { snapshot.cells[$0].phase == .current }
                Rectangle()
                    .contentShape(.accessibility, blocks)
                    .frame(width: bounds.width, height: bounds.height)
                    .position(x: bounds.midX, y: bounds.midY)
                    .accessibilityElement()
                    .accessibilityLabel(snapshot.spokenText(of: stretch))
                    .accessibilityValue(isCurrent ? "Now" : "")
                    .accessibilityAddTraits(stretch == selection ? .isSelected : [])
                    .modifier(StretchActions(grid: self, stretch: stretch))
            }
        }
    }

    /// The label beside the blocks, read as what's selected. Adjusting it moves the selection's end a block; its start
    /// has actions of its own. While nothing is, it's only what the pointer is over, which VoiceOver reads from the blocks.
    func selectionElement(_ label: some View) -> some View {
        label
            .accessibilityElement()
            .accessibilityLabel(selection.map { "Selected, \(snapshot.spokenText(of: $0, layer: selectedLayer))" } ?? "")
            .accessibilityAdjustableAction { direction in
                switch direction {
                case .increment: moveSelection(end: 1)
                case .decrement: moveSelection(end: -1)
                @unknown default: break
                }
            }
            .accessibilityAction(named: "Start Earlier") { moveSelection(start: -1) }
            .accessibilityAction(named: "Start Later") { moveSelection(start: 1) }
            .accessibilityAction(named: "Deselect") { onDeselect?() }
            .accessibilityHidden(selection == nil)
    }

    /// Selects from the selection's start to its end moved by some blocks, at least one and inside the day; still just
    /// the activity picked out while all of it holds that.
    private func moveSelection(start: Int = 0, end: Int = 0) {
        guard let selection else { return }
        let lower = max(0, selection.lowerBound + start)
        let upper = min(snapshot.cells.count, selection.upperBound + end)
        guard lower < upper else { return }
        let layer = selectedLayer.flatMap { layer in
            snapshot.cells[lower..<upper].allSatisfy { $0.layer(layer) != nil } ? layer : nil
        }
        select((lower..<upper, layer))
    }
}

/// What can be done with a stretch in a grid that takes edits; nothing in one that doesn't, such as a widget's.
private struct StretchActions: ViewModifier {
    let grid: BlockGridView
    let stretch: Range<Int>

    func body(content: Content) -> some View {
        if grid.onDrag != nil {
            let snapshot = grid.snapshot
            let first = stretch.lowerBound
            let layers = snapshot.cells[first].layers
            content
                .accessibilityAddTraits(.isButton)
                .accessibilityAction { grid.select(snapshot.target(at: first)) }
                .accessibilityActions {
                    if let onLog = grid.onLog {
                        Button(layers.isEmpty ? "Log" : "Edit") {
                            grid.select(snapshot.target(at: first))
                            onLog()
                        }
                    }
                    if layers.count > 1 {
                        ForEach(layers, id: \.categoryID) { layer in
                            Button("Select \(snapshot.categories[layer.categoryID]?.name ?? "")") {
                                grid.select(snapshot.target(at: first, card: layer.categoryID))
                            }
                        }
                    }
                    if let onClear = grid.onClear, !layers.isEmpty {
                        Button("Clear") { onClear(stretch, nil) }
                    }
                }
        } else {
            content
        }
    }
}

/// Some of the grid's blocks, drawn from the corner of the space they take up.
private struct BlocksShape: Shape {
    let frames: [CGRect]

    var bounds: CGRect { frames.dropFirst().reduce(frames.first ?? .zero) { $0.union($1) } }

    func path(in rect: CGRect) -> Path {
        let bounds = bounds
        return Path { path in path.addRects(frames.map { $0.offsetBy(dx: rect.minX - bounds.minX, dy: rect.minY - bounds.minY) }) }
    }
}

extension DaySnapshot {
    /// "09:00 to 11:00, Deep work, 2 hours, With Ana": what the label over the blocks shows, said in full. With `layer`,
    /// about that activity alone.
    func spokenText(of range: Range<Int>, layer: String? = nil) -> String {
        let cells = cells[range.clamped(to: cells.indices)]
        guard let first = cells.first else { return "" }
        let schedule = status.schedule
        let clock = { (block: Int) in Schedule.clockText(schedule.clockMinute(ofBlock: block)) }
        let ids = layer.map { [$0] } ?? first.categoryIDs
        let isShared = layer != nil || cells.allSatisfy { $0.categoryIDs == ids }
        let notes = Set(cells.map { cell in layer.map { cell.layer($0)?.note } ?? cell.note })
        var parts = ["\(clock(range.lowerBound)) to \(clock(range.upperBound))"]
        if !isShared {
            parts.append("Several activities")
        } else if ids.isEmpty {
            parts.append(first.emptyText)
        } else {
            parts.append(ids.map { categories[$0]?.name ?? "" }.joined(separator: " and "))
            if first.phase == .future { parts.append("planned") }
        }
        parts.append(spokenDuration(seconds: range.count * Schedule.blockMinutes * 60))
        if isShared, notes.count == 1, let note = notes.first ?? nil { parts.append(note) }
        return parts.joined(separator: ", ")
    }
}

extension BlockCell {
    /// What kind of empty it is.
    var emptyText: String {
        if isOvertime { return "Past bedtime" }
        return phase == .future ? isWindDown ? "Wind down" : "Nothing planned" : "Unlogged"
    }
}

/// "2 hours, 5 minutes", for reading out.
func spokenDuration(seconds: Int) -> String {
    Duration.seconds(seconds).formatted(.units(allowed: [.hours, .minutes, .seconds], width: .wide))
}
