package dev.timeblock.app.settings

import dev.timeblock.core.BlockCategory
import dev.timeblock.core.DayID
import dev.timeblock.core.DayLog
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.core.Template
import dev.timeblock.core.durationText
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs

// What the settings say about routines and sleep shifts, apart from the views so it's tested on the JVM.

// Routine

/**
 * "12:00–12:30 · Weekdays", "07:30–08:00 · 30m after waking · Every day", or "10:15–10:30, 18:15–18:30 · 15m after
 * Gym · Weekdays", with [today]'s times: each time after an activity, and none when it isn't on today.
 */
internal fun templateSubtitle(
    template: Template, categories: Map<String, BlockCategory>, today: DayLog, schedule: Schedule,
    locale: Locale = Locale.getDefault(),
): String {
    val starts = if (template.anchor == Template.Anchor.AFTER) {
        today.ends(template).map { template.startMinute(schedule, following = it) }
    } else {
        listOf(template.startMinute(schedule))
    }
    val times = starts.joinToString(", ") {
        "${Schedule.clockText(it)}–${Schedule.clockText(it + template.length * Schedule.BLOCK_MINUTES)}"
    }.ifEmpty { null }
    val offset = durationText(template.offset)
    val anchor = when (template.anchor) {
        Template.Anchor.CLOCK -> null
        Template.Anchor.WAKE -> "$offset after waking"
        Template.Anchor.BED -> "$offset before bed"
        Template.Anchor.AFTER -> listOfNotNull(
            offset.takeIf { template.offset != 0 }, "after",
            template.afterCategoryID?.let { categories[it]?.name } ?: "an activity",
        ).joinToString(" ")
    }
    return listOfNotNull(times, anchor, weekdaysText(template.weekdays, locale)).joinToString(" · ")
}

/** "Every day", "Weekdays", "Weekends", "Every day but Sun", or the days themselves: "Mon, Wed, Fri". */
internal fun weekdaysText(weekdays: Set<Int>, locale: Locale = Locale.getDefault()): String = when {
    weekdays == Template.everyDay -> "Every day"
    weekdays == Template.weekdaysOnly -> "Weekdays"
    weekdays == Template.weekends -> "Weekends"
    weekdays.isEmpty() -> "Never"
    weekdays.size == 6 ->
        "Every day but ${weekdayName((Template.everyDay - weekdays).first(), TextStyle.SHORT, locale)}"
    else -> orderedWeekdays(locale).filter { it in weekdays }
        .joinToString(", ") { weekdayName(it, TextStyle.SHORT, locale) }
}

/** The days of the week in the order the calendar shows them, starting on its first weekday: 1 is Sunday, as templates
 *  keep them. */
internal fun orderedWeekdays(locale: Locale = Locale.getDefault()): List<Int> {
    val first = WeekFields.of(locale).firstDayOfWeek
    return (0L until 7L).map { first.plus(it).value % 7 + 1 }
}

/** "Mon" for 2, or as long as [style] makes it. */
internal fun weekdayName(weekday: Int, style: TextStyle, locale: Locale = Locale.getDefault()): String =
    DayOfWeek.of((weekday + 5) % 7 + 1).getDisplayName(style, locale)

// Sleep shift

/** "07:00–23:00". */
internal fun timesText(schedule: Schedule): String =
    "${Schedule.clockText(schedule.wakeMinute)}–${Schedule.clockText(schedule.bedMinute)}"

/** "Today 11:30–02:30 · 30 min earlier every day". */
internal fun shiftSummary(shift: SleepShift, target: Schedule, today: Schedule): String {
    val wake = SleepShift.distance(shift.from.wakeMinute, target.wakeMinute)
    val bed = SleepShift.distance(shift.from.bedMinute, target.bedMinute)
    val direction = if ((if (abs(bed) >= abs(wake)) bed else wake) < 0) "earlier" else "later"
    val every = if (shift.everyDays == 1) "every day" else "every ${shift.everyDays} days"
    return "Today ${timesText(today)} · ${shift.stepMinutes} min $direction $every"
}

