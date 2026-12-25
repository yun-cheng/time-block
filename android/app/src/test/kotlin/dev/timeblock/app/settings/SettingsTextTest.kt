package dev.timeblock.app.settings

import dev.timeblock.core.BlockCategories
import dev.timeblock.core.DayLog
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.core.Span
import dev.timeblock.core.Template
import dev.timeblock.core.Track
import dev.timeblock.shared.IconCatalog
import dev.timeblock.shared.isShiftLate
import dev.timeblock.shared.orderedWeekdays
import dev.timeblock.shared.shiftDateText
import dev.timeblock.shared.shiftPreview
import dev.timeblock.shared.shiftStepsText
import dev.timeblock.shared.shiftSummary
import dev.timeblock.shared.templateSubtitle
import dev.timeblock.shared.weekdaysText
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsTextTest {
    /** 07:00–23:00. */
    private val hours = Schedule.standard
    private val categories = BlockCategories.defaults.associateBy { it.id }

    /** A Monday. */
    private val monday = "2026-10-26"
    private val today = DayLog(monday, hours.wakeMinute)
    private val lunch = Template(id = "lunch", categoryID = "lunch", startMinute = 12 * 60, length = 6)

    private fun subtitle(template: Template, log: DayLog = today) =
        templateSubtitle(template, categories, log, hours, Locale.UK)

    @Test fun subtitleSaysWhenAndWhichDays() {
        assertEquals("12:00–12:30 · Every day", subtitle(lunch))
        assertEquals(
            "07:30–08:00 · 30m after waking · Weekdays",
            subtitle(lunch.copy(anchor = Template.Anchor.WAKE, offset = 30, weekdays = Template.weekdaysOnly)))
        assertEquals(
            "21:30–22:00 · 1h 30m before bed · Weekends",
            subtitle(lunch.copy(anchor = Template.Anchor.BED, offset = 90, weekdays = Template.weekends)))
        assertEquals("23:50–00:20 · Every day", subtitle(lunch.copy(startMinute = 23 * 60 + 50)))
    }

    @Test fun subtitleAfterAnActivityHasEachOfItsTimes() {
        val shower = Template(
            id = "shower", categoryID = "shower", anchor = Template.Anchor.AFTER, afterCategoryID = "exercise",
            offset = 15, length = 3)
        assertEquals("15m after Exercise · Every day", subtitle(shower))
        // 09:00–10:00 and 17:00–18:00.
        val log = today.set(Span(24, 36), "exercise", Track.ACTIVITY, hours)
            .set(Span(120, 132), "exercise", Track.ACTIVITY, hours)
        assertEquals("10:15–10:30, 18:15–18:30 · 15m after Exercise · Every day", subtitle(shower, log))
        assertEquals("after an activity · Every day", subtitle(shower.copy(afterCategoryID = null, offset = 0)))
    }

    @Test fun daysReadAsYouWouldSayThem() {
        val text = { days: Set<Int> -> weekdaysText(days, Locale.UK) }
        assertEquals("Never", text(emptySet()))
        assertEquals("Every day but Sun", text(setOf(2, 3, 4, 5, 6, 7)))
        assertEquals("Mon, Wed, Fri", text(setOf(6, 2, 4)))
        // In the calendar's order: Sunday ends a British week and starts an American one.
        assertEquals("Mon, Sun", text(setOf(1, 2)))
        assertEquals("Sun, Mon", weekdaysText(setOf(1, 2), Locale.US))
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 1), orderedWeekdays(Locale.UK))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), orderedWeekdays(Locale.US))
    }

    /** 09:00–01:00, to 23:00 with wake time moving too. */
    private val late = Schedule(wakeMinute = 9 * 60, bedMinute = 60)
    private val target = late.moving(Schedule.End.BED, 23 * 60, keepsSleep = true)

    private fun preview(shift: SleepShift, to: Schedule = target) = shiftPreview(shift, to, monday, Locale.UK)

    @Test fun previewListsTheStepsAndWhenItEnds() {
        assertEquals("4 steps: 00:30, 00:00, 23:30, 23:00, there on Fri.", preview(SleepShift(late, monday)))
        assertEquals(
            "8 steps: 00:45, 00:30, 00:15, 00:00, 23:45, …, 23:00, there on Tue, Nov 3.",
            preview(SleepShift(late, monday, stepMinutes = 15)))
        assertEquals(
            "2 steps: 08:00, 07:00, there on Wed.",
            preview(SleepShift(late, monday, stepMinutes = 60, leads = Schedule.End.WAKE)))
        assertEquals("That's your bedtime already.", preview(SleepShift(late, monday), to = late))
    }

    @Test fun previewByADaySaysWhenItStarts() {
        val by = { day: String -> SleepShift.finishingOn(late, day, target) }
        assertEquals("4 steps: 00:30, 00:00, 23:30, 23:00, from tonight.", preview(by("2026-10-30")))
        assertEquals("4 steps: 00:30, 00:00, 23:30, 23:00, from tomorrow night.", preview(by("2026-10-31")))
        assertEquals("4 steps: 00:30, 00:00, 23:30, 23:00, from Wed night.", preview(by("2026-11-01")))
        assertFalse(isShiftLate(by("2026-10-30"), monday))
        assertTrue(isShiftLate(by("2026-10-29"), monday))
        assertEquals(
            "4 steps from tonight gets you there on Fri at the soonest. Take bigger steps or pick a later day.",
            preview(by("2026-10-29")))
    }

    @Test fun shiftUnderWaySaysWhereItIsAndWhatsNext() {
        val shift = SleepShift(late, monday)
        assertEquals(
            "Today 09:00–00:30 · 30 min earlier every day", shiftSummary(shift, target, shift.schedule(monday, target)))
        assertEquals(
            "Tomorrow 08:30–00:00 · Wed 08:00–23:30 · Thu 07:30–23:00 · Fri 07:00–23:00",
            shiftStepsText(shift, target, monday, Locale.UK))
        assertEquals(
            "Tomorrow 08:45–00:30 · Wed 08:30–00:15 · Thu 08:15–00:00 · … · Tue, Nov 3 07:00–23:00",
            shiftStepsText(shift.copy(stepMinutes = 15), target, monday, Locale.UK))
        assertEquals("", shiftStepsText(shift, target, "2026-10-30", Locale.UK))
    }

    @Test fun datesHaveTheirYearWhenItIsNotThisOne() {
        assertEquals("Mon, Oct 26", shiftDateText(monday, monday, Locale.UK))
        assertEquals("Fri, Jan 1, 2027", shiftDateText("2027-01-01", monday, Locale.UK))
    }

    @Test fun iconsAreFoundByNameAndByWhatUsesThem() {
        assertEquals("fork.knife", IconCatalog.results("fork.knife").first())
        assertTrue("fork.knife" in IconCatalog.results("Meal"))
        assertEquals(emptyList(), IconCatalog.results("no such icon"))
        // Not an activity's own, but it has a stand-in.
        assertEquals(listOf("stopwatch"), IconCatalog.results("stopwatch"))
        val all = IconCatalog.results(" ")
        assertEquals(all.size, all.toSet().size)
        assertTrue(all.size > 80)
    }
}
