import SwiftUI
import TimeBlockKit

/// "12:20 · Study → Exercise" or "18:20–19:25 · Social · 1h 5m · Dinner": when the blocks are, what they
/// hold (when it is one thing), how long, their note, and what the brush would make them.
struct BlockInfo: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    let range: Range<Int>
    /// The one activity of a stack it's about, if it's about one.
    let layer: String?
    let brush: Brush?

    var body: some View {
        let schedule = snapshot.status.schedule
        let cells = snapshot.cells[range.clamped(to: snapshot.cells.indices)]
        // Named when every block holds the same thing; about one activity, the blocks as they'd be holding just that.
        let shared = layer.map { layer in
            cells.first.map { $0.holding($0.layer(layer).map { [$0] } ?? [BlockCell.Layer(categoryID: layer)]) }
        } ?? cells.first.flatMap { first in cells.allSatisfy { $0.categoryIDs == first.categoryIDs } ? first : nil }
        let notes = Set(cells.map { cell in layer.map { cell.layer($0)?.note } ?? cell.note })
        HStack(spacing: 5) {
            let start = Schedule.clockText(schedule.clockMinute(ofBlock: range.lowerBound))
            Text(range.count == 1 ? start : "\(start)–\(Schedule.clockText(schedule.clockMinute(ofBlock: range.upperBound)))")
                .monospacedDigit()
                .foregroundStyle(theme.text)
                .fixedSize()
            if let shared {
                content(of: shared)
            }
            if range.count > 1 {
                Text(durationText(blocks: range.count)).foregroundStyle(theme.secondaryText).fixedSize()
            }
            if shared != nil, notes.count == 1, let note = notes.first ?? nil {
                // The label is as wide as what it says, up to the day's width, so a long note is shortened here.
                Text(note.count > 40 ? note.prefix(39) + "…" : note)
                    .italic()
                    .foregroundStyle(theme.text)
            }
            let timed = snapshot.sessions(of: layer.map { [$0] } ?? shared?.categoryIDs ?? [], in: range)
            if !timed.isEmpty {
                Label(
                    timed.prefix(2).map { "\(time($0.start))–\(time($0.end))" }.joined(separator: ", ")
                        + (timed.count > 2 ? " +\(timed.count - 2)" : ""),
                    systemImage: "stopwatch"
                )
                .monospacedDigit()
                .foregroundStyle(theme.secondaryText)
            }
            if case .layer = brush {
                Image(systemName: "plus").foregroundStyle(theme.secondaryText)
                if let category = brush?.categoryID.flatMap({ snapshot.categories[$0] }) {
                    Label(category.name, systemImage: category.symbol).foregroundStyle(theme.color(of: category))
                }
            } else if let brush, shared?.categoryIDs != (brush.categoryID.map { [$0] } ?? []) {
                Image(systemName: "arrow.right").foregroundStyle(theme.secondaryText)
                if let category = brush.categoryID.flatMap({ snapshot.categories[$0] }) {
                    Label(category.name, systemImage: category.symbol).foregroundStyle(theme.color(of: category))
                } else {
                    Label("Clear", systemImage: "eraser").foregroundStyle(theme.text)
                }
            }
        }
        .font(.system(size: 11, weight: .semibold))
        .lineLimit(1)
        .padding(.horizontal, 8)
        .padding(.vertical, 4)
        .background(RoundedRectangle(cornerRadius: 6).fill(theme.backgroundTop).shadow(color: .black.opacity(0.3), radius: 4, y: 1))
        .overlay(RoundedRectangle(cornerRadius: 6).strokeBorder(theme.text.opacity(0.15)))
    }

    /// What a block holds: its activities, bottom first, or else what kind of empty it is.
    @ViewBuilder private func content(of cell: BlockCell) -> some View {
        if !cell.layers.isEmpty {
            let categories = cell.categoryIDs.compactMap { snapshot.categories[$0] }
            ForEach(Array(categories.enumerated()), id: \.offset) { position, category in
                if position > 0 {
                    Text("+").foregroundStyle(theme.secondaryText)
                }
                let isLast = position == categories.count - 1
                Label(cell.phase == .future && isLast ? "\(category.name) (planned)" : category.name, systemImage: category.symbol)
                    .foregroundStyle(theme.color(of: category))
            }
        } else if cell.isOvertime {
            Text("Past bedtime").foregroundStyle(theme.accent)
        } else {
            Text(cell.phase == .future ? cell.isWindDown ? "Wind down" : "Nothing planned" : "Unlogged")
                .foregroundStyle(theme.secondaryText)
        }
    }

    /// A timer's exact time, "10:03".
    private func time(_ date: Date) -> String {
        date.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits))
    }
}
