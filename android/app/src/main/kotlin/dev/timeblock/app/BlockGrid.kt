package dev.timeblock.app

import android.os.SystemClock
import android.view.PointerIcon as SystemPointerIcon
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.timeblock.core.BlockCell
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.Target
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.GridLayout
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Two taps on one block within this long select that block alone. */
private const val DOUBLE_TAP_MILLIS = 400L

/** Rows of the whole day: clock hours, the first and last ones partly filled when the day starts or ends off the
 *  hour. */
fun rowCount(snapshot: DaySnapshot): Int {
    val slots = snapshot.status.schedule.gridOffset + snapshot.cells.size
    return (slots + Schedule.BLOCKS_PER_HOUR - 1) / Schedule.BLOCKS_PER_HOUR
}

/** How big the day's grid is with blocks of a given size, for what's laid out around it. */
class GridMetrics(snapshot: DaySnapshot) {
    val rows = Span(0, rowCount(snapshot))
    val rowsAfterGaps = snapshot.grid.rowsAfterGaps(snapshot.status.schedule, rows.count)
    val blocksPerGroup = snapshot.grid.blocksPerGroup
    private val offset = snapshot.status.schedule.gridOffset
    private val hasMinuteLabels = snapshot.grid.labeledMinutes.isNotEmpty()

    /** Room above the blocks for the minute labels, which stop growing with them. */
    fun header(side: Dp): Dp = if (hasMinuteLabels) minOf(side, 16.dp) else 0.dp

    fun width(side: Dp): Dp = LABEL_WIDTH + side * GridLayout.blocksWide(blocksPerGroup)

    fun blocksHeight(side: Dp): Dp = side * GridLayout.blocksHigh(rows, rowsAfterGaps)

    fun height(side: Dp): Dp = blocksHeight(side) + header(side)

    /** The biggest blocks that fit in [width], and in [height]. */
    fun sideFitting(width: Dp): Dp = (width - LABEL_WIDTH) / GridLayout.blocksWide(blocksPerGroup)

    fun sideFittingHeight(height: Dp): Dp =
        (height - if (hasMinuteLabels) 16.dp else 0.dp) / GridLayout.blocksHigh(rows, rowsAfterGaps)

    fun layout(size: Size, labelWidth: Float) =
        GridLayout(size, rows, offset, labelWidth, blocksPerGroup, rowsAfterGaps)

    companion object {
        /** Room left of the blocks for the hour labels. */
        val LABEL_WIDTH = 24.dp
    }
}

/**
 * The day as rows of clock hours, 12 five-minute blocks per row, split and labeled as `DaySnapshot.grid` says: the
 * Swift app's `BlockGridView`. A wake time of 08:30 starts halfway along the "08" row.
 *
 * A tap selects the run it lands on (one activity's, a card's of a stack, or a gap), a second tap on the same block
 * just that block, and a drag the blocks it crosses. A tap inside the selection, or a drag over exactly it again,
 * drops it. A run of one activity has a handle at each end to drag it longer or shorter, and a drag inside a selection
 * holding something moves it; the blocks show what they'd end up as until it's let go. A long press, or a right click,
 * opens a menu to clear. In a day that [scrolls], a finger going up or down from anywhere else scrolls it.
 */
