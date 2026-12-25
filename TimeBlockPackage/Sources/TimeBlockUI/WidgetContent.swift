import SwiftUI
import TimeBlockKit

/// macOS desktop widget sizes, so previews match what WidgetKit gives the real widget.
public enum WidgetMockSize: CaseIterable, Sendable {
    case small, medium, large

    public var size: CGSize {
        switch self {
        case .small: CGSize(width: 170, height: 170)
        case .medium: CGSize(width: 364, height: 170)
        case .large: CGSize(width: 364, height: 382)
        }
    }
}

/// Background, size and rounded corners of a desktop widget, for previewing outside WidgetKit.
struct WidgetChrome<Content: View>: View {
    let theme: MoodTheme
    let size: WidgetMockSize
    @ViewBuilder let content: Content

    var body: some View {
        content
            .frame(width: size.size.width, height: size.size.height)
            .background(MoodBackground(theme: theme))
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(Color.white.opacity(0.08), lineWidth: 1))
            .shadow(color: .black.opacity(0.25), radius: 10, y: 4)
    }
}

/// A widget's content without its background. The real widget puts `MoodBackground` in its
/// container background; previews wrap it in `WidgetChrome`. Each content view brings its own padding.
public struct WidgetContent: View {
    public enum Family: Sendable { case small, medium, large }

    let family: Family
    let snapshot: DaySnapshot
    let theme: MoodTheme

    public init(family: Family, snapshot: DaySnapshot, theme: MoodTheme) {
        self.family = family
        self.snapshot = snapshot
        self.theme = theme
    }

    public var body: some View {
        Group {
            switch family {
            case .small: small
            case .medium: medium
            case .large: large
            }
        }
        // A widget's size is what it is, whatever the text's.
        .dynamicTypeSize(.large)
    }

    /// Ring of the day with the counter in the middle.
    private var small: some View {
        // Past bedtime the day winds onto a ring inside the first, which leaves less room.
        let isOver = snapshot.status.overtimeBlocks > 0
        return ZStack {
            DayRingView(snapshot: snapshot, theme: theme)
            VStack(spacing: 0) {
                if snapshot.track != .activity {
                    Image(systemName: snapshot.track.symbol)
                        .dayFont(11, weight: .semibold)
                        .foregroundStyle(theme.secondaryText)
                }
                CounterView(
                    value: snapshot.status.blocksLeft, theme: theme, size: isOver ? 26 : 36,
                    total: snapshot.status.schedule.awakeBlocks)
                Text(MoodCopy.caption(snapshot.mood))
                    .dayFont(9, weight: .semibold)
                    .foregroundStyle(theme.secondaryText)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, isOver ? 38 : 30)
        }
        .padding(8)
    }

    /// Counter and current activity, with the hours around now.
    private var medium: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                CounterView(value: snapshot.status.blocksLeft, theme: theme, size: 44, total: snapshot.status.schedule.awakeBlocks)
                Text(MoodCopy.caption(snapshot.mood))
                    .dayFont(11, weight: .semibold)
                    .foregroundStyle(theme.secondaryText)
                Spacer(minLength: 0)
                NowChip(snapshot: snapshot, theme: theme)
                StatsLine(snapshot: snapshot, theme: theme)
            }
            .frame(width: 118, alignment: .leading)
            BlockGridView(snapshot: snapshot, theme: theme, rows: BlockGridView.rows(around: snapshot, count: 5))
        }
        .padding(14)
    }

    /// The whole day.
    private var large: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .firstTextBaseline, spacing: 8) {
                CounterView(value: snapshot.status.blocksLeft, theme: theme, size: 38, total: snapshot.status.schedule.awakeBlocks)
                Text(MoodCopy.caption(snapshot.mood))
                    .dayFont(12, weight: .semibold)
                    .foregroundStyle(theme.secondaryText)
                Spacer(minLength: 0)
                NowChip(snapshot: snapshot, theme: theme)
            }
            BlockGridView(snapshot: snapshot, theme: theme)
            StoryBar(snapshot: snapshot, theme: theme)
            if let line = MoodCopy.line(snapshot.mood) {
                Text(line)
                    .dayFont(11, weight: .bold, design: .monospaced)
                    .foregroundStyle(theme.accent)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            } else {
                Legend(snapshot: snapshot, theme: theme, limit: 4)
            }
        }
        .padding(16)
    }
}

/// A widget as it looks on the desktop, for the prototype and renders.
public struct WidgetMock: View {
    let size: WidgetMockSize
    let snapshot: DaySnapshot
    @Environment(\.colorScheme) private var colorScheme

    public init(_ size: WidgetMockSize, snapshot: DaySnapshot) {
        self.size = size
        self.snapshot = snapshot
    }

