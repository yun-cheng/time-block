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
    /// Opens what the selection can be logged as, for a screen reader's action to log a stretch in one go.
    var onLog: (() -> Void)?
    /// Shown beside the selection's label while it isn't being dragged: a button for what to do with it.
    var selectionAccessory: AnyView?
    /// Whether a label floats over the blocks it's about; the watch says the same above the grid.
    var showsLabel = true

    /// First and last block of the drag in progress.
    @State var drag: (start: Int, end: Int)?
    /// Where the drag in progress started, to tell a new one from one cut off without ending.
    @State var dragOrigin: CGPoint?
    @State var hovered: Int?
    /// The card of a stack the pointer is over, by activity.
    @State var hoveredLayer: String?
    /// The block the pointer was last over, and the card of it, kept once it leaves so a right-click menu stays on
    /// the block it opened on.
    @State var pointed: Int?
    @State var pointedLayer: String?
    /// The last single click, to spot a double click.
    @State var lastClick: (index: Int, time: Date)?
    /// The selection's end being dragged, and the blocks it would cover now.
    @State var resizing: (end: SelectionEnd, range: Range<Int>)?
    /// The block a drag inside the selection began on, and how many blocks along it has moved the selection.
    @State var moving: (from: Int, offset: Int)?
    /// Whether the pointer is over a selection handle.
    @State var isOverHandle = false
    /// Where the pointer last was across the grid, which the label follows.
    @State var pointerX: CGFloat?
    /// Where the pointer was when the selection was made, where its label stays.
    @State var selectionX: CGFloat?
    /// How wide the label is, to keep it inside its bounds.
    @State var infoWidth: CGFloat = 180

    enum SelectionEnd {
        case start, end
    }

    public init(
        snapshot: DaySnapshot, theme: MoodTheme, rows: Range<Int>? = nil,
        showsHourLabels: Bool = true, animates: Bool = false, blockSize: CGFloat? = nil,
        brush: Brush? = nil, isAdding: Bool = false, selection: Range<Int>? = nil, selectedLayer: String? = nil,
        onDrag: ((Range<Int>) -> Void)? = nil, onDeselect: (() -> Void)? = nil, onClear: ((Range<Int>, String?) -> Void)? = nil,
        onResize: ((Range<Int>, Range<Int>) -> Void)? = nil, onMove: ((Range<Int>, Int) -> Void)? = nil,
        onSelectLayer: ((Range<Int>, String) -> Void)? = nil, onLog: (() -> Void)? = nil,
        selectionAccessory: AnyView? = nil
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
        self.onLog = onLog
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
            Canvas { context, size in
                let size = CGSize(width: size.width, height: size.height - dripRoom)
                draw(in: &context, size: size, time: time, drawsRing: !pulsesRingApart)
            }
        }
            // The last row's drips run on under the grid.
            .padding(.bottom, -dripRoom)
            .frame(
                width: blockSize.map {
                    Self.contentWidth(of: snapshot, blockSize: $0, showsHourLabels: showsHourLabels) + 2 * margin
                },
                height: blockSize.map {
                    GridLayout.height(
                        side: $0, rows: resolvedRows, rowsAfterGaps: rowsAfterGaps, hasHeader: hasMinuteLabels)
                        + 2 * margin
                })
            .accessibilityLabel("The day's blocks")
            .accessibilityChildren { stretchElements }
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
                            // Its stretches are elements of their own.
                            .accessibilityHidden(true)
                        if showsLabel, let range = labeled {
                            let bounds = proxy.bounds(of: Self.labelSpace) ?? CGRect(origin: .zero, size: proxy.size)
                            HStack(spacing: Self.accessorySpacing) {
                                selectionElement(BlockInfo(
                                    snapshot: snapshot, theme: theme, range: range, layer: labeledLayer,
                                    brush: resizing != nil || moving != nil ? resizableCategory.map(Brush.category) : brush))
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

    var resolvedRows: Range<Int> { rows ?? 0..<Self.rowCount(for: snapshot) }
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
    /// Room under a fixed-size grid for the last row's drips, deep past bedtime.
    private var dripRoom: CGFloat { snapshot.mood >= .dread ? (blockSize ?? 0) * 2.4 : 0 }

    func layout(size: CGSize) -> GridLayout {
        GridLayout(
            size: size, rows: resolvedRows, offset: snapshot.status.schedule.gridOffset, labelWidth: labelWidth,
            blocksPerGroup: snapshot.grid.blocksPerGroup, rowsAfterGaps: rowsAfterGaps, hasHeader: hasMinuteLabels,
            margin: margin)
    }
}
