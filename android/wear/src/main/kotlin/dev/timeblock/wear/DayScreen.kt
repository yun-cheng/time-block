package dev.timeblock.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import dev.timeblock.core.DayID
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Track
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.BlockChange
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.hexColor
import dev.timeblock.shared.moodBackground
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.sin
import kotlinx.coroutines.delay

/** The screens over the day. */
private enum class Screen { TIMERS, CALENDAR, SETTINGS }

/**
 * The day on a watch. The first screenful is the day at a glance: the clock, the counter, the whole grid and what's on
 * now. Scrolling down gives the totals, then undo and redo, timers, the view, other days and settings. A watch is
 * always dark. Dimmed on the wrist, there's just the time and the counter.
 */
@Composable
fun DayScreen(model: DayModel, isAmbient: Boolean = false) {
    CompositionLocalProvider(LocalIsAmbient provides isAmbient) {
        val snapshot = model.snapshot
        val theme = MoodTheme(snapshot.mood, isDark = true)
        Day(model, snapshot, theme)
        if (isAmbient) {
            // In a window over any page open, which stays as it was for when the wrist comes up again.
            Dialog(
                onDismissRequest = {},
                DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) { AmbientDay(model.todaySnapshot) }
        }
    }
}

@Composable
private fun Day(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    var screen by remember { mutableStateOf<Screen?>(null) }
    val time = horrorClock(snapshot.mood, isCovered = screen != null || model.selection != null)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .moodBackground(theme, time),
    ) {
        val screenHeight = maxHeight
        val margin = maxWidth * 0.1f
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .requestFocusOnHierarchyActive()
                .rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), focus)
                .verticalScroll(scroll),
        ) {
            Glance(
                model, snapshot, theme, time,
                Modifier
                    .fillMaxWidth()
                    .height(screenHeight)) { screen = Screen.CALENDAR }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .padding(horizontal = margin)
                    .padding(bottom = screenHeight * 0.22f),
            ) {
                MoodCopy.line(snapshot.mood)?.let {
                    Text(
                        it, color = theme.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                }
                Totals(snapshot, theme)
                // What was selected comes back with it, which here would open over the day.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 2.dp)) {
                    RoundButton(
                        Icons.AutoMirrored.Rounded.Undo, "Undo", theme, size = 48.dp, isEnabled = model.canUndo) {
                        model.undo()
                        model.select(null)
                    }
                    RoundButton(
                        Icons.AutoMirrored.Rounded.Redo, "Redo", theme, size = 48.dp, isEnabled = model.canRedo) {
                        model.redo()
                        model.select(null)
                    }
                }
                RowButton(
                    if (model.timers.isEmpty()) "Start Timer" else "Timers", theme, Icons.Rounded.Timer,
                    value = model.timers.size.takeIf { it > 0 }?.toString(),
                ) { screen = Screen.TIMERS }
                for (track in Track.entries) {
                    RowButton(
                        track.title, theme, symbolIcon(track.symbol), isPicked = track == snapshot.track,
                    ) { model.showTrack(track) }
                }
                if (!model.isShowingToday) RowButton("Today", theme, Icons.Rounded.Today) { model.showToday() }
                RowButton("Go to a day", theme, Icons.Rounded.CalendarMonth) { screen = Screen.CALENDAR }
                RowButton("Settings", theme, Icons.Rounded.Settings) { screen = Screen.SETTINGS }
            }
        }
        UndoToast(
            model, theme,
            Modifier
                .align(Alignment.BottomCenter)
                // Up where a round screen is as wide as it.
                .padding(bottom = 26.dp))
    }
    SelectionPage(model, snapshot, theme)
    Page(screen == Screen.TIMERS, theme, { screen = null }) { TimersPage(model, theme) }
    Page(screen == Screen.SETTINGS, theme, { screen = null }) { SettingsPage(model, theme) }
    Page(screen == Screen.CALENDAR, theme, { screen = null }) {
        DayPicker(DayID.date(model.shownDay) ?: LocalDate.now(), theme) {
            screen = null
            model.show(DayID.string(it))
        }
    }
}

