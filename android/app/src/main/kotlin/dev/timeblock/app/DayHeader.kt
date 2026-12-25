package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.DayID
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Track
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.hexColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.sin

/** The day picker, with the clock beside it on today, and undo, redo and the settings at the far end, or under it
 *  where there's no room. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopLine(
    model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, showsSettings: Boolean, toggleSettings: () -> Unit,
) {
    var showsCalendar by rememberSaveable { mutableStateOf(false) }
    val date = DayID.date(model.shownDay) ?: LocalDate.now()
    val isThisYear = model.shownDay.take(4) == model.today.take(4)
    val format = DateTimeFormatter.ofPattern(if (isThisYear) "EEE, MMM d" else "EEE, MMM d, yyyy")
    val style = TextStyle(
        color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // The buttons' own room goes out in the margins, so the icons line up with what's under them.
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.offset(x = (-8).dp)) {
            DayButton(Icons.Rounded.ChevronLeft, "Previous day", theme) { model.showDay(-1) }
            Box(
                Modifier
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Go to a day") { showsCalendar = true }
                    .padding(horizontal = 2.dp, vertical = 3.dp),
            ) {
                // As wide as the month's longest date, so the arrows stay put going from day to day.
                Text(date.withDayOfMonth(28).format(format), Modifier.alpha(0f).clearAndSetSemantics {}, style = style)
                Text(date.format(format), style = style)
            }
            DayButton(Icons.Rounded.ChevronRight, "Next day", theme) { model.showDay(1) }
            if (model.isShowingToday) {
                Text(Schedule.clockText(snapshot.status.nowMinute), Modifier.padding(start = 4.dp), style = style)
            } else {
                Text(
                    "Today",
                    color = theme.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .clip(CircleShape)
                        .background(theme.text.copy(alpha = 0.14f))
                        .clickable { model.showToday() }
                        .padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
        Row(Modifier.offset(x = 7.dp)) {
            DayButton(Icons.AutoMirrored.Rounded.Undo, "Undo", theme, isEnabled = model.canUndo) { model.undo() }
            DayButton(Icons.AutoMirrored.Rounded.Redo, "Redo", theme, isEnabled = model.canRedo) { model.redo() }
            DayButton(
                Icons.Rounded.Settings, if (showsSettings) "Hide settings" else "Show settings", theme,
                isOn = showsSettings, onClick = toggleSettings)
        }
    }
    if (showsCalendar) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showsCalendar = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        model.show(DayID.string(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                    }
                    showsCalendar = false
                }) { Text("Go") }
            },
            dismissButton = { TextButton({ showsCalendar = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/** An icon drawn in the day's own colors rather than as a system button: its secondary text, dimmed when it's
 *  disabled and filled when it's on. */
@Composable
private fun DayButton(
    icon: ImageVector, description: String, theme: MoodTheme, isEnabled: Boolean = true, isOn: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(theme.text.copy(alpha = if (isOn) 0.14f else 0f))
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
            .alpha(if (isEnabled) 1f else 0.4f),
    ) {
        Icon(icon, description, tint = if (isOn) theme.text else theme.secondaryText, modifier = Modifier.size(20.dp))
    }
}

