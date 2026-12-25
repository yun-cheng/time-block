package dev.timeblock.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.timeblock.core.CountdownLength
import dev.timeblock.core.Schedule
import dev.timeblock.shared.MoodTheme
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The longest countdown, in hours, that fits as rows of five-minute blocks. */
const val COUNTDOWN_BLOCK_HOURS = 3

private const val COLUMNS = Schedule.BLOCKS_PER_HOUR
private const val HOURS_PER_ROW = COLUMNS / 2

private enum class CellKind { BLOCK, HOUR, MINUTE }

private data class LengthCell(val kind: CellKind, val index: Int)

/**
 * Where a countdown's blocks go in [width] pixels, and what filling them makes the length. Small blocks are as wide as
 * a row allows, with a wider gap at the half hour, as on the grid; an hour's block is two of them wide. Two rows of
 * hours show, and one more past the last filled, over a row of the minutes past them.
 */
private class LengthLayout(width: Float, val labelWidth: Float, val minutes: Int, val showsHours: Boolean) {
    val side = (width - labelWidth) / (COLUMNS + (COLUMNS - 1) * 0.15f + 0.3f)
    val gap = side * 0.15f
    private val bigSide = side * 2 + gap
    private val hourRows =
        min(max(2, minutes / 60 / HOURS_PER_ROW + 1), CountdownLength.LONGEST / 60 / HOURS_PER_ROW)
    val minutesY = hourRows * (bigSide + gap) + gap * 2
    val height = if (showsHours) minutesY + side else COUNTDOWN_BLOCK_HOURS * side + (COUNTDOWN_BLOCK_HOURS - 1) * gap

    val cells: List<LengthCell> = if (showsHours) {
        List(hourRows * HOURS_PER_ROW) { LengthCell(CellKind.HOUR, it) } +
            List(COLUMNS) { LengthCell(CellKind.MINUTE, it) }
    } else {
        List(COUNTDOWN_BLOCK_HOURS * COLUMNS) { LengthCell(CellKind.BLOCK, it) }
    }

    /** How many blocks of a kind are filled, any part of one filling it. */
    fun filled(kind: CellKind): Int = when (kind) {
        CellKind.BLOCK -> CountdownLength.blocks(minutes)
        CellKind.HOUR -> minutes / 60
        CellKind.MINUTE -> CountdownLength.blocks(minutes % 60)
    }

    /** The length with [filled] blocks of a kind, the rest kept, from one block to the longest. */
    fun length(kind: CellKind, filled: Int): Int = when (kind) {
        CellKind.BLOCK -> filled * Schedule.BLOCK_MINUTES
        CellKind.HOUR -> filled * 60 + minutes % 60
        CellKind.MINUTE -> minutes / 60 * 60 + filled * Schedule.BLOCK_MINUTES
    }.coerceIn(Schedule.BLOCK_MINUTES, CountdownLength.LONGEST)

    private fun x(column: Int) = labelWidth + column * (side + gap) + if (column >= COLUMNS / 2) side * 0.3f else 0f

    fun frame(cell: LengthCell): Rect = when (cell.kind) {
        CellKind.BLOCK ->
            Rect(Offset(x(cell.index % COLUMNS), cell.index / COLUMNS * (side + gap)), Size(side, side))
        CellKind.HOUR -> {
            val column = cell.index % HOURS_PER_ROW * 2
            val top = cell.index / HOURS_PER_ROW * (bigSide + gap)
            Rect(x(column), top, x(column + 1) + side, top + bigSide)
        }
        CellKind.MINUTE -> Rect(Offset(x(cell.index), minutesY), Size(side, side))
    }

    /** The block at [point], or the nearest one, of [kind] when given. */
    fun cell(point: Offset, kind: CellKind? = null): LengthCell =
        cells.filter { kind == null || it.kind == kind }.minBy {
            val rect = frame(it)
            hypot(
                maxOf(rect.left - point.x, 0f, point.x - rect.right),
                maxOf(rect.top - point.y, 0f, point.y - rect.bottom))
        }
}

/**
 * Sets a countdown the way the day is drawn: an hour to a row of five-minute blocks, filled up to the length, three
 * hours of them. Showing hours, an hour is one big block instead, up to 24, over a row of the minutes past them. Tap a
 * block to fill up to it, or the last one filled to empty it; drag to fill across.
 */
@Composable
fun CountdownBlocks(minutes: Int, showsHours: Boolean, theme: MoodTheme, set: (Int) -> Unit) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val width = constraints.maxWidth.toFloat()
        val labelWidth = with(density) { 26.dp.toPx() }
        val layout = LengthLayout(width, labelWidth, minutes, showsHours)
        val current by rememberUpdatedState(layout)
        val change by rememberUpdatedState(set)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(with(density) { layout.height.toDp() })
                .semantics {
                    contentDescription = "Countdown length"
                    stateDescription = CountdownLength.text(minutes)
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        minutes.toFloat(), 5f..CountdownLength.LONGEST.toFloat(),
                        CountdownLength.LONGEST / Schedule.BLOCK_MINUTES - 2)
                    setProgress {
                        change((it / Schedule.BLOCK_MINUTES).toInt() * Schedule.BLOCK_MINUTES)
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = current.cell(down.position)
                        val wasLast = start.index + 1 == current.filled(start.kind)
                        var cell = start
                        down.consume()
                        change(current.length(cell.kind, cell.index + 1))
                        while (true) {
                            val moved = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            cell = current.cell(moved.position, start.kind)
                            moved.consume()
                            if (!moved.pressed) {
                                // A tap on the last block filled empties it.
                                if (wasLast && cell == start) change(current.length(cell.kind, cell.index))
                                break
                            }
                            change(current.length(cell.kind, cell.index + 1))
                        }
                    }
                },
        ) {
            val style = TextStyle(
                color = theme.secondaryText, fontSize = 10.dp.toSp(), fontWeight = FontWeight.Medium)
            val label = { text: String, y: Float ->
                val measured = measurer.measure(text, style)
                drawText(measured, topLeft = Offset(0f, y - measured.size.height / 2f))
            }
            if (showsHours) {
                label("h", (layout.minutesY - layout.gap * 2) / 2)
                label("min", layout.minutesY + layout.side / 2)
            } else {
                for (row in 0 until COUNTDOWN_BLOCK_HOURS) {
                    label("${row}h", row * (layout.side + layout.gap) + layout.side / 2)
                }
            }
            for (cell in layout.cells) {
                val rect = layout.frame(cell)
                val color = if (cell.index < layout.filled(cell.kind)) theme.accent else theme.emptyBlock
                drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(rect.width * 0.2f))
            }
        }
    }
}
