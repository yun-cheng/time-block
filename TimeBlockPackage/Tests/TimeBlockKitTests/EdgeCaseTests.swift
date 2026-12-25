import Foundation
import Testing
@testable import TimeBlockKit

/// Days, schedules and files out of the ordinary.
struct EdgeCaseTests {
    let schedule = Schedule.standard
    let calendar = Calendar(identifier: .gregorian)
    /// 12:00–12:30.
    let lunch = Template(id: "lunch", categoryID: "lunch", startMinute: 12 * 60, length: 6)

    /// 2026-10-26 is a Monday.
    private func at(_ hour: Int, _ minute: Int = 0, day: Int = 26) -> Date {
        calendar.date(from: DateComponents(year: 2026, month: 10, day: day, hour: hour, minute: minute))!
    }

    // MARK: Schedules

    @Test func aDayLastsToABedtimeCloseToWaking() {
        // Bed at 06:30, half an hour before waking: 05:30 is still the night before.
        let short = Schedule(wakeMinute: 7 * 60, bedMinute: 6 * 60 + 30)
        #expect(short.dayID(for: at(5, 30), calendar: calendar) == "2026-10-25")
        #expect(short.dayID(for: at(6, 30), calendar: calendar) == "2026-10-26")
        // The same time for both is a day round the clock, each block of which comes.
        let whole = Schedule(wakeMinute: 7 * 60, bedMinute: 7 * 60)
        #expect(whole.awakeBlocks == 288)
        #expect(whole.dayID(for: at(6, 59), calendar: calendar) == "2026-10-25")
        #expect(whole.blockIndex(clockMinute: 6 * 60 + 59) == 287)
        // A usual night leaves the day rolling over two hours before waking.
        #expect(Schedule(wakeMinute: 7 * 60, bedMinute: 60).rolloverMinute == 5 * 60)
        #expect(Schedule(wakeMinute: 60, bedMinute: 17 * 60).rolloverMinute == 0)
    }

    // MARK: Reminders

