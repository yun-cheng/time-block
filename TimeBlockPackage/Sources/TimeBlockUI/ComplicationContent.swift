import SwiftUI
import TimeBlockKit

/// What a complication on a watch face shows, without its background: the widgets' ring and counter, in the room a
/// face has. The inline and corner ones are the face's own text and gauge, so they're made with the widget.
public struct ComplicationContent: View {
    public enum Family: Sendable { case circular, rectangular }

    let family: Family
    let snapshot: DaySnapshot
    let theme: MoodTheme

    public init(family: Family, snapshot: DaySnapshot, theme: MoodTheme) {
        self.family = family
        self.snapshot = snapshot
        self.theme = theme
    }

    public var body: some View {
        switch family {
        case .circular: circular
        case .rectangular: rectangular
        }
    }

    /// Ring of the day with the blocks left in the middle.
    private var circular: some View {
        ZStack {
            DayRingView(snapshot: snapshot, theme: theme)
            CounterView(value: snapshot.status.blocksLeft, theme: theme, size: 17)
                .padding(.horizontal, 8)
        }
    }

    /// Counter and what's on now, with the hours around it.
    private var rectangular: some View {
        HStack(spacing: 6) {
            VStack(alignment: .leading, spacing: 0) {
                CounterView(value: snapshot.status.blocksLeft, theme: theme, size: 28)
                Text(MoodCopy.caption(snapshot.mood))
                    .font(.system(size: 9, weight: .semibold))
                    .foregroundStyle(theme.secondaryText)
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
                Spacer(minLength: 0)
                // There's no block to name before waking.
                if snapshot.currentCell != nil {
                    NowChip(snapshot: snapshot, theme: theme)
                        .labelStyle(.titleOnly)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
            }
            .frame(width: 58, alignment: .leading)
            BlockGridView(snapshot: snapshot, theme: theme, rows: BlockGridView.rows(around: snapshot, count: 5), showsHourLabels: false)
        }
    }

    /// The count in words, for a line of text: "56 blocks left", "12 blocks past bedtime".
    public static func text(for snapshot: DaySnapshot) -> String {
        "\(abs(snapshot.status.blocksLeft)) \(MoodCopy.caption(snapshot.mood))"
    }
}