/** Each day after [today] whose schedule is new, up to the one that's all on [target]. */
internal fun shiftChanges(shift: SleepShift, target: Schedule, today: String): List<Pair<String, Schedule>> {
    val days = DayID.days(today, shift.finishDay(target)) ?: 0
    var previous = shift.schedule(today, target)
    return (1..days).mapNotNull { offset ->
        val day = DayID.adding(offset, today) ?: return@mapNotNull null
        val schedule = shift.schedule(day, target)
        val isNew = schedule != previous
        previous = schedule
        if (isNew) day to schedule else null
    }
}

/** The days still to change, the first few and the last: "Tomorrow 07:30–23:00 · Sat 07:00–22:30". Empty when none
 *  are. */
internal fun shiftStepsText(
    shift: SleepShift, target: Schedule, today: String, locale: Locale = Locale.getDefault(),
): String {
    val names = shiftChanges(shift, target, today).map { (day, schedule) ->
        "${shiftDayName(day, today, locale = locale)} ${timesText(schedule)}"
    }
    return (if (names.size > 5) names.take(3) + "…" + names.last() else names).joinToString(" · ")
}

/** "Tomorrow", "Thu", or "Thu, Nov 5" a week or more out; "on Thu" with [on]. */
internal fun shiftDayName(
    day: String, today: String, on: Boolean = false, locale: Locale = Locale.getDefault(),
): String {
    val days = DayID.days(today, day) ?: 0
    val date = DayID.date(day) ?: return day
    return when {
        days <= 0 -> if (on) "today" else "Today"
        days == 1 -> if (on) "tomorrow" else "Tomorrow"
        else -> (if (on) "on " else "") +
            date.format(DateTimeFormatter.ofPattern(if (days < 7) "EEE" else "EEE, MMM d", locale))
    }
}

/** "Sat, Oct 24", as the day's own date reads, with the year when it isn't [today]'s. */
internal fun shiftDateText(day: String, today: String, locale: Locale = Locale.getDefault()): String {
    val pattern = if (day.take(4) == today.take(4)) "EEE, MMM d" else "EEE, MMM d, yyyy"
    return DayID.date(day)?.format(DateTimeFormatter.ofPattern(pattern, locale)) ?: day
}

/** Whether [shift] would have had to start before [today] to get there by its finish day. */
internal fun isShiftLate(shift: SleepShift, today: String): Boolean = (DayID.days(today, shift.startDay) ?: 0) < 0

/** "4 steps: 00:30, 00:00, 23:30, 23:00, there on Fri." or, by a day, "… from tonight." */
internal fun shiftPreview(
    shift: SleepShift, target: Schedule, today: String, locale: Locale = Locale.getDefault(),
): String {
    val isBed = shift.leads == Schedule.End.BED
    val count = shift.stepCount(target)
    if (count == 0) return "That's your ${if (isBed) "bedtime" else "wake time"} already."
    val steps = "$count ${if (count == 1) "step" else "steps"}"
    if (isShiftLate(shift, today)) {
        val soonest = SleepShift(shift.from, today, shift.stepMinutes, shift.everyDays)
        val finish = shiftDayName(soonest.finishDay(target), today, on = true, locale)
        return "$steps from tonight gets you there $finish at the soonest. Take bigger steps or pick a later day."
    }
    val moved = (1..count).map { step ->
        val schedule = shift.schedule(afterSteps = step, target = target)
        Schedule.clockText(if (isBed) schedule.bedMinute else schedule.wakeMinute)
    }
    val shown = (if (moved.size > 6) moved.take(5) + "…" + moved.last() else moved).joinToString(", ")
    if (!shift.isByFinishDay) {
        return "$steps: $shown, there ${shiftDayName(shift.finishDay(target), today, on = true, locale)}."
    }
    val night = when (val start = shiftDayName(shift.startDay, today, locale = locale)) {
        "Today" -> "tonight"
        "Tomorrow" -> "tomorrow night"
        else -> "$start night"
    }
    return "$steps: $shown, from $night."
}
