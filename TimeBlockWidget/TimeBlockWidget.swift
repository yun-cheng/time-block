import SwiftUI
import TimeBlockKit
import TimeBlockUI
import WidgetKit

struct DayWidgetView: View {
    let entry: DayEntry
    @Environment(\.widgetFamily) private var widgetFamily
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let theme = MoodTheme(mood: entry.snapshot.mood, colorScheme: colorScheme)
        WidgetContent(family: family, snapshot: entry.snapshot, theme: theme)
            .containerBackground(for: .widget) { MoodBackground(theme: theme) }
    }

    private var family: WidgetContent.Family {
        switch widgetFamily {
        case .systemSmall: .small
        case .systemMedium: .medium
        default: .large
        }
    }
}

struct DayWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "DayWidget", intent: ViewIntent.self, provider: DayProvider()) { entry in
            DayWidgetView(entry: entry)
        }
        .configurationDisplayName("Time Block")
        .description("Your waking day in 5-minute blocks. Edit the widget to switch between Activity and Body.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        // The content views bring their own padding; the small ring wants to sit close to the edge.
        .contentMarginsDisabled()
    }
}

@main
struct TimeBlockWidgetBundle: WidgetBundle {
    var body: some Widget {
        DayWidget()
    }
}
