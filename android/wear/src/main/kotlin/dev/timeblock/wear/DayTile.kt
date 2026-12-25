package dev.timeblock.wear

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Arc
import androidx.wear.protolayout.LayoutElementBuilders.ArcLine
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.timeblock.core.BlockClock
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.shared.DayStore
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import java.time.Instant
import kotlin.math.abs

/** How many blocks ahead the tile and the complication are worked out, so neither has to be asked for each one. */
internal const val BLOCKS_AHEAD = 24

/** The day in the block starting at [start], a moment into it: right as it starts, a timer going hasn't reached it. */
internal fun DayStore.snapshotInBlock(start: Instant): DaySnapshot = snapshot(start.plusSeconds(1))

/** "142", or "−15" past bedtime. */
internal fun counterText(snapshot: DaySnapshot): String =
    snapshot.status.blocksLeft.let { if (it < 0) "−${-it}" else "$it" }

/** "142 blocks left". */
internal fun counterDescription(snapshot: DaySnapshot): String =
    "${abs(snapshot.status.blocksLeft)} ${MoodCopy.caption(snapshot.mood)}"

/** What's on now by name: an activity, nothing logged, or past bedtime, that it's time to sleep. */
internal fun nowText(snapshot: DaySnapshot): String = when {
    snapshot.currentCell?.isOvertime == true -> "Go to sleep"
    else -> snapshot.currentCategory?.name ?: "Unlogged"
}

/** The day beside the watch face: the counter and what's on now, in a ring of the day used so far. */
class DayTile : TileService() {
    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> {
        val store = DayStore(this)
        val starts = BlockClock.boundaries(Instant.now(), BLOCKS_AHEAD)
        val timeline = TimelineBuilders.Timeline.Builder()
        for ((start, end) in starts.zipWithNext()) {
            timeline.addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setValidity(
                        TimelineBuilders.TimeInterval.Builder()
                            .setStartMillis(start.toEpochMilli())
                            .setEndMillis(end.toEpochMilli())
                            .build())
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder().setRoot(layout(store.snapshotInBlock(start))).build())
                    .build())
        }
        return Futures.immediateFuture(
            TileBuilders.Tile.Builder()
                .setResourcesVersion("1")
                .setFreshnessIntervalMillis(60 * 60 * 1000)
                .setTileTimeline(timeline.build())
                .build())
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    internal fun layout(snapshot: DaySnapshot): LayoutElementBuilders.LayoutElement {
        val theme = MoodTheme(snapshot.mood, isDark = true)
        val status = snapshot.status
        val awake = maxOf(1, status.schedule.awakeBlocks)
        val used = 360f * (status.blocksUsed.toFloat() / awake).coerceIn(0f, 1f)
        val category = snapshot.currentCategory
        val now = nowText(snapshot)
        val color = when {
            snapshot.currentCell?.isOvertime == true -> theme.accent
            category != null -> theme.color(category)
            else -> theme.secondaryText
        }
        val open = ModifiersBuilders.Clickable.Builder()
            .setId("open")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MainActivity::class.java.name)
                            .build())
                    .build())
            .build()
        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(open)
                    .setSemantics(
                        ModifiersBuilders.Semantics.Builder()
                            .setContentDescription("${counterDescription(snapshot)}, now $now")
                            .build())
                    .setPadding(ModifiersBuilders.Padding.Builder().setAll(dp(6f)).build())
                    .build())
            .addContent(ring(360f, theme.emptyBlock))
            .apply {
                // Before waking none of the day is used, and an arc of nothing would still be a dot.
                if (used > 0) {
                    addContent(ring(used, if (snapshot.mood >= Mood.UNEASY) theme.overtimeBlock else theme.accent))
                }
            }
            .addContent(
                Column.Builder()
                    .addContent(
                        text(counterText(snapshot), 44f, if (snapshot.mood == Mood.CALM) theme.text else theme.accent))
                    .addContent(text(MoodCopy.caption(snapshot.mood), 13f, theme.secondaryText))
                    .addContent(text(now, 15f, color))
                    .build())
            .build()
    }

    /** An arc from the top, [length] degrees round. */
    private fun ring(length: Float, color: Color) = Arc.Builder()
        .setAnchorAngle(degrees(0f))
        .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
        .addContent(
            ArcLine.Builder().setLength(degrees(length)).setThickness(dp(7f)).setColor(argb(color.toArgb())).build())
        .build()

    private fun text(string: String, size: Float, color: Color) = Text.Builder()
        .setText(string)
        .setFontStyle(
            FontStyle.Builder()
                .setSize(sp(size))
                .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                .setColor(argb(color.toArgb()))
                .build())
        .build()
}
