import Foundation
import TimeBlockKit
import UserNotifications

/// Says when a countdown gets to zero, with a notification and a sound, even while the app is in front; the timer
/// keeps counting past it. Says when the day's reminders come too.
@MainActor
final class Alarms: NSObject, UNUserNotificationCenterDelegate {
    override init() {
        super.init()
        UNUserNotificationCenter.current().delegate = self
    }

    /// The countdowns whose alarms are wanted, which can be stopped while leave to notify is being asked.
    private var countdowns: Set<UUID> = []

    /// Sets the alarm for a countdown, asking leave to notify the first time.
    func set(for timer: LiveTimer, name: String) {
        guard let zero = timer.zeroDate, let countdown = timer.countdown else { return }
        countdowns.insert(timer.id)
        let content = UNMutableNotificationContent()
        content.title = "\(name): time's up"
        content.body = "\(Int(countdown) / 60) min done. The timer keeps going until you stop it."
        content.sound = .default
        let center = UNUserNotificationCenter.current()
        Task {
            guard (try? await center.requestAuthorization(options: [.alert, .sound])) == true else { return }
            // Counted from now, however long you took to answer.
            let left = zero.timeIntervalSinceNow
            guard countdowns.contains(timer.id), left > 0 else { return }
            try? await center.add(UNNotificationRequest(
                identifier: timer.id.uuidString, content: content,
                trigger: UNTimeIntervalNotificationTrigger(timeInterval: left, repeats: false)))
        }
    }

    /// The reminders set last, and the setting of them, which each new set waits on so they don't mix.
    private var reminders: [Reminder] = []
    private var planning: Task<Void, Never>?

    /// Sets `reminders` in place of those set before, asking leave to notify the first time there are any.
    func plan(_ reminders: [Reminder]) {
        guard reminders != self.reminders else { return }
        self.reminders = reminders
        let requests = reminders.map { reminder in
            let content = UNMutableNotificationContent()
            content.title = reminder.title
            content.body = reminder.body
            content.sound = .default
            let parts = Calendar.current.dateComponents(
                [.year, .month, .day, .hour, .minute, .second], from: reminder.date)
            return UNNotificationRequest(
                identifier: reminder.id, content: content,
                trigger: UNCalendarNotificationTrigger(dateMatching: parts, repeats: false))
        }
        let center = UNUserNotificationCenter.current()
        planning = Task { [planning] in
            await planning?.value
            let old = await center.pendingNotificationRequests().map(\.identifier)
                .filter { $0.hasPrefix(Reminder.idPrefix) }
            center.removePendingNotificationRequests(withIdentifiers: old)
            guard !requests.isEmpty,
                  (try? await center.requestAuthorization(options: [.alert, .sound])) == true else { return }
            for request in requests { try? await center.add(request) }
        }
    }

    func cancel(_ id: UUID) {
        countdowns.remove(id)
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id.uuidString])
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound]
    }
}
