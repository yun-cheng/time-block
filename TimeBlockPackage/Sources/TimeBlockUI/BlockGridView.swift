#if canImport(AppKit)
import AppKit
#endif
import SwiftUI
import TimeBlockKit

/// The day as rows of clock hours, 12 five-minute blocks per row, split and labeled as `DaySnapshot.grid` says.
/// A wake time of 08:30 starts halfway along the "08" row.
public struct BlockGridView: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    /// Hour rows to show; nil shows the whole day.
    var rows: Range<Int>?
    var showsHourLabels: Bool
    /// Whether it animates: the current block pulses and, deep past bedtime, the blocks twitch and drip. Without, it's
    /// a still frame, which is all a widget can show.
    var animates: Bool
    /// Side of one block in points; nil scales the grid to fill the space it gets.
    var blockSize: CGFloat?
    /// What dragging across blocks logs, previewed on the block under the pointer. With none, a drag selects.
    var brush: Brush?
    /// Whether activities are added to what blocks hold, shown by the add pointer over the blocks.
    var isAdding: Bool
    /// Blocks picked out to log next, outlined until something is done with them.
    var selection: Range<Int>?
    /// The one activity of the selected blocks picked out, when a card of a stack was clicked; nil when the selection
    /// is everything they hold.
    var selectedLayer: String?
    /// Called with the blocks dragged across. Without it the grid doesn't respond to the pointer at all.
    /// With no brush, a click reports the whole run it lands on, and a double click just the one block.
    var onDrag: ((Range<Int>) -> Void)?
    /// Called when a click should drop the selection: one off the blocks, inside the selection, or a
    /// drag over exactly the selection again.
    var onDeselect: (() -> Void)?
    /// Called with the blocks to empty, and the one activity to take off them (nil for everything), when Clear is
    /// picked from a logged block's right-click menu.
    var onClear: ((Range<Int>, String?) -> Void)?
    /// Called with the selection and its new extent when a handle at either end of a selection of one activity
    /// is dragged. Without it there are no handles.
    var onResize: ((Range<Int>, Range<Int>) -> Void)?
    /// Called with the selection and how many blocks along it was dragged, when a selection holding something logged
    /// is dragged from inside. Without it a drag there selects afresh.
    var onMove: ((Range<Int>, Int) -> Void)?
    /// Called with an activity's run and the activity when one card of a stack is clicked. Without it a click there
    /// selects the whole stack.
    var onSelectLayer: ((Range<Int>, String) -> Void)?
    /// Shown beside the selection's label while it isn't being dragged: a button for what to do with it.
    var selectionAccessory: AnyView?
    /// Whether a label floats over the blocks it's about; the watch says the same above the grid.
    var showsLabel = true

    /// First and last block of the drag in progress.
    @State var drag: (start: Int, end: Int)?
    /// Where the drag in progress started, to tell a new one from one cut off without ending.
    @State private var dragOrigin: CGPoint?
    @State private var hovered: Int?
    /// The card of a stack the pointer is over, by activity.
    @State private var hoveredLayer: String?
    /// The block the pointer was last over, and the card of it, kept once it leaves so a right-click menu stays on
    /// the block it opened on.
    @State private var pointed: Int?
    @State private var pointedLayer: String?
    /// The last single click, to spot a double click.
    @State private var lastClick: (index: Int, time: Date)?
    /// The selection's end being dragged, and the blocks it would cover now.
    @State private var resizing: (end: SelectionEnd, range: Range<Int>)?
    /// The block a drag inside the selection began on, and how many blocks along it has moved the selection.
    @State private var moving: (from: Int, offset: Int)?
    /// Whether the pointer is over a selection handle.
    @State private var isOverHandle = false
    /// Where the pointer last was across the grid, which the label follows.
    @State private var pointerX: CGFloat?
    /// Where the pointer was when the selection was made, where its label stays.
    @State private var selectionX: CGFloat?
    /// How wide the label is, to keep it inside its bounds.
    @State private var infoWidth: CGFloat = 180

    private enum SelectionEnd {
        case start, end
    }

    public init(
        snapshot: DaySnapshot, theme: MoodTheme, rows: Range<Int>? = nil,
        showsHourLabels: Bool = true, animates: Bool = false, blockSize: CGFloat? = nil,
        brush: Brush? = nil, isAdding: Bool = false, selection: Range<Int>? = nil, selectedLayer: String? = nil,
        onDrag: ((Range<Int>) -> Void)? = nil, onDeselect: (() -> Void)? = nil, onClear: ((Range<Int>, String?) -> Void)? = nil,
        onResize: ((Range<Int>, Range<Int>) -> Void)? = nil, onMove: ((Range<Int>, Int) -> Void)? = nil,
        onSelectLayer: ((Range<Int>, String) -> Void)? = nil, selectionAccessory: AnyView? = nil
    ) {
        self.snapshot = snapshot
        self.theme = theme
        self.rows = rows
        self.showsHourLabels = showsHourLabels
        self.animates = animates
        self.blockSize = blockSize
        self.brush = brush
        self.isAdding = isAdding
        self.selection = selection
        self.selectedLayer = selectedLayer
        self.onDrag = onDrag
        self.onDeselect = onDeselect
        self.onClear = onClear
        self.onResize = onResize
        self.onMove = onMove
        self.onSelectLayer = onSelectLayer
        self.selectionAccessory = selectionAccessory
    }

    /// The space the label may reach across, when a view around the grid names it; without one it stays inside the
    /// grid.
    public static let labelSpace = NamedCoordinateSpace.named("BlockGridView.labelSpace")

    /// The least room between the label, or the button beside it, and the edges of what it may reach across.
    private static let labelInset: CGFloat = 6
    /// Between the label and the button beside it, whose room to touch already sets it off on iOS.
    #if os(iOS)
    private static let accessorySpacing: CGFloat = 0
    #else
    private static let accessorySpacing: CGFloat = 6
    #endif

    public static func rowCount(for snapshot: DaySnapshot) -> Int {
        let slots = snapshot.status.schedule.gridOffset + snapshot.cells.count
        return (slots + Schedule.blocksPerHour - 1) / Schedule.blocksPerHour
    }

    /// `count` rows around the current hour, for widgets too small for the whole day.
    public static func rows(around snapshot: DaySnapshot, count: Int) -> Range<Int> {
        let total = rowCount(for: snapshot)
        let slot = (snapshot.status.currentIndex ?? 0) + snapshot.status.schedule.gridOffset
        let current = min(slot / Schedule.blocksPerHour, total - 1)
        let start = max(0, min(current - count / 2, total - count))
        return start..<min(total, start + count)
    }

    /// Whether every block moves, deep past bedtime, so the whole grid is drawn again each frame.
    private var animatesBlocks: Bool { animates && snapshot.mood >= .dread }

    /// Whether the current block's ring pulses on its own, over the rest of the grid, which then stays still.
    private var pulsesRingApart: Bool {
        animates && !animatesBlocks && snapshot.cells.contains { $0.phase == .current }
    }

    public var body: some View {
        AnimationClock(isOn: animatesBlocks) { time in
            Canvas { context, size in draw(in: &context, size: size, time: time, drawsRing: !pulsesRingApart) }
        }
            .frame(
                width: blockSize.map {
                    Self.contentWidth(of: snapshot, blockSize: $0, showsHourLabels: showsHourLabels) + 2 * margin
                },
                height: blockSize.map {
                    GridLayout.height(
                        side: $0, rows: resolvedRows, rowsAfterGaps: rowsAfterGaps, hasHeader: hasMinuteLabels)
                        + 2 * margin
                })
            .overlay {
                if pulsesRingApart {
                    GeometryReader { proxy in
                        let grid = layout(size: proxy.size)
                        if let index = snapshot.cells.first(where: { $0.phase == .current })?.index,
                           grid.rows.contains((index + snapshot.status.schedule.gridOffset) / Schedule.blocksPerHour) {
                            let ring = Self.ring(around: index, layout: grid)
                            PulsingRing(cornerRadius: ring.cornerRadius, lineWidth: ring.lineWidth, color: theme.text)
                                .frame(width: ring.rect.width + ring.lineWidth, height: ring.rect.height + ring.lineWidth)
                                .position(x: ring.rect.midX, y: ring.rect.midY)
                        }
                    }
                }
            }
            .overlay {
                if onDrag != nil {
                    GeometryReader { proxy in
                        let layout = layout(size: proxy.size)
                        Color.clear
                            .contentShape(Rectangle())
                            .gesture(paintGesture(size: proxy.size))
                            #if !os(watchOS)
                            .contextMenu {
                                if let onClear, let pointed, let target = snapshot.clearable(
                                    at: pointed, selection: selection, selectedLayer: selectedLayer, card: pointedLayer) {
                                    Button("Clear Blocks", systemImage: "eraser") { onClear(target.range, target.layer) }
                                }
                            }
                            .onContinuousHover { phase in
                                if case .active(let point) = phase {
                                    pointerX = point.x
                                    hovered = layout.index(at: point, count: snapshot.cells.count, clamped: false)
                                    hoveredLayer = hovered.flatMap { layer(at: point, in: $0, layout: layout) }
                                    pointed = hovered
                                    pointedLayer = hoveredLayer
                                    isOverHandle = handle(at: point, layout: layout) != nil
                                } else {
                                    hovered = nil
                                    hoveredLayer = nil
                                    isOverHandle = false
                                }
                            }
                            #endif
                        if showsLabel, let range = labeled {
                            let bounds = proxy.bounds(of: Self.labelSpace) ?? CGRect(origin: .zero, size: proxy.size)
                            HStack(spacing: Self.accessorySpacing) {
                                BlockInfo(
                                    snapshot: snapshot, theme: theme, range: range, layer: labeledLayer,
                                    brush: resizing != nil || moving != nil ? resizableCategory.map(Brush.category) : brush)
                                    .allowsHitTesting(false)
                                if let selectionAccessory, range == selection, drag == nil, resizing == nil, moving == nil {
                                    selectionAccessory
                                }
                            }
                            .fitted(toWidth: bounds.width - 2 * Self.labelInset)
                            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { infoWidth = $0 }
                            .position(infoPosition(
                                for: range, layout: layout, bounds: bounds.insetBy(dx: Self.labelInset, dy: 0)))
                        }
                    }
                }
            }
            .onChange(of: selection) { selectionX = pointerX }
            #if canImport(AppKit)
            .onChange(of: cursor) { old, new in
                if old != nil { NSCursor.pop() }
                new?.push()
            }
            #endif
    }

    #if canImport(AppKit)
    /// Resize arrows over a knob and while dragging one; an open hand over a selection that can be moved, closed while
    /// moving it; and the add pointer over the blocks while adding.
    private var cursor: NSCursor? {
        if moving != nil { return .closedHand }
        if resizing != nil || isOverHandle { return .resizeLeftRight }
        if isAdding, hovered != nil || drag != nil { return .dragCopy }
        if let hovered, isMovable, selection?.contains(hovered) == true { return .openHand }
        return nil
    }
    #endif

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

    private var hoveredRange: Range<Int>? { hoveredTarget?.range }

    /// Blocks the label describes: the drag in progress, else the selection, which keeps it still wherever the pointer
    /// goes, else what the pointer is over.
    private var labeled: Range<Int>? {
        resizing?.range ?? moved ?? dragged ?? selection ?? hoveredRange
    }

    /// The one activity the label describes, when it's about one card of a stack.
    private var labeledLayer: String? {
        if resizing != nil || moving != nil { return selectedLayer }
        if dragged != nil { return nil }
        if selection != nil { return selectedLayer }
        return hoveredTarget?.layer
    }

    /// The card of block `index` under `point`, by activity, with its stack spread apart as it is under the pointer.
    /// Nil over a block holding one activity or none, and while painting.
    private func layer(at point: CGPoint, in index: Int, layout: GridLayout) -> String? {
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
    private var isMovable: Bool {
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
    private var moved: Range<Int>? {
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
    private func frame(of layer: String?, at index: Int, layout: GridLayout) -> CGRect {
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
    private func handle(at point: CGPoint, layout: GridLayout) -> SelectionEnd? {
        guard let range = handled else { return nil }
        let points = handlePoints(of: range, layout: layout)
        let reach = Self.knobDiameter(side: layout.side) / 2 + 5
        let isNear = { (handle: CGPoint) in hypot(point.x - handle.x, point.y - handle.y) <= reach }
        if isNear(points.end) { return .end }
        if isNear(points.start) { return .start }
        return nil
    }

    /// Just above the first block it's about, on the top row too, where it floats over what's above the grid.
    /// Across, it follows the pointer, but stays still over a selection, where it was made, so its button can be
    /// reached; it's kept inside `bounds`, in the grid's own coordinates.
    private func infoPosition(for range: Range<Int>, layout: GridLayout, bounds: CGRect) -> CGPoint {
        let first = layout.frame(range.lowerBound)
        let isStill = range == selection && drag == nil && resizing == nil && moving == nil
        let x = (isStill ? selectionX : pointerX) ?? first.midX
        let half = infoWidth / 2
        return CGPoint(x: min(max(x, bounds.minX + half), max(bounds.minX + half, bounds.maxX - half)), y: first.minY - 16)
    }

    private var resolvedRows: Range<Int> { rows ?? 0..<Self.rowCount(for: snapshot) }
    private var labelWidth: CGFloat { Self.labelWidth(showsHourLabels) }
    private static func labelWidth(_ showsHourLabels: Bool) -> CGFloat { showsHourLabels ? 24 : 0 }

    /// How wide a grid of `blockSize` blocks is, its hour labels in and the room around it out, for what's laid out
    /// with it to line up with its edges.
    static func contentWidth(of snapshot: DaySnapshot, blockSize: CGFloat, showsHourLabels: Bool = true) -> CGFloat {
        GridLayout.width(side: blockSize, labelWidth: labelWidth(showsHourLabels), blocksPerGroup: snapshot.grid.blocksPerGroup)
    }

    /// How many blocks high the whole day of `snapshot` is, the gaps, the room around it and the minute labels in.
    static func blocksHigh(for snapshot: DaySnapshot) -> CGFloat {
        let count = rowCount(for: snapshot)
        let gaps = snapshot.grid.rowsAfterGaps(schedule: snapshot.status.schedule, rowCount: count)
        return GridLayout.height(side: 1, rows: 0..<count, rowsAfterGaps: gaps, hasHeader: !snapshot.grid.labeledMinutes.isEmpty)
            + 2 * marginRatio
    }

    private var hasMinuteLabels: Bool { showsHourLabels && !snapshot.grid.labeledMinutes.isEmpty }
    private var rowsAfterGaps: Set<Int> {
        snapshot.grid.rowsAfterGaps(schedule: snapshot.status.schedule, rowCount: Self.rowCount(for: snapshot))
    }
    /// Room around a fixed-size grid for what reaches past the blocks, like the current block's ring.
    private var margin: CGFloat { blockSize.map { $0 * Self.marginRatio } ?? 0 }
    private static let marginRatio: CGFloat = 0.4

    func layout(size: CGSize) -> GridLayout {
        GridLayout(
            size: size, rows: resolvedRows, offset: snapshot.status.schedule.gridOffset, labelWidth: labelWidth,
            blocksPerGroup: snapshot.grid.blocksPerGroup, rowsAfterGaps: rowsAfterGaps, hasHeader: hasMinuteLabels,
            margin: margin)
    }

    private func paintGesture(size: CGSize) -> some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                // A drag cut off never ends, as when a long press opens the menu or a scroll takes over: start afresh
                // rather than carry on from where it was.
                if value.startLocation != dragOrigin {
                    dragOrigin = value.startLocation
                    drag = nil
                    moving = nil
                    resizing = nil
                }
                pointerX = value.location.x
                let layout = layout(size: size)
                let count = snapshot.cells.count
                // A press on a handle that moves drags that end; one that doesn't is an ordinary click.
                if resizing == nil, drag.map({ $0.start == $0.end }) ?? true,
                   hypot(value.translation.width, value.translation.height) >= 3, let selection,
                   let end = handle(at: value.startLocation, layout: layout) {
                    resizing = (end, selection)
                    drag = nil
                }
                // So does a press inside a selection that can be moved: it moves it.
                if resizing == nil, moving == nil, isMovable, let drag, drag.start == drag.end,
                   hypot(value.translation.width, value.translation.height) >= 3, selection?.contains(drag.start) == true {
                    moving = (drag.start, 0)
                    self.drag = nil
                }
                if let moving, let selection {
                    // It stops at either end of the day.
                    guard let index = layout.index(at: value.location, count: count, clamped: true) else { return }
                    let offset = min(max(index - moving.from, -selection.lowerBound), count - selection.upperBound)
                    self.moving = (moving.from, offset)
                    return
                }
                if let resizing, let selection {
                    // Drag an end past the other and it stops there: a run is at least one block.
                    guard let index = layout.index(at: value.location, count: count, clamped: true) else { return }
                    let range = switch resizing.end {
                    case .start: min(index, selection.upperBound - 1)..<selection.upperBound
                    case .end: selection.lowerBound..<max(index + 1, selection.lowerBound + 1)
                    }
                    self.resizing = (resizing.end, range)
                    return
                }
                guard let start = drag?.start ?? layout.index(at: value.startLocation, count: count, clamped: false),
                      let end = layout.index(at: value.location, count: count, clamped: true)
                else { return }
                drag = (start, end)
            }
            .onEnded { value in
                defer {
                    drag = nil
                    dragOrigin = nil
                }
                if let moving {
                    self.moving = nil
                    if let selection, moving.offset != 0 { onMove?(selection, moving.offset) }
                    return
                }
                if let resizing {
                    self.resizing = nil
                    if let selection, resizing.range != selection { onResize?(selection, resizing.range) }
                    return
                }
                guard let dragged else {
                    onDeselect?()
                    return
                }
                if brush != nil {
                    onDrag?(dragged)
                } else if dragged.count == 1 {
                    let index = dragged.lowerBound
                    let now = Date()
                    let isDouble = lastClick.map {
                        $0.index == index && now.timeIntervalSince($0.time) < Self.doubleClickInterval
                    } ?? false
                    lastClick = isDouble ? nil : (index, now)
                    if isDouble {
                        onDrag?(dragged)
                    } else if let card = layer(at: value.startLocation, in: index, layout: layout(size: size)) {
                        // A card of a stack: its activity's run, or nothing when that's what was selected.
                        let target = snapshot.target(at: index, card: card)
                        if selection == target.range, selectedLayer == target.layer { onDeselect?() } else { select(target) }
                    } else if let selection, selection.contains(index) {
                        onDeselect?()
                    } else {
                        select(snapshot.target(at: index))
                    }
                } else if dragged == selection {
                    onDeselect?()
                } else {
                    onDrag?(dragged)
                }
            }
    }

    /// Selects what a click picked out: one activity of the blocks, or everything they hold.
    private func select(_ target: (range: Range<Int>, layer: String?)) {
        if let layer = target.layer, let onSelectLayer {
            onSelectLayer(target.range, layer)
        } else {
            onDrag?(target.range)
        }
    }

    private static var doubleClickInterval: TimeInterval {
        #if canImport(AppKit)
        NSEvent.doubleClickInterval
        #else
        0.4
        #endif
    }
}
