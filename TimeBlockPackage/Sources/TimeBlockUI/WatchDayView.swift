import SwiftUI
import TimeBlockKit

/// The day at a glance on the watch: what's on now, and every block of the day on one screen, under the counter
/// (`WatchCounter`), which goes in the corner across from the system's clock. Tapping a block picks out what it's
/// logged as, or just that block when it's empty: an empty stretch can be most of the day.
public struct WatchDayView: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    /// Whether the current block pulses and, past bedtime, the horror moves.
    var animates: Bool
    /// Without one the day is read-only.
    var editor: DayEditor?

    public init(snapshot: DaySnapshot, theme: MoodTheme, animates: Bool = false, editor: DayEditor? = nil) {
        self.snapshot = snapshot
        self.theme = theme
        self.animates = animates
        self.editor = editor
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            header
            GeometryReader { proxy in
                let rows = 0..<BlockGridView.rowCount(for: snapshot)
                let fitted = BlockGridView.fitted(snapshot, rows: rows, in: proxy.size)
                let grid = BlockGridView(
                    snapshot: snapshot, theme: theme, animates: animates, blockSize: fitted.blockSize)
                grid
                    .contentShape(Rectangle())
                    .gesture(SpatialTapGesture().onEnded { tap in
                        let index = grid.layout(size: fitted.size)
                            .index(at: tap.location, count: snapshot.cells.count, clamped: false)
                        if let index { select(index) }
                    }, including: editor == nil ? .none : .all)
                    // Its blocks are drawn, so what they hold is said a stretch at a time.
                    .accessibilityChildren {
                        ForEach(stretches, id: \.lowerBound) { range in
                            Button("\(snapshot.times(of: range)), \(snapshot.contents(of: range))") {
                                select(range.lowerBound)
                            }
                        }
                    }
                    .frame(maxWidth: .infinity)
            }
        }
    }

    /// The day as runs of blocks holding the same.
    private var stretches: [Range<Int>] {
        var stretches: [Range<Int>] = []
        while let next = stretches.isEmpty ? 0 : stretches.last?.upperBound, next < snapshot.cells.count {
            stretches.append(snapshot.run(around: next))
        }
        return stretches
    }

    /// What's on now and what the counter counts, or the date of another day. The icon of what's on goes first when
    /// there's no room for it all.
    private var header: some View {
        ViewThatFits(in: .horizontal) {
            headerLine
            headerLine.labelStyle(.titleOnly)
        }
        .font(.system(size: 11, weight: .semibold))
        .lineLimit(1)
        .minimumScaleFactor(0.6)
        .frame(height: 14)
        .padding(.horizontal, 4)
        .accessibilityElement(children: .combine)
    }

    private var headerLine: some View {
        HStack(spacing: 4) {
            if snapshot.status.isOver || snapshot.status.isAhead {
                if let date = snapshot.day.flatMap({ DayID.date($0) }) {
                    Text(date.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated)))
                        .foregroundStyle(theme.text)
                }
                Spacer(minLength: 0)
            } else {
                // There's no block to name before waking.
                if snapshot.currentCell != nil {
                    NowChip(snapshot: snapshot, theme: theme)
                }
                Spacer(minLength: 4)
                if snapshot.track != .activity {
                    Image(systemName: snapshot.track.symbol)
                        .foregroundStyle(theme.secondaryText)
                        .accessibilityLabel(snapshot.track.name)
                }
                Text(MoodCopy.caption(snapshot.mood))
                    .foregroundStyle(theme.secondaryText)
            }
        }
    }

    private func select(_ index: Int) {
        guard let editor else { return }
        let target = snapshot.cells[index].categoryID == nil
            ? (range: index..<index + 1, layer: nil) : snapshot.target(at: index)
        if let layer = target.layer {
            editor.selectLayer(target.range, layer)
        } else {
            editor.dragged(target.range)
        }
    }
}

