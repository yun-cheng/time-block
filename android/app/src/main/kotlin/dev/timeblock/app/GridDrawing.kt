package dev.timeblock.app

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.shared.CellPaint
import dev.timeblock.shared.GridLayout
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.noise
import kotlin.math.max
import kotlin.math.sin

/** The hour of each row, left of its blocks, and the minutes the settings ask for, over the column each starts. */
fun DrawScope.drawGridLabels(edit: GridEdit, theme: MoodTheme, grid: GridLayout, measurer: TextMeasurer) {
    val schedule = edit.snapshot.status.schedule
    // Sized by the blocks, whatever the system's text size: there's only so much room beside them.
    val style = TextStyle(
        fontSize = (grid.side / density * 0.8f).coerceIn(7f, 11f).dp.toSp(),
        fontWeight = FontWeight.Medium,
        fontFamily = if (edit.snapshot.mood >= Mood.UNEASY) FontFamily.Monospace else FontFamily.Default)
    for (row in grid.rows) {
        val first = row * Schedule.BLOCKS_PER_HOUR - schedule.gridOffset
        val color = if (first >= schedule.awakeBlocks) theme.accent else theme.secondaryText
        val text = measurer.measure("%02d".format(schedule.hour(row)), style.copy(color = color))
        drawText(
            text,
            topLeft = Offset(
                grid.originX - 6.dp.toPx() - text.size.width, grid.y(row) + (grid.side - text.size.height) / 2))
    }
    for (minute in edit.snapshot.grid.labeledMinutes) {
        val text = measurer.measure("%02d".format(minute), style.copy(color = theme.secondaryText))
        val x = grid.x(minute / Schedule.BLOCK_MINUTES) + (grid.side - text.size.width) / 2
        drawText(text, topLeft = Offset(x, grid.originY - text.size.height - 1.dp.toPx()))
    }
}

/** The blocks at [time] on the animation clock, 0 for a still frame, with what's selected, dragged or pointed at. A
 *  widget too small for the whole day has only some rows of them. */
fun DrawScope.drawBlocks(edit: GridEdit, theme: MoodTheme, grid: GridLayout, time: Double) {
    val visible = edit.snapshot.cells.filter { (it.index + grid.offset) / Schedule.BLOCKS_PER_HOUR in grid.rows }
    for (cell in visible) drawBlock(cell, edit, theme, grid, time)
    drawHandles(edit, theme, grid)
    if (theme.mood >= Mood.DREAD) drawDrips(visible, edit, theme, grid, time)
    drawBedtimeLine(edit, theme, grid)
}

/** The ring around the block in progress, in the gaps beside it. */
fun DrawScope.drawRing(index: Int, grid: GridLayout, color: Color) {
    val ring = grid.frame(index).inflate(grid.gap * 0.55f)
    drawRoundRect(
        color, ring.topLeft, ring.size, CornerRadius(grid.radius + grid.gap * 0.55f),
        style = Stroke(max(1.dp.toPx(), grid.gap * 0.45f)))
}