/** Today's counter, or another day's share logged, beside the view switch and the day's stats. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Header(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, time: State<Double>) {
    val status = snapshot.status
    FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        // Said as one: "78 /192 blocks left".
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            if (model.isShowingToday) {
                Counter(status.blocksLeft, status.schedule.awakeBlocks, theme, time)
                Caption(MoodCopy.caption(snapshot.mood), theme)
            } else {
                val awake = status.schedule.awakeBlocks
                val logged = snapshot.cells.take(awake).count { it.categoryID != null }
                Text(
                    "${if (awake > 0) logged * 100 / awake else 0}%",
                    color = theme.text, fontSize = counterSize(), lineHeight = counterSize(), fontWeight = FontWeight.Bold)
                Caption(if (status.isAhead) "planned" else "logged", theme)
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            TrackSwitch(snapshot.track, theme, model::showTrack)
            Spacer(Modifier.height(3.dp))
            Stat("${status.schedule.awakeBlocks}", "usable", theme)
            if (!status.isOver && !status.isAhead) Stat("${status.blocksUsed}", "used", theme)
            if (!status.isAhead) Stat("${snapshot.loggedCount}", "logged", theme)
            snapshot.longestSit?.let { Stat(blocksDurationText(it), "longest sit", theme) }
            if (status.overtimeBlocks > 0) Stat("${status.overtimeBlocks}", "over", theme, theme.accent)
        }
    }
}

/** How big the counter is. It's big already, so it grows only a little with the system's text size. */
@Composable
private fun counterSize(): TextUnit = with(LocalDensity.current) { (64.dp * fontScale.coerceIn(0.85f, 1.25f)).toSp() }

/** The big "blocks left" number, with the day's usable total beside it. Past bedtime it turns red and monospaced, then
 *  splits into a glitch that flutters with [time]. */
@Composable
private fun Counter(value: Int, total: Int, theme: MoodTheme, time: State<Double>) {
    val mood = theme.mood
    val isHorror = mood >= Mood.UNEASY
    val isNightmare = mood == Mood.NIGHTMARE
    val size = counterSize()
    val label = if (value < 0) "−${-value}" else "$value"
    val style = TextStyle(
        fontSize = size, lineHeight = size, fontWeight = if (isHorror) FontWeight.Black else FontWeight.Bold,
        fontFamily = if (isHorror) FontFamily.Monospace else FontFamily.Default)
    // Moved as it's drawn, so a frame lays nothing out again.
    val shaken = { sideways: Float ->
        Modifier.graphicsLayer {
            val now = time.value
            val flutter = if (now > 0) 0.6 + 0.4 * sin(now * 23) else 1.0
            val split = size.toPx() * (if (isNightmare) 0.05 else 0.03) * flutter * sideways
            val shake = if (now > 0 && isNightmare) sin(now * 53) * size.toPx() * 0.02 else 0.0
            translationX = (split + shake).toFloat()
            translationY = (-split * 0.3).toFloat()
        }
    }
    Row {
        Box(Modifier.alignByBaseline()) {
            if (mood >= Mood.DREAD) {
                Text(label, shaken(-1f).clearAndSetSemantics {}, color = hexColor(0xFF0033, 0.75f), style = style)
                Text(label, shaken(1f).clearAndSetSemantics {}, color = hexColor(0x00E5FF, 0.45f), style = style)
            }
            Text(label, shaken(0f), color = if (mood == Mood.CALM) theme.text else theme.accent, style = style)
        }
        Text(
            "/$total",
            color = theme.secondaryText, fontSize = size * 0.36f, fontWeight = FontWeight.SemiBold,
            fontFamily = if (isHorror) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier
                .alignByBaseline()
                .padding(start = 3.dp))
    }
}

@Composable
private fun Caption(text: String, theme: MoodTheme) {
    Text(text, color = theme.secondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Stat(value: String, label: String, theme: MoodTheme, color: Color = theme.text) {
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alignByBaseline())
        Text(label, color = theme.secondaryText, fontSize = 12.sp, modifier = Modifier.alignByBaseline())
    }
}

/** Switches between views of the day: the one shown named beside its symbol, the others just their symbols. */
@Composable
private fun TrackSwitch(track: Track, theme: MoodTheme, show: (Track) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (option in Track.entries) {
            val isOn = option == track
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(theme.text.copy(alpha = if (isOn) 0.14f else 0f))
                    .selectable(isOn, role = Role.Tab) { show(option) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                val color = if (isOn) theme.text else theme.secondaryText
                Icon(
                    if (option == Track.ACTIVITY) Icons.Rounded.Apps else Icons.AutoMirrored.Rounded.DirectionsWalk,
                    option.title, tint = color, modifier = Modifier.size(16.dp))
                if (isOn) Text(option.title, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
