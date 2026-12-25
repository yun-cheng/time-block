package dev.timeblock.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.timeblock.core.DayID
import dev.timeblock.core.GridMarks
import dev.timeblock.core.Schedule
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.timesText

/** The settings with pages of their own. */
private enum class Section { GRID, SHIFT, ROUTINE, ACTIVITIES }

/** The day's times and what notifies, then the grid, sleep shift, routine and activities, each a page away. */
@Composable
fun SettingsPage(model: DayModel, theme: MoodTheme) {
    val settings = model.settings
    val schedule = model.schedule
    var section by remember { mutableStateOf<Section?>(null) }
    val askToNotify = rememberNotificationRequest()
    val set = { new: Schedule ->
        // A bedtime at the wake time would be a day without a night.
        if (new.wakeMinute != new.bedMinute) model.setSchedule(new)
    }
    PageList {
        item { Heading("Schedule", theme) }
        item { TimeRow("Wake up", schedule.wakeMinute, theme) { set(Schedule(it, schedule.bedMinute)) } }
        item { TimeRow("Bedtime", schedule.bedMinute, theme) { set(Schedule(schedule.wakeMinute, it)) } }
        // A sleep shift that has started moves today's times, and carries on from them.
        if (settings.sleepShift?.let { (DayID.days(model.today, it.startDay) ?: 0) <= 0 } == true) {
            item { Caption("Today's times, on a sleep shift.", theme) }
        }
        item {
            LengthRow("Wind down", settings.windDownMinutes, 0..2 * 60, theme, none = "None") {
                model.settings = model.settings.copy(windDownMinutes = it)
            }
        }
        item {
            Caption("Usable blocks: ${schedule.awakeBlocks} · ${blocksDurationText(schedule.awakeBlocks)}", theme)
        }
        item { Heading("Notifications", theme) }
        item {
            SwitchRow("Wind down", settings.notifiesWindDown, theme, isEnabled = settings.windDownMinutes != 0) {
                if (it) askToNotify()
                model.settings = model.settings.copy(notifiesWindDown = it)
            }
        }
        item {
            SwitchRow("Bedtime", settings.notifiesBedtime, theme) {
                if (it) askToNotify()
                model.settings = model.settings.copy(notifiesBedtime = it)
            }
        }
        item {
            LengthRow(
                "Before bedtime", settings.bedtimeNoticeMinutes, 0..2 * 60, theme, none = "At bedtime",
                isEnabled = settings.notifiesBedtime,
            ) { model.settings = model.settings.copy(bedtimeNoticeMinutes = it) }
        }
        item { Heading("More", theme) }
        item { RowButton("Grid", theme, Icons.Rounded.GridOn) { section = Section.GRID } }
        item {
            RowButton(
                "Sleep Shift", theme, Icons.Rounded.Bedtime,
                caption = settings.sleepShift?.let { "Heading to ${timesText(settings.schedule)}" },
            ) { section = Section.SHIFT }
        }
        item {
            RowButton(
                "Routine", theme, Icons.Rounded.EventRepeat,
                value = settings.templates.size.takeIf { it > 0 }?.toString(),
            ) { section = Section.ROUTINE }
        }
        item { RowButton("Activities", theme, Icons.Rounded.Apps) { section = Section.ACTIVITIES } }
    }
    Page(section == Section.GRID, theme, { section = null }) { GridPage(model, theme) }
    Page(section == Section.SHIFT, theme, { section = null }) { ShiftPage(model, theme) }
    Page(section == Section.ROUTINE, theme, { section = null }) { RoutinePage(model, theme) }
    Page(section == Section.ACTIVITIES, theme, { section = null }) { ActivitiesPage(model, theme) }
}

/** How the grid marks the time. */
@Composable
private fun GridPage(model: DayModel, theme: MoodTheme) {
    val grid = model.settings.grid
    val set = { new: GridMarks -> model.settings = model.settings.copy(grid = new) }
    val everyMinutes = listOf(10, 15, 20, 30).map { "Every $it minutes" to it } + ("None" to 0)
    PageList {
        item { Heading("Grid", theme) }
        item { ChoiceRow("Minute gaps", grid.gapMinutes, everyMinutes, theme) { set(grid.copy(gapMinutes = it)) } }
        item {
            ChoiceRow("Minute numbers", grid.labelMinutes, everyMinutes, theme) { set(grid.copy(labelMinutes = it)) }
        }
        item {
            ChoiceRow(
                "Hour gaps", grid.hourGaps,
                listOf(
                    "On the clock" to GridMarks.HourGaps.CLOCK, "Dividing the day" to GridMarks.HourGaps.DIVIDED,
                    "None" to GridMarks.HourGaps.NONE),
                theme,
            ) { set(grid.copy(hourGaps = it)) }
        }
        when (grid.hourGaps) {
            GridMarks.HourGaps.CLOCK -> item {
                ChoiceRow("Every", grid.gapHours, listOf(3, 6, 12).map { "$it hours" to it }, theme) {
                    set(grid.copy(gapHours = it))
                }
            }
            GridMarks.HourGaps.DIVIDED -> item {
                ChoiceRow("Into", grid.dayParts, (2..6).map { "$it parts" to it }, theme) {
                    set(grid.copy(dayParts = it))
                }
            }
            GridMarks.HourGaps.NONE -> Unit
        }
    }
}
