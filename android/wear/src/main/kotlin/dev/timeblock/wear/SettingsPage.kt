package dev.timeblock.wear

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import dev.timeblock.core.Schedule
import dev.timeblock.core.durationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme

/** The day's times, and what notifies. */
@Composable
fun SettingsPage(model: DayModel, theme: MoodTheme) {
    val settings = model.settings
    val schedule = model.schedule
    val askToNotify = rememberNotificationRequest()
    val move = { end: Schedule.End, by: Int ->
        val from = if (end == Schedule.End.WAKE) schedule.wakeMinute else schedule.bedMinute
        val to = (from + by * Schedule.BLOCK_MINUTES + Schedule.DAY_MINUTES) % Schedule.DAY_MINUTES
        val moved = schedule.moving(end, to, keepsSleep = false)
        // A bedtime at the wake time would be a day without a night.
        if (moved.wakeMinute != moved.bedMinute) model.setSchedule(moved)
    }
    PageList {
        item { Heading("Settings", theme) }
        item { Stepper("Wake", Schedule.clockText(schedule.wakeMinute), theme) { move(Schedule.End.WAKE, it) } }
        item { Stepper("Bedtime", Schedule.clockText(schedule.bedMinute), theme) { move(Schedule.End.BED, it) } }
        item {
            val minutes = settings.windDownMinutes
            Stepper("Wind down", if (minutes == 0) "Off" else durationText(minutes), theme) {
                val to = (minutes + it * Schedule.BLOCK_MINUTES).coerceIn(0, LONGEST_WIND_DOWN)
                model.settings = settings.copy(windDownMinutes = to)
            }
        }
        item { Heading("Notifications", theme) }
        item {
            Toggle("Wind down", settings.notifiesWindDown, theme) {
                if (it) askToNotify()
                model.settings = settings.copy(notifiesWindDown = it)
            }
        }
        item {
            Toggle("Bedtime", settings.notifiesBedtime, theme) {
                if (it) askToNotify()
                model.settings = settings.copy(notifiesBedtime = it)
            }
        }
    }
}

private const val LONGEST_WIND_DOWN = 180

@Composable
private fun Toggle(name: String, isOn: Boolean, theme: MoodTheme, set: (Boolean) -> Unit) =
    RowButton(name, theme, value = if (isOn) "On" else "Off", isPicked = isOn) { set(!isOn) }

/** A time between buttons that move it 5 minutes. */
@Composable
private fun Stepper(name: String, value: String, theme: MoodTheme, move: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        RoundButton(Icons.Rounded.Remove, "$name 5 minutes less", theme) { move(-1) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(name, color = theme.secondaryText, fontSize = 12.sp)
            Text(value, color = theme.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        RoundButton(Icons.Rounded.Add, "$name 5 minutes more", theme) { move(1) }
    }
}
