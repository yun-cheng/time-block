package dev.timeblock.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.shared.CellPaint
import dev.timeblock.shared.GridLayout
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.noise
import kotlin.math.max
import kotlin.math.sin

/** Room left of the blocks for the hour labels. */
private val labelWidth = 13.dp

/** Rows of the whole day: clock hours, the first and last ones partly filled when the day starts or ends off the
 *  hour. */
private fun rowCount(snapshot: DaySnapshot): Int {
    val slots = snapshot.status.schedule.gridOffset + snapshot.cells.size
    return (slots + Schedule.BLOCKS_PER_HOUR - 1) / Schedule.BLOCKS_PER_HOUR
}

/**
 * The whole day as rows of clock hours, as big as fits. The blocks are too small to drag across on a watch: a tap
 * selects the run it lands on (one activity's, or a gap), and a long press just that block.
 */
@Composable
fun BlockGrid(
    snapshot: DaySnapshot, theme: MoodTheme, selection: Span?, onSelect: (Span, String?) -> Unit,
    modifier: Modifier = Modifier, time: State<Double>? = null,
) {
    val rows = Span(0, rowCount(snapshot))
    val rowsAfterGaps = snapshot.grid.rowsAfterGaps(snapshot.status.schedule, rows.count)
    val current by rememberUpdatedState(snapshot)
    val select by rememberUpdatedState(onSelect)
    val measurer = rememberTextMeasurer()
    // Room above the blocks for the minute numbers, when the settings ask for them.
    val minutes = snapshot.grid.labeledMinutes
    val labelHeight by rememberUpdatedState(if (minutes.isEmpty()) 0.dp else 9.dp)
    val layoutOf by rememberUpdatedState { size: Size, label: Float ->
        GridLayout(size, rows, snapshot.status.schedule.gridOffset, label, snapshot.grid.blocksPerGroup, rowsAfterGaps)
    }

    Canvas(
        modifier.pointerInput(Unit) {
            val block = { at: Offset ->
                val top = labelHeight.toPx()
                layoutOf(Size(size.width.toFloat(), size.height - top), labelWidth.toPx())
                    .index(at - Offset(0f, top), current.cells.size, clamped = false)
            }
            detectTapGestures(
                onLongPress = { at -> block(at)?.let { select(Span(it, it + 1), null) } },
                onTap = { at -> block(at)?.let { index -> current.target(index).let { select(it.range, it.layer) } } })
        },
    ) {
        val top = labelHeight.toPx()
        val grid = layoutOf(Size(size.width, size.height - top), labelWidth.toPx())
        val now = time?.value ?: 0.0
        for (minute in minutes) {
            val text = measurer.measure("$minute", TextStyle(color = theme.secondaryText, fontSize = 7.sp))
            val column = minute / Schedule.BLOCK_MINUTES
            drawText(text, topLeft = Offset(grid.x(column) + (grid.side - text.size.width) / 2, 0f))
        }
        translate(top = top) { drawDay(snapshot, theme, selection, grid, rows, measurer, now) }
    }
}