/// The blocks left out of the day's, which glitches past bedtime, or another day's share of blocks logged, or planned.
public struct WatchCounter: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    var animates: Bool

    public init(snapshot: DaySnapshot, theme: MoodTheme, animates: Bool = false) {
        self.snapshot = snapshot
        self.theme = theme
        self.animates = animates
    }

    public var body: some View {
        Group {
            if snapshot.status.isOver || snapshot.status.isAhead {
                share
            } else {
                AnimationClock(isOn: animates && snapshot.mood >= .dread) { time in
                    CounterView(
                        value: snapshot.status.blocksLeft, theme: theme, size: 30,
                        total: snapshot.status.schedule.awakeBlocks, time: time)
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(ComplicationContent.text(for: snapshot))
            }
        }
        .fixedSize()
    }

    private var share: some View {
        let awake = snapshot.status.schedule.awakeBlocks
        let logged = snapshot.cells.prefix(awake).filter { $0.categoryID != nil }.count
        return HStack(alignment: .firstTextBaseline, spacing: 4) {
            Text("\(awake > 0 ? logged * 100 / awake : 0)%")
                .font(.system(size: 26, weight: .bold, design: .rounded))
                .foregroundStyle(theme.text)
            Text(snapshot.status.isAhead ? "planned" : "logged")
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(theme.secondaryText)
        }
    }
}

/// The day's buttons on the watch: capsules a finger can hit that leave the blocks the most room, as the system's own
/// are as high as three rows of them.
public struct WatchButtonStyle: ButtonStyle {
    let theme: MoodTheme
    @Environment(\.isEnabled) private var isEnabled

    public init(theme: MoodTheme) {
        self.theme = theme
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .semibold))
            .lineLimit(1)
            .minimumScaleFactor(0.6)
            .foregroundStyle(theme.text)
            .padding(.horizontal, 7)
            .frame(minWidth: 38, minHeight: 36)
            .background(Capsule().fill(theme.text.opacity(configuration.isPressed ? 0.3 : 0.15)))
            .opacity(isEnabled ? 1 : 0.4)
            .contentShape(Capsule())
    }
}

/// Where the day went, under the watch's blocks: a line for the mood, the bar of the day, and its totals one to a line.
public struct WatchDayTotals: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme

    public init(snapshot: DaySnapshot, theme: MoodTheme) {
        self.snapshot = snapshot
        self.theme = theme
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let line = MoodCopy.line(snapshot.mood) {
                Text(line)
                    .font(.system(size: 13, weight: .bold, design: .monospaced))
                    .foregroundStyle(theme.accent)
                    .fixedSize(horizontal: false, vertical: true)
            }
            StoryBar(snapshot: snapshot, theme: theme)
                .accessibilityHidden(true)
            ForEach(snapshot.legendTotals) { total in
                HStack(spacing: 6) {
                    RoundedRectangle(cornerRadius: 2.5)
                        .fill(Color(rgb: theme.grade(total.color)))
                        .frame(width: 10, height: 10)
                    Text(total.name)
                        .foregroundStyle(theme.text)
                    Spacer(minLength: 4)
                    Text(durationText(blocks: total.blocks))
                        .monospacedDigit()
                        .foregroundStyle(theme.secondaryText)
                }
                .font(.system(size: 14, weight: .semibold))
                .lineLimit(1)
                .accessibilityElement(children: .combine)
            }
            Text(stats)
                .font(.system(size: 12, weight: .medium).monospacedDigit())
                .foregroundStyle(theme.secondaryText)
                .fixedSize(horizontal: false, vertical: true)
            if let longestSit = snapshot.longestSit {
                Text("Longest sit \(durationText(blocks: longestSit))")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(theme.secondaryText)
            }
        }
    }

    /// The day in numbers, as beside the phone's counter: "192 usable · 100 used · 88 logged".
    private var stats: String {
        let status = snapshot.status
        return [
            "\(status.schedule.awakeBlocks) usable",
            status.isOver || status.isAhead ? nil : "\(status.blocksUsed) used",
            status.isAhead ? nil : "\(snapshot.loggedCount) logged",
            status.overtimeBlocks > 0 ? "\(status.overtimeBlocks) over" : nil,
        ].compactMap { $0 }.joined(separator: " · ")
    }
}

