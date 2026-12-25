package dev.timeblock.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.Track
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.CellPaint
import dev.timeblock.shared.GridLayout
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor
import kotlin.math.max
import kotlin.math.min

/** What a widget has room for, as the Swift widget's families. */
enum class WidgetFamily {
    SMALL, MEDIUM, LARGE;

    companion object {
        /** The family that suits a widget of [width] by [height], in dp. */
        fun of(width: Float, height: Float): WidgetFamily = when {
            width < 230 -> SMALL
            height < 230 -> MEDIUM
            else -> LARGE
        }
    }
}

/**
 * Draws a widget whole, as the Swift app's `WidgetContent`: a small one is the ring of the day around the counter, a
 * medium one the counter beside the hours around now, and a large one the whole day over its totals. Sizes are in dp,
 * drawn [scale] pixels to each. It only needs a snapshot, so a test can draw one too.
 */
class WidgetDrawing(
    private val snapshot: DaySnapshot, isDark: Boolean, private val width: Float, private val height: Float,
    private val scale: Float,
) {
    private val theme = MoodTheme(snapshot.mood, isDark)
    private val horror = snapshot.mood >= Mood.UNEASY
    private lateinit var canvas: Canvas

    /** The widget as a picture, its corners rounded by [cornerRadius] dp where the system doesn't round them. */
    fun bitmap(cornerRadius: Float = 0f): Bitmap {
        val bitmap = Bitmap.createBitmap(
            max(1, (width * scale).toInt()), max(1, (height * scale).toInt()), Bitmap.Config.ARGB_8888)
        canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        if (cornerRadius > 0) {
            canvas.clipPath(
                Path().apply {
                    addRoundRect(RectF(0f, 0f, width, height), cornerRadius, cornerRadius, Path.Direction.CW)
                })
        }
        drawBackground()
        when (WidgetFamily.of(width, height)) {
            WidgetFamily.SMALL -> drawSmall()
            WidgetFamily.MEDIUM -> drawMedium()
            WidgetFamily.LARGE -> drawLarge()
        }
        return bitmap
    }

    private fun drawBackground() {
        val paint = Paint()
        paint.shader = LinearGradient(
            0f, 0f, 0f, height, theme.backgroundTop.toArgb(), theme.backgroundBottom.toArgb(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width, height, paint)
        if (!horror) return
        val edge = Color.Black.copy(alpha = if (snapshot.mood == Mood.UNEASY) 0.45f else 0.75f)
        paint.shader = RadialGradient(
            width / 2, height / 2, max(width, height) * 0.75f, Color.Transparent.toArgb(), edge.toArgb(),
            Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    // Families

    /** Ring of the day with the counter in the middle. */
    private fun drawSmall() {
        val diameter = min(width, height) - 16
        drawRing(width / 2, height / 2, diameter)
        // The Swift widget is 170 points across; the middle grows and shrinks with the ring.
        val unit = diameter / 154
        val room = diameter * 0.66f
        val counter = 36 * unit
        val caption = text(9 * unit, theme.secondaryText)
        val lines = wrapped(MoodCopy.caption(snapshot.mood), caption, room)
        val icon = if (snapshot.track == Track.ACTIVITY) 0f else 13 * unit
        var y = height / 2 - (icon + counter + lines.size * 11 * unit) / 2
        if (icon > 0) {
            drawIcon(symbolIcon(snapshot.track.symbol), width / 2 - icon / 2, y, icon, theme.secondaryText)
            y += icon
        }
        val shrink = min(1f, room / counterWidth(counter))
        drawCounter(width / 2 - counterWidth(counter * shrink) / 2, y + counter * 0.86f, counter * shrink)
        y += counter
        for (line in lines) {
            canvas.drawText(line, width / 2 - caption.measureText(line) / 2, y + 9 * unit, caption)
            y += 11 * unit
        }
    }

    /** Counter and current activity, with the hours around now: as many as there's height for, 5 or more. */
    private fun drawMedium() {
        val padding = 14f
        val column = 118f
        val shrink = min(1f, column / counterWidth(44f))
        drawCounter(padding, padding + 38, 44 * shrink)
        drawText(MoodCopy.caption(snapshot.mood), padding, padding + 54, 11f, theme.secondaryText, column)
        drawText(
            "${snapshot.status.blocksUsed} used · ${snapshot.loggedCount} logged", padding, height - padding - 3, 10f,
            theme.secondaryText, column)
        drawNowChip(padding, height - padding - 18, column)

        val area = Rect(padding + column + 12, padding, width - padding, height - padding)
        val side = (area.width - LABEL_WIDTH) / GridLayout.blocksWide(snapshot.grid.blocksPerGroup)
        val fitting = ((area.height / side + GridLayout.GAP_RATIO) / (1 + GridLayout.GAP_RATIO)).toInt()
        drawGrid(area, rowsAroundNow(max(5, fitting)))
    }

    /** The whole day. */
    private fun drawLarge() {
        val padding = 16f
        val right = width - padding
        drawCounter(padding, padding + 32, 38f)
        val captionX = padding + counterWidth(38f) + 8
        val chip = min(nowChipWidth(), max(0f, (right - captionX) / 2))
        drawText(
            MoodCopy.caption(snapshot.mood), captionX, padding + 32, 12f, theme.secondaryText,
            right - chip - 8 - captionX)
        drawNowChip(right - chip, padding + 32, chip)

        val foot = height - padding
        val line = MoodCopy.line(snapshot.mood)
        if (line != null) {
            drawText(line, padding, foot - 3, 11f, theme.accent, right - padding, isMono = true)
        } else {
            drawLegend(padding, foot - 3, right - padding, limit = 4)
        }
        drawStoryBar(padding, foot - 32, right - padding)
        drawGrid(Rect(padding, padding + 46, right, foot - 42), Span(0, rowCount))
    }

    // Parts

    private fun counterText() = snapshot.status.blocksLeft.let { if (it < 0) "−${-it}" else "$it" }

    private fun counterPaints(size: Float): Pair<Paint, Paint> {
        val color = if (snapshot.mood == Mood.CALM) theme.text else theme.accent
        return text(size, color, isBold = true, isMono = horror) to
            text(size * 0.36f, theme.secondaryText, isMono = horror)
    }

    private fun counterWidth(size: Float): Float {
        val (value, total) = counterPaints(size)
        return value.measureText(counterText()) + size * 0.04f +
            total.measureText("/${snapshot.status.schedule.awakeBlocks}")
    }

    /** The blocks left on the baseline [y], with the day's usable total beside it. It splits in two late at night. */
    private fun drawCounter(x: Float, y: Float, size: Float) {
        val (value, total) = counterPaints(size)
        val label = counterText()
        if (snapshot.mood >= Mood.DREAD) {
            val split = size * if (snapshot.mood == Mood.NIGHTMARE) 0.05f else 0.03f
            val ghost = Paint(value)
            ghost.color = Color(0xBFFF0033).toArgb()
            canvas.drawText(label, x - split, y + split * 0.3f, ghost)
            ghost.color = Color(0x7300E5FF).toArgb()
            canvas.drawText(label, x + split, y - split * 0.3f, ghost)
        }
        canvas.drawText(label, x, y, value)
        canvas.drawText(
            "/${snapshot.status.schedule.awakeBlocks}", x + value.measureText(label) + size * 0.04f, y, total)
    }

    /** The waking day as one ring of blocks. Blocks past bedtime wind onto inner rings, like debt piling up. */
    private fun drawRing(centerX: Float, centerY: Float, diameter: Float) {
        val awake = snapshot.status.schedule.awakeBlocks
        if (awake <= 0) return
        val line = diameter * 0.075f
        val outer = diameter / 2 - line
        val step = 360f / awake
        val gap = step * 0.22f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        for (cell in snapshot.cells) {
            val radius = outer - cell.index / awake * line * 1.6f
            if (radius <= line) continue
            val isCurrent = cell.phase == BlockCell.Phase.CURRENT
            val color = when (val fill = theme.paint(cell, snapshot.categories)) {
                is CellPaint.Solid -> fill.color
                is CellPaint.Planned -> fill.color.copy(alpha = 0.45f)
                is CellPaint.Empty -> fill.color
            }
            paint.color = (if (isCurrent) theme.text else color).toArgb()
            paint.strokeWidth = if (isCurrent) line * 1.7f else line
            canvas.drawArc(
                centerX - radius, centerY - radius, centerX + radius, centerY + radius,
                -90 + cell.index % awake * step + gap / 2, step - gap, false, paint)
        }
    }

    private val rowCount: Int
        get() {
            val slots = snapshot.status.schedule.gridOffset + snapshot.cells.size
            return (slots + Schedule.BLOCKS_PER_HOUR - 1) / Schedule.BLOCKS_PER_HOUR
        }

    /** [count] rows around the current hour, for widgets too small for the whole day. */
    private fun rowsAroundNow(count: Int): Span {
        val slot = (snapshot.status.currentIndex ?: 0) + snapshot.status.schedule.gridOffset
        val current = min(slot / Schedule.BLOCKS_PER_HOUR, rowCount - 1)
        val start = max(0, min(current - count / 2, rowCount - count))
        return Span(start, min(rowCount, start + count))
    }

    /** [rows] of the day in [area], as the app's grid draws them. */
    private fun drawGrid(area: Rect, rows: Span) {
        if (rows.isEmpty || area.width <= LABEL_WIDTH || area.height <= 0) return
        val schedule = snapshot.status.schedule
        val grid = GridLayout(
            Size(area.width, area.height), rows, schedule.gridOffset, LABEL_WIDTH, snapshot.grid.blocksPerGroup,
            snapshot.grid.rowsAfterGaps(schedule, rowCount))
        val used = grid.side * GridLayout.blocksHigh(rows, grid.rowsAfterGaps)
        canvas.save()
        canvas.translate(area.left, area.top + (area.height - used) / 2)
        val size = (grid.side * 0.8f).coerceIn(7f, 11f)
        for (row in rows) {
            val first = row * Schedule.BLOCKS_PER_HOUR - schedule.gridOffset
            val label = text(
                size, if (first >= schedule.awakeBlocks) theme.accent else theme.secondaryText, isMono = horror)
            val hour = "%02d".format(schedule.hour(row))
            canvas.drawText(
                hour, grid.originX - 6 - label.measureText(hour), grid.y(row) + grid.side / 2 + size * 0.36f, label)
        }
        for (cell in snapshot.cells) {
            if ((cell.index + schedule.gridOffset) / Schedule.BLOCKS_PER_HOUR !in rows) continue
            val rect = grid.frame(cell.index)
            drawCell(rect, grid.radius, theme.paint(cell, snapshot.categories))
            if (cell.phase != BlockCell.Phase.CURRENT) continue
            val ring = Paint(Paint.ANTI_ALIAS_FLAG)
            ring.style = Paint.Style.STROKE
            ring.strokeWidth = max(1f, grid.gap * 0.45f)
            ring.color = theme.text.toArgb()
            drawRounded(rect.inflate(grid.gap * 0.55f), grid.radius + grid.gap * 0.55f, ring)
        }
        canvas.restore()
    }

    private fun drawCell(rect: Rect, radius: Float, fill: CellPaint) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (fill) {
            is CellPaint.Solid -> drawRounded(rect, radius, paint.apply { color = fill.color.toArgb() })
            is CellPaint.Empty -> drawRounded(rect, radius, paint.apply { color = fill.color.toArgb() })
            is CellPaint.Planned -> {
                val line = max(0.6f, rect.width * 0.1f)
                drawRounded(rect, radius, paint.apply { color = fill.color.copy(alpha = 0.18f).toArgb() })
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = line
                paint.color = fill.color.copy(alpha = 0.9f).toArgb()
                if (fill.dashed) paint.pathEffect = DashPathEffect(floatArrayOf(line * 1.6f, line * 1.2f), 0f)
                drawRounded(rect.deflate(line / 2), radius, paint)
            }
        }
    }

    private fun drawRounded(rect: Rect, radius: Float, paint: Paint) =
        canvas.drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, radius, radius, paint)

    /** What the block in progress holds: its symbol, name and color. */
    private fun nowChip(): Triple<String, ImageVector, Color> {
        val category = snapshot.currentCategory
        return when {
            snapshot.currentCell?.isOvertime == true ->
                Triple("Go to sleep", symbolIcon("moon.zzz.fill"), theme.accent)
            category != null -> Triple(category.name, symbolIcon(category.symbol), theme.color(category))
            else -> Triple("Unlogged", symbolIcon("questionmark.square.dashed"), theme.secondaryText)
        }
    }

    private fun nowChipWidth(): Float = 18 + text(11f, theme.text).measureText(nowChip().first) + 1

    private fun drawNowChip(x: Float, y: Float, room: Float) {
        val (name, icon, color) = nowChip()
        drawIcon(icon, x, y - 11.5f, 14f, color)
        drawText(name, x + 18, y, 11f, color, room - 18)
    }

    /** The day so far as one bar split like the legend, then unlogged time, then time taken from sleep. */
    private fun drawStoryBar(x: Float, y: Float, room: Float) {
        val segments = (
            snapshot.legendTotals.map { it.blocks to theme.grade(it.color).toColor() } +
                listOf(
                    snapshot.unloggedCount to theme.unloggedBlock, snapshot.pastOvertimeCount to theme.overtimeBlock)
            ).filter { it.first > 0 }
        val total = segments.sumOf { it.first }
        val free = room - 2 * (segments.size - 1)
        var left = x
        for ((blocks, color) in segments) {
            val length = free * blocks / total
            drawRounded(
                Rect(left, y, left + length, y + 10), min(3f, length / 2),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() })
            left += length + 2
        }
    }

    /** Where the day went, up to [limit] of them and as many as fit: "Work 5h 10m" in Activity, "Sitting 6h" in
     *  Body. */
    private fun drawLegend(x: Float, y: Float, room: Float, limit: Int) {
        val name = text(10f, theme.text)
        val time = text(10f, theme.secondaryText)
        var left = x
        for (total in snapshot.legendTotals.take(limit)) {
            val duration = blocksDurationText(total.blocks)
            val length = 13 + name.measureText(total.name) + time.measureText(duration)
            if (left + length > x + room) return
            drawRounded(
                Rect(left, y - 7.3f, left + 7, y - 0.3f), 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.grade(total.color).toColor().toArgb() })
            canvas.drawText(total.name, left + 10, y, name)
            canvas.drawText(duration, left + 13 + name.measureText(total.name), y, time)
            left += length + 9
        }
    }

    // Text and symbols

    private fun text(size: Float, color: Color, isBold: Boolean = false, isMono: Boolean = false): Paint {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        paint.textSize = size
        paint.color = color.toArgb()
        paint.typeface = when {
            isMono -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isBold -> Typeface.DEFAULT_BOLD
            else -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        return paint
    }

    /** One line on the baseline [y], shrunk to fit [room], or cut short when that would make it too small. */
    private fun drawText(
        string: String, x: Float, y: Float, size: Float, color: Color, room: Float, isMono: Boolean = false,
    ) {
        if (room <= 0) return
        val paint = text(size, color, isMono = isMono)
        paint.textSize = size * (room / paint.measureText(string)).coerceIn(0.7f, 1f)
        val fitting = paint.breakText(string, true, room + 0.5f, null)
        canvas.drawText(
            if (fitting < string.length) string.take(max(0, fitting - 1)).trimEnd() + "…" else string, x, y, paint)
    }

    /** [string] on one line, or broken between words over as many as it takes. */
    private fun wrapped(string: String, paint: Paint, room: Float): List<String> =
        string.split(" ").fold(emptyList()) { lines, word ->
            val longer = lines.lastOrNull()?.let { "$it $word" }
            if (longer != null && paint.measureText(longer) <= room) lines.dropLast(1) + longer else lines + word
        }

    private fun drawIcon(icon: ImageVector, x: Float, y: Float, size: Float, color: Color) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(size / icon.viewportWidth, size / icon.viewportHeight)
        drawPaths(icon.root, paint)
        canvas.restore()
    }

    /** The filled paths of a Material icon, which has no transforms. */
    private fun drawPaths(group: VectorGroup, paint: Paint) {
        for (node in group) {
            when (node) {
                is VectorGroup -> drawPaths(node, paint)
                is VectorPath -> {
                    val path = node.pathData.toPath().apply { fillType = node.pathFillType }
                    val alpha = paint.alpha
                    paint.alpha = (alpha * node.fillAlpha).toInt()
                    canvas.drawPath(path.asAndroidPath(), paint)
                    paint.alpha = alpha
                }
            }
        }
    }

    private companion object {
        /** Room left of the blocks for the hour labels. */
        const val LABEL_WIDTH = 20f
    }
}
