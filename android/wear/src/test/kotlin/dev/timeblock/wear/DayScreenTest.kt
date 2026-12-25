package dev.timeblock.wear

import android.app.Activity
import android.app.Application
import android.app.RemoteInput
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.watchface.complications.data.ComplicationType
import dev.timeblock.core.BlockClock
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.LiveTimer
import dev.timeblock.core.SampleDay
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.Template
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.DayStore
import dev.timeblock.shared.IconCatalog
import dev.timeblock.shared.Tool
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Drives the watch's screens at the size of a round watch. Set WIDGET_RENDERS to a folder to keep pictures of them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w227dp-h227dp-round-watch-xhdpi")
class DayScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val application: Application get() = ApplicationProvider.getApplicationContext()

    /** What the watch's own input is said to have heard. */
    private var heard = ""

    @Before
    fun holdStill() {
        // The late night's looks never stop moving, and a test waits until everything has.
        Settings.Global.putFloat(application.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    /** The day, with 07:00 to 23:00 awake, or [schedule]. */
    private fun open(schedule: Schedule? = null): DayModel {
        val model = DayModel(application)
        if (schedule != null) model.settings = model.settings.copy(schedule = schedule)
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                val intent = input as? Intent ?: return
                val inputs = RemoteInputIntentHelper.getRemoteInputsExtra(intent) ?: return
                val answer = Intent()
                RemoteInput.addResultsToIntent(
                    inputs.toTypedArray(), answer, Bundle().apply { putCharSequence(inputs.first().resultKey, heard) })
                dispatchResult(requestCode, Activity.RESULT_OK, answer)
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { DayScreen(model) }
        }
        return model
    }

    /** Taps [matcher] on the page in front, scrolling its list to it. */
    private fun tap(matcher: SemanticsMatcher) {
        compose.waitForIdle()
        val lists = compose.onAllNodes(hasScrollToNodeAction())
        if (lists.fetchSemanticsNodes().isNotEmpty()) lists.onLast().performScrollToNode(matcher)
        compose.onAllNodes(matcher).onLast().performClick()
        compose.waitForIdle()
    }

    private fun tap(text: String) = tap(hasText(text))
    private fun press(description: String) = tap(hasContentDescription(description))

    /** Taps a row of the day itself, under the first screenful. */
    private fun tapOnDay(matcher: SemanticsMatcher) {
        compose.onNode(matcher).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun select(model: DayModel, span: Span) {
        compose.runOnUiThread { model.select(span) }
        compose.waitForIdle()
    }

    /** Past the pause after the last turn, when moved blocks are taken. */
    private fun settle() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun held(model: DayModel, block: Int): List<String> = model.snapshot.cells[block].categoryIDs

    @Test
    fun logsResizesAndMoves() {
        val model = open()
        select(model, Span(0, 12))
        press("Log")
        save("activities")
        tap("Work")
        assertEquals(listOf("work"), held(model, 11))

        press("5 minutes later")
        press("5 minutes later")
        settle()
        assertEquals(Span(0, 14), model.selection)
        assertEquals(listOf("work"), held(model, 13))
        save("selection")

        // The length picked, the blocks move as they are.
        tap("1h 10m")
        press("5 minutes later")
        settle()
        assertEquals(Span(1, 15), model.selection)
        assertEquals(emptyList<String>(), held(model, 0))
        assertEquals(listOf("work"), held(model, 14))

        press("Undo")
        assertEquals(listOf("work"), held(model, 0))
        press("More")
        save("more")
        tap("Redo")
        assertEquals(emptyList<String>(), held(model, 0))
        press("More")
        tap("Clear")
        assertEquals(emptyList<String>(), held(model, 5))
    }

    @Test
    fun selectsPartOfARunWithoutResizingIt() {
        val model = open()
        compose.runOnUiThread {
            model.select(Span(0, 12))
            model.choose("work")
        }
        select(model, Span(0, 2))
        press("5 minutes later")
        settle()
        assertEquals(Span(0, 3), model.selection)
        assertEquals(listOf("work"), held(model, 11))
    }

    @Test
    fun addsAnActivityAndPicksItOut() {
        val model = open()
        select(model, Span(0, 12))
        press("Log")
        tap("Work")
        press("Log")
        tap("Normal")
        heard = "podcast"
        tap("Find an activity")
        save("search")
        tap("Podcast")
        assertEquals(setOf("work", "podcast"), held(model, 0).toSet())
        assertEquals(Tool.NORMAL, model.tool)

        press("More")
        tap("Podcast")
        assertEquals("podcast", model.selectedLayer)
        press("More")
        heard = "Episode 12"
        tap("Add a note")
        assertEquals("Episode 12", model.snapshot.cells[0].layer("podcast")?.note)
        assertNull(model.snapshot.cells[0].layer("work")?.note)
        save("note")
        tap("Clear")
        assertEquals(listOf("work"), held(model, 0))
    }

    @Test
    fun starsFromALongPress() {
        val model = open()
        select(model, Span(0, 12))
        press("Log")
        compose.onNode(hasText("Work")).performTouchInput { longClick() }
        tap("Unstar")
        assertFalse("work" in model.settings.favorites)
    }

    @Test
    fun undoesAndRedoesOnTheDay() {
        val model = open()
        compose.runOnUiThread {
            model.select(Span(0, 12))
            model.choose("work")
            model.select(null)
        }
        compose.waitForIdle()
        tapOnDay(hasContentDescription("Undo"))
        assertEquals(emptyList<String>(), held(model, 0))
        assertNull(model.selection)
        tapOnDay(hasContentDescription("Redo"))
        assertEquals(listOf("work"), held(model, 0))
        save("totals")
    }

    @Test
    fun startsStopsAndDeletesTimers() {
        val model = open()
        tapOnDay(hasText("Start Timer"))
        tap("Count Down")
        assertEquals(30, model.countdownMinutes)
        tap("1 h")
        assertEquals(60, model.countdownMinutes)
        tap("Set as Default")
        assertEquals(60, model.countdownDefault)
        tap("Start Timer")
        tap("Work")
        assertEquals(3600.0, model.timers.single().countdown)
        save("timers")
        tap(hasContentDescription("Delete the Work timer"))
        save("delete")
        tap("Delete")
        assertTrue(model.timers.isEmpty())
        tap("Count Up")
        tap("Start Timer")
        tap("Work")
        assertNull(model.timers.single().countdown)
        press("Stop the Work timer")
        assertTrue(model.timers.isEmpty())
    }

    @Test
    fun setsTheGrid() {
        val model = open()
        tapOnDay(hasText("Settings"))
        save("settings")
        tap("Grid")
        tap("Minute numbers")
        tap("Every 15 minutes")
        assertEquals(15, model.settings.grid.labelMinutes)
        tap("Hour gaps")
        tap("On the clock")
        assertEquals(3, model.settings.grid.gapHours)
        save("grid")
    }

    @Test
    fun editsTheRoutine() {
        val model = open()
        tapOnDay(hasText("Settings"))
        tap("Routine")
        tap("Add to Routine")
        save("template")
        val template = { model.settings.templates.single() }
        assertEquals("lunch", template().categoryID)
        tap("Starts")
        tap("After Waking")
        assertEquals(Template.Anchor.WAKE, template().anchor)
        tap("Repeats")
        tap("Monday")
        assertFalse(2 in template().weekdays)
    }

    @Test
    fun pausesAndRemovesFromTheRoutine() {
        val model = open()
        compose.runOnUiThread { model.addTemplate() }
        tapOnDay(hasText("Settings"))
        tap("Routine")
        save("routine")
        press("Lunch, On")
        assertFalse(model.settings.templates.single().isEnabled)
        press("Lunch, Off")
        assertTrue(model.settings.templates.single().isEnabled)
        tap("Lunch")
        tap("Remove")
        assertTrue(model.settings.templates.isEmpty())
    }

    @Test
    fun shiftsSleep() {
        val model = open()
        tapOnDay(hasText("Settings"))
        tap("Sleep Shift")
        tap("Shift Gradually…")
        save("shift")
        tap("Start Shift")
        assertEquals(22 * 60, model.settings.schedule.bedMinute)
        assertEquals(22 * 60 + 30, model.schedule.bedMinute)
        save("shifting")
        tap("Hold Tonight")
        assertEquals(23 * 60, model.schedule.bedMinute)
        tap("Step Tonight")
        assertEquals(22 * 60 + 30, model.schedule.bedMinute)
        tap("Stop Shift")
        assertNull(model.settings.sleepShift)
        assertEquals(22 * 60 + 30, model.settings.schedule.bedMinute)
    }

    @Test
    fun renamesAndRemovesActivities() {
        val model = open()
        tapOnDay(hasText("Settings"))
        tap("Activities")
        tap("Work")
        tap("New Activity")
        heard = "Standup"
        tap("Name")
        val own = model.settings.customCategories.single()
        assertEquals("Standup", own.name)
        save("activity")
        tap("Icon")
        save("icons")
        heard = "lunch"
        tap("Search icons")
        press(IconCatalog.name("fork.knife"))
        assertEquals("fork.knife", model.settings.customCategories.single().symbol)
        tap("Remove")
        assertTrue(own.id in model.settings.removedCategories)
        tap("Removed")
        tap("Standup")
        assertTrue(model.settings.removedCategories.isEmpty())
    }

    @Test
    fun recolorsAGroup() {
        val model = open()
        tapOnDay(hasText("Settings"))
        tap("Activities")
        tap("Learn")
        tap("Edit Group")
        tap("Color")
        save("colors")
        press("Color 4")
        assertEquals(CategoryGroup.builtIn[3].color, model.settings.groups.first { it.name == "Learn" }.color)
    }

    @Test
    fun dimsToTheTimeAndTheCounter() {
        var isAmbient by mutableStateOf(false)
        val model = DayModel(application)
        compose.setContent { DayScreen(model, isAmbient) }
        select(model, Span(0, 12))
        press("More")
        compose.runOnUiThread { isAmbient = true }
        compose.waitForIdle()
        save("ambient")
        val front = compose.onAllNodes(isRoot()).onLast()
        front.assert(hasAnyDescendant(hasText(counterText(model.todaySnapshot))))
        front.assert(!hasAnyDescendant(hasText("Undo")))
        // The page open comes back with the wrist.
        compose.runOnUiThread { isAmbient = false }
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().assert(hasAnyDescendant(hasText("Undo")))
    }

    @Test
    @Config(qualifiers = "w240dp-h240dp-round-watch-xhdpi")
    fun turnsWithTheNightOnALargeWatch() {
        turnWithTheNight("large")
    }

    @Test
    @Config(qualifiers = "w192dp-h192dp-round-watch-xhdpi")
    fun turnsWithTheNightOnASmallWatch() {
        val model = turnWithTheNight("small")
        select(model, Span(0, 12))
        save("selection-small")
        press("Log")
        save("activities-small")
    }

    private fun turnWithTheNight(size: String): DayModel {
        val moods = mapOf("winddown" to -15, "uneasy" to 10, "nightmare" to 200)
        val now = LocalTime.now().let { it.hour * 60 + it.minute } / 5 * 5
        val bed = { late: Int -> Math.floorMod(now - late, Schedule.DAY_MINUTES) }
        val schedule = { late: Int -> Schedule(Math.floorMod(bed(late) - 16 * 60, Schedule.DAY_MINUTES), bed(late)) }
        val model = open(schedule(-15))
        for ((mood, late) in moods) {
            compose.runOnUiThread { model.setSchedule(schedule(late)) }
            compose.waitForIdle()
            save("$mood-$size")
        }
        return model
    }

    @Test
    fun countsTime() {
        assertEquals("4:05", clock(245.0))
        assertEquals("1:04:05", clock(3845.0))
        assertEquals("−0:12", clock(-12.0))
        assertEquals("0:00", clock(-0.5))
        assertEquals("120", counterText(SampleDay.snapshot(Schedule.standard, 13 * 60)))
        assertEquals("−15", counterText(SampleDay.snapshot(Schedule.standard, 24 * 60 + 12)))
    }

    @Test
    fun fillsTheTileAndComplication() {
        // Before waking, midday, the last block, bedtime itself and well past it.
        val counts = mapOf(
            6 * 60 to "192", 13 * 60 to "120", 22 * 60 + 59 to "1", 23 * 60 to "−1", 24 * 60 + 12 to "−15")
        for ((minute, count) in counts) {
            val snapshot = SampleDay.snapshot(Schedule.standard, minute)
            assertEquals(count, counterText(snapshot))
            assertNotNull(Robolectric.setupService(DayTile::class.java).layout(snapshot))
        }
        assertEquals("Go to sleep", nowText(SampleDay.snapshot(Schedule.standard, 23 * 60)))
        val complication = Robolectric.setupService(DayComplication::class.java)
        assertNotNull(complication.getPreviewData(ComplicationType.SHORT_TEXT))
        assertNotNull(complication.getPreviewData(ComplicationType.RANGED_VALUE))
    }

    @Test
    fun keepsATimerGoingInTheBlocksAhead() {
        val store = DayStore(application)
        val noon = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()
        store.save(listOf(LiveTimer(categoryID = "work", startedAt = noon.minusSeconds(120))))
        for (start in BlockClock.boundaries(noon, 3)) assertEquals("Work", nowText(store.snapshot(start)))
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
