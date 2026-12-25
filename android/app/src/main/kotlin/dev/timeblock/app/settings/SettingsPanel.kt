package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.timeblock.core.DayID
import dev.timeblock.core.GridMarks
import dev.timeblock.core.Schedule
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel

/** The settings, as the Swift app's `SettingsView`: beside the day where there's room, or in a sheet over it. It
 *  scrolls on its own and draws its own background. */
@Composable
fun SettingsPanel(model: DayModel, isDark: Boolean, modifier: Modifier = Modifier) {
    val typedNumber = remember { TypedNumber() }
    MaterialTheme(colorScheme = settingsColors(isDark)) {
        CompositionLocalProvider(
            LocalTypedNumber provides typedNumber,
            LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = modifier
                    .background(MaterialTheme.colorScheme.background)
                    // A number being typed goes in before whatever is tapped next does its work.
                    .pointerInput(typedNumber) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            typedNumber.commit?.invoke()
                        }
                    }
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
            ) {
                ScheduleSettings(model)
                NotificationSettings(model)
                GridSettings(model)
                SleepShiftSettings(model)
                TemplateSettings(model)
                ActivitySettings(model)
            }
        }
    }
}

/** Today's times, which a sleep shift moves day by day. */
@Composable
private fun ScheduleSettings(model: DayModel) {
    val schedule = model.schedule
    // Whether a sleep shift has started moving today's times, which it carries on from.
    val isShifting = model.settings.sleepShift?.let { (DayID.days(model.today, it.startDay) ?: 0) <= 0 } ?: false
    SettingsSection("Schedule", footer = if (isShifting) "Today's times, on a sleep shift." else null) {
        // Rebuilt so the day's rollover point follows the new wake time.
        LabeledRow("Wake up", Modifier.rowPadding()) {
            TimeField("Wake up", schedule.wakeMinute) { model.setSchedule(Schedule(it, model.schedule.bedMinute)) }
        }
        RowDivider()
        LabeledRow("Bedtime", Modifier.rowPadding()) {
            TimeField("Bedtime", schedule.bedMinute) { model.setSchedule(Schedule(model.schedule.wakeMinute, it)) }
        }
        RowDivider()
        LabeledRow("Wind down", Modifier.rowPadding()) {
            // None to 2 hours.
            DurationPicker("Wind down", model.settings.windDownMinutes, 0..2 * 60) {
                model.settings = model.settings.copy(windDownMinutes = it)
            }
        }
        RowDivider()
        LabeledRow("Usable blocks", Modifier.rowPadding()) {
            Text(
                "${schedule.awakeBlocks} · ${blocksDurationText(schedule.awakeBlocks)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun NotificationSettings(model: DayModel) {
    val settings = model.settings
    SettingsSection("Notifications") {
        SwitchRow(
            "Wind down", settings.notifiesWindDown, { model.settings = model.settings.copy(notifiesWindDown = it) },
            Modifier.rowPadding(), isEnabled = settings.windDownMinutes != 0)
        RowDivider()
        SwitchRow(
            "Bedtime", settings.notifiesBedtime, { model.settings = model.settings.copy(notifiesBedtime = it) },
            Modifier.rowPadding())
        RowDivider()
        LabeledRow("Before bedtime", Modifier.rowPadding(), isEnabled = settings.notifiesBedtime) {
            // At bedtime to 2 hours before.
            DurationPicker(
                "Before bedtime", settings.bedtimeNoticeMinutes, 0..2 * 60, isEnabled = settings.notifiesBedtime,
            ) {
                model.settings = model.settings.copy(bedtimeNoticeMinutes = it)
            }
        }
    }
}

@Composable
private fun GridSettings(model: DayModel) {
    val grid = model.settings.grid
    val set = { new: GridMarks -> model.settings = model.settings.copy(grid = new) }
    val everyMinutes = listOf(10, 15, 20, 30).map { "Every $it minutes" to it } + ("None" to 0)
    SettingsSection("Grid") {
        MenuRow("Minute gaps", grid.gapMinutes, everyMinutes, Modifier.rowPadding()) { set(grid.copy(gapMinutes = it)) }
        RowDivider()
        MenuRow("Minute numbers", grid.labelMinutes, everyMinutes, Modifier.rowPadding()) {
            set(grid.copy(labelMinutes = it))
        }
        RowDivider()
        MenuRow(
            "Hour gaps", grid.hourGaps,
            listOf(
                "On the clock" to GridMarks.HourGaps.CLOCK, "Dividing the day" to GridMarks.HourGaps.DIVIDED,
                "None" to GridMarks.HourGaps.NONE),
            Modifier.rowPadding(),
        ) { set(grid.copy(hourGaps = it)) }
        when (grid.hourGaps) {
            GridMarks.HourGaps.CLOCK -> {
                RowDivider()
                MenuRow("Every", grid.gapHours, listOf(3, 6, 12).map { "$it hours" to it }, Modifier.rowPadding()) {
                    set(grid.copy(gapHours = it))
                }
            }
            GridMarks.HourGaps.DIVIDED -> {
                RowDivider()
                MenuRow("Into", grid.dayParts, (2..6).map { "$it parts" to it }, Modifier.rowPadding()) {
                    set(grid.copy(dayParts = it))
                }
            }
            GridMarks.HourGaps.NONE -> Unit
        }
    }
}
