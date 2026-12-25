package dev.timeblock.app

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Room left of the blocks for the hour labels. */
private val labelWidth = 24.dp

/** Two taps on one block within this long select that block alone. */
private const val DOUBLE_TAP_MILLIS = 400L

/** Rows of the whole day: clock hours, the first and last ones partly filled when the day starts or ends off the
 *  hour. */
fun rowCount(snapshot: DaySnapshot): Int {
    val slots = snapshot.status.schedule.gridOffset + snapshot.cells.size
    return (slots + Schedule.BLOCKS_PER_HOUR - 1) / Schedule.BLOCKS_PER_HOUR
}

/**
 * The day as rows of clock hours, 12 five-minute blocks per row, split by the wider gaps of `DaySnapshot.grid`: the
 * Swift app's `BlockGridView`. A wake time of 08:30 starts halfway along the "08" row. It fills the width it's given,
 * as high as that makes it, and shrinks to fit a height too short for that.
 *
 * A tap selects the run it lands on (one activity's, or a gap), a second tap on the same block just that block, and a
 * drag the blocks it crosses. A tap inside the selection, or a drag over exactly it again, drops it.
 */
@Composable
fun BlockGrid(
    snapshot: DaySnapshot,
    theme: MoodTheme,
    selection: Span?,
    selectedLayer: String?,
    onSelect: (Span, String?) -> Unit,
    onDeselect: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shown floating just above the first block of the selection, or of the drag making one. */
    label: (@Composable (range: Span, isDragging: Boolean) -> Unit)? = null,
) {
    val rows = Span(0, rowCount(snapshot))
    val rowsAfterGaps = snapshot.grid.rowsAfterGaps(snapshot.status.schedule, rows.count)
    val blocksPerGroup = snapshot.grid.blocksPerGroup
    val density = LocalDensity.current
    val labelPx = with(density) { labelWidth.toPx() }
    val layoutOf = { size: Size ->
        GridLayout(size, rows, snapshot.status.schedule.gridOffset, labelPx, blocksPerGroup, rowsAfterGaps)
    }

    BoxWithConstraints(modifier) {
        // As wide as it's given, unless that makes it too high.
        val widest = (maxWidth - labelWidth) / GridLayout.blocksWide(blocksPerGroup)
        val side = minOf(widest, maxHeight / GridLayout.blocksHigh(rows, rowsAfterGaps))
        val width = labelWidth + side * GridLayout.blocksWide(blocksPerGroup)
        val height = side * GridLayout.blocksHigh(rows, rowsAfterGaps)

        var dragged by remember { mutableStateOf<Span?>(null) }
        val current by rememberUpdatedState(Triple(snapshot, selection, layoutOf))
        val select by rememberUpdatedState(onSelect)
        val deselect by rememberUpdatedState(onDeselect)
        val textMeasurer = rememberTextMeasurer()

        Box(
            Modifier
                .size(width, height)
                .pointerInput(Unit) {
                    var lastTap: Pair<Int, Long>? = null
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val (shown, selected, layout) = current
                        val grid = layout(Size(size.width.toFloat(), size.height.toFloat()))
                        val count = shown.cells.size
                        val start = grid.index(down.position, count, clamped = false)
                        var isDragging = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (!isDragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                isDragging = true
                            }
                            if (isDragging && start != null) {
                                val end = grid.index(change.position, count, clamped = true) ?: start
                                dragged = Span(min(start, end), max(start, end) + 1)
                                change.consume()
                            }
                        }
                        val range = dragged
                        dragged = null
                        when {
                            start == null -> if (!isDragging) deselect()
                            range != null -> if (range == selected) deselect() else select(range, null)
                            isDragging -> {}
                            else -> {
                                val time = down.uptimeMillis
                                val isDouble = lastTap?.let { (index, at) ->
                                    index == start && time - at < DOUBLE_TAP_MILLIS
                                } ?: false
                                lastTap = if (isDouble) null else start to time
                                when {
                                    isDouble -> select(Span(start, start + 1), null)
                                    selected != null && start in selected -> deselect()
                                    else -> shown.target(start).let { select(it.range, it.layer) }
                                }
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val grid = layoutOf(size)
                val schedule = snapshot.status.schedule
                val labelStyle = TextStyle(
                    fontSize = (grid.side / density.density * 0.8f).coerceIn(7f, 11f).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (snapshot.mood >= Mood.UNEASY) FontFamily.Monospace else FontFamily.Default,
                )
                for (row in rows) {
                    val first = row * Schedule.BLOCKS_PER_HOUR - schedule.gridOffset
                    val text = textMeasurer.measure(
                        "%02d".format(schedule.hour(row)),
                        labelStyle.copy(
                            color = if (first >= schedule.awakeBlocks) theme.accent else theme.secondaryText))
                    drawText(
                        text,
                        topLeft = Offset(
                            grid.originX - 6.dp.toPx() - text.size.width,
                            grid.y(row) + (grid.side - text.size.height) / 2))
                }

                val line = max(1.5.dp.toPx(), grid.side * 0.12f)
                for (cell in snapshot.cells) {
                    val rect = grid.frame(cell.index)
                    drawCell(rect, grid.radius, theme.paint(cell, snapshot.categories))
                    // A selection, or a drag making one, is washed over and outlined.
                    val shown = dragged ?: selection
                    if (shown != null && cell.index in shown &&
                        (dragged != null || selectedLayer == null || cell.layer(selectedLayer) != null)
                    ) {
                        drawRoundRect(theme.text.copy(alpha = 0.2f), rect.topLeft, rect.size, CornerRadius(grid.radius))
                        drawRoundRect(
                            theme.text, rect.topLeft, rect.size, CornerRadius(grid.radius), style = Stroke(line))
                    }
                }
            }
            CurrentRing(snapshot, theme, layoutOf)
            val labeled = dragged ?: selection
            if (label != null && labeled != null && !labeled.isEmpty) {
                FloatingLabel(labeled, snapshot.cells.size, layoutOf) { label(labeled, dragged != null) }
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
            drawRoundRect(
                paint.color.copy(alpha = 0.9f), inset.topLeft, inset.size, corner,
                style = Stroke(
                    line,
                    pathEffect = if (paint.dashed) PathEffect.dashPathEffect(floatArrayOf(line * 1.6f, line * 1.2f)) else null))
        }
    }
}

/** [content] just above the first block of [range], over what's above the grid on the top row, and kept inside the
 *  grid's width. */
@Composable
private fun FloatingLabel(range: Span, count: Int, layoutOf: (Size) -> GridLayout, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            val grid = layoutOf(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))
            val first = grid.frame(range.lowerBound.coerceIn(0, maxOf(0, count - 1)))
            val x = (first.center.x - placeable.width / 2f)
                .coerceIn(0f, maxOf(0f, constraints.maxWidth - placeable.width.toFloat()))
            placeable.place(x.roundToInt(), (first.top - grid.gap - placeable.height).roundToInt())
        }
    }
}

/** The ring around the block in progress, brightening and dimming on its own so the rest of the grid stays still. */
@Composable
private fun CurrentRing(snapshot: DaySnapshot, theme: MoodTheme, layoutOf: (Size) -> GridLayout) {
    val index = snapshot.cells.firstOrNull { it.phase == BlockCell.Phase.CURRENT }?.index ?: return
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 1f, targetValue = 0.1f,
        animationSpec = infiniteRepeatable(tween(780), RepeatMode.Reverse), label = "pulse")
    Canvas(Modifier.fillMaxSize()) {
        val grid = layoutOf(size)
        val ring = grid.frame(index).inflate(grid.gap * 0.55f)
        val width = max(1f, grid.gap * 0.45f)
        drawRoundRect(
            theme.text.copy(alpha = theme.text.alpha * pulse), ring.topLeft, ring.size,
            CornerRadius(grid.radius + grid.gap * 0.55f), style = Stroke(width))
    }
}
