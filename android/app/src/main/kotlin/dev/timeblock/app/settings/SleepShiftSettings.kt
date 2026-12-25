package dev.timeblock.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.timeblock.core.DayID
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.isShiftLate
import dev.timeblock.shared.shiftDateText
import dev.timeblock.shared.shiftPreview
import dev.timeblock.shared.shiftStepsText
import dev.timeblock.shared.shiftSummary
import dev.timeblock.shared.timesText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Moves your schedule to new times a step at a time, like 30 minutes a day, instead of all at once. While a shift
 *  runs, the schedule above is where it's heading and each day's grid uses that day's step. */
@Composable
internal fun SleepShiftSettings(model: DayModel) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    val shift = model.settings.sleepShift
    SettingsSection("Sleep Shift") {
        if (isEditing) {
            SleepShiftEditor(model, done = { isEditing = false })
        } else if (shift != null) {
            RunningShift(model, shift, edit = { isEditing = true })
        } else {
            ButtonRow("Shift Gradually…", Icons.Rounded.Bedtime) { isEditing = true }
        }
    }
}

/** Where the shift under way is heading and its steps to come, with a way to hold it back, change it or stop it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunningShift(model: DayModel, shift: SleepShift, edit: () -> Unit) {
    val target = model.settings.schedule
    val today = model.today
    Column(Modifier.padding(top = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.rowPadding(),
        ) {
            Icon(
                Icons.Rounded.Bedtime, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Heading to ${timesText(target)}", style = MaterialTheme.typography.bodyLarge)
                Caption(shiftSummary(shift, target, model.schedule))
            }
        }
        val steps = shiftStepsText(shift, target, today)
        if (steps.isNotEmpty()) Caption(steps, Modifier.padding(start = 46.dp, top = 8.dp, end = 16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        ) {
            if (shift.movesOnNight(today, target)) {
                // Keeps last night's bedtime tonight, and takes each step a night later.
                FormButton("Hold Tonight") { model.resumeSleepShift(DayID.adding(1, today) ?: today) }
            } else {
                // Takes the next step tonight instead of on its own night.
                FormButton("Step Tonight") { model.resumeSleepShift(today) }
            }
            Row {
                FormButton("Edit…", onClick = edit)
                // Keeps today's times as your schedule.
                FormButton("Stop Shift") { model.stopSleepShift() }
            }
        }
    }
}

/** Sets up a shift, or changes the one under way from tonight on: the bedtime or wake time to get to, how big and how
 *  often the steps are, and the night they start or the day to be there by. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepShiftEditor(model: DayModel, done: () -> Unit) {
    val today = model.today
    val from = model.shiftPosition
    // The shift as you set it, from where it's got to, or else an hour earlier, from tonight.
    val current = remember { model.settings.sleepShift }
    val goal = remember { model.settings.schedule }
    var end by rememberSaveable { mutableStateOf(current?.leads ?: Schedule.End.BED) }
    var minute by rememberSaveable {
        mutableIntStateOf(
            when (current?.leads) {
                null -> anHourBefore(model.schedule.bedMinute)
                Schedule.End.BED -> goal.bedMinute
                Schedule.End.WAKE -> goal.wakeMinute
            })
    }
    var keepsSleep by rememberSaveable {
        mutableStateOf(
            current == null || SleepShift.distance(from.bedMinute, goal.bedMinute) ==
                SleepShift.distance(from.wakeMinute, goal.wakeMinute))
    }
    var stepMinutes by rememberSaveable { mutableIntStateOf(current?.stepMinutes ?: 30) }
    var everyDays by rememberSaveable { mutableIntStateOf(current?.everyDays ?: 1) }
    var isByFinishDay by rememberSaveable { mutableStateOf(current?.isByFinishDay ?: false) }
    var day by rememberSaveable {
        mutableStateOf(
            when {
                current == null -> today
                current.isByFinishDay -> current.finishDay(goal)
                else -> current.nextStepDay(today)
            })
    }

    val isBed = end == Schedule.End.BED
    val target = from.moving(end, minute, keepsSleep)
    // Starting on the chosen day, or starting as late as gets you there by it.
    val shift = if (isByFinishDay) {
        SleepShift.finishingOn(from, day, target, stepMinutes, everyDays, end)
    } else {
        SleepShift(from, day, stepMinutes, everyDays, end)
    }
    val isLate = isShiftLate(shift, today)

    Column(
        Modifier
            .scrolledIntoView(true)
            .padding(top = 8.dp),
    ) {
        Column(Modifier.rowPadding()) {
            SegmentedRow("Move", end, listOf("Bedtime" to Schedule.End.BED, "Wake time" to Schedule.End.WAKE)) {
                if (it != end) {
                    end = it
                    minute = anHourBefore(if (it == Schedule.End.BED) from.bedMinute else from.wakeMinute)
                }
            }
            LabeledRow("To") { TimeField("To", minute) { minute = it } }
            val (stays, moves) = if (isBed) {
                from.wakeMinute to target.wakeMinute
            } else {
                from.bedMinute to target.bedMinute
            }
            SwitchRow(
                if (isBed) "Wake time moves too" else "Bedtime moves too", keepsSleep, { keepsSleep = it },
                caption = if (keepsSleep) {
                    "To ${Schedule.clockText(moves)}, so you sleep as long"
                } else {
                    "Stays at ${Schedule.clockText(stays)}"
                })
            MenuRow("Step", stepMinutes, listOf(10, 15, 20, 30, 45, 60).map { "$it min" to it }) { stepMinutes = it }
            MenuRow("Every", everyDays, (1..7).map { (if (it == 1) "day" else "$it days") to it }) { everyDays = it }
            SegmentedRow("Set", isByFinishDay, listOf("Start day" to false, "Finish day" to true)) {
                if (it != isByFinishDay) {
                    // The same shift, by its other end.
                    day = if (it) shift.finishDay(target) else shift.startDay
                    isByFinishDay = it
                }
            }
            ShiftDayPicker(if (isByFinishDay) "There by" else "Starts", day, today) { day = it }
            Caption(
                shiftPreview(shift, target, today), Modifier.padding(top = 4.dp),
                color = if (isLate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        ) {
            FormButton("Cancel", onClick = done)
            FormButton(
                if (current != null) "Save" else "Start Shift", isProminent = true,
                isEnabled = shift.stepCount(target) != 0 && !isLate,
            ) {
                model.startSleepShift(shift, target)
                done()
            }
        }
    }
}

private fun anHourBefore(minute: Int): Int = (minute + 23 * 60) % Schedule.DAY_MINUTES

/** A day from [today] on, as the day's own ‹ and › go: a day back or on either side of the date, which picks one from a
 *  calendar. ‹ stops at today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShiftDayPicker(title: String, day: String, today: String, choose: (String) -> Unit) {
    var showsCalendar by remember { mutableStateOf(false) }
    LabeledRow(title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Days as "2026-10-26" sort as they come.
            IconButton({ choose(DayID.adding(-1, day) ?: day) }, enabled = day > today) {
                Icon(Icons.Rounded.ChevronLeft, "Previous Day")
            }
            val date = shiftDateText(day, today)
            FormButton(date, Modifier.semantics { contentDescription = "$date, Choose a Day" }) { showsCalendar = true }
            IconButton({ choose(DayID.adding(1, day) ?: day) }) {
                Icon(Icons.Rounded.ChevronRight, "Next Day")
            }
        }
    }
    if (!showsCalendar) return
    // The calendar goes by midnights in UTC.
    val first = remember(today) { midnight(today) }
    val year = DayID.date(today)?.year ?: LocalDate.now().year
    val state = rememberDatePickerState(
        initialSelectedDateMillis = midnight(day),
        yearRange = year..year + 10,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= first
            override fun isSelectableYear(year: Int): Boolean = true
        })
    DatePickerDialog(
        onDismissRequest = { showsCalendar = false },
        confirmButton = {
            FormButton("Done", isProminent = true, isEnabled = state.selectedDateMillis != null) {
                state.selectedDateMillis?.let {
                    choose(DayID.string(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                }
                showsCalendar = false
            }
        },
        dismissButton = { FormButton("Cancel") { showsCalendar = false } },
    ) {
        DatePicker(state)
    }
}

private fun midnight(day: String): Long =
    (DayID.date(day) ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
