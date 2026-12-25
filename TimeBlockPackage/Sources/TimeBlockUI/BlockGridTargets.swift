import SwiftUI
import TimeBlockKit

/// What the pointer is over, the drag in progress and the selection come to: the blocks each is about, and what an edit
/// being dragged would make of them.
extension BlockGridView {
    var dragged: Range<Int>? {
        drag.map { min($0.start, $0.end)..<(max($0.start, $0.end) + 1) }
    }

    /// What the pointer is over: with a brush, the one block it would paint; over a card of a stack, the run of its
    /// activity (the selection when that's what's selected); otherwise the whole selection when over it, or what a
    /// click would pick out (see `DaySnapshot.target`).
    var hoveredTarget: (range: Range<Int>, layer: String?)? {
        guard let hovered, !isOverHandle else { return nil }
        if brush != nil { return (hovered..<(hovered + 1), nil) }
        if let hoveredLayer {
            if let selection, selection.contains(hovered), selectedLayer == hoveredLayer { return (selection, hoveredLayer) }
            return snapshot.target(at: hovered, card: hoveredLayer)
        }
        if let selection, selection.contains(hovered) { return (selection, selectedLayer) }
        return snapshot.target(at: hovered)
    }

    var hoveredRange: Range<Int>? { hoveredTarget?.range }

    /// Blocks the label describes: the drag in progress, else the selection, which keeps it still wherever the pointer
    /// goes, else what the pointer is over.
    var labeled: Range<Int>? {
        resizing?.range ?? moved ?? dragged ?? selection ?? hoveredRange
    }

    /// The one activity the label describes, when it's about one card of a stack.
    var labeledLayer: String? {
        if resizing != nil || moving != nil { return selectedLayer }
        if dragged != nil { return nil }
        if selection != nil { return selectedLayer }
        return hoveredTarget?.layer
    }

    /// The card of block `index` under `point`, by activity, with its stack spread apart as it is under the pointer.
    /// Nil over a block holding one activity or none, and while painting.
    func layer(at point: CGPoint, in index: Int, layout: GridLayout) -> String? {
        guard brush == nil, snapshot.cells.indices.contains(index) else { return nil }
        let shown = snapshot.cells[index].layers.suffix(3)
        guard shown.count > 1 else { return nil }
        let cards = Self.cards(in: layout.frame(index), count: shown.count, spread: true)
        for (card, layer) in zip(cards, shown).reversed() where card.insetBy(dx: -1, dy: -1).contains(point) {
            return layer.categoryID
        }
        return shown.last?.categoryID
    }

    /// Where each drawn layer of a block goes, bottom first: cards of one size, the top one at the bottom-right and each
    /// under it a step up and to the left. Spread apart, as under the pointer, they step further and reach a little
    /// past the block, so each is easy to click.
    static func cards(in rect: CGRect, count: Int, spread: Bool) -> [CGRect] {
        guard count > 1 else { return [rect] }
        let step = rect.width * 0.26 / CGFloat(count - 1)
        let size = rect.width - step * CGFloat(count - 1)
        let stride = spread ? step * 1.7 : step
        let span = size + stride * CGFloat(count - 1)
        let left = rect.midX - span / 2
        let top = rect.midY - span / 2
        return (0..<count).map { level in
            let along = stride * CGFloat(level)
            return CGRect(x: left + along, y: top + along, width: size, height: size)
        }
    }

    /// Whether dragging inside the selection moves it: it holds something logged, and there's no brush.
    var isMovable: Bool {
        guard onMove != nil, brush == nil, let selection else { return false }
        return snapshot.isLogged(anyOf: selection)
    }

    /// The blocks an edit being dragged is put on: the brush's drag (or the block under it), or where a dragged end
    /// or a moved selection would put the selection.
    var edited: Range<Int>? {
        if let range = resizing?.range ?? moved { return range }
        guard brush != nil else { return nil }
        return dragged ?? hovered.map { $0..<($0 + 1) }
    }

