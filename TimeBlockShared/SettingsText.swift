import Foundation
import TimeBlockKit
import TimeBlockUI

/// What the settings say about a routine, on every device.
enum RoutineText {
    /// "12:00–12:30 · Weekdays", "07:30–08:00 · 30m after waking · Every day", or "10:15–10:30, 18:15–18:30 · 15m
    /// after Gym · Weekdays", with `today`'s times: each time after an activity, and none when it isn't on today.
    static func subtitle(
        of template: Template, categories: [String: BlockCategory], today: DayLog, schedule: Schedule
    ) -> String {
        let starts = template.anchor == .after
            ? today.ends(of: template).map { template.startMinute(in: schedule, following: $0) }
            : [template.startMinute(in: schedule)]
        let times = starts.isEmpty ? nil : starts.map {
            "\(Schedule.clockText($0))–\(Schedule.clockText($0 + template.length * Schedule.blockMinutes))"
        }.joined(separator: ", ")
        let offset = durationText(minutes: template.offset)
        let anchor: String? = switch template.anchor {
        case .clock: nil
        case .wake: "\(offset) after waking"
        case .bed: "\(offset) before bed"
        case .after:
            [template.offset == 0 ? nil : offset, "after",
             template.afterCategoryID.flatMap { categories[$0]?.name } ?? "an activity"]
                .compactMap { $0 }.joined(separator: " ")
        }
        return [times, anchor, days(template.weekdays)].compactMap { $0 }.joined(separator: " · ")
    }

    /// "Every day", "Weekdays", "Weekends", "Every day but Sun", or the days themselves: "Mon, Wed, Fri".
    static func days(_ weekdays: Set<Int>, calendar: Calendar = .current) -> String {
        switch weekdays {
        case Template.everyDay: "Every day"
        case Template.weekdaysOnly: "Weekdays"
        case Template.weekends: "Weekends"
        case []: "Never"
        case _ where weekdays.count == 6:
            "Every day but \(Template.everyDay.subtracting(weekdays).map { calendar.shortWeekdaySymbols[$0 - 1] }[0])"
        default:
            orderedWeekdays(calendar).filter(weekdays.contains)
                .map { calendar.shortWeekdaySymbols[$0 - 1] }
                .joined(separator: ", ")
        }
    }

    /// The days of the week in the order the calendar shows them, starting on its first weekday.
    static func orderedWeekdays(_ calendar: Calendar = .current) -> [Int] {
        (0..<7).map { (calendar.firstWeekday - 1 + $0) % 7 + 1 }
    }
}

/// What the settings say about a sleep shift, on every device.
enum SleepShiftText {
    /// "07:00–23:00".
    static func times(_ schedule: Schedule) -> String {
        "\(Schedule.clockText(schedule.wakeMinute))–\(Schedule.clockText(schedule.bedMinute))"
    }

    /// "Today 11:30–02:30 · 30 min earlier every day".
    static func summary(of shift: SleepShift, target: Schedule, today: Schedule) -> String {
        let wake = SleepShift.distance(from: shift.from.wakeMinute, to: target.wakeMinute)
        let bed = SleepShift.distance(from: shift.from.bedMinute, to: target.bedMinute)
        let direction = (abs(bed) >= abs(wake) ? bed : wake) < 0 ? "earlier" : "later"
        let every = shift.everyDays == 1 ? "every day" : "every \(shift.everyDays) days"
        return "Today \(times(today)) · \(shift.stepMinutes) min \(direction) \(every)"
    }

    /// The steps after `today`, the first few and the last: "Tomorrow 11:00–02:00 · Thu 10:30–01:30". Nil once there
    /// are none.
    static func steps(of shift: SleepShift, target: Schedule, after today: String) -> String? {
        let names = changes(of: shift, target: target, after: today)
            .map { "\(dayName($0.day, today: today)) \(times($0.schedule))" }
        guard !names.isEmpty else { return nil }
        return (names.count > 5 ? names.prefix(3) + ["…", names[names.count - 1]] : names[...]).joined(separator: " · ")
    }

    /// Each day after `today` whose schedule is new, up to the one that's all on `target`.
    private static func changes(
        of shift: SleepShift, target: Schedule, after today: String
    ) -> [(day: String, schedule: Schedule)] {
        let days = DayID.days(from: today, to: shift.finishDay(target: target)) ?? 0
        guard days > 0 else { return [] }
        var previous = shift.schedule(on: today, target: target)
        return (1...days).compactMap { offset in
            guard let day = DayID.adding(offset, to: today) else { return nil }
            let schedule = shift.schedule(on: day, target: target)
            defer { previous = schedule }
            return schedule == previous ? nil : (day, schedule)
        }
    }

    /// "Tomorrow", "Thu", or "Thu 5 Nov" a week or more out; "on Thu" with `on`.
    static func dayName(_ day: String, today: String, on: Bool = false) -> String {
        let days = DayID.days(from: today, to: day) ?? 0
        guard let date = DayID.date(day) else { return day }
        switch days {
        case ...0: return on ? "today" : "Today"
        case 1: return on ? "tomorrow" : "Tomorrow"
        case 2..<7: return (on ? "on " : "") + date.formatted(.dateTime.weekday(.abbreviated))
        default: return (on ? "on " : "") + date.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated))
        }
    }

    /// Whether a shift being set up would have had to start before `today` to be there by its day.
    static func isLate(_ shift: SleepShift, today: String) -> Bool {
        (DayID.days(from: today, to: shift.startDay) ?? 0) < 0
    }

    /// What a shift being set up would do: "4 steps: 00:30, 00:00, 23:30, 23:00, there on Fri." or, by a day, "… from
    /// tonight."
    static func preview(_ shift: SleepShift, target: Schedule, today: String) -> String {
        let count = shift.stepCount(to: target)
        guard count > 0 else { return "That's your \(shift.leads == .bed ? "bedtime" : "wake time") already." }
        if isLate(shift, today: today) {
            let soonest = SleepShift(
                from: shift.from, startDay: today, stepMinutes: shift.stepMinutes, everyDays: shift.everyDays)
            let finish = dayName(soonest.finishDay(target: target), today: today, on: true)
            let steps = "\(count) \(count == 1 ? "step" : "steps")"
            return "\(steps) from tonight gets you there \(finish) at the soonest. "
                + "Take bigger steps or pick a later day."
        }
        let moved = (1...count).map { step in
            let schedule = shift.schedule(afterSteps: step, target: target)
            return Schedule.clockText(shift.leads == .bed ? schedule.bedMinute : schedule.wakeMinute)
        }
        let shown = moved.count > 6 ? moved.prefix(5) + ["…", moved[moved.count - 1]] : moved[...]
        let steps = "\(count) \(count == 1 ? "step" : "steps"): \(shown.joined(separator: ", "))"
        guard shift.isByFinishDay else {
            return "\(steps), there \(dayName(shift.finishDay(target: target), today: today, on: true))."
        }
        let start = dayName(shift.startDay, today: today)
        let night = switch start {
        case "Today": "tonight"
        case "Tomorrow": "tomorrow night"
        default: "\(start) night"
        }
        return "\(steps), from \(night)."
    }
}