    public var body: some View {
        let theme = MoodTheme(mood: snapshot.mood, colorScheme: colorScheme)
        WidgetChrome(theme: theme, size: size) {
            WidgetContent(family: size.family, snapshot: snapshot, theme: theme)
        }
    }
}

extension WidgetMockSize {
    var family: WidgetContent.Family {
        switch self {
        case .small: .small
        case .medium: .medium
        case .large: .large
        }
    }
}

struct NowChip: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme

    var body: some View {
        if snapshot.currentCell?.isOvertime == true {
            Label("Go to sleep", systemImage: "moon.zzz.fill")
                .foregroundStyle(theme.accent)
                .dayFont(11, weight: .semibold)
        } else if let category = snapshot.currentCategory {
            Label(category.name, systemImage: category.symbol)
                .foregroundStyle(theme.color(of: category))
                .dayFont(11, weight: .semibold)
        } else {
            Label("Unlogged", systemImage: "questionmark.square.dashed")
                .foregroundStyle(theme.secondaryText)
                .dayFont(11, weight: .semibold)
        }
    }
}

struct StatsLine: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme

    var body: some View {
        Text("\(snapshot.status.blocksUsed) used · \(snapshot.loggedCount) logged")
            .dayFont(10, weight: .medium).monospacedDigit()
            .foregroundStyle(theme.secondaryText)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
    }
}

/// Where the day went: "Focus 5h 10m" in Activity, "Sitting 6h" in Body. Names and times are never cut: what doesn't
/// fit across goes on a second line when it `wraps`, or else is left out, the shortest first.
struct Legend: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme
    var limit: Int
    var fontSize: CGFloat = 10
    var wraps = false

    var body: some View {
        let totals = Array(snapshot.legendTotals.prefix(limit))
        if wraps {
            FlowLayout(spacing: spacing) { items(totals) }
        } else {
            ViewThatFits(in: .horizontal) {
                ForEach((0..<totals.count).reversed(), id: \.self) { last in
                    HStack(spacing: spacing) { items(Array(totals[...last])) }
                }
            }
        }
    }

    private var spacing: CGFloat { fontSize * 0.9 }

    private func items(_ totals: [LegendItem]) -> some View {
        ForEach(totals) { total in
            HStack(spacing: 3) {
                RoundedRectangle(cornerRadius: 2)
                    .fill(Color(rgb: theme.grade(total.color)))
                    .frame(width: fontSize * 0.7, height: fontSize * 0.7)
                Text(total.name)
                    .dayFont(fontSize, weight: .semibold)
                    .foregroundStyle(theme.text)
                Text(durationText(blocks: total.blocks))
                    .dayFont(fontSize, weight: .medium).monospacedDigit()
                    .foregroundStyle(theme.secondaryText)
            }
            .lineLimit(1)
            .accessibilityElement(children: .combine)
        }
    }
}

/// The day so far as one bar split like the legend, then unlogged time, then time taken from sleep.
struct StoryBar: View {
    let snapshot: DaySnapshot
    let theme: MoodTheme

    private struct Segment: Identifiable {
        let id: String
        let blocks: Int
        let color: Color
    }

    var body: some View {
        let segments =
            snapshot.legendTotals.map { Segment(id: $0.id, blocks: $0.blocks, color: Color(rgb: theme.grade($0.color))) }
            + [
                Segment(id: "unlogged", blocks: snapshot.unloggedCount, color: theme.unloggedBlock),
                Segment(id: "overtime", blocks: snapshot.pastOvertimeCount, color: theme.overtimeBlock),
            ].filter { $0.blocks > 0 }
        let total = max(1, segments.reduce(0) { $0 + $1.blocks })

        GeometryReader { proxy in
            let spacing: CGFloat = 2
            let width = proxy.size.width - spacing * CGFloat(max(0, segments.count - 1))
            HStack(spacing: spacing) {
                ForEach(segments) { segment in
                    RoundedRectangle(cornerRadius: 3)
                        .fill(segment.color)
                        .frame(width: width * CGFloat(segment.blocks) / CGFloat(total))
                }
            }
        }
        .frame(height: 10)
        // The legend says it.
        .accessibilityHidden(true)
    }
}

/// "1h 25m" for 17 blocks.
public func durationText(blocks: Int) -> String {
    durationText(minutes: blocks * Schedule.blockMinutes)
}

/// "45m", "1h", "1h 30m".
public func durationText(minutes: Int) -> String {
    let (h, m) = (minutes / 60, minutes % 60)
    if h == 0 { return "\(m)m" }
    return m == 0 ? "\(h)h" : "\(h)h \(m)m"
}
