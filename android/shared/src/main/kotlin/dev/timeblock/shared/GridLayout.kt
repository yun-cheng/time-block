package dev.timeblock.shared

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span

/** Where the grid's blocks go in a space of a given size, in pixels: TimeBlockUI's `GridLayout`. */
class GridLayout(
    size: Size,
    val rows: Span,
    val offset: Int,
    labelWidth: Float,
    /** Blocks between the wider gaps, or null for none. */
    val blocksPerGroup: Int?,
    /** Rows with a wider gap above them, counted from the first row of the day. */
    val rowsAfterGaps: Set<Int>,
) {
    val side: Float
    val gap: Float
    val radius: Float
    val gridWidth: Float
    val originX: Float
    val originY: Float

    init {
        val blocksWide = blocksWide(blocksPerGroup)
        side = minOf((size.width - labelWidth) / blocksWide, size.height / blocksHigh(rows, rowsAfterGaps))
        gap = side * GAP_RATIO
        radius = side * 0.28f
        gridWidth = side * blocksWide
        originX = labelWidth + (size.width - labelWidth - gridWidth) / 2
        originY = 0f
    }

    fun frame(index: Int): Rect {
        val slot = index + offset
        val left = x(ofColumn = slot % Schedule.BLOCKS_PER_HOUR)
        val top = y(ofRow = slot / Schedule.BLOCKS_PER_HOUR)
        return Rect(left, top, left + side, top + side)
    }

    /** The top edge of the blocks in [ofRow], counted from the first row of the day. */
    fun y(ofRow: Int): Float {
        val groupGaps = rowsAfterGaps.count { it > rows.lowerBound && it <= ofRow }
        return originY + (ofRow - rows.lowerBound) * (side + gap) + groupGaps * side * GROUP_GAP_RATIO
    }

    /** The gap above [row]: wider when the settings put one there. */
    fun gapBeforeRow(row: Int): Float =
        if (row > rows.lowerBound && row in rowsAfterGaps) gap + side * GROUP_GAP_RATIO else gap

    /** The left edge of the blocks in [ofColumn]. */
    fun x(ofColumn: Int): Float {
        val groupGaps = blocksPerGroup?.let { ofColumn / it } ?: 0
        return originX + ofColumn * (side + gap) + groupGaps * side * GROUP_GAP_RATIO
    }

    /** The gap to the left of [column]: wider when it starts a group. */
    fun gapBeforeColumn(column: Int): Float {
        val perGroup = blocksPerGroup ?: return gap
        return if (column > 0 && column % perGroup == 0) gap + side * GROUP_GAP_RATIO else gap
    }

    /**
     * The block under [point], out of [count]. Unclamped, points off the blocks give null; clamped, they give the
     * nearest block, so a drag can run past the grid's edge.
     */
    fun index(point: Offset, count: Int, clamped: Boolean): Int? {
        val columns = Schedule.BLOCKS_PER_HOUR
        // Each block reaches halfway across the gaps on either side of it.
        val column = if (point.x < originX - gap / 2) {
            -1
        } else {
            (0 until columns).firstOrNull { point.x < x(it) + side + gapBeforeColumn(it + 1) / 2 } ?: columns
        }
        val row = if (point.y < originY - gap / 2) {
            -1
        } else {
            rows.firstOrNull { point.y < y(it) + side + gapBeforeRow(it + 1) / 2 }?.let { it - rows.lowerBound }
                ?: rows.count
        }
        if (!clamped && (column !in 0 until columns || row !in 0 until rows.count)) return null
        val slot = (row.coerceIn(0, rows.count - 1) + rows.lowerBound) * columns + column.coerceIn(0, columns - 1)
        val index = slot - offset
        if (clamped) return if (count > 0) index.coerceIn(0, count - 1) else null
        return if (index in 0 until count) index else null
    }

    companion object {
        const val GAP_RATIO = 0.24f

        /** How much wider the gaps between groups of blocks are. */
        const val GROUP_GAP_RATIO = 0.3f

        /** How many blocks wide a row is, its gaps included. */
        fun blocksWide(blocksPerGroup: Int?): Float {
            val columns = Schedule.BLOCKS_PER_HOUR
            val groupGaps = blocksPerGroup?.let { (columns - 1) / it } ?: 0
            return columns + (columns - 1) * GAP_RATIO + groupGaps * GROUP_GAP_RATIO
        }

        /** How many blocks high [rows] are, their gaps included. */
        fun blocksHigh(rows: Span, rowsAfterGaps: Set<Int>): Float {
            val count = maxOf(1, rows.count)
            val groupGaps = rowsAfterGaps.count { it > rows.lowerBound && it in rows }
            return count + (count - 1) * GAP_RATIO + groupGaps * GROUP_GAP_RATIO
        }
    }
}