/** Offers to take back the last change to the blocks, or put back the one just undone, for a few seconds after it. */
@Composable
private fun UndoToast(model: DayModel, theme: MoodTheme, modifier: Modifier) {
    val change = model.lastChange
    // What's changed already when the screen opens isn't news, and with blocks selected their own page covers it.
    var seen by remember { mutableStateOf(change) }
    val isSelecting = model.selection != null
    LaunchedEffect(change, isSelecting) {
        if (change === seen || isSelecting) return@LaunchedEffect
        delay(5_000)
        seen = change
    }
    if (change == null || change === seen || isSelecting) return
    val isRedo = change.kind == BlockChange.Kind.UNDONE
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(theme.backgroundTop)
            .border(1.dp, theme.text.copy(alpha = 0.25f), CircleShape)
            .clickable(role = Role.Button) {
                if (isRedo) model.redo() else model.undo()
                model.select(null)
            }
            .semantics { liveRegion = LiveRegionMode.Polite }
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp),
    ) {
        Icon(
            if (isRedo) Icons.AutoMirrored.Rounded.Redo else Icons.AutoMirrored.Rounded.Undo, null, tint = theme.text,
            modifier = Modifier.size(16.dp))
        Text(
            "${if (isRedo) "Redo" else "Undo"} ${change.name}", color = theme.text, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Today on a dimmed watch: thin and gray on black, a little elsewhere each minute, so nothing burns in. */
@Composable
private fun AmbientDay(snapshot: DaySnapshot) {
    val status = snapshot.status
    val drift = (status.nowMinute % 5 - 2) * 3
    val gray = Color.White.copy(alpha = 0.6f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .offset(x = drift.dp, y = (-drift).dp),
    ) {
        Text(Schedule.clockText(status.nowMinute), color = gray, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
        Text(counterText(snapshot), color = gray, fontSize = 48.sp, fontWeight = FontWeight.Light)
        Text(MoodCopy.caption(snapshot.mood), color = gray, fontSize = 13.sp)
        Text(nowText(snapshot), color = gray, fontSize = 13.sp)
    }
}

/** The first screenful, with the days before and after at the sides, where a round screen is widest. The date opens a
 *  calendar. */
@Composable
private fun Glance(
    model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, time: State<Double>, modifier: Modifier,
    openCalendar: () -> Unit,
) {
    val date = DayID.date(model.shownDay) ?: LocalDate.now()
    val isThisYear = model.shownDay.take(4) == model.today.take(4)
    BoxWithConstraints(modifier) {
        val unit = maxHeight / 100
        val gridWidth = maxWidth * 0.62f
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = unit * 5),
        ) {
            Text(
                date.format(DateTimeFormatter.ofPattern(if (isThisYear) "EEE, MMM d" else "MMM d, yyyy")) +
                    if (model.isShowingToday) " ${Schedule.clockText(snapshot.status.nowMinute)}" else "",
                color = theme.secondaryText, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace, maxLines = 1,
                modifier = Modifier
                    .clickable(onClickLabel = "Go to a day", role = Role.Button, onClick = openCalendar)
                    // Low enough for a round screen to be as wide as it.
                    .padding(start = 12.dp, top = unit * 7.5f, end = 12.dp))
            Counter(model, snapshot, theme, time)
            BlockGrid(
                snapshot, theme, model.selection, model::select,
                Modifier
                    .weight(1f)
                    .width(gridWidth)
                    .padding(vertical = 2.dp)
                    .semantics { contentDescription = "Blocks. ${counterDescription(snapshot)}" },
                time)
            NowChip(snapshot, theme)
        }
        RoundButton(
            Icons.Rounded.ChevronLeft, "Previous day", theme,
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = 2.dp),
            size = 36.dp, fill = 0f) { model.showDay(-1) }
        RoundButton(
            Icons.Rounded.ChevronRight, "Next day", theme,
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = (-2).dp),
            size = 36.dp, fill = 0f) { model.showDay(1) }
    }
}

/** Today's blocks left out of the usable total, or the share of another day logged. Late in the night it splits into a
 *  glitch, which flutters with [time]. */
