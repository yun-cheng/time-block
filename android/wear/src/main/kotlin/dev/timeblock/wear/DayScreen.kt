package dev.timeblock.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Today
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The screens over the day. */
private enum class Screen { TIMERS, SETTINGS }

/**
 * The day on a watch. The first screenful is the day at a glance: the clock, the counter, the whole grid and what's on
 * now. Scrolling down gives the totals, then the view, undo, timers and settings. A watch is always dark.
 */
@Composable
fun DayScreen(model: DayModel) {
    val snapshot = model.snapshot
    val theme = MoodTheme(snapshot.mood, isDark = true)
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    var screen by remember { mutableStateOf<Screen?>(null) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .moodBackground(theme),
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
                model, snapshot, theme,
                Modifier
                    .fillMaxWidth()
                    .height(screenHeight))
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
                Spacer(Modifier.height(2.dp))
                for (track in Track.entries) {
                    RowButton(
                        track.title, theme, symbolIcon(track.symbol), isPicked = track == snapshot.track,
                    ) { model.showTrack(track) }
                }
                if (!model.isShowingToday) RowButton("Today", theme, Icons.Rounded.Today) { model.showToday() }
                RowButton("Undo", theme, Icons.AutoMirrored.Rounded.Undo, isEnabled = model.canUndo) {
                    model.undo()
                    // It brings back what was selected too, which here would open over the day.
                    model.select(null)
                }
                RowButton(
                    "Timers", theme, Icons.Rounded.Timer,
                    value = model.timers.size.takeIf { it > 0 }?.toString(),
                ) { screen = Screen.TIMERS }
                RowButton("Settings", theme, Icons.Rounded.Settings) { screen = Screen.SETTINGS }
            }
        }
    }
    SelectionPage(model, snapshot, theme)
    Page(screen == Screen.TIMERS, theme, { screen = null }) { TimersPage(model, theme) }
    Page(screen == Screen.SETTINGS, theme, { screen = null }) { SettingsPage(model, theme) }
}

/** The first screenful, with the days before and after at the sides, where a round screen is widest. */
@Composable
private fun Glance(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, modifier: Modifier) {
    val date = DayID.date(model.shownDay) ?: LocalDate.now()
    BoxWithConstraints(modifier) {
        val unit = maxHeight / 100
        val gridWidth = maxWidth * 0.62f
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = unit * 5),
        ) {
            Text(
                date.format(DateTimeFormatter.ofPattern("EEE, MMM d")) +
                    if (model.isShowingToday) "  ${Schedule.clockText(snapshot.status.nowMinute)}" else "",
                color = theme.secondaryText, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace, maxLines = 1)
            Counter(model, snapshot, theme)
            BlockGrid(
                snapshot, theme, model.selection, model::select,
                Modifier
                    .weight(1f)
                    .width(gridWidth)
                    .padding(vertical = 2.dp))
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

/** Today's blocks left out of the usable total, or the share of another day logged. */
@Composable
private fun Counter(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    val status = snapshot.status
    val horror = snapshot.mood >= Mood.UNEASY
    val font = if (horror) FontFamily.Monospace else FontFamily.Default
    val awake = status.schedule.awakeBlocks
    val (value, rest) = if (model.isShowingToday) {
        (if (status.blocksLeft < 0) "−${-status.blocksLeft}" else "${status.blocksLeft}") to "/$awake"
    } else {
        val logged = snapshot.cells.take(awake).count { it.categoryID != null }
        "${if (awake > 0) logged * 100 / awake else 0}%" to if (status.isAhead) " planned" else " logged"
    }
    Row {
        Text(
            value, color = if (snapshot.mood == Mood.CALM) theme.text else theme.accent, fontSize = 26.sp,
            lineHeight = 28.sp, fontWeight = if (horror) FontWeight.Black else FontWeight.Bold, fontFamily = font,
            modifier = Modifier.alignByBaseline())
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