private fun DrawScope.drawBlock(cell: BlockCell, edit: GridEdit, theme: MoodTheme, grid: GridLayout, time: Double) {
    val side = grid.side
    val isNightmare = theme.mood == Mood.NIGHTMARE
    var rect = grid.frame(cell.index)
    var angle = 0.0
    if (isNightmare && cell.phase != BlockCell.Phase.FUTURE) {
        // A few blocks twitch when animated; the rest just sit crooked.
        val seed = if (time > 0 && noise(cell.index, 99) < 0.15) (time * 9).toInt() else 0
        rect = rect.translate(
            ((noise(cell.index, 1 + seed) - 0.5) * side * 0.3).toFloat(),
            ((noise(cell.index, 2 + seed) - 0.5) * side * 0.3).toFloat())
        angle = (noise(cell.index, 3 + seed) - 0.5) * 0.5
    }
    val shown = edit.shown(cell)
    // Several activities at once are stacked as cards, three at most drawn.
    val depth = minOf(shown.layers.size, GridEdit.MAX_CARDS)
    val stack = if (depth == 0) {
        listOf(shown)
    } else {
        (shown.layers.size - depth + 1..shown.layers.size).map { shown.holding(shown.layers.take(it)) }
    }
    val cards = GridEdit.cards(rect, stack.size, edit.isSpread(cell.index, depth))
    val radius = if (depth > 1) minOf(grid.radius, cards.first().width * 0.3f) else grid.radius
    val isDead = isNightmare && cell.phase == BlockCell.Phase.PAST && noise(cell.index, 5) < 0.1

    /** Washes over and outlines the card holding [layer], or the whole block. */
    fun outline(layer: String?, wash: Float, alpha: Float) {
        val level = if (layer != null && depth > 1) stack.indexOfFirst { it.categoryID == layer } else -1
        val target = if (level >= 0) cards[level] else rect
        val corner = CornerRadius(if (level >= 0) radius else grid.radius)
        if (wash > 0) drawRoundRect(theme.text.copy(alpha = wash), target.topLeft, target.size, corner)
        drawRoundRect(
            theme.text.copy(alpha = alpha * theme.text.alpha), target.topLeft, target.size, corner,
            style = Stroke(max(1.5.dp.toPx(), side * 0.12f)))
    }

    rotate(Math.toDegrees(angle).toFloat(), rect.center) {
        stack.forEachIndexed { level, layer ->
            val paint = theme.paint(layer, edit.snapshot.categories)
            // A sliver of the grid between a card and the ones under it, so two of one color still read as two.
            withoutCards(cards.drop(level + 1), radius, max(1f, side * 0.07f)) {
                drawCard(cards[level], radius, paint, side, isDead)
            }
        }
        val selection = edit.selection
        val hovered = edit.hoveredTarget
        when {
            edit.edited != null -> if (cell.index in edit.edited) outline(edit.selectedLayer, 0f, 1f)
            edit.dragged != null -> if (cell.index in edit.dragged) outline(null, 0.2f, 1f)
            selection != null && cell.index in selection -> outline(edit.selectedLayer, 0.2f, 1f)
            // The stretch of one category (or one gap) under the mouse.
            hovered != null && cell.index in hovered.range -> outline(hovered.layer, 0f, 0.75f)
        }
    }
}

/** Draws [content] with the room of [cards], and [edge] above and left of them, left out. */
private fun DrawScope.withoutCards(cards: List<Rect>, radius: Float, edge: Float, content: DrawScope.() -> Unit) {
    if (cards.isEmpty()) return content()
    val path = Path().apply {
        for (card in cards) {
            addRoundRect(RoundRect(Rect(card.left - edge, card.top - edge, card.right, card.bottom), CornerRadius(radius)))
        }
    }
    clipPath(path, ClipOp.Difference) { content() }
}

private fun DrawScope.drawCard(rect: Rect, radius: Float, paint: CellPaint, side: Float, isDead: Boolean) {
    val corner = CornerRadius(radius)
    when (paint) {
        is CellPaint.Solid -> if (isDead) {
            // Dead block: only the outline is left.
            drawRoundRect(
                paint.color.copy(alpha = paint.color.alpha * 0.6f), rect.topLeft, rect.size, corner,
                style = Stroke(max(1f, side * 0.08f)))
        } else {
            drawRoundRect(paint.color, rect.topLeft, rect.size, corner)
        }
        is CellPaint.Empty -> drawRoundRect(paint.color, rect.topLeft, rect.size, corner)
        is CellPaint.Planned -> {
            val line = max(1f, side * 0.1f)
            drawRoundRect(paint.color.copy(alpha = 0.18f), rect.topLeft, rect.size, corner)
            val inset = rect.deflate(line / 2)
            val dash = if (paint.dashed) PathEffect.dashPathEffect(floatArrayOf(line * 1.6f, line * 1.2f)) else null
            drawRoundRect(
                paint.color.copy(alpha = 0.9f), inset.topLeft, inset.size, corner,
                style = Stroke(line, pathEffect = dash))
        }
    }
}

