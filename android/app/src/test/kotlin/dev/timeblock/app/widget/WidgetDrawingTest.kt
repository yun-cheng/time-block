package dev.timeblock.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.ImageView
import dev.timeblock.app.R
import dev.timeblock.core.SampleDay
import dev.timeblock.core.Schedule
import dev.timeblock.core.Track
import dev.timeblock.shared.DayStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws the widget at the sizes a home screen gives it, by day and past bedtime. Set WIDGET_RENDERS to a folder to
 *  keep the pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetDrawingTest {
    private val sizes = mapOf(
        "small" to (170f to 170f), "medium" to (364f to 170f), "tall-medium" to (330f to 220f),
        "large" to (364f to 382f), "wide" to (600f to 300f))
    private val times = mapOf("day" to 15 * 60 + 47, "winddown" to 22 * 60 + 40, "dread" to 24 * 60 + 12)

    @Test
    fun drawsEverySize() {
        for ((time, minute) in times) for ((name, size) in sizes) for (isDark in listOf(false, true)) {
            for (track in Track.entries) {
                val snapshot = SampleDay.snapshot(Schedule.standard, minute, track)
                val bitmap = WidgetDrawing(snapshot, isDark, size.first, size.second, 2f).bitmap(20f)
                assertEquals((size.first * 2).toInt(), bitmap.width)
                assertEquals("Rounded corner", 0, Color.alpha(bitmap.getPixel(0, 0)))
                assertNotEquals("Background", 0, Color.alpha(bitmap.getPixel(bitmap.width / 2, 2)))
                save(bitmap, "$time-$name-${if (isDark) "dark" else "light"}-${track.name.lowercase()}")
            }
        }
    }

    @Test
    fun picksFamilyBySize() {
        assertEquals(WidgetFamily.SMALL, WidgetFamily.of(170f, 170f))
        assertEquals(WidgetFamily.SMALL, WidgetFamily.of(170f, 400f))
        assertEquals(WidgetFamily.MEDIUM, WidgetFamily.of(364f, 170f))
        assertEquals(WidgetFamily.MEDIUM, WidgetFamily.of(361f, 235f))
        assertEquals(WidgetFamily.LARGE, WidgetFamily.of(364f, 382f))
    }

    @Test
    fun describesTheCounter() {
        val snapshot = SampleDay.snapshot(Schedule.standard, 13 * 60)
        assertEquals("120 blocks left, now Work", DayWidget.description(snapshot))
    }

    /** The layout takes what the provider puts in it, as on a home screen. */
    @Test
    fun putsTheDayOnTheHomeScreen() {
        val context = RuntimeEnvironment.getApplication()
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        val id = manager.createWidget(DayWidget::class.java, R.layout.widget_day)
        AppWidgetManager.getInstance(context)
            .bindAppWidgetIdIfAllowed(id, ComponentName(context, DayWidget::class.java))
        DayWidget.update(context)
        assertEquals(
            DayWidget.description(DayStore(context).snapshot(track = Track.ACTIVITY)),
            manager.getViewFor(id).contentDescription)
        assertNotNull(manager.getViewFor(id).findViewById<ImageView>(R.id.widget_light).drawable)
    }

    /** The new ids can be some of the old ones. */
    @Test
    fun keepsItsViewWhenRestored() {
        val context = RuntimeEnvironment.getApplication()
        DayWidget.setTrack(context, 4, Track.BODY)
        DayWidget.setTrack(context, 5, Track.ACTIVITY)
        DayWidget().onRestored(context, intArrayOf(4, 5), intArrayOf(5, 6))
        assertEquals(Track.BODY, DayWidget.track(context, 5))
        assertEquals(Track.ACTIVITY, DayWidget.track(context, 6))
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = System.getenv("WIDGET_RENDERS")?.let(::File) ?: return
        folder.mkdirs()
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
