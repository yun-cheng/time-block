import SwiftUI

/// The watch app: the day on the wrist, with settings and logs of its own until devices sync.
@main
struct TimeBlockWatchApp: App {
    @State private var model = AppModel()

    var body: some Scene {
        WindowGroup {
            DayScreen(model: model)
        }
    }
}
