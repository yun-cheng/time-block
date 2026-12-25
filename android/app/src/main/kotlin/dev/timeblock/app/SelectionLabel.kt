package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** When blocks [range] are: "10:00–11:30", or "10:00" for one. */
fun rangeText(snapshot: DaySnapshot, range: Span): String {
    val clock = { block: Int -> Schedule.clockText(snapshot.status.schedule.clockMinute(block)) }
    return if (range.count == 1) clock(range.lowerBound) else "${clock(range.lowerBound)}–${clock(range.upperBound)}"
}

/** What blocks [range] all hold: one of them, or null when they differ. About one activity, [layer], a block as it'd
 *  be holding just that. */
private fun shared(snapshot: DaySnapshot, range: Span, layer: String?): BlockCell? {
    val cells = range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it] }
    val first = cells.firstOrNull() ?: return null
    if (layer != null) return first.holding(listOf(first.layer(layer) ?: BlockCell.Layer(layer)))
    return first.takeIf { cells.all { it.categoryIDs == first.categoryIDs } }
}

/** The kind of empty a block holding nothing is. */
private fun emptyText(cell: BlockCell): String = when {
    cell.isOvertime -> "Past bedtime"
    cell.phase != BlockCell.Phase.FUTURE -> "Unlogged"
    cell.isWindDown -> "Wind down"
    else -> "Nothing planned"
}

/** Blocks [range] in words, for a screen reader: "10:00–11:30, Work, 1h 30m". */
fun describe(snapshot: DaySnapshot, range: Span, layer: String?): String {
    val held = shared(snapshot, range, layer)
    val what = when {
        held == null -> "several activities"
        held.layers.isEmpty() -> emptyText(held)
        else -> held.categoryIDs.mapNotNull { snapshot.categories[it]?.name }.joinToString(" and ")
    }
    return "${rangeText(snapshot, range)}, $what, ${blocksDurationText(range.count)}"
}

/**
 * What the blocks of [range] hold and when, floating over the grid as the Swift app's `BlockInfo`: "10:00–11:30 Work
 * 1h 30m", then their note and exactly when timers ran in them. While an end or the selection is dragged, an arrow
 * says what the blocks would become. Over the selection it ends in a button for the activities, a + for empty blocks
 * and a pencil for logged ones; the whole label opens them too, 48 dp high to touch, more than is drawn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectionLabel(edit: GridEdit, theme: MoodTheme, range: Span, onOpen: (() -> Unit)?) {
    val snapshot = edit.snapshot
    val layer = edit.labeledLayer
    val held = shared(snapshot, range, layer)
    val note = range.map { snapshot.cells[it] }
        .map { cell -> if (layer != null) cell.layer(layer)?.note else cell.note }.distinct().singleOrNull()
    val timed = snapshot.sessions(layer?.let(::listOf) ?: held?.categoryIDs ?: emptyList(), range)
    val becoming = if (edit.edited != null) edit.resizableCategory?.let { snapshot.categories[it] } else null
    val isLogged = snapshot.isLogged(range)
    val shape = RoundedCornerShape(6.dp)
    val size = 12.sp
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = if (onOpen == null) {
            Modifier.padding(bottom = 2.dp)
        } else {
            Modifier
                .clickable(
                    remember { MutableInteractionSource() }, indication = null,
                    onClickLabel = "Open the activities", onClick = onOpen)
                .heightIn(min = 48.dp)
                .padding(bottom = 2.dp)
        },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .shadow(4.dp, shape)
                .background(theme.backgroundTop, shape)
                .border(1.dp, theme.text.copy(alpha = 0.15f), shape)
                .padding(start = 8.dp, end = if (onOpen != null) 4.dp else 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                LabelText(rangeText(snapshot, range), theme.text, size)
                if (held != null) CellContent(snapshot, theme, held, size)
                if (range.count > 1) LabelText(blocksDurationText(range.count), theme.secondaryText, size)
                if (held != null && note != null) {
                    Text(
                        if (note.length > 40) note.take(39) + "…" else note,
                        color = theme.text, fontSize = size, fontStyle = FontStyle.Italic, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                if (timed.isNotEmpty()) {
                    val more = if (timed.size > 2) " +${timed.size - 2}" else ""
                    IconLabel(
                        timed.take(2).joinToString { "${time(it.start)}–${time(it.end)}" } + more,
                        symbolIcon("stopwatch"), theme.secondaryText, size)
                }
                if (becoming != null && held?.categoryIDs != listOf(becoming.id)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward, "becomes", tint = theme.secondaryText,
                        modifier = Modifier.size(14.dp))
                    IconLabel(becoming.name, symbolIcon(becoming.symbol), theme.color(becoming), size)
                }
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
}

@Composable
private fun LabelText(text: String, color: Color, size: TextUnit) {
    Text(text, color = color, fontSize = size, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** What a block holds: its activities, bottom first, or else what kind of empty it is. */
@Composable
private fun CellContent(snapshot: DaySnapshot, theme: MoodTheme, cell: BlockCell, size: TextUnit) {
    val categories = cell.categoryIDs.mapNotNull { snapshot.categories[it] }
    if (categories.isEmpty()) {
        LabelText(emptyText(cell), if (cell.isOvertime) theme.accent else theme.secondaryText, size)
    }
    categories.forEachIndexed { position, category ->
        if (position > 0) LabelText("+", theme.secondaryText, size)
        val isPlanned = cell.phase == BlockCell.Phase.FUTURE && position == categories.lastIndex
        IconLabel(
            if (isPlanned) "${category.name} (planned)" else category.name, symbolIcon(category.symbol),
            theme.color(category), size)
    }
}

/** A timer's exact time, "10:03". */
private fun time(at: Instant): String =
    at.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
