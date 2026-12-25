package dev.timeblock.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.edit
import dev.timeblock.app.MainActivity
import dev.timeblock.app.R
import dev.timeblock.core.BlockClock
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Track
import dev.timeblock.shared.DayStore
import dev.timeblock.shared.MoodCopy
import java.time.Instant
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The home screen widget: a picture of the day, drawn again as each block starts, when the app changes the day, and
 * when it's resized. Tapping it opens the app.
 */
class DayWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_BLOCK) redraw(context) else super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = redraw(context)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle,
    ) = redraw(context)

    override fun onDeleted(context: Context, ids: IntArray) {
        preferences(context).edit { for (id in ids) remove(id.toString()) }
    }

    /** Restored from a backup, as to a new phone, the widgets have new ids: each keeps the view picked for it. */
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val picked = oldIds.map { preferences(context).getString(it.toString(), null) }
        preferences(context).edit {
            for (id in oldIds) remove(id.toString())
            for ((id, name) in newIds.zip(picked)) if (name != null) putString(id.toString(), name)
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(blockIntent(context))
    }

    /** Reads the day and draws it off the main thread, which the system waits for. */
    private fun redraw(context: Context) {
        val pending = goAsync()
        thread {
            try {
                update(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_BLOCK = "dev.timeblock.app.widget.BLOCK"

        /** Corners of the widget before Android 12, which rounds them itself. */
        private const val CORNER_RADIUS = 20f

        /** Draws every widget again from what's saved, and sets the next time to. One at a time, so a drawing begun
         *  before a change doesn't end up over the one after it. */
        @Synchronized
        fun update(context: Context, at: Instant = Instant.now()) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, DayWidget::class.java))
            if (ids.isEmpty()) return
            val store = DayStore(context)
            val snapshots = HashMap<Track, DaySnapshot>()
            for (id in ids) {
                val track = track(context, id)
                val snapshot = snapshots.getOrPut(track) { store.snapshot(at, track) }
                manager.updateAppWidget(id, views(context, snapshot, manager.getAppWidgetOptions(id)))
            }
            snapshots.values.firstOrNull()?.let { setAlarm(context, it, at) }
        }

        /** The view widget [id] shows, picked in its settings: Activity until it is. */
        fun track(context: Context, id: Int): Track =
            preferences(context).getString(id.toString(), null)?.let { name -> Track.entries.find { it.name == name } }
                ?: Track.ACTIVITY

        fun setTrack(context: Context, id: Int, track: Track) =
            preferences(context).edit { putString(id.toString(), track.name) }

        private fun preferences(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

        /** Upright and, where it differs, sideways, for the home screen to choose from as it turns. */
        private fun views(context: Context, snapshot: DaySnapshot, options: Bundle): RemoteViews {
            fun size(width: String, height: String) =
                options.getInt(width).takeIf { it > 0 }?.toFloat()?.let { w ->
                    options.getInt(height).takeIf { it > 0 }?.toFloat()?.let { w to it }
                } ?: (330f to 160f)
            val upright = size(
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val sideways = size(
                AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val sizes = setOf(upright, sideways)
            // The pictures of one widget can take up to 1.5 screens of pixels between them, all told.
            val screen = context.resources.displayMetrics
            val pictures = if (snapshot.mood <= Mood.WIND_DOWN) 2 else 1
            val area = sizes.sumOf { (it.first * it.second).toDouble() } * pictures
            val scale = min(
                screen.density, sqrt(1.3 * screen.widthPixels * screen.heightPixels / area).toFloat())
            val portrait = views(context, snapshot, upright, scale)
            return if (sizes.size == 1) portrait else RemoteViews(views(context, snapshot, sideways, scale), portrait)
        }

        private fun views(
            context: Context, snapshot: DaySnapshot, size: Pair<Float, Float>, scale: Float,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_day)
            val corners = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) CORNER_RADIUS else 0f
            val draw = { isDark: Boolean ->
                WidgetDrawing(snapshot, isDark, size.first, size.second, scale).bitmap(corners)
            }
            // Light and dark both go along, and the home screen's own layout shows the one for its mode. Past bedtime
            // they're the same picture, sent once. Neither is hidden here: the home screen keeps the views it has, so
            // that would last into the day after.
            val light = draw(false)
            views.setImageViewBitmap(R.id.widget_light, light)
            views.setImageViewBitmap(R.id.widget_dark, if (snapshot.mood <= Mood.WIND_DOWN) draw(true) else light)
            views.setContentDescription(android.R.id.background, description(snapshot))
            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            return views
        }

        /** "142 blocks left, now Work". */
        fun description(snapshot: DaySnapshot): String {
            val now = when {
                snapshot.currentCell?.isOvertime == true -> null
                else -> snapshot.currentCategory?.name
            }
            return "${abs(snapshot.status.blocksLeft)} ${MoodCopy.caption(snapshot.mood)}" +
                if (now == null) "" else ", now $now"
        }

        /** Draws the widgets again when the next block starts, or when the day does. It doesn't wake the device: a
         *  widget nobody sees can wait. */
        private fun setAlarm(context: Context, snapshot: DaySnapshot, at: Instant) {
            val status = snapshot.status
            val block = BlockClock.boundaries(at, 1).last()
            val next = if (status.currentIndex == null) {
                val blocks = (status.schedule.wakeMinute - status.nowMinute - 1) / Schedule.BLOCK_MINUTES
                block.plusSeconds(blocks * Schedule.BLOCK_MINUTES * 60L)
            } else {
                block
            }
            val manager = context.getSystemService(AlarmManager::class.java)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
                manager.setExact(AlarmManager.RTC, next.toEpochMilli(), blockIntent(context))
            } else {
                manager.set(AlarmManager.RTC, next.toEpochMilli(), blockIntent(context))
            }
        }

        private fun blockIntent(context: Context) = PendingIntent.getBroadcast(
            context, 0, Intent(context, DayWidget::class.java).setAction(ACTION_BLOCK), PendingIntent.FLAG_IMMUTABLE)
    }
}
