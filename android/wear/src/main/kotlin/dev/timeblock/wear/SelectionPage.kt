package dev.timeblock.wear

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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatClear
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
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * The blocks selected: when they are and what they hold, with buttons to log, clear and undo. Turning the crown, or
 * the buttons beside them, moves the end picked. That resizes a whole run of an activity; on a gap, or a part of a
 * run, it only changes what's selected.
 */
@Composable
fun SelectionPage(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme) {
    val range = model.selection
    val layer = model.selectedLayer
    var draft by remember(range) { mutableStateOf(range) }
    var movesStart by remember { mutableStateOf(false) }
    var isPicking by remember { mutableStateOf(false) }

    /** Takes the ends as they've been moved, all in one change to undo. */
    fun settle() {
        val to = draft ?: return
        if (range == null || to == range) return
        val first = snapshot.cells.getOrNull(range.lowerBound)
        val isRun = first?.categoryID != null &&
            if (layer != null) snapshot.layerRun(range.lowerBound, layer) == range
            else snapshot.target(range.lowerBound).let { it.range == range && it.layer == null }
        if (isRun) model.resize(to) else model.select(to)
    }

    fun move(by: Int) {
        val now = draft ?: return
        draft = if (movesStart) {
            Span((now.lowerBound + by).coerceIn(0, now.upperBound - 1), now.upperBound)
        } else {
            val last = maxOf(now.upperBound, snapshot.cells.size)
            Span(now.lowerBound, (now.upperBound + by).coerceIn(now.lowerBound + 1, last))
        }
    }

    LaunchedEffect(draft) {
        delay(700)
        settle()
    }

    Page(range != null, theme, {
        settle()
        isPicking = false
        model.select(null)
    }) {
        val shown = draft ?: return@Page
        val focus = remember { FocusRequester() }
        var turned by remember { mutableFloatStateOf(0f) }
        val step = with(LocalDensity.current) { 24.dp.toPx() }
        LaunchedEffect(isPicking) { if (!isPicking) focus.requestFocus() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .onRotaryScrollEvent {
                    turned += it.verticalScrollPixels
                    if (abs(turned) >= step) {
                        move((turned / step).toInt())
                        turned %= step
                    }
                    true
                }
                .focusRequester(focus)
                .focusable()
                .padding(horizontal = 18.dp),
        ) {
            Text(
                held(snapshot, range ?: shown, layer), color = theme.text, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                End(snapshot, shown.lowerBound, "Start", movesStart, theme) { movesStart = true }
                Text("–", color = theme.secondaryText, fontSize = 18.sp)
                End(snapshot, shown.upperBound, "End", !movesStart, theme) { movesStart = false }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundButton(Icons.Rounded.Remove, "5 minutes earlier", theme, size = 36.dp) { move(-1) }
                Text(blocksDurationText(shown.count), color = theme.secondaryText, fontSize = 13.sp)
                RoundButton(Icons.Rounded.Add, "5 minutes later", theme, size = 36.dp) { move(1) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundButton(
                    Icons.Rounded.FormatClear, "Clear", theme, isEnabled = snapshot.isLogged(shown)) {
                    settle()
                    model.choose(null)
                }
                RoundButton(Icons.Rounded.Edit, "Log", theme, fill = 0.28f) {
                    settle()
                    isPicking = true
                }
                val isMoved = shown != range
                RoundButton(
                    Icons.AutoMirrored.Rounded.Undo, "Undo", theme, isEnabled = isMoved || model.canUndo) {
                    // Ends moved but not taken yet just go back.
                    if (isMoved) draft = range else model.undo()
                }
            }
        }
        Page(isPicking, theme, { isPicking = false }) {
            ActivityList(snapshot, theme, "Log as", tool = model.tool, setTool = { model.tool = it }) { id ->
                if (model.tool == Tool.ADD) model.toggle(id) else model.choose(id)
                isPicking = false
            }
        }
    }
}

/** What the blocks of [range] hold, or [layer] alone of it. */
private fun held(snapshot: DaySnapshot, range: Span, layer: String?): String {
    val ids = if (layer != null) listOf(layer) else {
        range.clamped(Span(0, snapshot.cells.size)).flatMap { snapshot.cells[it].categoryIDs }.distinct()
    }
    return ids.mapNotNull { snapshot.categories[it]?.name }.joinToString(", ").ifEmpty { "Unlogged" }
}

/** One end's time, filled in when it's the one that moves. */
@Composable
private fun End(
    snapshot: DaySnapshot, block: Int, name: String, isPicked: Boolean, theme: MoodTheme, pick: () -> Unit,
) {
    Text(
        Schedule.clockText(snapshot.status.schedule.clockMinute(block)),
        color = if (isPicked) theme.text else theme.secondaryText, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(CircleShape)
            .background(theme.text.copy(alpha = if (isPicked) 0.16f else 0f))
            .clickable(onClickLabel = "Move the ${name.lowercase()}", onClick = pick)
            .padding(horizontal = 9.dp, vertical = 5.dp))
}