    /// What each block an edit being dragged would change ends up holding: its activities, or none once it's emptied.
    var preview: [Int: [BlockCell.Layer]] {
        var preview: [Int: [BlockCell.Layer]] = [:]
        if let moving, let moved, let selection, selectedLayer == nil {
            for index in selection { preview[index] = [] }
            for index in moved where snapshot.cells.indices.contains(index - moving.offset) {
                preview[index] = snapshot.cells[index - moving.offset].layers
            }
        } else if let moving, let moved, let selection, let layer = selectedLayer {
            // Only that activity moves, onto what the blocks it lands on hold.
            for index in selection { preview[index] = snapshot.cells[index].layers.filter { $0.categoryID != layer } }
            for index in moved where snapshot.cells.indices.contains(index) {
                let others = (preview[index] ?? snapshot.cells[index].layers).filter { $0.categoryID != layer }
                let source = index - moving.offset
                let carried = snapshot.cells.indices.contains(source) ? snapshot.cells[source].layer(layer) : nil
                preview[index] = others + (carried.map { [$0] } ?? [])
            }
        } else if let resizing, let selection, let category = resizableCategory, selectedLayer != nil {
            for index in selection { preview[index] = snapshot.cells[index].layers.filter { $0.categoryID != category } }
            for index in resizing.range where snapshot.cells.indices.contains(index) {
                let others = (preview[index] ?? snapshot.cells[index].layers).filter { $0.categoryID != category }
                let resized = snapshot.cells[selection.lowerBound].layer(category) ?? BlockCell.Layer(categoryID: category)
                preview[index] = others + [resized]
            }
        } else if let resizing, let selection, let category = resizableCategory {
            for index in selection { preview[index] = [] }
            for index in resizing.range { preview[index] = [BlockCell.Layer(categoryID: category)] }
        } else if case .layer(let id) = brush, let edited {
            // Added, or taken off when every block holds it already.
            let cells = edited.filter(snapshot.cells.indices.contains).map { snapshot.cells[$0] }
            let isHeld = cells.allSatisfy { $0.categoryIDs.contains(id) }
            for cell in cells {
                let others = cell.layers.filter { $0.categoryID != id }
                preview[cell.index] = isHeld ? others : others + [BlockCell.Layer(categoryID: id)]
            }
        } else if let brush, let edited {
            for index in edited { preview[index] = brush.categoryID.map { [BlockCell.Layer(categoryID: $0)] } ?? [] }
        }
        return preview.filter { snapshot.cells.indices.contains($0.key) }
    }

    /// Where the selection being moved would land.
    var moved: Range<Int>? {
        guard let moving, let selection else { return nil }
        return selection.lowerBound + moving.offset..<selection.upperBound + moving.offset
    }

    /// The activity the selection holds throughout, when it's logged as that alone, so its ends can be dragged.
    var resizableCategory: String? {
        guard onResize != nil, brush == nil, let selection, snapshot.cells.indices.contains(selection.lowerBound),
              snapshot.cells.indices.contains(selection.upperBound - 1)
        else { return nil }
        if let selectedLayer {
            return snapshot.cells[selection].allSatisfy({ $0.layer(selectedLayer) != nil }) ? selectedLayer : nil
        }
        guard let category = snapshot.cells[selection.lowerBound].categoryID,
              snapshot.cells[selection].allSatisfy({ $0.categoryIDs == [category] })
        else { return nil }
        return category
    }

    /// The blocks with handles: the selection, or what it's being dragged to. None while it's being moved.
    var handled: Range<Int>? {
        guard moving == nil else { return nil }
        return resizing?.range ?? (resizableCategory != nil ? selection : nil)
    }

    /// The middle of the knob on each end of `range`: on the top-left corner of its first block and the bottom-right
    /// corner of its last, like the ends of selected text that runs over several lines. Where the activity is a card of
    /// a stack, on that card's corners.
    func handlePoints(of range: Range<Int>, layout: GridLayout) -> (start: CGPoint, end: CGPoint) {
        let first = frame(of: resizableCategory, at: range.lowerBound, layout: layout)
        let last = frame(of: resizableCategory, at: range.upperBound - 1, layout: layout)
        let inset = layout.radius * 0.3
        return (
            CGPoint(x: first.minX + inset, y: first.minY + inset),
            CGPoint(x: last.maxX - inset, y: last.maxY - inset))
    }

    /// Where `layer`'s card in block `index` is drawn, as the block shows it now (an edit being dragged included), or
    /// the whole block when it isn't in a stack.
    func frame(of layer: String?, at index: Int, layout: GridLayout) -> CGRect {
        let rect = layout.frame(index)
        guard let layer, snapshot.cells.indices.contains(index) else { return rect }
        let cell = preview[index].map(snapshot.cells[index].holding) ?? snapshot.cells[index]
        let shown = cell.layers.suffix(3)
        guard shown.count > 1, let level = shown.firstIndex(where: { $0.categoryID == layer }) else { return rect }
        let cards = Self.cards(in: rect, count: shown.count, spread: isSpread(index, depth: shown.count))
        return cards[level - shown.startIndex]
    }

    /// Whether block `index`'s stack of `depth` cards is spread apart: under the pointer, and while one of its cards is
    /// the selection, so each can be clicked, its ends dragged included. Not while painting or moving.
    func isSpread(_ index: Int, depth: Int) -> Bool {
        guard depth > 1, brush == nil, onDrag != nil, moving == nil else { return false }
        if let resizing { return selectedLayer != nil && resizing.range.contains(index) }
        return index == hovered || (selectedLayer != nil && selection?.contains(index) == true)
    }

    /// The knobs' size, and how far from one a press still grabs it.
    static func knobDiameter(side: CGFloat) -> CGFloat { max(9, side * 0.55) }

    /// The selection end whose handle is under `point`, given a little room around it to grab.
    func handle(at point: CGPoint, layout: GridLayout) -> SelectionEnd? {
        guard let range = handled else { return nil }
        let points = handlePoints(of: range, layout: layout)
        let reach = Self.knobDiameter(side: layout.side) / 2 + 5
        let isNear = { (handle: CGPoint) in hypot(point.x - handle.x, point.y - handle.y) <= reach }
        if isNear(points.end) { return .end }
        if isNear(points.start) { return .start }
        return nil
    }
}
