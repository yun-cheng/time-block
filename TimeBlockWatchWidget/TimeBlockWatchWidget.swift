import SwiftUI
import TimeBlockKit
import TimeBlockUI
import WidgetKit

/// A complication of the day, in the shape the face or the Smart Stack asks for.
struct DayComplicationView: View {
    let entry: DayEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        let snapshot = entry.snapshot
        // On a tinted face only a color's opacity is left, which the calm theme tells blocks apart by, as in a widget.
        let theme = MoodTheme(mood: renderingMode == .fullColor ? snapshot.mood : .calm, colorScheme: .dark)
        content(snapshot, theme: theme)
            .containerBackground(for: .widget) { MoodBackground(theme: theme) }
    }

    @ViewBuilder private func content(_ snapshot: DaySnapshot, theme: MoodTheme) -> some View {
        switch family {
        case .accessoryInline:
            Label(ComplicationContent.text(for: snapshot), systemImage: snapshot.track.symbol)
        case .accessoryCorner:
            CounterView(value: snapshot.status.blocksLeft, theme: theme, size: 24)
                .widgetCurvesContent()
                .widgetLabel {
                    // The day used up, full past bedtime.
                    Gauge(value: used(snapshot)) { Text("Blocks used") }
                        .tint(theme.accent)
                }
        case .accessoryRectangular:
            ComplicationContent(family: .rectangular, snapshot: snapshot, theme: theme)
        default:
            ComplicationContent(family: .circular, snapshot: snapshot, theme: theme)
        }
    }

    private func used(_ snapshot: DaySnapshot) -> Double {
        let awake = snapshot.status.schedule.awakeBlocks
        return awake > 0 ? min(1, Double(snapshot.status.blocksUsed) / Double(awake)) : 1
    }
}

struct DayComplication: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "DayComplication", intent: ViewIntent.self, provider: DayProvider()) { entry in
            DayComplicationView(entry: entry)
        }
        .configurationDisplayName("Time Block")
        .description("Your waking day in 5-minute blocks: how many are left, and where the rest went.")
        .supportedFamilies([.accessoryCircular, .accessoryRectangular, .accessoryInline, .accessoryCorner])
    }
}

@main
struct TimeBlockWatchWidgetBundle: WidgetBundle {
    var body: some Widget {
        DayComplication()
    }
}
