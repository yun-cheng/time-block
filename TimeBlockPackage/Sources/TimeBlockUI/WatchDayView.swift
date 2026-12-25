import SwiftUI
import TimeBlockKit

/// The day at a glance on the watch: the counter, what's on now, and every block of the day on one screen. The clock
/// is the system's own, in the corner over it. Tapping a block picks out what it's logged as, or just that block when
/// it's empty: an empty stretch can be most of the day.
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
                let grid = BlockGridView(snapshot: snapshot, theme: theme, animates: animates)
                grid
                    .contentShape(Rectangle())
                    .gesture(SpatialTapGesture().onEnded { tap in
                        let index = grid.layout(size: proxy.size)
                            .index(at: tap.location, count: snapshot.cells.count, clamped: false)
                        if let index { select(index) }
                    }, including: editor == nil ? .none : .all)
            }
        }
    }

    private var header: some View {
        HStack(alignment: .center, spacing: 6) {
            if snapshot.status.isOver || snapshot.status.isAhead {
                share
            } else {
                AnimationClock(isOn: animates && snapshot.mood >= .dread) { time in
                    CounterView(
                        value: snapshot.status.blocksLeft, theme: theme, size: 30,
                        total: snapshot.status.schedule.awakeBlocks, time: time)
                }
                .layoutPriority(1)
                Spacer(minLength: 0)
                VStack(alignment: .trailing, spacing: 1) {
                    NowChip(snapshot: snapshot, theme: theme)
                    Text(MoodCopy.caption(snapshot.mood))
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundStyle(theme.secondaryText)
                }
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            }
        }
        .frame(height: 34)
    }

    /// Where today's counter would be, another day's share of blocks logged, or planned.
    private var share: some View {
        let awake = snapshot.status.schedule.awakeBlocks
        let logged = snapshot.cells.prefix(awake).filter { $0.categoryID != nil }.count
        return HStack(alignment: .firstTextBaseline, spacing: 5) {
            Text("\(awake > 0 ? logged * 100 / awake : 0)%")
                .font(.system(size: 30, weight: .bold, design: .rounded))
                .foregroundStyle(theme.text)
            Text(snapshot.status.isAhead ? "planned" : "logged")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(theme.secondaryText)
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
            }
            if let longestSit = snapshot.longestSit {
                Text("Longest sit \(durationText(blocks: longestSit))")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(theme.secondaryText)
            }
        }
    }
}

/// A timer going, on a line of its own: its activity and its time, as in `TimerList`, with no room for its buttons.
public struct WatchTimerRow: View {
    let timer: LiveTimer
    let category: BlockCategory?
    let theme: MoodTheme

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
            SecondClock { date in
                let remaining = timer.remaining(at: date)
                Text(TimerList.clock(remaining ?? timer.elapsed(at: date)))
                    .font(.system(size: 14, weight: .bold, design: .monospaced))
                    .foregroundStyle((remaining ?? 0) < 0 ? theme.accent : theme.text)
            }
        }
        .lineLimit(1)
        .minimumScaleFactor(0.7)
    }
}

