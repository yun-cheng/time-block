package dev.timeblock.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Span
import dev.timeblock.core.Target
import dev.timeblock.shared.GridLayout
import kotlin.math.max
import kotlin.math.min

/** An end of the selection, which its handle drags. */
enum class SelectionEnd { START, END }

/** What a drag on the grid is doing. */
sealed interface GridDrag {
    /** Picking out blocks, from the first touched to the last. */
    data class Selecting(val start: Int, val end: Int) : GridDrag {
        val range: Span get() = Span(min(start, end), max(start, end) + 1)
    }

    /** Dragging an end of the selection, and the blocks it would cover now. */
    data class Resizing(val end: SelectionEnd, val range: Span) : GridDrag

    /** Moving the selection: the block the drag began on, and how many blocks along it is. */
    data class Moving(val from: Int, val offset: Int) : GridDrag
}

/**
 * The grid's selection with what's being done to it, and what the blocks would end up as: what `BlockGridView` works
 * out from its state. It holds no state of its own, so drawing and touches read the same thing.
 */
class GridEdit(
    val snapshot: DaySnapshot,
    val selection: Span?,
    /** The one activity of the selected blocks picked out, or null for all they hold. */
    val selectedLayer: String?,
    val drag: GridDrag? = null,
    /** The block under the mouse, and the card of its stack. */
    val hovered: Int? = null,
    val hoveredLayer: String? = null,
) {
    private val cells get() = snapshot.cells
    private val day = Span(0, cells.size)

    private val resizing = drag as? GridDrag.Resizing
    private val moving = drag as? GridDrag.Moving
    val dragged: Span? = (drag as? GridDrag.Selecting)?.range

    /** Where the selection being moved would land. */
    private val moved: Span? = if (moving != null) selection?.shifted(moving.offset) else null

    /** The blocks an edit being dragged is put on: where a dragged end or a moved selection would put it. */
    val edited: Span? = resizing?.range ?: moved

    /** Whether dragging inside the selection moves it: it holds something logged. */
    val isMovable: Boolean = selection != null && snapshot.isLogged(selection)

    /** The activity the selection holds throughout, when it's logged as that alone, so its ends can be dragged. */
    val resizableCategory: String? = run {
        val range = selection?.takeIf { !it.isEmpty && it in day } ?: return@run null
        if (selectedLayer != null) {
            return@run selectedLayer.takeIf { layer -> range.all { cells[it].layer(layer) != null } }
        }
        val category = cells[range.lowerBound].categoryID ?: return@run null
        category.takeIf { range.all { cells[it].categoryIDs == listOf(category) } }
    }

    /** The blocks with handles: the selection, or what it's being dragged to. None while it's being moved. */
    val handled: Span? = when {
        moving != null -> null
        resizing != null -> resizing.range
        else -> selection.takeIf { resizableCategory != null && drag == null }
    }

    /** What the mouse is over: the run of the card under it, the whole selection when over it, or what a click would
     *  pick out. */
    val hoveredTarget: Target? = hovered?.takeIf { it in cells.indices }?.let { index ->
        val isSelected = selection != null && index in selection
        when {
            hoveredLayer != null && isSelected && selectedLayer == hoveredLayer -> Target(selection!!, hoveredLayer)
            hoveredLayer != null -> snapshot.target(index, hoveredLayer)
            isSelected -> Target(selection!!, selectedLayer)
            else -> snapshot.target(index)
        }
    }

    /** Blocks the label describes: the drag in progress, else the selection, else what the mouse is over. */
    val labeled: Span? = (edited ?: dragged ?: selection ?: hoveredTarget?.range)?.takeIf { !it.isEmpty && it in day }

    /** The one activity the label describes, when it's about one card of a stack. */
    val labeledLayer: String? = when {
        edited != null -> selectedLayer
        dragged != null -> null
        selection != null -> selectedLayer
        else -> hoveredTarget?.layer
    }

    /** What each block an edit being dragged would change ends up holding: its activities, or none once emptied. */
    private val preview: Map<Int, List<BlockCell.Layer>> = buildMap {
        val range = selection?.clamped(day) ?: return@buildMap
        val category = resizableCategory
        if (moving != null && moved != null) {
            if (selectedLayer == null) {
                for (index in range) put(index, emptyList())
                for (index in moved) cells.getOrNull(index - moving.offset)?.let { put(index, it.layers) }
            } else {
                // Only that activity moves, onto what the blocks it lands on hold.
                for (index in range) put(index, cells[index].layers.filter { it.categoryID != selectedLayer })
                for (index in moved.clamped(day)) {
                    val others = (this[index] ?: cells[index].layers).filter { it.categoryID != selectedLayer }
                    put(index, others + listOfNotNull(cells.getOrNull(index - moving.offset)?.layer(selectedLayer)))
                }
            }
        } else if (resizing != null && category != null) {
            if (selectedLayer != null) {
                for (index in range) put(index, cells[index].layers.filter { it.categoryID != category })
                val resized = cells[range.lowerBound].layer(category) ?: BlockCell.Layer(category)
                for (index in resizing.range.clamped(day)) {
                    val others = (this[index] ?: cells[index].layers).filter { it.categoryID != category }
                    put(index, others + resized)
                }
            } else {
                for (index in range) put(index, emptyList())
                for (index in resizing.range) put(index, listOf(BlockCell.Layer(category)))
            }
        }
    }

    /** A block as it's drawn: an edit being dragged over it shows what it would end up as. */
    fun shown(cell: BlockCell): BlockCell = preview[cell.index]?.let(cell::holding) ?: cell

    /** Whether block [index]'s stack of [depth] cards is spread apart: under the mouse, and while one of its cards is
     *  the selection, so each can be tapped, its ends dragged included. Not while moving. */
    fun isSpread(index: Int, depth: Int): Boolean = when {
        depth < 2 || moving != null -> false
        resizing != null -> selectedLayer != null && index in resizing.range
        else -> index == hovered || (selectedLayer != null && selection != null && index in selection)
    }

    /** The card of block [index] under [point], by activity, with its stack spread apart. Null over a block holding
     *  one activity or none. */
    fun layerAt(point: Offset, index: Int, layout: GridLayout): String? {
        val shown = cells.getOrNull(index)?.layers?.takeLast(MAX_CARDS) ?: return null
        if (shown.size < 2) return null
        val cards = cards(layout.frame(index), shown.size, spread = true)
        return cards.zip(shown).lastOrNull { (card, _) -> card.inflate(1f).contains(point) }?.second?.categoryID
            ?: shown.last().categoryID
    }

    /** Where [layer]'s card in block [index] is drawn, or the whole block when it isn't in a stack. */
    private fun frame(layer: String?, index: Int, layout: GridLayout): Rect {
        val rect = layout.frame(index)
        val cell = cells.getOrNull(index) ?: return rect
        val shown = shown(cell).layers.takeLast(MAX_CARDS)
        val level = shown.indexOfFirst { it.categoryID == layer }
        if (shown.size < 2 || level < 0) return rect
        return cards(rect, shown.size, isSpread(index, shown.size))[level]
    }

    /** The middle of the knob on each end of the handled blocks: on the top-left corner of the first and the
     *  bottom-right corner of the last, like the ends of selected text that runs over several lines. */
    fun handlePoints(layout: GridLayout): Pair<Offset, Offset>? {
        val range = handled ?: return null
        val first = frame(resizableCategory, range.lowerBound, layout)
        val last = frame(resizableCategory, range.upperBound - 1, layout)
        val inset = layout.radius * 0.3f
        return Offset(first.left + inset, first.top + inset) to Offset(last.right - inset, last.bottom - inset)
    }

    /** The selection end whose handle is under [point], the nearer one, within [reach] of it; less far inside the
     *  selection, which leaves room to press there and move it. */
    fun handleAt(point: Offset, layout: GridLayout, reach: Float): SelectionEnd? {
        val (start, end) = handlePoints(layout) ?: return null
        val inside = layout.index(point, cells.size, clamped = false)?.let { selection != null && it in selection } == true
        val limit = if (inside) min(reach, max(layout.side * 0.5f, knobDiameter(layout) / 2)) else reach
        val toStart = (point - start).getDistance()
        val toEnd = (point - end).getDistance()
        return when {
            min(toStart, toEnd) > limit -> null
            toEnd <= toStart -> SelectionEnd.END
            else -> SelectionEnd.START
        }
    }

    companion object {
        /** The most activities of a stack drawn. */
        const val MAX_CARDS = 3

        fun knobDiameter(layout: GridLayout): Float = layout.side * 0.55f

        /**
         * Where each drawn layer of a block goes, bottom first: cards of one size, the top one at the bottom right and
         * each under it a step up and to the left. Spread apart, they step further and reach a little past the block,
         * so each is easy to tap.
         */
        fun cards(rect: Rect, count: Int, spread: Boolean): List<Rect> {
            if (count < 2) return listOf(rect)
            val step = rect.width * 0.26f / (count - 1)
            val size = rect.width - step * (count - 1)
            val stride = if (spread) step * 1.7f else step
            val span = size + stride * (count - 1)
            return (0 until count).map { level ->
                val left = rect.center.x - span / 2 + stride * level
                val top = rect.center.y - span / 2 + stride * level
                Rect(left, top, left + size, top + size)
            }
        }
    }
}
