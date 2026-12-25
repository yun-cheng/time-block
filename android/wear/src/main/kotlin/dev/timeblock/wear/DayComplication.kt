package dev.timeblock.wear

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import dev.timeblock.core.BlockClock
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.SampleDay
import dev.timeblock.core.Schedule
import dev.timeblock.shared.DayStore
import java.time.Instant

/** The blocks left on a watch face, as a number or as a gauge of the day left. */
class DayComplication : ComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        data(SampleDay.snapshot(Schedule.standard, nowMinute = 13 * 60), type)

    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        val at = Instant.now()
        val starts = BlockClock.boundaries(at, BLOCKS_AHEAD)
        val snapshots = DayStore(this).snapshots(listOf(at) + starts.dropLast(1))
        val now = data(snapshots.first(), request.complicationType)
        if (now == null) return listener.onComplicationData(null)
        val entries = starts.zipWithNext().zip(snapshots.drop(1)).mapNotNull { (block, snapshot) ->
            data(snapshot, request.complicationType)
                ?.let { TimelineEntry(TimeInterval(block.first, block.second), it) }
        }
        listener.onComplicationDataTimeline(ComplicationDataTimeline(now, entries))
    }

    private fun data(snapshot: DaySnapshot, type: ComplicationType): ComplicationData? {
        val text = PlainComplicationText.Builder(counterText(snapshot)).build()
        val title = PlainComplicationText.Builder("blocks").build()
        val description = PlainComplicationText.Builder(counterDescription(snapshot)).build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, description)
                .setTitle(title)
                .setTapAction(open)
                .build()
            ComplicationType.RANGED_VALUE -> {
                val awake = maxOf(1, snapshot.status.schedule.awakeBlocks)
                RangedValueComplicationData.Builder(
                    value = snapshot.status.blocksLeft.coerceIn(0, awake).toFloat(), min = 0f, max = awake.toFloat(),
                    contentDescription = description)
                    .setText(text)
                    .setTitle(title)
                    .setTapAction(open)
                    .build()
            }
            else -> null
        }
    }
}
