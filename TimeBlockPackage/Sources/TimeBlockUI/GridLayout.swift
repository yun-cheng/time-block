import SwiftUI
import TimeBlockKit

/// Where each block sits in a grid of `rows` hour rows fitted into `size`, `margin` in from its edges.
struct GridLayout {
    let rows: Range<Int>
    let offset: Int
    let side: CGFloat
    /// Room above the blocks for the minute labels.
    let headerHeight: CGFloat
    let gap: CGFloat
    let radius: CGFloat
    let gridWidth: CGFloat
    let originX: CGFloat
    let originY: CGFloat

    /// Blocks between the wider gaps, or nil for none.
    let blocksPerGroup: Int?
    /// Rows with a wider gap above them, counted from the first row of the day.
    let rowsAfterGaps: Set<Int>

    static let gapRatio: CGFloat = 0.24
    /// How much wider the gaps between groups of blocks are.
    static let groupGapRatio: CGFloat = 0.3
    /// The minute labels' room is a block high, up to this, as their text stops growing.
    static let maxHeaderHeight: CGFloat = 16

    /// Grid width for blocks of `side` points.
    static func width(side: CGFloat, labelWidth: CGFloat, blocksPerGroup: Int?) -> CGFloat {
        labelWidth + side * blocksWide(blocksPerGroup)
    }

    /// How many blocks wide a row is, its gaps included.
    private static func blocksWide(_ blocksPerGroup: Int?) -> CGFloat {
        let columns = CGFloat(Schedule.blocksPerHour)
        let groupGaps = blocksPerGroup.map { CGFloat((Schedule.blocksPerHour - 1) / $0) } ?? 0
        return columns + (columns - 1) * gapRatio + groupGaps * groupGapRatio
    }

    static func height(side: CGFloat, rows: Range<Int>, rowsAfterGaps: Set<Int>, hasHeader: Bool) -> CGFloat {
        (hasHeader ? min(side, maxHeaderHeight) : 0) + side * blocksHigh(rows: rows, rowsAfterGaps: rowsAfterGaps)
    }

    /// How many blocks high `rows` are, their gaps included.
    private static func blocksHigh(rows: Range<Int>, rowsAfterGaps: Set<Int>) -> CGFloat {
        let count = CGFloat(max(1, rows.count))
        let groupGaps = CGFloat(rowsAfterGaps.filter { $0 > rows.lowerBound && rows.contains($0) }.count)
        return count + (count - 1) * gapRatio + groupGaps * groupGapRatio
    }

    init(
        size: CGSize, rows: Range<Int>, offset: Int, labelWidth: CGFloat, blocksPerGroup: Int?,
        rowsAfterGaps: Set<Int>, hasHeader: Bool, margin: CGFloat = 0
    ) {
        let gapRatio = Self.gapRatio
        let blocksWide = Self.blocksWide(blocksPerGroup)
        self.rows = rows
        self.offset = offset
        self.blocksPerGroup = blocksPerGroup
        self.rowsAfterGaps = rowsAfterGaps
        let available = CGSize(width: size.width - 2 * margin, height: size.height - 2 * margin)
        // A block high header counts as one more row, until it stops growing.
        let rowsHigh = Self.blocksHigh(rows: rows, rowsAfterGaps: rowsAfterGaps)
        var tallest = available.height / (rowsHigh + (hasHeader ? 1 : 0))
        if hasHeader, tallest > Self.maxHeaderHeight {
            tallest = (available.height - Self.maxHeaderHeight) / rowsHigh
        }
        side = min((available.width - labelWidth) / blocksWide, tallest)
        headerHeight = hasHeader ? min(side, Self.maxHeaderHeight) : 0
        gap = side * gapRatio
        radius = side * 0.28
        gridWidth = side * blocksWide
        originX = margin + labelWidth + (available.width - labelWidth - gridWidth) / 2
        originY = margin + headerHeight
    }

    func frame(_ index: Int) -> CGRect {
        let slot = index + offset
        return CGRect(
            x: x(ofColumn: slot % Schedule.blocksPerHour), y: y(ofRow: slot / Schedule.blocksPerHour),
            width: side, height: side)
    }

    /// The top edge of the blocks in `row`, counted from the first row of the day.
    func y(ofRow row: Int) -> CGFloat {
        let groupGaps = rowsAfterGaps.filter { $0 > rows.lowerBound && $0 <= row }.count
        return originY + CGFloat(row - rows.lowerBound) * (side + gap) + CGFloat(groupGaps) * side * Self.groupGapRatio
    }

    /// The gap above `row`: wider when the settings put one there.
    func gap(beforeRow row: Int) -> CGFloat {
        row > rows.lowerBound && rowsAfterGaps.contains(row) ? gap + side * Self.groupGapRatio : gap
    }

    /// The left edge of the blocks in `column`.
    func x(ofColumn column: Int) -> CGFloat {
        let groupGaps = blocksPerGroup.map { column / $0 } ?? 0
        return originX + CGFloat(column) * (side + gap) + CGFloat(groupGaps) * side * Self.groupGapRatio
    }

    /// The gap to the left of `column`: wider when it starts a group.
    func gap(beforeColumn column: Int) -> CGFloat {
        guard let blocksPerGroup, column > 0, column % blocksPerGroup == 0 else { return gap }
        return gap + side * Self.groupGapRatio
    }

    /// The block under `point`, out of `count`. Unclamped, points off the blocks give nil;
    /// clamped, they give the nearest block, so a drag can run past the grid's edge.
    func index(at point: CGPoint, count: Int, clamped: Bool) -> Int? {
        let columns = Schedule.blocksPerHour
        // Each block reaches halfway across the gaps on either side of it.
        let column = point.x < originX - gap / 2
            ? -1 : (0..<columns).first { point.x < x(ofColumn: $0) + side + gap(beforeColumn: $0 + 1) / 2 } ?? columns
        let row = point.y < originY - gap / 2
            ? -1
            : rows.first { point.y < y(ofRow: $0) + side + gap(beforeRow: $0 + 1) / 2 }.map { $0 - rows.lowerBound }
                ?? rows.count
        if !clamped, !(0..<columns).contains(column) || !(0..<rows.count).contains(row) { return nil }
        let slot = (min(max(row, 0), rows.count - 1) + rows.lowerBound) * columns + min(max(column, 0), columns - 1)
        let index = slot - offset
        if clamped { return count > 0 ? min(max(index, 0), count - 1) : nil }
        return (0..<count).contains(index) ? index : nil
    }
}
