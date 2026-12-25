package dev.timeblock.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.wear.compose.material3.DatePicker
import dev.timeblock.core.DayID
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.isShiftLate
import dev.timeblock.shared.shiftDateText
import dev.timeblock.shared.shiftPreview
import dev.timeblock.shared.shiftStepsText
import dev.timeblock.shared.shiftSummary
import dev.timeblock.shared.timesText
import java.time.LocalDate

/** Moves your schedule to new times a step at a time: where the shift under way is, with a way to hold it back, change
 *  it or stop it, or a way to start one. */
@Composable
fun ShiftPage(model: DayModel, theme: MoodTheme) {
    var isEditing by remember { mutableStateOf(false) }
    val shift = model.settings.sleepShift
    PageList {
        item { Heading("Sleep Shift", theme) }
        if (shift == null) {
            item { RowButton("Shift Gradually…", theme, Icons.Rounded.Bedtime) { isEditing = true } }
            return@PageList
        }
        val target = model.settings.schedule
        val today = model.today
        item { Caption("Heading to ${timesText(target)}", theme, theme.text) }
        item { Caption(shiftSummary(shift, target, model.schedule), theme) }
        val steps = shiftStepsText(shift, target, today)
        if (steps.isNotEmpty()) item { Caption(steps, theme) }
        item {
            if (shift.movesOnNight(today, target)) {
                // Keeps last night's bedtime tonight, and takes each step a night later.
                RowButton("Hold Tonight", theme, Icons.Rounded.Pause) {
                    model.resumeSleepShift(DayID.adding(1, today) ?: today)
                }
            } else {
                // Takes the next step tonight instead of on its own night.
                RowButton("Step Tonight", theme, Icons.Rounded.SkipNext) { model.resumeSleepShift(today) }
            }
        }
        item { RowButton("Edit…", theme, Icons.Rounded.Edit) { isEditing = true } }
        // Keeps today's times as your schedule.
        item { RowButton("Stop Shift", theme, Icons.Rounded.Stop) { model.stopSleepShift() } }
    }
    Page(isEditing, theme, { isEditing = false }) { ShiftEditor(model, theme) { isEditing = false } }
}

/** Sets up a shift, or changes the one under way from tonight on, as the phone's editor does. */
@Composable
private fun ShiftEditor(model: DayModel, theme: MoodTheme, close: () -> Unit) {
    val today = model.today
    val from = model.shiftPosition
    // The shift as you set it, from where it's got to, or else an hour earlier, from tonight.
    val current = remember { model.settings.sleepShift }
    val goal = remember { model.settings.schedule }
    var end by remember { mutableStateOf(current?.leads ?: Schedule.End.BED) }
    var minute by remember {
        mutableIntStateOf(
            when (current?.leads) {
                null -> anHourBefore(model.schedule.bedMinute)
                Schedule.End.BED -> goal.bedMinute
                Schedule.End.WAKE -> goal.wakeMinute
            })
    }
    var keepsSleep by remember {
        mutableStateOf(
            current == null || SleepShift.distance(from.bedMinute, goal.bedMinute) ==
                SleepShift.distance(from.wakeMinute, goal.wakeMinute))
    }
    var stepMinutes by remember { mutableIntStateOf(current?.stepMinutes ?: 30) }
    var everyDays by remember { mutableIntStateOf(current?.everyDays ?: 1) }
    var isByFinishDay by remember { mutableStateOf(current?.isByFinishDay ?: false) }
    var day by remember {
        mutableStateOf(
            when {
                current == null -> today
                current.isByFinishDay -> current.finishDay(goal)
                else -> current.nextStepDay(today)
            })
    }
    var showsCalendar by remember { mutableStateOf(false) }

    val isBed = end == Schedule.End.BED
    val target = from.moving(end, minute, keepsSleep)
    // Starting on the chosen day, or starting as late as gets you there by it.
    val shift = if (isByFinishDay) {
        SleepShift.finishingOn(from, day, target, stepMinutes, everyDays, end)
    } else {
        SleepShift(from, day, stepMinutes, everyDays, end)
    }
    val isLate = isShiftLate(shift, today)

    PageList {
        item { Heading("Sleep Shift", theme) }
        item {
            ChoiceRow("Move", end, listOf("Bedtime" to Schedule.End.BED, "Wake time" to Schedule.End.WAKE), theme) {
                if (it != end) {
                    end = it
                    minute = anHourBefore(if (it == Schedule.End.BED) from.bedMinute else from.wakeMinute)
                }
            }
        }
        item { TimeRow("To", minute, theme) { minute = it } }
        item {
            val (stays, moves) = if (isBed) {
                from.wakeMinute to target.wakeMinute
            } else {
                from.bedMinute to target.bedMinute
            }
            SwitchRow(
                if (isBed) "Wake time moves too" else "Bedtime moves too", keepsSleep, theme,
                caption = if (keepsSleep) {
                    "To ${Schedule.clockText(moves)}, so you sleep as long"
                } else {
                    "Stays at ${Schedule.clockText(stays)}"
                }) { keepsSleep = it }
        }
        item {
            ChoiceRow("Step", stepMinutes, listOf(10, 15, 20, 30, 45, 60).map { "$it min" to it }, theme) {
                stepMinutes = it
            }
        }
        item {
            ChoiceRow("Every", everyDays, (1..7).map { (if (it == 1) "day" else "$it days") to it }, theme) {
                everyDays = it
            }
        }
        item {
            ChoiceRow("Set", isByFinishDay, listOf("Start day" to false, "Finish day" to true), theme) {
                if (it != isByFinishDay) {
                    // The same shift, by its other end.
                    day = if (it) shift.finishDay(target) else shift.startDay
                    isByFinishDay = it
                }
            }
        }
        item {
            RowButton(if (isByFinishDay) "There by" else "Starts", theme, caption = shiftDateText(day, today)) {
                showsCalendar = true
            }
        }
        item { Caption(shiftPreview(shift, target, today), theme, if (isLate) theme.overtimeBlock else theme.text) }
        item {
            RowButton(
                if (current != null) "Save" else "Start Shift", theme, Icons.Rounded.Check, isPicked = true,
                isEnabled = shift.stepCount(target) != 0 && !isLate,
            ) {
                model.startSleepShift(shift, target)
                close()
            }
        }
        item { RowButton("Cancel", theme, Icons.Rounded.Cancel, onClick = close) }
    }
    Page(showsCalendar, theme, { showsCalendar = false }) {
        val first = DayID.date(today) ?: LocalDate.now()
        DatePicker(
            initialDate = maxOf(DayID.date(day) ?: first, first),
            onDatePicked = {
                showsCalendar = false
                day = DayID.string(it)
            },
            minValidDate = first)
    }
}

private fun anHourBefore(minute: Int): Int = (minute + 23 * 60) % Schedule.DAY_MINUTES