    @Test func nothingSaysItsPastBedtimeOnceTheNextDayHasCome() {
        // Bed at 04:00 and up at 07:00: the day is over at 05:00, before it's two hours past.
        let late = AppSettings(schedule: Schedule(wakeMinute: 7 * 60, bedMinute: 4 * 60), notifiesWindDown: false)
        let log = DayLog(day: "2026-10-26", wakeMinute: 7 * 60)
        #expect(late.reminders(for: log, after: at(12), calendar: calendar).map(\.title)
            == ["It's bedtime", "30 minutes past bedtime"])
    }

    @Test func onlyTheSoonestRemindersAreSetWhenThereAreTooMany() {
        let routines = (0..<40).map { number in
            Template(id: "t\(number)", categoryID: "coffee", startMinute: 8 * 60 + number * 10, length: 1, notifies: true)
        }
        let settings = AppSettings(schedule: schedule, templates: routines)
        let days = ["2026-10-26", "2026-10-27"].map { day in
            var log = DayLog(day: day, wakeMinute: schedule.wakeMinute)
            log.plan(routines, schedule: schedule, calendar: calendar)
            return log
        }
        let all = days.flatMap { settings.reminders(for: $0, after: at(7), calendar: calendar) }
        #expect(all.count == 88)
        // The days in any order: today's all come before tomorrow's.
        let soonest = Reminder.soonest(all.reversed(), leavingRoomFor: 2)
        #expect(soonest.count == Reminder.mostPending - 2)
        #expect(soonest == Array(all.prefix(Reminder.mostPending - 2)))
        #expect(Reminder.soonest(all, leavingRoomFor: 100).isEmpty)
    }

    // MARK: Routines

    @Test func aNoteOnARoutineStaysWhenItsLaidOutAgain() {
        var log = DayLog(day: "2026-10-26", wakeMinute: schedule.wakeMinute)
        log.plan([lunch], schedule: schedule, calendar: calendar)
        log.setNote("With Ana", for: 60..<66, in: .activity, schedule: schedule)
        var later = lunch
        later.startMinute = 13 * 60
        log.plan([later], schedule: schedule, calendar: calendar)
        #expect(log.logs.map(\.range) == [72..<78])
        #expect(log.logs.map(\.note) == ["With Ana"])
    }

    @Test func aNoteOnWhatFollowsAnActivityMovesWithIt() {
        let shower = Template(id: "shower", categoryID: "shower", anchor: .after, afterCategoryID: "gym", length: 3)
        var log = DayLog(day: "2026-10-26", wakeMinute: schedule.wakeMinute)
        log.set(24..<36, to: "gym", in: .activity, schedule: schedule)
        log.plan([shower], schedule: schedule, calendar: calendar)
        log.setNote("Cold", for: 36..<39, in: .activity, schedule: schedule)
        let before = log
        log.move(24..<36, by: 24, in: .activity, schedule: schedule)
        log.follow([shower], from: 0, after: before, schedule: schedule, calendar: calendar)
        #expect(log.logs.filter { $0.categoryID == "shower" }.map(\.range) == [60..<63])
        #expect(log.logs.filter { $0.categoryID == "shower" }.map(\.note) == ["Cold"])
    }

    // MARK: Files

    @Test func logsThatCoverNothingAreLeftOut() throws {
        let log = { (start: Int, length: Int) in
            """
            {"id":"\(UUID().uuidString)","startIndex":\(start),"length":\(length),"categoryID":"work","source":"manual"}
            """
        }
        let json = """
            {"day":"2026-10-26","wakeMinute":420,"logs":[\(log(0, -3)),\(log(5, 0)),\(log(6, 4)),\(log(0, Int.max)),\(log(Int.max, 2))]}
            """
        let day = try JSONDecoder().decode(DayLog.self, from: Data(json.utf8))
        #expect(day.logs.map(\.range) == [6..<10])
    }

    @Test func aFileOfAnotherDayIsKeptAside() throws {
        let directory = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let store = LogStore(directory: directory)
        var log = DayLog(day: "2026-10-26", wakeMinute: schedule.wakeMinute)
        log.set(0..<6, to: "work", in: .activity, schedule: schedule)
        try store.save(log)
        try FileManager.default.copyItem(
            at: directory.appending(path: "2026-10-26.json"), to: directory.appending(path: "2026-10-27.json"))
        #expect(store.load(day: "2026-10-27", wakeMinute: 420) == DayLog(day: "2026-10-27", wakeMinute: 420))
        #expect(store.savedDays() == ["2026-10-26"])
    }

    @Test func settingsOutOfRangeDontBreakTheGrid() throws {
        let marks = try JSONDecoder().decode(GridMarks.self, from: Data(#"{"gapMinutes":3,"dayParts":0,"gapHours":-1}"#.utf8))
        #expect(marks.blocksPerGroup == nil)
        var backwards = lunch
        backwards.length = -4
        #expect(backwards.range(in: schedule).isEmpty)
    }

    // MARK: Calendars

    @Test func daysAreGregorianWhateverTheDevicesCalendar() {
        var buddhist = Calendar(identifier: .buddhist)
        buddhist.timeZone = calendar.timeZone
        #expect(DayID.string(from: at(12), calendar: buddhist) == "2026-10-26")
        #expect(DayID.date("2026-10-26", calendar: buddhist) == at(12))
        #expect(DayID.adding(1, to: "2026-12-31", calendar: buddhist) == "2027-01-01")
    }

    @Test func aDayWithNothingLeftOrNothingLoggedStillCounts() {
        // 04:59 on the night before: over by six hours, and every block shown has started.
        let status = DayStatus(schedule: schedule, nowMinute: schedule.timelineMinute(clockMinute: 4 * 60 + 59))
        #expect(status.blocksLeft == -72)
        #expect(status.visibleBlocks == 264)
        let empty = DaySnapshot(status: status, logs: [], categories: BlockCategory.defaults)
        #expect(empty.legendTotals.isEmpty)
        #expect(empty.unloggedCount == 192)
        // Before waking, the last run of the day isn't cut by a block in progress.
        let early = DaySnapshot(
            status: DayStatus(schedule: schedule, nowMinute: 6 * 60), logs: [], categories: BlockCategory.defaults)
        #expect(early.run(around: 0) == 0..<186)
        #expect(early.currentCell == nil)
    }
}
