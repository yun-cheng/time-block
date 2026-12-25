package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DayID
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.Track
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The day, as the Swift app's `DayView` lays it out on a phone: the day picker and the clock, the counter beside the
 * view switch and stats, the grid, then what's logged now and the day's story. A selection on the grid gets a label
 * whose button opens the activities in a sheet.
 */
@Composable
fun DayScreen(model: DayModel, isDark: Boolean) {
    val snapshot = model.snapshot
    val theme = MoodTheme(snapshot.mood, isDark)
    val status = snapshot.status
    val selection = model.selection
    var showsActivities by remember { mutableStateOf(false) }
    LaunchedEffect(selection) { if (selection == null) showsActivities = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom)))
            // A tap anywhere off the blocks drops the selection.
            .clickable(remember { MutableInteractionSource() }, indication = null) { model.select(null) },
    ) {
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                TopLine(model, snapshot, theme)
                Header(model, snapshot, theme)
            }
            MoodCopy.line(snapshot.mood)?.let {
                Text(it, color = theme.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            BlockGrid(
                snapshot, theme, selection, model.selectedLayer,
                onSelect = { range, layer -> model.select(range, layer) },
                onDeselect = { model.select(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                label = { range, isDragging ->
                    SelectionLabel(
                        snapshot, theme, range, if (isDragging) null else model.selectedLayer,
                        onOpen = if (isDragging) null else ({ showsActivities = true }))
                },
            )
            if (!status.isOver && !status.isAhead) NowChip(snapshot, theme)
            StoryBar(snapshot, theme)
            Legend(snapshot, theme, limit = 4)
        }
        if (showsActivities && selection != null) {
            ActivitiesSheet(model, snapshot, theme, selection, onDismiss = { showsActivities = false })
        }
    }
}

/** The day picker, with the clock beside it on today, and undo and redo at the far end. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopLine(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    var showsCalendar by remember { mutableStateOf(false) }
    val date = DayID.date(model.shownDay) ?: LocalDate.now()
    val isThisYear = model.shownDay.take(4) == model.today.take(4)
    Row(verticalAlignment = Alignment.CenterVertically) {
        DayButton(Icons.Rounded.ChevronLeft, "Previous day", theme) { model.showDay(-1) }
        Text(
            date.format(DateTimeFormatter.ofPattern(if (isThisYear) "EEE, MMM d" else "EEE, MMM d, yyyy")),
            color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { showsCalendar = true }
                .padding(horizontal = 4.dp, vertical = 3.dp))
        DayButton(Icons.Rounded.ChevronRight, "Next day", theme) { model.showDay(1) }
        if (model.isShowingToday) {
            Text(
                Schedule.clockText(snapshot.status.nowMinute),
                color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace, modifier = Modifier.padding(start = 6.dp))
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
        Spacer(Modifier.weight(1f))
        DayButton(Icons.AutoMirrored.Rounded.Undo, "Undo", theme, isEnabled = model.canUndo) { model.undo() }
        DayButton(Icons.AutoMirrored.Rounded.Redo, "Redo", theme, isEnabled = model.canRedo) { model.redo() }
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

/** An icon drawn in the day's own colors rather than as a system button: its secondary text, dimmed when it's off. */
@Composable
private fun DayButton(
    icon: ImageVector, description: String, theme: MoodTheme, isEnabled: Boolean = true, onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = isEnabled, onClick = onClick)
            .alpha(if (isEnabled) 1f else 0.4f),
    ) {
        Icon(icon, description, tint = theme.secondaryText, modifier = Modifier.size(20.dp))
    }
}

