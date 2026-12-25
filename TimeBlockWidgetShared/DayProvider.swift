import AppIntents
import TimeBlockKit
import WidgetKit

/// The view a widget shows, chosen in the widget's Edit sheet.
enum ViewOption: String, AppEnum {
    case activity, body

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "View"
    static let caseDisplayRepresentations: [ViewOption: DisplayRepresentation] = [
        // App Intents reads these at build time, so symbol names must be literals (matching `Track.symbol`).
        .activity: DisplayRepresentation(title: "Activity", image: .init(systemName: "square.grid.3x3.fill")),
        .body: DisplayRepresentation(title: "Body", image: .init(systemName: "figure.walk")),
    ]

    var track: Track {
        switch self {
        case .activity: .activity
        case .body: .body
        }
    }
}

struct ViewIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Choose View"
    static let description = IntentDescription("Show what you did, or what your body did.")

    @Parameter(title: "View", default: .activity)
    var view: ViewOption
}

struct DayEntry: TimelineEntry {
    let date: Date
    let snapshot: DaySnapshot

    /// How much it's worth showing in a Smart Stack: the most once it's time for bed, then while an activity is being
    /// timed, and hardly before waking.
    var relevance: TimelineEntryRelevance? {
        let score: Float = if snapshot.mood > .windDown { 100 } else if snapshot.mood == .windDown { 80 }
            else if snapshot.sessions.contains(where: { $0.end >= date }) { 50 }
            else if snapshot.status.currentIndex == nil { 1 } else { 20 }
        return TimelineEntryRelevance(score: score, duration: TimeInterval(Schedule.blockMinutes * 60))
    }
}

struct DayProvider: AppIntentTimelineProvider {
    /// 12 hours of 5-minute entries. Precomputed entries don't count against WidgetKit's reload budget;
    /// the app reloads the timeline whenever settings change.
    private static let entryCount = 12 * Schedule.blocksPerHour

    func placeholder(in context: Context) -> DayEntry {
        DayEntry(date: .now, snapshot: Self.sample(at: .now, track: .activity))
    }

    func snapshot(for configuration: ViewIntent, in context: Context) async -> DayEntry {
        // The widget gallery shows a filled-in day rather than an empty one.
        let track = configuration.view.track
        if context.isPreview { return DayEntry(date: .now, snapshot: Self.sample(at: .now, track: track)) }
        let settings = SettingsStore.load()
        let log = Self.log(of: settings.dayID(for: .now), settings: settings)
        return DayEntry(date: .now, snapshot: settings.snapshot(at: .now, log: log, track: track, timers: TimerStore.load()))
    }

    func timeline(for configuration: ViewIntent, in context: Context) async -> Timeline<DayEntry> {
        let settings = SettingsStore.load()
        // Timers going are drawn as running on, until the app says they've stopped.
        let timers = TimerStore.load()
        var logs: [String: DayLog] = [:]
        let entries = BlockClock.boundaries(from: .now, count: Self.entryCount).map { date in
            let day = settings.dayID(for: date)
            let log = logs[day] ?? Self.log(of: day, settings: settings)
            logs[day] = log
            return DayEntry(
                date: date, snapshot: settings.snapshot(at: date, log: log, track: configuration.view.track, timers: timers))
        }
        return Timeline(entries: entries, policy: .atEnd)
    }

    /// The saved logs of `day`, with its routines laid out as the app lays them out the first time it sees the day,
    /// which it may not have yet: the day has just come, and the app isn't running.
    private static func log(of day: String, settings: AppSettings) -> DayLog {
        let schedule = settings.schedule(on: day)
        var log = LogStore.shared.load(day: day, wakeMinute: schedule.wakeMinute)
        if !log.isPlanned { log.plan(settings.templates, schedule: schedule, categories: settings.categories) }
        return log
    }

    #if os(watchOS)
    /// The complications to pick from, as a watch has no Edit sheet to choose the view in.
    func recommendations() -> [AppIntentRecommendation<ViewIntent>] {
        [ViewOption.activity, .body].map { view in
            let intent = ViewIntent()
            intent.view = view
            return AppIntentRecommendation(intent: intent, description: view.track.name)
        }
    }
    #endif

    private static func sample(at date: Date, track: Track) -> DaySnapshot {
        let schedule = Schedule.standard
        return SampleDay.snapshot(schedule: schedule, nowMinute: schedule.timelineMinute(for: date), track: track)
    }
}
