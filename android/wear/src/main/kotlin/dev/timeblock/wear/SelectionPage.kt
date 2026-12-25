package dev.timeblock.wear

import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool
import dev.timeblock.shared.symbolIcon
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.coroutines.delay

/** What the crown and the buttons move: an end of the selected blocks, or all of them. */
private enum class Handle { START, WHOLE, END }

/**
 * The blocks selected: when they are and what they hold, with buttons to undo, to log, and for the rest. Turning the
 * crown, or the buttons beside the length, moves the end picked, or with the length picked, the blocks as they are.
 * Moving an end resizes a whole run of an activity; on a gap, or a part of a run, it only changes what's selected.
 */
@Composable
fun SelectionPage(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    val range = model.selection
    val layer = model.selectedLayer
    var draft by remember(range) { mutableStateOf(range) }
    var handle by remember { mutableStateOf(Handle.END) }
    var isPicking by remember { mutableStateOf(false) }
    var showsMore by remember { mutableStateOf(false) }

    /** Takes the blocks as they've been moved, all in one change to undo. */
    fun settle() {
        val to = draft ?: return
        if (range == null || to == range) return
        when {
            handle == Handle.WHOLE && snapshot.isLogged(range) -> model.move(to.lowerBound - range.lowerBound)
            handle != Handle.WHOLE && isRun(snapshot, range, layer) -> model.resize(to)
            else -> model.select(to, layer)
        }
    }

    fun move(by: Int) {
        val now = draft ?: return
        val end = maxOf(now.upperBound, snapshot.cells.size)
        draft = when (handle) {
            Handle.START -> Span((now.lowerBound + by).coerceIn(0, now.upperBound - 1), now.upperBound)
            Handle.WHOLE -> now.shifted(by.coerceIn(-now.lowerBound, end - now.upperBound))
            Handle.END -> Span(now.lowerBound, (now.upperBound + by).coerceIn(now.lowerBound + 1, end))
        }
    }

    fun take(new: Handle) {
        settle()
        handle = new
    }

    LaunchedEffect(draft) {
        delay(700)
        settle()
    }

    Page(range != null, theme, {
        settle()
        handle = Handle.END
        model.tool = Tool.NORMAL
        model.select(null)
    }) {
        val shown = draft ?: return@Page
        val focus = remember { FocusRequester() }
        var turned by remember { mutableFloatStateOf(0f) }
        // A click of a bezel, or as much of a turn of a smooth crown, is a block.
        val context = LocalContext.current
        val step = remember(context) { ViewConfiguration.get(context).scaledVerticalScrollFactor }
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(isPicking, showsMore) { if (!isPicking && !showsMore) focus.requestFocus() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .onRotaryScrollEvent {
                    turned += it.verticalScrollPixels
                    if (abs(turned) >= step) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        move((turned / step).toInt())
                        turned %= step
                    }
                    true
                }
                .focusRequester(focus)
                .focusable()
                .padding(horizontal = 14.dp),
        ) {
            val note = notes(snapshot, range ?: shown, layer).singleOrNull()
            Text(
                held(snapshot, range ?: shown, layer), color = theme.text, fontSize = 14.sp, lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold, maxLines = if (note == null) 2 else 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp))
            if (note != null) {
                Text(
                    note, color = theme.secondaryText, fontSize = 12.sp, lineHeight = 13.sp,
                    fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val clock = { block: Int -> Schedule.clockText(snapshot.status.schedule.clockMinute(block)) }
                HandleText(clock(shown.lowerBound), "Move the start", handle == Handle.START, theme) {
                    take(Handle.START)
                }
                Text("–", color = theme.secondaryText, fontSize = 18.sp)
                HandleText(clock(shown.upperBound), "Move the end", handle == Handle.END, theme) { take(Handle.END) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoundButton(Icons.Rounded.Remove, "5 minutes earlier", theme) { move(-1) }
                HandleText(
                    blocksDurationText(shown.count), "Move the blocks", handle == Handle.WHOLE, theme, 14.sp,
                ) { take(Handle.WHOLE) }
                RoundButton(Icons.Rounded.Add, "5 minutes later", theme) { move(1) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isMoved = shown != range
                RoundButton(
                    Icons.AutoMirrored.Rounded.Undo, "Undo", theme, isEnabled = isMoved || model.canUndo) {
                    // Blocks moved but not taken yet just go back.
                    if (isMoved) draft = range else model.undo()
                }
                RoundButton(Icons.Rounded.Edit, "Log", theme, fill = 0.28f) {
                    settle()
                    isPicking = true
                }
                RoundButton(Icons.Rounded.MoreHoriz, "More", theme) {
                    settle()
                    showsMore = true
                }
            }
        }
        val selected = range ?: shown
        Page(isPicking, theme, { isPicking = false }) {
            ActivityList(
                snapshot, theme, "Log as", model::toggleFavorite, chosen(snapshot, selected, layer), model.tool,
                setTool = { model.tool = it },
                clear = {
                    model.choose(null)
                    isPicking = false
                },
            ) { id ->
                if (model.tool == Tool.ADD) model.toggle(id) else model.choose(id)
                isPicking = false
            }
        }
        Page(showsMore, theme, { showsMore = false }) {
            MorePage(model, snapshot, theme, selected, layer) { showsMore = false }
        }
    }
}

/** What else can be done with the blocks of [range]: pick one activity of several, note something, clear, undo and
 *  redo. */
@Composable
private fun MorePage(
    model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, range: Span, layer: String?, close: () -> Unit,
) {
    val cells = range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it] }
    val stacked = cells.flatMap { it.categoryIDs }.distinct().mapNotNull { snapshot.categories[it] }
    val notes = notes(snapshot, range, layer)
    val write = rememberTextInput("Add a note") { text ->
        // Nothing said keeps the note there was.
        if (text.isNotEmpty()) model.annotate(text)
    }
    val isLogged = cells.any { it.layers.isNotEmpty() }
    val timed = snapshot.sessions(layer?.let(::listOf) ?: stacked.map { it.id }, range)
    PageList {
        item { Heading(held(snapshot, range, layer), theme) }
        if (timed.isNotEmpty()) {
            item { Caption(timed.joinToString { "${time(it.start)}–${time(it.end)}" }, theme) }
        }
        if (isLogged) {
            item {
                RowButton(
                    if (notes.size > 1) "Several notes" else notes.firstOrNull() ?: "Add a note", theme,
                    Icons.AutoMirrored.Rounded.Comment) { write() }
            }
            if (notes.any { it != null }) {
                item {
                    RowButton("Remove Note", theme, Icons.Rounded.Remove) {
                        model.annotate(null)
                        close()
                    }
                }
            }
        }
        if (stacked.size > 1) {
            // One of them picked out is what logging, moving, resizing and notes are about.
            for (category in stacked) {
                item {
                    RowButton(
                        category.name, theme, symbolIcon(category.symbol), theme.color(category),
                        isPicked = category.id == layer,
                    ) {
                        val at = cells.first { it.layer(category.id) != null }.index
                        val target = snapshot.target(at, category.id)
                        model.select(target.range, target.layer)
                        close()
                    }
                }
            }
            if (layer != null) {
                item {
                    RowButton("All activities", theme, Icons.Rounded.Layers) {
                        model.select(range)
                        close()
                    }
                }
            }
        }
        if (isLogged) {
            item {
                RowButton("Clear", theme, symbolIcon("eraser")) {
                    model.choose(null)
                    close()
                }
            }
        }
        item {
            RowButton("Undo", theme, Icons.AutoMirrored.Rounded.Undo, isEnabled = model.canUndo) {
                model.undo()
                close()
            }
        }
        item {
            RowButton("Redo", theme, Icons.AutoMirrored.Rounded.Redo, isEnabled = model.canRedo) {
                model.redo()
                close()
            }
        }
    }
}