/** Today's counter, or another day's share logged, beside the view switch and the day's stats. */
@Composable
private fun Header(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    val status = snapshot.status
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            if (model.isShowingToday) {
                Counter(status.blocksLeft, status.schedule.awakeBlocks, snapshot.mood, theme)
                Caption(MoodCopy.caption(snapshot.mood), theme)
            } else {
                val awake = status.schedule.awakeBlocks
                val logged = snapshot.cells.take(awake).count { it.categoryID != null }
                Text(
                    "${if (awake > 0) logged * 100 / awake else 0}%",
                    color = theme.text, fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.Bold)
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

/** The big "blocks left" number, with the day's usable total beside it. Past bedtime it turns red and monospaced. */
@Composable
private fun Counter(value: Int, total: Int, mood: Mood, theme: MoodTheme) {
    val horror = mood >= Mood.UNEASY
    val size = 64.sp
    Row {
        Text(
            if (value < 0) "−${-value}" else "$value",
            color = if (mood == Mood.CALM) theme.text else theme.accent,
            fontSize = size, lineHeight = size,
            fontWeight = if (horror) FontWeight.Black else FontWeight.Bold,
            fontFamily = if (horror) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.alignByBaseline())
        Text(
            "/$total",
            color = theme.secondaryText, fontSize = size * 0.36f, fontWeight = FontWeight.SemiBold,
            fontFamily = if (horror) FontFamily.Monospace else FontFamily.Default,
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
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    .clickable { show(option) }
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

/** What the block in progress holds, or that it's unlogged, or that it's time to sleep. */
@Composable
private fun NowChip(snapshot: DaySnapshot, theme: MoodTheme) {
    val category = snapshot.currentCategory
    when {
        snapshot.currentCell?.isOvertime == true -> IconLabel("Go to sleep", symbolIcon("moon.zzz.fill"), theme.accent)
        category != null -> IconLabel(category.name, symbolIcon(category.symbol), theme.color(category))
        else -> IconLabel("Unlogged", symbolIcon("questionmark.square.dashed"), theme.secondaryText)
    }
}

/** A symbol before a name, as SwiftUI's `Label`. */
@Composable
fun IconLabel(text: String, icon: ImageVector, color: Color, fontSize: TextUnit = 13.sp) {
    val iconSize = with(LocalDensity.current) { (fontSize * 1.25f).toDp() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(iconSize))
        Text(text, color = color, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The day so far as one bar split like the legend, then unlogged time, then time taken from sleep. */
@Composable
private fun StoryBar(snapshot: DaySnapshot, theme: MoodTheme) {
    val segments = snapshot.legendTotals.map { it.blocks to theme.grade(it.color).toColor() } +
        listOf(snapshot.unloggedCount to theme.unloggedBlock, snapshot.pastOvertimeCount to theme.overtimeBlock)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        for ((blocks, color) in segments.filter { it.first > 0 }) {
            Box(
                Modifier
                    .weight(blocks.toFloat())
                    .height(10.dp)
                    .background(color, RoundedCornerShape(3.dp)))
        }
    }
}

/** Where the day went: "Work 5h 10m" in Activity, "Sitting 6h" in Body. */
@Composable
private fun Legend(snapshot: DaySnapshot, theme: MoodTheme, limit: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (total in snapshot.legendTotals.take(limit)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(theme.grade(total.color).toColor(), RoundedCornerShape(2.dp)))
                Text(total.name, color = theme.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(blocksDurationText(total.blocks), color = theme.secondaryText, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/**
 * What blocks [range] hold and when, floating over the grid as the Swift app's `BlockInfo`: "10:00–11:30 Work 1h 30m".
 * Over the selection it ends in a button for the activities, a + for empty blocks and a pencil for logged ones; the
 * whole label opens them too.
 */
@Composable
private fun SelectionLabel(
    snapshot: DaySnapshot, theme: MoodTheme, range: Span, layer: String?, onOpen: (() -> Unit)?,
) {
    val schedule = snapshot.status.schedule
    val cells = range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it] }
    // Named when every block holds the same thing; about one activity, the blocks as they'd be holding just that.
    val shared: BlockCell? = if (layer != null) {
        cells.firstOrNull()?.let { first -> first.holding(listOf(first.layer(layer) ?: BlockCell.Layer(layer))) }
    } else {
        cells.firstOrNull()?.takeIf { first -> cells.all { it.categoryIDs == first.categoryIDs } }
    }
    val notes = cells.map { cell -> if (layer != null) cell.layer(layer)?.note else cell.note }.toSet()
    val start = Schedule.clockText(schedule.clockMinute(range.lowerBound))
    val isLogged = snapshot.isLogged(range)
    val shape = RoundedCornerShape(6.dp)
    val size = 12.sp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .shadow(4.dp, shape)
            .background(theme.backgroundTop, shape)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(start = 8.dp, end = if (onOpen != null) 4.dp else 8.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Text(
            if (range.count == 1) start else "$start–${Schedule.clockText(schedule.clockMinute(range.upperBound))}",
            color = theme.text, fontSize = size, fontWeight = FontWeight.SemiBold)
        if (shared != null) CellContent(snapshot, theme, shared, size)
        if (range.count > 1) {
            Text(blocksDurationText(range.count), color = theme.secondaryText, fontSize = size, fontWeight = FontWeight.SemiBold)
        }
        val note = notes.singleOrNull()
        if (shared != null && note != null) {
            Text(
                if (note.length > 40) note.take(39) + "…" else note,
                color = theme.text, fontSize = size, fontStyle = FontStyle.Italic, maxLines = 1)
        }
        if (onOpen != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .shadow(2.dp, CircleShape)
                    .background(theme.text, CircleShape),
            ) {
                Icon(
                    if (isLogged) Icons.Rounded.EditNote else Icons.Rounded.Add,
                    if (isLogged) "Edit the selected blocks" else "Log the selected blocks",
                    tint = theme.backgroundBottom, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** What a block holds: its activities, bottom first, or else what kind of empty it is. */
@Composable
private fun CellContent(snapshot: DaySnapshot, theme: MoodTheme, cell: BlockCell, size: TextUnit) {
    val categories = cell.categoryIDs.mapNotNull { snapshot.categories[it] }
    when {
        categories.isNotEmpty() -> categories.forEachIndexed { position, category ->
            if (position > 0) Text("+", color = theme.secondaryText, fontSize = size)
            val isPlanned = cell.phase == BlockCell.Phase.FUTURE && position == categories.lastIndex
            IconLabel(
                if (isPlanned) "${category.name} (planned)" else category.name, symbolIcon(category.symbol),
                theme.color(category), size)
        }
        cell.isOvertime -> Text("Past bedtime", color = theme.accent, fontSize = size, fontWeight = FontWeight.SemiBold)
        else -> Text(
            when {
                cell.phase != BlockCell.Phase.FUTURE -> "Unlogged"
                cell.isWindDown -> "Wind down"
                else -> "Nothing planned"
            },
            color = theme.secondaryText, fontSize = size, fontWeight = FontWeight.SemiBold)
    }
}