private fun DrawScope.drawDay(
    snapshot: DaySnapshot, theme: MoodTheme, selection: Span?, grid: GridLayout, rows: Span,
    measurer: TextMeasurer, now: Double,
) {
    val schedule = snapshot.status.schedule
    for (row in rows) {
        val first = row * Schedule.BLOCKS_PER_HOUR - schedule.gridOffset
        val text = measurer.measure(
            "%02d".format(schedule.hour(row)),
            TextStyle(
                color = if (first >= schedule.awakeBlocks) theme.accent else theme.secondaryText,
                fontSize = (grid.side * 0.85f).toSp(), fontWeight = FontWeight.Medium))
        drawText(
            text,
            topLeft = Offset(
                grid.originX - 3.dp.toPx() - text.size.width, grid.y(row) + (grid.side - text.size.height) / 2))
    }
    for (cell in snapshot.cells) {
        val rect = grid.frame(cell.index)
        val corner = CornerRadius(grid.radius)
        if (cell.layers.size > 1) {
            // Several activities at once: the top one a card over the one under it.
            val card = Size(rect.width * 0.72f, rect.height * 0.72f)
            val under = cell.holding(cell.layers.dropLast(1))
            drawCell(Rect(rect.topLeft, card), grid.radius * 0.8f, theme.paint(under, snapshot.categories))
            val over = Rect(rect.bottomRight - Offset(card.width, card.height), card)
            drawRoundRect(theme.backgroundBottom, over.topLeft - Offset(1f, 1f), card, corner)
            drawCell(over, grid.radius * 0.8f, theme.paint(cell, snapshot.categories))
        } else {
            drawCell(rect, grid.radius, theme.paint(cell, snapshot.categories))
        }
        if (selection != null && cell.index in selection) {
            drawRoundRect(theme.text.copy(alpha = 0.2f), rect.topLeft, rect.size, corner)
            drawRoundRect(theme.text, rect.topLeft, rect.size, corner, style = Stroke(1.dp.toPx()))
        }
        if (cell.phase == BlockCell.Phase.CURRENT) {
            val ring = rect.inflate(grid.gap * 0.55f)
            drawRoundRect(
                theme.text, ring.topLeft, ring.size, CornerRadius(grid.radius + grid.gap * 0.55f),
                style = Stroke(max(1f, grid.gap * 0.45f)))
        }
    }
    if (theme.mood >= Mood.DREAD) drawDrips(snapshot, theme, grid, now)
}

/** Late in the night, some blocks drip, the ones that do on the phone, growing and shrinking a little with [now]. */
private fun DrawScope.drawDrips(snapshot: DaySnapshot, theme: MoodTheme, grid: GridLayout, now: Double) {
    val isNightmare = theme.mood == Mood.NIGHTMARE
    for (cell in snapshot.cells) {
        if (cell.phase == BlockCell.Phase.FUTURE || noise(cell.index, 7) >= if (isNightmare) 0.3 else 0.16) continue
        val color = (theme.paint(cell, snapshot.categories) as? CellPaint.Solid)?.color ?: continue
        val rect = grid.frame(cell.index)
        val reach = grid.side * (if (isNightmare) 2.4 else 1.3) * (0.35 + 0.65 * noise(cell.index, 8))
        val growth = if (now > 0) 0.85 + 0.15 * sin(now * 0.8 + noise(cell.index, 9) * 6) else 1.0
        val width = (grid.side * (0.16 + 0.12 * noise(cell.index, 10))).toFloat()
        val x = (rect.left + rect.width * (0.25 + 0.5 * noise(cell.index, 11))).toFloat() - width / 2
        val from = Offset(x, rect.bottom - grid.radius)
        drawRoundRect(color, from, Size(width, (reach * growth).toFloat() + grid.radius), CornerRadius(width / 2))
    }
}

private fun DrawScope.drawCell(rect: Rect, radius: Float, paint: CellPaint) {
    val corner = CornerRadius(radius)
    when (paint) {
        is CellPaint.Solid -> drawRoundRect(paint.color, rect.topLeft, rect.size, corner)
        is CellPaint.Empty -> drawRoundRect(paint.color, rect.topLeft, rect.size, corner)
        is CellPaint.Planned -> {
            val line = max(1f, rect.width * 0.1f)
            drawRoundRect(paint.color.copy(alpha = 0.18f), rect.topLeft, rect.size, corner)
            val inset = rect.deflate(line / 2)
            val dash = if (paint.dashed) PathEffect.dashPathEffect(floatArrayOf(line * 1.6f, line * 1.2f)) else null
            drawRoundRect(
                paint.color.copy(alpha = 0.9f), inset.topLeft, inset.size, corner,
                style = Stroke(line, pathEffect = dash))
        }
    }
}