/** Whether [range] is a whole run of one activity, whose ends can be moved, rather than some of its blocks. */
private fun isRun(snapshot: DaySnapshot, range: Span, layer: String?): Boolean {
    val category = snapshot.cells.getOrNull(range.lowerBound)?.categoryID ?: return false
    if (snapshot.layerRun(range.lowerBound, layer ?: category) != range) return false
    return layer != null || range.all { snapshot.cells[it].layers.size == 1 }
}

/** The notes on the logged blocks of [range], or on [layer] of them, each once; null for none. */
private fun notes(snapshot: DaySnapshot, range: Span, layer: String?): List<String?> =
    range.clamped(Span(0, snapshot.cells.size)).mapNotNull { index ->
        val cell = snapshot.cells[index]
        if (layer != null) cell.layer(layer) else cell.layers.lastOrNull()
    }.map { it.note }.distinct()

/** The activity picked out, or else what every block of [range] holds. */
private fun chosen(snapshot: DaySnapshot, range: Span, layer: String?): Set<String> {
    if (layer != null) return setOf(layer)
    return range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it].categoryIDs.toSet() }
        .reduceOrNull { shared, ids -> shared intersect ids } ?: emptySet()
}

/** What the blocks of [range] hold, or [layer] alone of it: "Work + Podcast" together, "Work, Lunch" apart. */
private fun held(snapshot: DaySnapshot, range: Span, layer: String?): String {
    val cells = range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it] }
    val first = cells.firstOrNull() ?: return "Unlogged"
    val ids = if (layer != null) listOf(layer) else cells.flatMap { it.categoryIDs }.distinct()
    val isShared = cells.all { it.categoryIDs == first.categoryIDs }
    val names = ids.mapNotNull { snapshot.categories[it]?.name }.joinToString(if (isShared) " + " else ", ")
    return when {
        names.isNotEmpty() -> if (first.phase == BlockCell.Phase.FUTURE) "$names (planned)" else names
        first.isOvertime -> "Past bedtime"
        first.phase != BlockCell.Phase.FUTURE -> "Unlogged"
        first.isWindDown -> "Wind down"
        else -> "Nothing planned"
    }
}

/** A timer's exact time, "10:03". */
private fun time(at: Instant): String =
    at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

/** One end's time, or the length between them, filled in when it's what moves. */
@Composable
private fun HandleText(
    text: String, label: String, isPicked: Boolean, theme: MoodTheme, size: TextUnit = 22.sp, pick: () -> Unit,
) {
    Text(
        text, color = if (isPicked) theme.text else theme.secondaryText, fontSize = size, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(CircleShape)
            .background(theme.text.copy(alpha = if (isPicked) 0.16f else 0f))
            .clickable(onClickLabel = label, role = Role.Button, onClick = pick)
            .semantics { selected = isPicked }
            .padding(horizontal = 9.dp, vertical = 5.dp))
}