@Composable
fun BlockGrid(
    model: DayModel,
    snapshot: DaySnapshot,
    theme: MoodTheme,
    side: Dp,
    /** The horror's clock, read as the blocks are drawn. */
    time: State<Double>,
    scrolls: Boolean,
    modifier: Modifier = Modifier,
    /** Where the label may reach, in the window. */
    labelBounds: () -> Rect?,
    /** Shown floating just above the first block it's about; [isStill] over a selection that isn't being dragged. */
    label: @Composable (edit: GridEdit, range: Span, isStill: Boolean) -> Unit,
) {
    val metrics = remember(snapshot) { GridMetrics(snapshot) }
    val density = LocalDensity.current
    val labelWidth = with(density) { GridMetrics.LABEL_WIDTH.toPx() }
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()

    var drag by remember { mutableStateOf<GridDrag?>(null) }
    var hovered by remember { mutableStateOf<Pair<Int, String?>?>(null) }
    var isOverHandle by remember { mutableStateOf(false) }
    // Where the label is across the grid: it follows the pointer, but stays still over a selection.
    var labelX by remember { mutableFloatStateOf(0f) }
    var menu by remember { mutableStateOf<Pair<Offset, Target>?>(null) }

    val edit = GridEdit(
        snapshot, model.selection, model.selectedLayer, drag,
        hovered?.first.takeIf { !isOverHandle }, hovered?.second.takeIf { !isOverHandle })
    val currentEdit by rememberUpdatedState(edit)
    val currentMetrics by rememberUpdatedState(metrics)
    val currentScrolls by rememberUpdatedState(scrolls)

    /** Opens the menu for what's at [point], if there's anything there to clear. */
    fun openMenu(point: Offset, layout: GridLayout): Boolean {
        val shown = currentEdit
        val index = layout.index(point, shown.snapshot.cells.size, clamped = false) ?: return false
        val target = shown.snapshot.clearable(
            index, shown.selection, shown.selectedLayer, shown.layerAt(point, index, layout)) ?: return false
        menu = point to target
        return true
    }

    val icon = when {
        drag is GridDrag.Moving -> SystemPointerIcon.TYPE_GRABBING
        drag is GridDrag.Resizing || isOverHandle -> SystemPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW
        edit.isMovable && hovered?.first?.let { it in model.selection!! } == true -> SystemPointerIcon.TYPE_GRAB
        else -> SystemPointerIcon.TYPE_ARROW
    }

    Box(
        modifier
            .padding(top = metrics.header(side))
            .size(metrics.width(side), metrics.blocksHeight(side))
            .gridSemantics(model, snapshot)
            .pointerHoverIcon(PointerIcon(icon))
            .pointerInput(Unit) {
                // The mouse, before the touches: what it's over, and its right button.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.first()
                        if (change.type != PointerType.Mouse) continue
                        val layout = currentMetrics.layout(Size(size.width.toFloat(), size.height.toFloat()), labelWidth)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            if (openMenu(change.position, layout)) change.consume()
                            continue
                        }
                        if (event.type == PointerEventType.Exit) {
                            hovered = null
                            isOverHandle = false
                        } else {
                            val shown = currentEdit
                            val index = layout.index(change.position, shown.snapshot.cells.size, clamped = false)
                            hovered = index?.let { it to shown.layerAt(change.position, it, layout) }
                            isOverHandle = drag == null &&
                                shown.handleAt(change.position, layout, layout.side * 0.28f + 5.dp.toPx()) != null
                            if (shown.selection == null) labelX = change.position.x
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                var lastTap: Pair<Int, Long>? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val isMouse = down.type == PointerType.Mouse
                    if (isMouse && currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
                    val edit = currentEdit
                    val selection = edit.selection
                    val count = edit.snapshot.cells.size
                    val layout = currentMetrics.layout(Size(size.width.toFloat(), size.height.toFloat()), labelWidth)
                    val start = layout.index(down.position, count, clamped = false)
                    val reach = if (isMouse) layout.side * 0.28f + 5.dp.toPx() else 24.dp.toPx()
                    val handle = edit.handleAt(down.position, layout, reach)
                    // Off the blocks, it's the day's to take, which drops the selection.
                    if (start == null && handle == null) return@awaitEachGesture
                    down.consume()
                    val slop = if (isMouse) 3.dp.toPx() else viewConfiguration.touchSlop
                    var waitsForMenu = !isMouse
                    var isUp = false
                    try {
                        while (true) {
                            val event = if (waitsForMenu && drag == null) {
                                val held = SystemClock.uptimeMillis() - down.uptimeMillis
                                withTimeoutOrNull(max(1, viewConfiguration.longPressTimeoutMillis - held)) {
                                    awaitPointerEvent()
                                }
                            } else {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                // A long press opens the menu, and the rest of the touch is its.
                                waitsForMenu = false
                                if (!openMenu(down.position, layout)) continue
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                do {
                                    val rest = awaitPointerEvent()
                                    rest.changes.forEach { it.consume() }
                                } while (rest.changes.any { it.pressed })
                                return@awaitEachGesture
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                            // Taken by something else, such as a scroll.
                            if (change.isConsumed) return@awaitEachGesture
                            if (!change.pressed) {
                                change.consume()
                                isUp = true
                                break
                            }
                            val moved = change.position - down.position
                            if (drag == null) {
                                if (moved.getDistance() <= slop) continue
                                drag = when {
                                    handle != null && selection != null -> GridDrag.Resizing(handle, selection)
                                    start == null -> return@awaitEachGesture
                                    edit.isMovable && start in selection!! -> GridDrag.Moving(start, 0)
                                    currentScrolls && !isMouse && abs(moved.y) > abs(moved.x) -> return@awaitEachGesture
                                    else -> GridDrag.Selecting(start, start)
                                }
                            }
                            change.consume()
                            labelX = change.position.x
                            val index = layout.index(change.position, count, clamped = true) ?: continue
                            drag = when (val going = drag) {
                                is GridDrag.Selecting -> going.copy(end = index)
                                // It stops at either end of the day.
                                is GridDrag.Moving -> going.copy(
                                    offset = (index - going.from).coerceIn(
                                        -selection!!.lowerBound, max(-selection.lowerBound, count - selection.upperBound)))
                                // Drag an end past the other and it stops there: a run is at least one block.
                                is GridDrag.Resizing -> going.copy(
                                    range = when (going.end) {
                                        SelectionEnd.START ->
                                            Span(min(index, selection!!.upperBound - 1), selection.upperBound)
                                        SelectionEnd.END ->
                                            Span(selection!!.lowerBound, max(index + 1, selection.lowerBound + 1))
                                    })
                                null -> null
                            }
                        }
                        val done = drag
                        drag = null
                        if (!isUp) return@awaitEachGesture
                        when (done) {
                            is GridDrag.Moving -> if (done.offset != 0) model.move(done.offset)
                            is GridDrag.Resizing -> if (done.range != selection) model.resize(done.range)
                            is GridDrag.Selecting -> model.select(done.range.takeIf { it != selection })
                            null -> if (start != null) {
                                labelX = down.position.x
                                val isDouble = lastTap?.let { (index, at) ->
                                    index == start && down.uptimeMillis - at < DOUBLE_TAP_MILLIS
                                } ?: false
                                lastTap = if (isDouble) null else start to down.uptimeMillis
                                val card = edit.layerAt(down.position, start, layout)
                                // A card of a stack: its activity's run, or nothing when that's what was selected.
                                val target = edit.snapshot.target(start, card)
                                when {
                                    isDouble -> model.select(Span(start, start + 1))
                                    card != null && Target(selection ?: Span.empty, edit.selectedLayer) == target ->
                                        model.select(null)
                                    card == null && selection != null && start in selection -> model.select(null)
                                    else -> model.select(target.range, target.layer)
                                }
                            }
                        }
                    } finally {
                        drag = null
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawGridLabels(edit, theme, metrics.layout(size, labelWidth), measurer)
        }
        Canvas(Modifier.fillMaxSize()) {
            drawBlocks(edit, theme, metrics.layout(size, labelWidth), time.value)
        }
        CurrentRing(snapshot, theme) { metrics.layout(it, labelWidth) }
        val labeled = edit.labeled
        if (labeled != null && menu == null) {
            FloatingLabel(
                labeled, labelX, labelBounds, layoutOf = { metrics.layout(it, labelWidth) },
            ) { label(edit, labeled, drag == null && labeled == model.selection) }
        }
        menu?.let { (point, target) ->
            Box(Modifier.offset { IntOffset(point.x.roundToInt(), point.y.roundToInt()) }) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = null }) {
                    DropdownMenuItem(
                        text = { Text("Clear Blocks") },
                        leadingIcon = { Icon(symbolIcon("eraser"), null) },
                        onClick = {
                            menu = null
                            model.clear(target.range, target.layer)
                        })
                }
            }
        }
    }
}