/** A knob at each end of the selection, in the activity's color with a ring, to drag it longer or shorter. */
private fun DrawScope.drawHandles(edit: GridEdit, theme: MoodTheme, grid: GridLayout) {
    val points = edit.handlePoints(grid) ?: return
    val radius = max(GridEdit.knobDiameter(grid), 12.dp.toPx()) / 2
    val color = edit.resizableCategory?.let { edit.snapshot.categories[it] }?.let(theme::color) ?: theme.text
    for (point in listOf(points.first, points.second)) {
        drawCircle(Color.Black.copy(alpha = 0.35f), radius, point + Offset(0f, 1.dp.toPx()))
        drawCircle(theme.text.copy(alpha = 1f), radius, point)
        drawCircle(color, radius * 0.6f, point)
    }
}

/** Past bedtime, some blocks drip, their drops growing and shrinking a little. */
private fun DrawScope.drawDrips(
    cells: List<BlockCell>, edit: GridEdit, theme: MoodTheme, grid: GridLayout, time: Double,
) {
    val side = grid.side
    val isNightmare = theme.mood == Mood.NIGHTMARE
    for (cell in cells) {
        if (cell.phase == BlockCell.Phase.FUTURE || noise(cell.index, 7) >= if (isNightmare) 0.3 else 0.16) continue
        val color = (theme.paint(cell, edit.snapshot.categories) as? CellPaint.Solid)?.color ?: continue
        val rect = grid.frame(cell.index)
        val reach = side * (if (isNightmare) 2.4 else 1.3) * (0.35 + 0.65 * noise(cell.index, 8))
        val growth = if (time > 0) 0.85 + 0.15 * sin(time * 0.8 + noise(cell.index, 9) * 6) else 1.0
        val width = (side * (0.16 + 0.12 * noise(cell.index, 10))).toFloat()
        val x = (rect.left + rect.width * (0.25 + 0.5 * noise(cell.index, 11))).toFloat() - width / 2
        val top = rect.bottom - grid.radius
        val height = (reach * growth).toFloat() + grid.radius
        drawRoundRect(color, Offset(x, top), Size(width, height), CornerRadius(width / 2))
        val drop = width * 1.5f
        drawOval(color, Offset(x + width / 2 - drop / 2, top + height - drop * 0.8f), Size(drop, drop * 1.15f))
    }
}

/** Bedtime, once the day has spilled past it. The line steps around a bedtime that isn't on the hour. */
private fun DrawScope.drawBedtimeLine(edit: GridEdit, theme: MoodTheme, grid: GridLayout) {
    val status = edit.snapshot.status
    val boundary = status.schedule.awakeBlocks + status.schedule.gridOffset
    val row = boundary / Schedule.BLOCKS_PER_HOUR
    if (status.overtimeBlocks <= 0 || row !in grid.rows) return
    val column = boundary % Schedule.BLOCKS_PER_HOUR
    val top = grid.y(row) - grid.gapBeforeRow(row) / 2
    val bottom = grid.y(row) + grid.side + grid.gapBeforeRow(row + 1) / 2
    val x = grid.x(column) - grid.gapBeforeColumn(column) / 2
    val margin = 2.dp.toPx()
    val line = Path()
    if (column == 0) {
        line.moveTo(grid.originX - margin, top)
    } else {
        if (boundary + status.overtimeBlocks > (row + 1) * Schedule.BLOCKS_PER_HOUR) {
            line.moveTo(grid.originX - margin, bottom)
            line.lineTo(x, bottom)
        } else {
            line.moveTo(x, bottom)
        }
        line.lineTo(x, top)
    }
    line.lineTo(grid.originX + grid.gridWidth + margin, top)
    val dash = 3.dp.toPx()
    drawPath(
        line, theme.accent.copy(alpha = 0.8f),
        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))))
}
