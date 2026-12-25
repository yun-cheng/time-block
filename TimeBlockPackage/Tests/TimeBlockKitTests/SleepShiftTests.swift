import Foundation
import Testing
@testable import TimeBlockKit

struct SleepShiftTests {
    let calendar = Calendar(identifier: .gregorian)
    /// 09:00–01:00, heading to 07:00–23:00.
    let late = Schedule(wakeMinute: 9 * 60, bedMinute: 60)
    let target = Schedule.standard

    private func bedtimes(_ shift: SleepShift, days: ClosedRange<Int>) -> [String] {
        days.map { offset in
            let day = DayID.adding(offset, to: "2026-10-26", calendar: calendar)!
            let schedule = shift.schedule(on: day, target: target, calendar: calendar)
            return String(format: "%02d:%02d", schedule.bedMinute / 60, schedule.bedMinute % 60)
        }
    }

    private func schedule(_ shift: SleepShift, _ offset: Int) -> Schedule {
        shift.schedule(on: DayID.adding(offset, to: "2026-10-26", calendar: calendar)!, target: target, calendar: calendar)
    }

    @Test func bedtimeStepsOverMidnightToTheTarget() {
        let shift = SleepShift(from: late, startDay: "2026-10-26")
        #expect(bedtimes(shift, days: -1...4) == ["01:00", "00:30", "00:00", "23:30", "23:00", "23:00"])
        #expect(shift.stepCount(to: target) == 4)
        // The last step is Thursday night; Friday morning is on 07:00 too.
        #expect(shift.finishDay(target: target, calendar: calendar) == "2026-10-30")
        #expect(!shift.isDone(on: "2026-10-29", target: target, calendar: calendar))
        #expect(shift.isDone(on: "2026-10-30", target: target, calendar: calendar))
    }

    @Test func wakeTimeFollowsTheNextMorningSoEveryNightIsAsLong() {
        let shift = SleepShift(from: late, startDay: "2026-10-26")
        // The first day keeps its morning and takes the first step at night.
        #expect(schedule(shift, 0) == Schedule(wakeMinute: 9 * 60, bedMinute: 30))
        #expect(schedule(shift, 1) == Schedule(wakeMinute: 8 * 60 + 30, bedMinute: 0))
        for offset in 0...5 {
            let night = (schedule(shift, offset).wakeMinute - schedule(shift, offset - 1).bedMinute + 24 * 60) % (24 * 60)
            #expect(night == 8 * 60)
        }
        // The rollover follows wake time, so 05:30 Tuesday is still Monday night.
        #expect(schedule(shift, 1).rolloverMinute == 6 * 60 + 30)
    }

    @Test func aFixedWakeTimeStaysPut() {
        let shift = SleepShift(from: Schedule(wakeMinute: 7 * 60, bedMinute: 60), startDay: "2026-10-26", stepMinutes: 60)
        let schedules = (0...2).map { schedule(shift, $0) }
        #expect(schedules.map(\.wakeMinute) == [420, 420, 420])
        #expect(schedules.map(\.bedMinute) == [0, 23 * 60, 23 * 60])
        #expect(shift.finishDay(target: target, calendar: calendar) == "2026-10-27")
    }

    @Test func aWakeTimeShiftMovesNoMorningOnItsFirstDay() {
        let shift = SleepShift(from: Schedule(wakeMinute: 9 * 60, bedMinute: 23 * 60), startDay: "2026-10-26", stepMinutes: 60)
        #expect((0...3).map { schedule(shift, $0).wakeMinute } == [540, 480, 420, 420])
        #expect(shift.finishDay(target: target, calendar: calendar) == "2026-10-28")
    }

    @Test func stepsCanBeDaysApartAndLater() {
        let early = Schedule(wakeMinute: 6 * 60, bedMinute: 22 * 60)
        let shift = SleepShift(from: early, startDay: "2026-10-26", stepMinutes: 45, everyDays: 2)
        #expect(bedtimes(shift, days: 0...4) == ["22:45", "22:45", "23:00", "23:00", "23:00"])
        #expect(shift.finishDay(target: target, calendar: calendar) == "2026-10-29")
    }

