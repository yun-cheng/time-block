package dev.timeblock.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.shared.CellPaint
import dev.timeblock.shared.GridLayout
import dev.timeblock.shared.MoodTheme
import kotlin.math.max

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
    modifier: Modifier = Modifier,
) {
    val rows = Span(0, rowCount(snapshot))
    val rowsAfterGaps = snapshot.grid.rowsAfterGaps(snapshot.status.schedule, rows.count)
    val current by rememberUpdatedState(snapshot)
    val select by rememberUpdatedState(onSelect)
    val measurer = rememberTextMeasurer()
    val layoutOf by rememberUpdatedState { size: Size, label: Float ->
        GridLayout(size, rows, snapshot.status.schedule.gridOffset, label, snapshot.grid.blocksPerGroup, rowsAfterGaps)
    }

    Canvas(
        modifier.pointerInput(Unit) {
            val block = { at: Offset ->
                layoutOf(Size(size.width.toFloat(), size.height.toFloat()), labelWidth.toPx())
                    .index(at, current.cells.size, clamped = false)
            }
            detectTapGestures(
                onLongPress = { at -> block(at)?.let { select(Span(it, it + 1), null) } },
                onTap = { at -> block(at)?.let { index -> current.target(index).let { select(it.range, it.layer) } } })
        },
    ) {
        val grid = layoutOf(size, labelWidth.toPx())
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
            drawCell(rect, grid.radius, theme.paint(cell, snapshot.categories))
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