/// The selected blocks up close, a few hours of the day around them: when they start and end, what they hold, and
/// below, logging or clearing them. The Digital Crown moves the end picked, a block at a time; dragging across the
/// blocks selects others, and dragging a knob makes what's logged longer or shorter, as on the phone.
public struct WatchSelectionView: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    let editor: DayEditor
    /// Opens the activities for the selection.
    let log: () -> Void
    /// Called once the selection is cleared.
    let cleared: () -> Void
    @State private var movesStart: Bool
    /// The block boundary the crown is at.
    @State private var crown: Double

    public init(
        snapshot: DaySnapshot, theme: MoodTheme, editor: DayEditor, log: @escaping () -> Void, cleared: @escaping () -> Void,
        movesStart: Bool = false
    ) {
        self.snapshot = snapshot
        self.theme = theme
        self.editor = editor
        self.log = log
        self.cleared = cleared
        _movesStart = State(initialValue: movesStart)
        let range = editor.selection.wrappedValue
        _crown = State(initialValue: Double((movesStart ? range?.lowerBound : range?.upperBound) ?? 0))
    }

    /// The selection, kept on the day as a sleep shift or a new day changes its length.
    private var range: Range<Int>? {
        editor.selection.wrappedValue.map { $0.clamped(to: snapshot.cells.indices) }.flatMap { $0.isEmpty ? nil : $0 }
    }

    public var body: some View {
        if let range {
            VStack(spacing: 6) {
                times(range)
                description(of: range)
                GeometryReader { proxy in
                    BlockGridView(
                        snapshot: snapshot, theme: theme, rows: rows(around: range, fitting: proxy.size), animates: true,
                        selection: range, selectedLayer: editor.layer.wrappedValue, onDrag: editor.dragged,
                        onResize: editor.resize.map { _ in { editor.resized($0, to: $1) } }, onSelectLayer: editor.selectLayer)
                        .withoutLabel()
                }
                HStack(spacing: 6) {
                    Button(action: log) {
                        Label(
                            snapshot.isLogged(anyOf: range) ? "Change" : "Log",
                            systemImage: snapshot.isLogged(anyOf: range) ? "square.and.pencil" : "plus")
                            .frame(maxWidth: .infinity)
                    }
                    if snapshot.isLogged(anyOf: range) {
                        Button {
                            editor.clearSelection()
                            cleared()
                        } label: {
                            Image(systemName: "eraser")
                        }
                        .accessibilityLabel("Clear")
                        .fixedSize()
                    }
                }
                .font(.system(size: 14, weight: .semibold))
                .buttonBorderShape(.capsule)
                .controlSize(.small)
            }
            #if os(watchOS)
            .focusable()
            .digitalCrownRotation(
                $crown, from: 0, through: Double(snapshot.cells.count), by: 1, sensitivity: .low, isContinuous: false,
                isHapticFeedbackEnabled: true)
            #endif
            .onChange(of: crown) { move(to: Int(crown.rounded())) }
            .onChange(of: range) { syncCrown() }
            .onChange(of: movesStart) { syncCrown() }
        }
    }

    /// When the selection starts and ends, the one the crown moves lit.
    private func times(_ range: Range<Int>) -> some View {
        HStack(spacing: 4) {
            time(of: range.lowerBound, name: "Start", isPicked: movesStart) { movesStart = true }
            Text("–").foregroundStyle(theme.secondaryText)
            time(of: range.upperBound, name: "End", isPicked: !movesStart) { movesStart = false }
            Spacer(minLength: 0)
        }
        .lineLimit(1)
        .fixedSize(horizontal: false, vertical: true)
    }

    private func time(of block: Int, name: String, isPicked: Bool, pick: @escaping () -> Void) -> some View {
        Button(action: pick) {
            Text(Schedule.clockText(snapshot.status.schedule.clockMinute(ofBlock: block)))
                .font(.system(size: 18, weight: .bold, design: .rounded).monospacedDigit())
                .fixedSize()
                .foregroundStyle(isPicked ? theme.text : theme.secondaryText)
                .padding(.horizontal, 7)
                .padding(.vertical, 2)
                .background(Capsule().fill(theme.text.opacity(isPicked ? 0.16 : 0)))
                .overlay { if isPicked { Capsule().strokeBorder(theme.text.opacity(0.5)) } }
                .contentShape(Capsule())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(name)
        .accessibilityAddTraits(isPicked ? .isSelected : [])
    }

    /// What the blocks hold, the activity picked out of them or those they all hold, and how long they are.
    private func description(of range: Range<Int>) -> some View {
        let cells = snapshot.cells[range]
        let ids = editor.layer.wrappedValue.map { [$0] } ?? cells.first?.categoryIDs ?? []
        let isShared = editor.layer.wrappedValue != nil || cells.allSatisfy { $0.categoryIDs == ids }
        return HStack(spacing: 6) {
            if !isShared {
                Text("Several activities").foregroundStyle(theme.secondaryText)
            } else if ids.isEmpty {
                Text(cells.first?.phase == .future ? "Nothing planned" : "Unlogged").foregroundStyle(theme.secondaryText)
            } else {
                ForEach(ids.compactMap { snapshot.categories[$0] }) { category in
                    Label(category.name, systemImage: category.symbol).foregroundStyle(theme.color(of: category))
                }
            }
            Spacer(minLength: 4)
            Text(durationText(blocks: range.count))
                .foregroundStyle(theme.secondaryText)
                .layoutPriority(1)
        }
        .font(.system(size: 12, weight: .semibold))
        .lineLimit(1)
        .minimumScaleFactor(0.7)
    }

    /// The hours with the end being moved in them, as many as fit with blocks as wide as the screen allows; more of
    /// them on the side the selection is.
    private func rows(around range: Range<Int>, fitting size: CGSize) -> Range<Int> {
        let total = BlockGridView.rowCount(for: snapshot)
        let labels = BlockGridView.contentWidth(of: snapshot, blockSize: 0)
        let side = (size.width - labels) / (BlockGridView.contentWidth(of: snapshot, blockSize: 1) - labels)
        // A little shorter than the blocks need still counts, as they shrink to fit.
        let count = max(3, Int(size.height / max(1, side * (1 + GridLayout.gapRatio)) + 0.4))
        let slot = (movesStart ? range.lowerBound : range.upperBound - 1) + snapshot.status.schedule.gridOffset
        let start = max(0, min(slot / Schedule.blocksPerHour - (movesStart ? count / 3 : count / 2), total - count))
        return start..<min(total, start + count)
    }

    /// Takes the end picked to `boundary`. It stops at the other: a selection is at least one block.
    private func move(to boundary: Int) {
        guard let range else { return }
        let moved = movesStart
            ? max(0, min(boundary, range.upperBound - 1))..<range.upperBound
            : range.lowerBound..<min(max(boundary, range.lowerBound + 1), snapshot.cells.count)
        if moved != range { editor.dragged(moved) }
    }

    private func syncCrown() {
        guard let range else { return }
        let boundary = movesStart ? range.lowerBound : range.upperBound
        if Int(crown.rounded()) != boundary { crown = Double(boundary) }
    }
}