    @Test func settingsUseEachDaysSchedule() throws {
        var settings = AppSettings(schedule: target, sleepShift: SleepShift(from: late, startDay: "2026-10-26"))
        #expect(settings.schedule(on: "2026-10-25", calendar: calendar) == late)
        #expect(settings.schedule(on: "2026-10-27", calendar: calendar).bedMinute == 0)
        let decoded = try JSONDecoder().decode(AppSettings.self, from: JSONEncoder().encode(settings))
        #expect(decoded == settings)
        settings.sleepShift = nil
        #expect(settings.schedule(on: "2026-10-27", calendar: calendar) == target)
    }

    @Test func aMomentBelongsToTheDayItsDatesRolloverSays() {
        let settings = AppSettings(schedule: target, sleepShift: SleepShift(from: late, startDay: "2026-10-26"))
        let at = { (day: Int, hour: Int, minute: Int) in
            self.calendar.date(from: DateComponents(year: 2026, month: 10, day: day, hour: hour, minute: minute))!
        }
        // Tuesday's rollover is 06:30 (wake 08:30), so 06:00 Tuesday is still Monday night.
        #expect(settings.dayID(for: at(27, 6, 0), calendar: calendar) == "2026-10-26")
        #expect(settings.dayID(for: at(27, 6, 30), calendar: calendar) == "2026-10-27")
        #expect(settings.schedule(for: at(26, 12, 0), calendar: calendar).bedMinute == 30)
    }

    @Test func aShiftCanBeSetToFinishByADay() {
        let shift = SleepShift(from: late, finishingOn: "2026-10-31", target: target, everyDays: 2, calendar: calendar)
        #expect(shift.startDay == "2026-10-24")
        #expect(shift.finishDay(target: target, calendar: calendar) == "2026-10-31")
        let oneStep = SleepShift(from: late, finishingOn: "2026-10-31", target: target, stepMinutes: 120, calendar: calendar)
        #expect(oneStep.startDay == "2026-10-30")
    }

    @Test func holdingTonightPutsEachStepANightLater() {
        let shift = SleepShift(from: late, startDay: "2026-10-26")
        #expect(shift.position(on: "2026-10-27", target: target, calendar: calendar) == Schedule(wakeMinute: 510, bedMinute: 30))
        #expect(shift.movesOnNight(of: "2026-10-27", target: target, calendar: calendar))
        let held = shift.resumed(today: "2026-10-27", nextStepOn: "2026-10-28", target: target, calendar: calendar)
        // Tuesday keeps its morning, and its night stays at Monday's bedtime.
        #expect(schedule(held, 1) == Schedule(wakeMinute: 510, bedMinute: 30))
        #expect(schedule(held, 2) == Schedule(wakeMinute: 510, bedMinute: 0))
        #expect(!held.movesOnNight(of: "2026-10-27", target: target, calendar: calendar))
        #expect(held.finishDay(target: target, calendar: calendar) == "2026-10-31")
        for offset in 1...6 {
            let night = (schedule(held, offset).wakeMinute - schedule(held, offset - 1).bedMinute + 24 * 60) % (24 * 60)
            #expect(offset == 1 || night == 8 * 60)
        }
    }

    @Test func resumingOnTheNextStepKeepsTheShiftAsItWas() {
        let shift = SleepShift(from: late, startDay: "2026-10-26", everyDays: 2)
        #expect(shift.nextStepDay(from: "2026-10-20", calendar: calendar) == "2026-10-26")
        #expect(shift.nextStepDay(from: "2026-10-27", calendar: calendar) == "2026-10-28")
        #expect(shift.nextStepDay(from: "2026-10-28", calendar: calendar) == "2026-10-28")
        let today = "2026-10-27"
        let resumed = shift.resumed(
            today: today, nextStepOn: shift.nextStepDay(from: today, calendar: calendar), target: target,
            calendar: calendar)
        #expect((1...10).map { schedule(resumed, $0) } == (1...10).map { schedule(shift, $0) })
        #expect(resumed.finishDay(target: target, calendar: calendar) == shift.finishDay(target: target, calendar: calendar))
    }

    @Test func aShiftKeepsHowItWasSetThroughAHoldAndSaving() throws {
        let shift = SleepShift(
            from: late, finishingOn: "2026-10-31", target: target, everyDays: 2, leads: .wake, calendar: calendar)
        let held = shift.resumed(today: "2026-10-27", nextStepOn: "2026-10-29", target: target, calendar: calendar)
        #expect(held.leads == .wake && held.isByFinishDay)
        #expect(try JSONDecoder().decode(SleepShift.self, from: JSONEncoder().encode(held)) == held)
        // Shifts saved before these were kept.
        let old = #"{"from":{"wakeMinute":540,"bedMinute":60,"rolloverMinute":420},"startDay":"2026-10-26","stepMinutes":30,"everyDays":1}"#
        let decoded = try JSONDecoder().decode(SleepShift.self, from: Data(old.utf8))
        #expect(decoded.leads == .bed && !decoded.isByFinishDay)
    }

