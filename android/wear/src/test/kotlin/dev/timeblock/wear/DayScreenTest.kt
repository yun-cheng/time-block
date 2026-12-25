package dev.timeblock.wear

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.wear.watchface.complications.data.ComplicationType
import dev.timeblock.core.SampleDay
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.shared.DayModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Opens the watch's screens at the size of a round watch. Set WIDGET_RENDERS to a folder to keep pictures of them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class DayScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun opensEveryScreen() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val model = DayModel(application)
        compose.setContent { DayScreen(model) }
        save("day")

        // Work from the first block, then an hour longer.
        compose.runOnUiThread {
            model.select(Span(0, 12))
            model.choose("work")
        }
        save("selection")
        compose.runOnUiThread { model.resize(Span(0, 24)) }
        compose.waitForIdle()
        assertEquals("work", model.snapshot.cells[23].categoryID)
        compose.onAllNodes(hasContentDescription("Log")).onLast().performClick()
        save("activities")
        compose.runOnUiThread { model.select(null) }
        compose.waitForIdle()

        compose.onNode(hasText("Undo")).performScrollTo()
        save("totals")
        compose.onNode(hasText("Timers")).performScrollTo().performClick()
        compose.runOnUiThread { model.startTimer("work") }
        assertEquals(1, model.timers.size)
        save("timers")
    }

    @Test
    fun opensSettings() {
        val model = DayModel(ApplicationProvider.getApplicationContext())
        compose.setContent { DayScreen(model) }
        compose.onNode(hasText("Settings")).performScrollTo().performClick()
        save("settings")
    }

    @Test
    fun countsTime() {
        assertEquals("4:05", clock(245.0))
        assertEquals("1:04:05", clock(3845.0))
        assertEquals("−0:12", clock(-12.0))
        assertEquals("120", counterText(SampleDay.snapshot(Schedule.standard, 13 * 60)))
        assertEquals("−15", counterText(SampleDay.snapshot(Schedule.standard, 24 * 60 + 12)))
    }

    @Test
    fun fillsTheTileAndComplication() {
        for (minute in listOf(6 * 60, 13 * 60, 24 * 60 + 12)) {
            val snapshot = SampleDay.snapshot(Schedule.standard, minute)
            assertNotNull(Robolectric.setupService(DayTile::class.java).layout(snapshot))
        }
        val complication = Robolectric.setupService(DayComplication::class.java)
        assertNotNull(complication.getPreviewData(ComplicationType.SHORT_TEXT))
        assertNotNull(complication.getPreviewData(ComplicationType.RANGED_VALUE))
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("WIDGET_RENDERS")?.let(::File) ?: return
        folder.mkdirs()
        // Drawn straight from the view: taking a picture of the window waits for a frame that never comes here.
        val root = compose.onAllNodes(isRoot()).onLast().fetchSemanticsNode().root as ViewRootForTest
        val bitmap = Bitmap.createBitmap(root.view.width, root.view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.view.draw(Canvas(bitmap)) }
        File(folder, "wear-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
