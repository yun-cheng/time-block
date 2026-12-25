import SwiftUI
import TimeBlockKit
import TimeBlockUI
import WidgetKit

struct DayWidgetView: View {
    let entry: DayEntry
    @Environment(\.widgetFamily) private var widgetFamily
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.widgetRenderingMode) private var renderingMode
    @Environment(\.showsWidgetContainerBackground) private var showsBackground

    /// The day's own theme, or on the system's background one that shows there. Tinted, or on a Lock Screen, every color
    /// turns into one and only its opacity is left, which the calm dark theme tells blocks apart by; and StandBy, which
    /// takes the background away, is black.
    private var theme: MoodTheme {
        #if os(iOS)
        let isOneColor = renderingMode != .fullColor
        let isDark = isOneColor || !showsBackground
        #else
        let isOneColor = renderingMode == .accented
        let isDark = isOneColor
        #endif
        return MoodTheme(mood: isOneColor ? .calm : entry.snapshot.mood, colorScheme: isDark ? .dark : colorScheme)
    }

    var body: some View {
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