/// A timer going, on a line of its own: its activity and its time, as in `TimerList`, with no room for its buttons.
/// Dimmed on the wrist, where seconds wouldn't move, it's just the minutes.
public struct WatchTimerRow: View {
    let timer: LiveTimer
    let category: BlockCategory?
    let theme: MoodTheme
    @Environment(\.isLuminanceReduced) private var isLuminanceReduced

    public init(timer: LiveTimer, category: BlockCategory?, theme: MoodTheme) {
        self.timer = timer
        self.category = category
        self.theme = theme
    }

    public var body: some View {
        HStack(spacing: 6) {
            Label(category?.name ?? timer.categoryID, systemImage: category?.symbol ?? "questionmark")
                .foregroundStyle(category.map { theme.color(of: $0) } ?? theme.text)
                .font(.system(size: 13, weight: .semibold))
            Spacer(minLength: 4)
            if isLuminanceReduced {
                TimelineView(.everyMinute) { context in
                    time(at: context.date) { "\($0 <= -60 ? "\u{2212}" : "")\(Int(abs($0)) / 60) min" }
                }
            } else {
                SecondClock { time(at: $0, as: Self.clock) }
            }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.7)
        .accessibilityElement(children: .combine)
    }

    private func time(at date: Date, as text: (TimeInterval) -> String) -> some View {
        let remaining = timer.remaining(at: date)
        return Text(text(remaining ?? timer.elapsed(at: date)))
            .font(.system(size: 14, weight: .bold, design: .monospaced))
            .foregroundStyle((remaining ?? 0) < 0 ? theme.accent : theme.text)
    }

    /// "4:07", "1:02:03", or "−2:13" past zero.
    public static func clock(_ interval: TimeInterval) -> String { TimerList.clock(interval) }
}