@Composable
private fun Counter(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, time: State<Double>) {
    val status = snapshot.status
    val horror = snapshot.mood >= Mood.UNEASY
    val font = if (horror) FontFamily.Monospace else FontFamily.Default
    val awake = status.schedule.awakeBlocks
    val (value, rest) = if (model.isShowingToday) {
        counterText(snapshot) to "/$awake"
    } else {
        val logged = snapshot.cells.take(awake).count { it.categoryID != null }
        "${if (awake > 0) logged * 100 / awake else 0}%" to if (status.isAhead) " planned" else " logged"
    }
    val style = TextStyle(
        fontSize = 26.sp, lineHeight = 28.sp, fontWeight = if (horror) FontWeight.Black else FontWeight.Bold,
        fontFamily = font)
    // Moved as it's drawn, so a frame lays nothing out again.
    val split = { sideways: Float ->
        Modifier.graphicsLayer {
            val now = time.value
            val flutter = if (now > 0) 0.6 + 0.4 * sin(now * 23) else 1.0
            val by = (style.fontSize.toPx() * (if (snapshot.mood == Mood.NIGHTMARE) 0.05 else 0.03) * flutter).toFloat()
            translationX = by * sideways
            translationY = -by * 0.3f * sideways
        }
    }
    Row {
        Box(Modifier.alignByBaseline()) {
            if (snapshot.mood >= Mood.DREAD) {
                Text(value, split(-1f).clearAndSetSemantics {}, color = hexColor(0xFF0033, 0.75f), style = style)
                Text(value, split(1f).clearAndSetSemantics {}, color = hexColor(0x00E5FF, 0.45f), style = style)
            }
            Text(value, color = if (snapshot.mood == Mood.CALM) theme.text else theme.accent, style = style)
        }
        Text(
            rest, color = theme.secondaryText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = font,
            modifier = Modifier.alignByBaseline())
    }
}

/** What the block in progress holds, or that it's unlogged, or that it's time to sleep. */
@Composable
private fun NowChip(snapshot: DaySnapshot, theme: MoodTheme) {
    if (snapshot.status.isOver || snapshot.status.isAhead) return Spacer(Modifier.height(16.dp))
    val category = snapshot.currentCategory
    val (name, symbol, color) = when {
        snapshot.currentCell?.isOvertime == true -> Triple("Go to sleep", "moon.zzz.fill", theme.accent)
        category != null -> Triple(category.name, category.symbol, theme.color(category))
        else -> Triple("Unlogged", "questionmark.square.dashed", theme.secondaryText)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.height(16.dp),
    ) {
        Icon(symbolIcon(symbol), null, tint = color, modifier = Modifier.size(13.dp))
        Text(
            name, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** The day so far: how much is used and logged, one bar split by what it went on, and the time each took. */
@Composable
private fun Totals(snapshot: DaySnapshot, theme: MoodTheme) {
    val status = snapshot.status
    val stats = listOfNotNull(
        if (status.isOver || status.isAhead) null else "${status.blocksUsed} used",
        if (status.isAhead) null else "${snapshot.loggedCount} logged",
        snapshot.longestSit?.let { "${blocksDurationText(it)} longest sit" })
    if (!status.isOver && !status.isAhead) {
        Text(
            MoodCopy.caption(snapshot.mood), color = theme.secondaryText, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold)
    }
    if (stats.isNotEmpty()) {
        Text(stats.joinToString(" · "), color = theme.secondaryText, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
    val segments = snapshot.legendTotals.map { it.blocks to theme.grade(it.color).toColor() } +
        listOf(snapshot.unloggedCount to theme.unloggedBlock, snapshot.pastOvertimeCount to theme.overtimeBlock)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        for ((blocks, color) in segments.filter { it.first > 0 }) {
            Box(
                Modifier
                    .weight(blocks.toFloat())
                    .height(8.dp)
                    .background(color, RoundedCornerShape(3.dp)))
        }
    }
    for (total in snapshot.legendTotals.take(4)) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .background(theme.grade(total.color).toColor(), RoundedCornerShape(2.dp)))
            Text(
                total.name, color = theme.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.weight(1f))
            Text(blocksDurationText(total.blocks), color = theme.secondaryText, fontSize = 13.sp)
        }
    }
}