extension DayEditor {
    /// An activity was picked from a list: log the selection as it, or with the Add tool, add it to what's there.
    public func picked(_ categoryID: String) {
        if tool.wrappedValue == .add { toggled(categoryID) } else { chose(.category(categoryID)) }
    }
}

extension BlockGridView {
    /// The grid without the label over its blocks, for a screen that says what they are itself.
    func withoutLabel() -> BlockGridView {
        var grid = self
        grid.showsLabel = false
        return grid
    }
}

/// What to log or time: the starred activities, then each group's; in a track without groups, all of it. Search finds
/// any of them, by dictation or typed.
public struct WatchActivityList<Header: View>: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    /// The activities ticked: what the blocks hold, or what has a timer going.
    let marked: Set<String>
    let choose: (String) -> Void
    let header: Header
    @State private var query = ""

    /// `header` goes over the activities, for what's set along with picking one.
    public init(
        snapshot: DaySnapshot, theme: MoodTheme, marked: Set<String> = [], choose: @escaping (String) -> Void,
        @ViewBuilder header: () -> Header
    ) {
        self.snapshot = snapshot
        self.theme = theme
        self.marked = marked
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
            Button {
                choose(category.id)
            } label: {
                HStack {
                    Label {
                        Text(category.name)
                    } icon: {
                        Image(systemName: category.symbol).foregroundStyle(theme.color(of: category))
                    }
                    Spacer(minLength: 4)
                    if marked.contains(category.id) {
                        Image(systemName: "checkmark").foregroundStyle(theme.secondaryText)
                    }
                }
            }
        }
    }
}