    @Test func changingTodayBeforeAShiftStartsMovesWhereItStartsFrom() {
        let shift = SleepShift(from: late, startDay: "2026-11-26")
        let now = Schedule(wakeMinute: 10 * 60, bedMinute: 2 * 60)
        let rebased = shift.rebased(onto: now, on: "2026-10-26", target: target, calendar: calendar)
        #expect(rebased.startDay == "2026-11-26")
        #expect(schedule(rebased, 0) == now)
        #expect(rebased.stepCount(to: target) == 6)
    }

    @Test func changingTodayMidShiftCarriesOnFromTheNewTimesTomorrowNight() {
        let shift = SleepShift(from: late, startDay: "2026-10-26")
        // Tuesday was to be 08:30–00:00; you slept in to 09:30 and keep tonight at 00:30.
        let now = Schedule(wakeMinute: 9 * 60 + 30, bedMinute: 30)
        let rebased = shift.rebased(onto: now, on: "2026-10-27", target: target, calendar: calendar)
        #expect(schedule(rebased, 1) == now)
        #expect(schedule(rebased, 2) == Schedule(wakeMinute: 9 * 60 + 30, bedMinute: 0))
        #expect(schedule(rebased, 3) == Schedule(wakeMinute: 9 * 60, bedMinute: 23 * 60 + 30))
    }

    @Test func changingTodayKeepsTheFinishDayYouSet() {
        let shift = SleepShift(from: late, finishingOn: "2026-11-30", target: target, calendar: calendar)
        let now = Schedule(wakeMinute: 10 * 60, bedMinute: 2 * 60)
        let rebased = shift.rebased(onto: now, on: "2026-10-26", target: target, calendar: calendar)
        #expect(rebased.finishDay(target: target, calendar: calendar) == "2026-11-30")
        #expect(schedule(rebased, 0) == now)
        // Too close to make it by then: it starts tomorrow night instead.
        let soon = SleepShift(from: late, finishingOn: "2026-10-28", target: target, calendar: calendar)
            .rebased(onto: now, on: "2026-10-26", target: target, calendar: calendar)
        #expect(soon.startDay == "2026-10-27")
    }

    @Test func theNightRunsOnUntilTheNextMorningsRollover() {
        // From 07:00–23:00 to 09:00–01:00: the 27th rolls over at 05:30, half an hour later than the 26th would.
        let shift = SleepShift(from: target, startDay: "2026-10-26")
        let settings = AppSettings(schedule: late, sleepShift: shift)
        let date = calendar.date(from: DateComponents(year: 2026, month: 10, day: 27, hour: 5, minute: 15))!
        #expect(settings.dayID(for: date, calendar: calendar) == "2026-10-26")
        let snapshot = settings.snapshot(at: date, log: DayLog(day: "2026-10-26", wakeMinute: 7 * 60), calendar: calendar)
        // Bedtime was 23:30, and 05:15 is still the night past it.
        #expect(snapshot.status.nowMinute == 29 * 60 + 15)
        #expect(snapshot.status.blocksLeft == -70)
    }

    @Test func eitherEndCanLeadAndTheOtherFollowOrStay() {
        #expect(late.moving(.bed, to: 23 * 60, keepsSleep: true) == target)
        #expect(late.moving(.wake, to: 7 * 60, keepsSleep: true) == target)
        #expect(late.moving(.wake, to: 7 * 60, keepsSleep: false) == Schedule(wakeMinute: 7 * 60, bedMinute: 60))
        #expect(late.moving(.bed, to: 23 * 60, keepsSleep: false) == Schedule(wakeMinute: 9 * 60, bedMinute: 23 * 60))
    }

    @Test func distanceTakesTheShortWayRound() {
        #expect(SleepShift.distance(from: 60, to: 23 * 60) == -120)
        #expect(SleepShift.distance(from: 23 * 60, to: 60) == 120)
        #expect(SleepShift.distance(from: 7 * 60, to: 7 * 60) == 0)
    }
}