/** What the grid is and what's selected, said aloud, with actions to go through the day a stretch at a time, as the
 *  blocks themselves are only drawn. */
private fun Modifier.gridSemantics(model: DayModel, snapshot: DaySnapshot): Modifier = semantics {
    val cells = snapshot.cells
    val selection = model.selection
    contentDescription = "The day's blocks, ${rangeText(snapshot, Span(0, cells.size))}"
    stateDescription = selection?.let { describe(snapshot, it, model.selectedLayer) } ?: "Nothing selected"
    if (cells.isEmpty()) return@semantics
    val select = { index: Int ->
        val target = snapshot.target(index.coerceIn(0, cells.lastIndex))
        model.select(target.range, target.layer)
        true
    }
    customActions = listOf(
        CustomAccessibilityAction("Select the next stretch") {
            select(selection?.upperBound ?: snapshot.status.currentIndex ?: 0)
        },
        CustomAccessibilityAction("Select the previous stretch") {
            select((selection?.lowerBound ?: snapshot.status.currentIndex ?: 1) - 1)
        },
    )
}

/** [content] just above the first block of [range], on the top row too, where it floats over what's above the grid, or
 *  under the last one where there's no room above. Across, it's centered on [x] in the grid, but always inside
 *  [bounds]. */
@Composable
private fun FloatingLabel(
    range: Span, x: Float, bounds: () -> Rect?, layoutOf: (Size) -> GridLayout, content: @Composable () -> Unit,
) {
    Layout(content, Modifier.fillMaxSize()) { measurables, constraints ->
        val room = bounds()
        val widest = room?.width?.toInt()?.coerceAtLeast(0) ?: constraints.maxWidth
        val placeable = measurables.first().measure(Constraints(maxWidth = widest))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val grid = layoutOf(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))
            val origin = coordinates?.positionInRoot() ?: Offset.Zero
            val left = room?.let { it.left - origin.x } ?: 0f
            val right = room?.let { it.right - origin.x } ?: constraints.maxWidth.toFloat()
            val top = room?.let { it.top - origin.y } ?: Float.NEGATIVE_INFINITY
            val above = grid.frame(range.lowerBound).top - grid.gap - placeable.height
            val below = grid.frame(range.upperBound - 1).bottom + grid.gap
            val isRoomBelow = room == null || below + placeable.height <= room.bottom - origin.y
            placeable.place(
                (x - placeable.width / 2f).coerceIn(left, max(left, right - placeable.width)).roundToInt(),
                (if (above < top && isRoomBelow) below else max(top, above)).roundToInt(),
                zIndex = 1f)
        }
    }
}

/** The ring around the block in progress, brightening and dimming on its own so the rest of the grid stays still. */
@Composable
private fun CurrentRing(snapshot: DaySnapshot, theme: MoodTheme, layoutOf: (Size) -> GridLayout) {
    val index = snapshot.cells.firstOrNull { it.phase == BlockCell.Phase.CURRENT }?.index ?: return
    val pulse = if (reducesMotion()) {
        remember { mutableFloatStateOf(1f) }
    } else {
        rememberInfiniteTransition(label = "ring").animateFloat(
            initialValue = 1f, targetValue = 0.1f,
            animationSpec = infiniteRepeatable(tween(780), RepeatMode.Reverse), label = "pulse")
    }
    Canvas(Modifier.fillMaxSize()) {
        val grid = layoutOf(size)
        val ring = grid.frame(index).inflate(grid.gap * 0.55f)
        drawRoundRect(
            theme.text.copy(alpha = theme.text.alpha * pulse.value), ring.topLeft, ring.size,
            CornerRadius(grid.radius + grid.gap * 0.55f), style = Stroke(max(1f, grid.gap * 0.45f)))
    }
}