/// The selected blocks up close, a few hours of the day around them: when they start and end, what they hold, and
/// below, logging, moving or clearing them. The Digital Crown moves the end picked, a block at a time, or while moving,
/// all of it; dragging across the blocks selects others, and dragging a knob or what's selected makes what's logged
/// longer or shorter or moves it, as on the phone. A stack's cards are too small for a finger here, so its activities
/// are named over the blocks, to pick one of.
public struct WatchSelectionView: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    /// Whether the current block pulses and, past bedtime, the horror moves.
    let animates: Bool
    let editor: DayEditor
    /// The day as it would be with what's selected moved some blocks along.
    let moved: (Int) -> DaySnapshot
    /// Opens the activities for the selection.
    let log: () -> Void
    /// Called once the selection is cleared.
    let cleared: () -> Void
    @State private var crownMoves: CrownTarget
    /// The block boundary the crown is at.
    @State private var crown: Double
    /// How many blocks along the selection has been taken, until it's moved there.
    @State private var offset = 0

    /// What the Digital Crown moves.
    public enum CrownTarget: Sendable {
        case start, end, selection
    }

    public init(
        snapshot: DaySnapshot, theme: MoodTheme, animates: Bool = false, editor: DayEditor,
        moved: @escaping (Int) -> DaySnapshot, log: @escaping () -> Void, cleared: @escaping () -> Void,
        crownMoves: CrownTarget = .end
    ) {
        self.snapshot = snapshot
        self.theme = theme
        self.animates = animates
        self.editor = editor
        self.moved = moved
        self.log = log
        self.cleared = cleared
        _crownMoves = State(initialValue: crownMoves)
        let range = editor.selection.wrappedValue
        _crown = State(initialValue: Double((crownMoves == .end ? range?.upperBound : range?.lowerBound) ?? 0))
    }

    /// The selection, kept on the day as a sleep shift or a new day changes its length.
    private var range: Range<Int>? {
        editor.selection.wrappedValue.map { $0.clamped(to: snapshot.cells.indices) }.flatMap { $0.isEmpty ? nil : $0 }
    }

    private var isMoving: Bool { crownMoves == .selection }

    public var body: some View {
        if let range {
            // While it's being moved, the day is shown as it would be.
            let shown = isMoving && offset != 0 ? moved(offset) : snapshot
            let shownRange = isMoving ? range.lowerBound + offset..<range.upperBound + offset : range
            VStack(spacing: 5) {
                times(shownRange)
                description(of: range)
                GeometryReader { proxy in
                    let hours = hours(around: shownRange, fitting: proxy.size)
                    BlockGridView(
                        snapshot: shown, theme: theme, rows: hours.rows, animates: animates, blockSize: hours.blockSize,
                        selection: shownRange, selectedLayer: editor.layer.wrappedValue,
                        onDrag: editor.dragged,
                        onResize: editor.resize.map { _ in { editor.resized($0, to: $1) } },
                        onMove: editor.move.map { _ in { editor.moved($0, by: $1) } },
                        onSelectLayer: editor.selectLayer)
                        .withoutLabel()
                        .allowsHitTesting(!isMoving)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                        .accessibilityHidden(true)
                }
                actions(range)
                    .buttonStyle(WatchButtonStyle(theme: theme))
            }
            #if os(watchOS)
            .focusable()
            .digitalCrownRotation(
                $crown, from: 0, through: Double(snapshot.cells.count), by: 1, sensitivity: .low, isContinuous: false,
                isHapticFeedbackEnabled: true)
            #endif
            .onChange(of: crown) { turn(to: Int(crown.rounded())) }
            .onChange(of: range) {
                // Something else moved or changed it, such as an undo.
                offset = 0
                if isMoving { crownMoves = .end }
                syncCrown()
            }
            .onChange(of: crownMoves) {
                offset = 0
                syncCrown()
            }
        }
    }

    // MARK: When it is

    /// When the selection starts and ends, the one the crown moves lit, and how long it is; smaller on a small watch.
    private func times(_ range: Range<Int>) -> some View {
        ViewThatFits(in: .horizontal) {
            times(range, size: 18)
            times(range, size: 15)
            times(range, size: 13)
        }
    }

    private func times(_ range: Range<Int>, size: CGFloat) -> some View {
        HStack(spacing: size / 5) {
            time(of: range.lowerBound, name: "Start", target: .start, size: size)
            Text("–").foregroundStyle(theme.secondaryText)
                .accessibilityHidden(true)
            time(of: range.upperBound, name: "End", target: .end, size: size)
            Spacer(minLength: 2)
            Text(durationText(blocks: range.count))
                .font(.system(size: size * 0.7, weight: .semibold))
                .foregroundStyle(theme.secondaryText)
                .fixedSize()
        }
        .lineLimit(1)
        .fixedSize(horizontal: false, vertical: true)
    }

    private func time(of block: Int, name: String, target: CrownTarget, size: CGFloat) -> some View {
        let isPicked = isMoving || crownMoves == target
        let clock = Schedule.clockText(snapshot.status.schedule.clockMinute(ofBlock: block))
        return Button {
            crownMoves = target
        } label: {
            Text(clock)
                .font(.system(size: size, weight: .bold, design: .rounded).monospacedDigit())
                .fixedSize()
                .foregroundStyle(isPicked ? theme.text : theme.secondaryText)
                .padding(.horizontal, size * 0.4)
                .padding(.vertical, 2)
                .background(Capsule().fill(theme.text.opacity(isPicked ? 0.16 : 0)))
                .overlay { if isPicked { Capsule().strokeBorder(theme.text.opacity(0.5)) } }
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(name)
        .accessibilityValue(clock)
        .accessibilityAddTraits(isPicked ? .isSelected : [])
        .accessibilityAdjustableAction { direction in
            if !isMoving { crownMoves = target }
            // Moving goes by where the selection starts, whichever end is asked to.
            let boundary = isMoving && target == .end ? block - (range?.count ?? 0) : block
            turn(to: boundary + (direction == .increment ? 1 : -1))
        }
    }

    // MARK: What it holds

    /// What the blocks hold: their one activity, or each that only some of them hold or that's stacked, to pick it out;
    /// and under it, its note and when a timer ran it.
    private func description(of range: Range<Int>) -> some View {
        let cells = snapshot.cells[range]
        let layer = editor.layer.wrappedValue
        let held = snapshot.held(in: range)
        let notes = Set(cells.map { cell in layer.map { cell.layer($0)?.note } ?? cell.note })
        let isShared = layer != nil || cells.allSatisfy { $0.categoryIDs == cells.first?.categoryIDs }
        let note = isShared && notes.count == 1 ? notes.first ?? nil : nil
        let timed = isShared ? snapshot.sessions(of: layer.map { [$0] } ?? held.map(\.id), in: range) : []
        return VStack(alignment: .leading, spacing: 2) {
            if held.count > 1 || (held.count == 1 && cells.contains { $0.categoryID == nil }) {
                ScrollView(.horizontal) {
                    HStack(spacing: 4) {
                        ForEach(held) { chip($0, isPicked: $0.id == layer, in: range) }
                    }
                }
                .scrollIndicators(.hidden)
            } else if let category = held.first {
                Label(snapshot.contents(of: range), systemImage: category.symbol)
                    .foregroundStyle(theme.color(of: category))
            } else {
                Text(snapshot.contents(of: range))
                    .foregroundStyle(cells.first?.isOvertime == true ? theme.accent : theme.secondaryText)
            }
            if note != nil || !timed.isEmpty {
                HStack(spacing: 6) {
                    if let note {
                        Text(note).italic().foregroundStyle(theme.text)
                    }
                    if let session = timed.first {
                        Label(
                            "\(clock(session.start))–\(clock(session.end))"
                                + (timed.count > 1 ? " +\(timed.count - 1)" : ""),
                            systemImage: "stopwatch")
                            .monospacedDigit()
                            .foregroundStyle(theme.secondaryText)
                            .layoutPriority(1)
                    }
                }
                .font(.system(size: 11, weight: .medium))
            }
        }
        .font(.system(size: 12, weight: .semibold))
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// One activity of several, which a tap picks out, its own stretch and it alone, or puts back with the rest.
    private func chip(_ category: BlockCategory, isPicked: Bool, in range: Range<Int>) -> some View {
        Button {
            if isPicked { editor.dragged(range) } else { pick(category.id, in: range) }
        } label: {
            Label(category.name, systemImage: category.symbol)
                .foregroundStyle(theme.color(of: category))
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .background(Capsule().fill(theme.text.opacity(isPicked ? 0.2 : 0.07)))
                .overlay { if isPicked { Capsule().strokeBorder(theme.text.opacity(0.5)) } }
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .disabled(isMoving)
        .accessibilityAddTraits(isPicked ? .isSelected : [])
    }

    private func pick(_ categoryID: String, in range: Range<Int>) {
        guard let index = range.first(where: { snapshot.cells[$0].layer(categoryID) != nil }) else { return }
        let target = snapshot.target(at: index, card: categoryID)
        if let layer = target.layer { editor.selectLayer(target.range, layer) } else { editor.dragged(target.range) }
    }

    /// A timer's exact time, "10:03".
    private func clock(_ date: Date) -> String {
        date.formatted(.dateTime.hour(.twoDigits(amPM: .omitted)).minute(.twoDigits))
    }

    // MARK: What to do with it

    @ViewBuilder private func actions(_ range: Range<Int>) -> some View {
        let isLogged = snapshot.isLogged(anyOf: range)
        HStack(spacing: 6) {
            if isMoving {
                Button("Cancel") { crownMoves = .end }
                Button {
                    let offset = offset
                    crownMoves = .end
                    if offset != 0 { editor.moved(range, by: offset) }
                } label: {
                    Text("Move").frame(maxWidth: .infinity)
                }
                .disabled(offset == 0)
            } else {
                Button(action: log) {
                    // Just its name where there's no room for both.
                    ViewThatFits(in: .horizontal) {
                        Label(isLogged ? "Edit" : "Log", systemImage: isLogged ? "square.and.pencil" : "plus")
                            .fixedSize()
                        Text(isLogged ? "Edit" : "Log")
                    }
                    .frame(maxWidth: .infinity)
                }
                .accessibilityLabel(isLogged ? "Edit Blocks" : "Log Blocks")
                if isLogged {
                    if editor.move != nil {
                        Button {
                            crownMoves = .selection
                        } label: {
                            Image(systemName: "arrow.left.and.right")
                        }
                        .accessibilityLabel("Move Blocks")
                        .fixedSize()
                    }
                    Button {
                        editor.clearSelection()
                        cleared()
                    } label: {
                        Image(systemName: "eraser")
                    }
                    .accessibilityLabel("Clear Blocks")
                    .fixedSize()
                }
            }
        }
    }

    /// The hours with the end being moved in them, as many as fit with blocks as wide as the screen allows, and how big
    /// those are; more of the hours on the side the selection is.
    private func hours(around range: Range<Int>, fitting size: CGSize) -> (rows: Range<Int>, blockSize: CGFloat) {
        let total = BlockGridView.rowCount(for: snapshot)
        let widest = BlockGridView.widestBlock(of: snapshot, across: size.width)
        // A little shorter than the blocks need still counts, as they shrink to fit.
        let count = max(3, Int(size.height / (widest * (1 + GridLayout.gapRatio))))
        let slot = (crownMoves == .end ? range.upperBound - 1 : range.lowerBound) + snapshot.status.schedule.gridOffset
        let before = crownMoves == .end ? count / 2 : count / 3
        let start = max(0, min(slot / Schedule.blocksPerHour - before, total - count))
        let rows = start..<min(total, start + count)
        return (rows, BlockGridView.fitted(snapshot, rows: rows, in: size).blockSize)
    }

    // MARK: The crown

    /// Takes what the crown moves to `boundary`. An end stops at the other, as a selection is at least one block, and
    /// all of it at either end of the day.
    private func turn(to boundary: Int) {
        guard let range else { return }
        switch crownMoves {
        case .start: select(max(0, min(boundary, range.upperBound - 1))..<range.upperBound)
        case .end: select(range.lowerBound..<min(max(boundary, range.lowerBound + 1), snapshot.cells.count))
        case .selection:
            offset = min(max(boundary - range.lowerBound, -range.lowerBound), snapshot.cells.count - range.upperBound)
        }
        // Turned past where that stops, the crown stops there too, so turning it back moves it at once.
        syncCrown()
    }

    /// Selects `new`, still just the activity picked out while all of it holds that.
    private func select(_ new: Range<Int>) {
        guard new != range else { return }
        if let layer = editor.layer.wrappedValue, snapshot.cells[new].allSatisfy({ $0.layer(layer) != nil }) {
            editor.selectLayer(new, layer)
        } else {
            editor.dragged(new)
        }
    }

    private func syncCrown() {
        guard let range else { return }
        let boundary = crownMoves == .end ? range.upperBound : range.lowerBound + offset
        if Int(crown.rounded()) != boundary { crown = Double(boundary) }
    }
}

extension DaySnapshot {
    /// "12:00–12:30".
    fileprivate func times(of range: Range<Int>) -> String {
        let clock = { (block: Int) in Schedule.clockText(status.schedule.clockMinute(ofBlock: block)) }
        return "\(clock(range.lowerBound))–\(clock(range.upperBound))"
    }

    /// Every activity in `range`, in the order they come, the bottom of a stack first.
    fileprivate func held(in range: Range<Int>) -> [BlockCategory] {
        var seen = Set<String>()
        return cells[range].flatMap(\.categoryIDs).filter { seen.insert($0).inserted }.compactMap { categories[$0] }
    }

    /// What `range` holds in words, "Commute + Podcast" or "Lunch (planned)", or else what kind of empty it is.
    fileprivate func contents(of range: Range<Int>) -> String {
        let held = held(in: range)
        let first = cells[range.lowerBound]
        if !held.isEmpty {
            return held.map(\.name).joined(separator: " + ") + (first.phase == .future ? " (planned)" : "")
        }
        if first.isOvertime { return "Past bedtime" }
        return first.phase == .future ? first.isWindDown ? "Wind down" : "Nothing planned" : "Unlogged"
    }
}

/// The note on the selected blocks that are logged, or on the activity picked out of them, to type, dictate or write by
/// hand. There is none to edit while none are logged.
public struct WatchNoteField: View {
    let snapshot: DaySnapshot
    let editor: DayEditor

    public init(snapshot: DaySnapshot, editor: DayEditor) {
        self.snapshot = snapshot
        self.editor = editor
    }

    public var body: some View {
        if let range = editor.selection.wrappedValue {
            let layer = editor.layer.wrappedValue
            let logged = snapshot.cells[range.clamped(to: snapshot.cells.indices)].compactMap { cell in
                layer.map { cell.layer($0) } ?? cell.layers.last
            }
            if !logged.isEmpty {
                let notes = Set(logged.map(\.note))
                Field(note: notes.count == 1 ? notes.first ?? nil : nil, isMixed: notes.count > 1) {
                    editor.annotate?(range, $0, layer)
                }
                // A new selection starts a new edit.
                .id("\(range)\(layer ?? "")")
            }
        }
    }

    private struct Field: View {
        let note: String?
        /// The blocks hold different notes; typing one replaces them all.
        let isMixed: Bool
        let save: (String?) -> Void
        @State private var text: String

        init(note: String?, isMixed: Bool, save: @escaping (String?) -> Void) {
            self.note = note
            self.isMixed = isMixed
            self.save = save
            _text = State(initialValue: note ?? "")
        }

        var body: some View {
            TextField(isMixed ? "Several notes" : "Add a note", text: $text)
                .onSubmit {
                    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                    // Leaving a mixed field empty keeps the notes it had.
                    guard trimmed != (note ?? ""), !(isMixed && trimmed.isEmpty) else { return }
                    save(trimmed.isEmpty ? nil : trimmed)
                }
        }
    }
}

extension DayEditor {
    /// An activity was picked from a list: log the selection as it, or with the Add tool, add it to what's there.
    public func picked(_ categoryID: String) {
        if tool.wrappedValue == .add { toggled(categoryID) } else { chose(.category(categoryID)) }
    }
}

extension BlockGridView {
    /// The room a grid of a set size keeps around its blocks, in blocks (see `margin`), for what reaches past them: the
    /// ring, a selection's knobs, and the crooked blocks past bedtime.
    private static let roomAround: CGFloat = 0.4

    /// The biggest blocks that fit across `width`.
    fileprivate static func widestBlock(of snapshot: DaySnapshot, across width: CGFloat) -> CGFloat {
        let labels = contentWidth(of: snapshot, blockSize: 0)
        return max(1, (width - labels) / (contentWidth(of: snapshot, blockSize: 1) - labels + 2 * roomAround))
    }

    /// The biggest blocks that fit `rows` in `size`, and how big the grid of them is.
    fileprivate static func fitted(
        _ snapshot: DaySnapshot, rows: Range<Int>, in size: CGSize
    ) -> (blockSize: CGFloat, size: CGSize) {
        let gaps = snapshot.grid.rowsAfterGaps(schedule: snapshot.status.schedule, rowCount: rowCount(for: snapshot))
        let high = { (side: CGFloat) in
            GridLayout.height(
                side: side, rows: rows, rowsAfterGaps: gaps, hasHeader: !snapshot.grid.labeledMinutes.isEmpty)
                + 2 * roomAround * side
        }
        let blockSize = max(1, min(widestBlock(of: snapshot, across: size.width), size.height / high(1)))
        let width = contentWidth(of: snapshot, blockSize: blockSize) + 2 * roomAround * blockSize
        return (blockSize, CGSize(width: width, height: high(blockSize)))
    }

    /// The grid without the label over its blocks, for a screen that says what they are itself.
    func withoutLabel() -> BlockGridView {
        var grid = self
        grid.showsLabel = false
        return grid
    }
}

/// What to log or time: the starred activities, then each group's; in a track without groups, all of it. Search finds
/// any of them, by dictation or typed. Swiping one stars or unstars it.
public struct WatchActivityList<Header: View>: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    /// The activities ticked: what the blocks hold, or what has a timer going.
    let marked: Set<String>
    /// The activities that can't be picked, and why.
    let unavailable: (ids: Set<String>, reason: String)?
    let toggleFavorite: ((String) -> Void)?
    let choose: (String) -> Void
    let header: Header
    @State private var query = ""

    /// `header` goes over the activities, for what's set along with picking one.
    public init(
        snapshot: DaySnapshot, theme: MoodTheme, marked: Set<String> = [],
        unavailable: (ids: Set<String>, reason: String)? = nil, toggleFavorite: ((String) -> Void)? = nil,
        choose: @escaping (String) -> Void, @ViewBuilder header: () -> Header
    ) {
        self.snapshot = snapshot
        self.theme = theme
        self.marked = marked
        self.unavailable = unavailable
        self.toggleFavorite = toggleFavorite
        self.choose = choose
        self.header = header()
    }

    private var groups: [CategoryGroup] {
        var seen = Set<String>()
        return snapshot.trackCategories.compactMap(\.group).filter { seen.insert($0.id).inserted }
    }

    public var body: some View {
        List {
            if !query.trimmingCharacters(in: .whitespaces).isEmpty {
                rows(Array(ActivitySearch.results(for: query, in: snapshot.trackCategories).prefix(30)))
            } else {
                header
                if groups.isEmpty {
                    rows(snapshot.trackCategories)
                } else {
                    Section("Starred") { rows(snapshot.favorites) }
                    Section("Groups") {
                        ForEach(groups) { group in
                            NavigationLink {
                                List { rows(snapshot.trackCategories.filter { $0.group?.id == group.id }) }
                                    .navigationTitle(group.name)
                            } label: {
                                Label {
                                    Text(group.name)
                                } icon: {
                                    Circle().fill(Color(rgb: theme.grade(group.color))).frame(width: 12, height: 12)
                                }
                            }
                        }
                    }
                }
            }
        }
        .searchable(text: $query, prompt: "Find an activity")
    }

    private func rows(_ categories: [BlockCategory]) -> some View {
        ForEach(categories) { category in
            let isStarred = snapshot.favorites.contains { $0.id == category.id }
            let isUnavailable = unavailable?.ids.contains(category.id) ?? false
            Button {
                choose(category.id)
            } label: {
                HStack {
                    Label {
                        VStack(alignment: .leading, spacing: 0) {
                            Text(category.name)
                            if isUnavailable, let unavailable {
                                Text(unavailable.reason).font(.caption2).foregroundStyle(theme.secondaryText)
                            }
                        }
                    } icon: {
                        Image(systemName: category.symbol).foregroundStyle(theme.color(of: category))
                    }
                    Spacer(minLength: 4)
                    if marked.contains(category.id) {
                        Image(systemName: "checkmark").foregroundStyle(theme.secondaryText)
                    }
                }
            }
            .disabled(isUnavailable)
            .accessibilityAddTraits(marked.contains(category.id) ? .isSelected : [])
            .swipeActions(edge: .trailing) {
                if let toggleFavorite {
                    Button(isStarred ? "Unstar" : "Star", systemImage: isStarred ? "star.slash" : "star") {
                        toggleFavorite(category.id)
                    }
                    .tint(.yellow)
                }
            }
        }
    }
}
