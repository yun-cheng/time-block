package dev.timeblock.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import dev.timeblock.core.AppSettings
import dev.timeblock.core.DayID
import dev.timeblock.core.DayLog
import dev.timeblock.core.LiveTimer
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.core.Span
import dev.timeblock.core.Template
import dev.timeblock.core.Track
import dev.timeblock.core.reminders
import dev.timeblock.core.upTo
import dev.timeblock.shared.Alarms
import dev.timeblock.shared.BlockChange
import dev.timeblock.shared.ClockReceiver
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.DayStore
import dev.timeblock.shared.Tool
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The model behind the screen, on a day four hours in: its first 48 blocks are over, and it has 120 more. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DayModelTest {
    private val zone = TimeZone.getDefault()

    init {
        // Where it's about noon, whatever the time the tests run, so a few hours either way are still the same date.
        val hour = Instant.now().atOffset(ZoneOffset.UTC).hour
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(12 - hour)))
    }

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private val app = RuntimeEnvironment.getApplication()
    private val store = DayStore(app)

    /** The clock [hours] from now, on a block. */
    private fun clock(hours: Int): Int {
        val now = LocalTime.now()
        return (now.hour * 60 + now.minute / 5 * 5 + hours * 60).mod(Schedule.DAY_MINUTES)
    }

    private val schedule = Schedule(clock(-4), clock(10))

    /** A block still to come, and what comes back on it. */
    private val lunch = Template(id = "lunch", categoryID = "lunch", startMinute = clock(2), length = 6)
    private val lunchRange = 72 upTo 78

    private fun model(vararg templates: Template): DayModel {
        store.save(AppSettings(schedule, templates = templates.toList()))
        return DayModel(app)
    }

    private fun DayModel.log(range: Span, categoryID: String?) {
        select(range)
        choose(categoryID)
    }

    /** The blocks of the day shown that hold [categoryID]. */
    private fun DayModel.blocks(categoryID: String): List<Int> =
        snapshot.cells.filter { categoryID in it.categoryIDs }.map { it.index }

    /** Waits for what's done in the background, and gives up after a while. */
    private fun <T> eventually(expected: T, actual: () -> T) {
        val end = System.nanoTime() + 30_000_000_000
        while (actual() != expected && System.nanoTime() < end) Thread.sleep(10)
        assertEquals(expected, actual())
    }

    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    /** What the alarms set would say, the soonest first. */
    @Suppress("DEPRECATION")
    private fun alarmTitles(): List<String?> = synchronized(alarms) { alarms.toList() }.sortedBy { it.triggerAtMs }
        .map { shadowOf(it.operation).savedIntent.getStringExtra("title") }

    // Editing

    @Test
    fun anEditIsUndoneAndRedone() {
        val model = model()
        model.log(10 upTo 14, "work")
        assertEquals((10..13).toList(), model.blocks("work"))
        assertEquals(10 upTo 14, model.selection)
        assertEquals(BlockChange.Kind.MADE, model.lastChange?.kind)

        model.log(12 upTo 16, "reading")
        assertEquals(listOf(10, 11), model.blocks("work"))
        model.undo()
        assertEquals((10..13).toList(), model.blocks("work"))
        assertEquals(12 upTo 16, model.selection)
        assertEquals(BlockChange.Kind.UNDONE, model.lastChange?.kind)
        model.undo()
        assertEquals(emptyList(), model.blocks("work"))
        assertFalse(model.canUndo)

        model.redo()
        model.redo()
        assertEquals(listOf(10, 11), model.blocks("work"))
        assertEquals((12..15).toList(), model.blocks("reading"))
        assertFalse(model.canRedo)
        eventually(2) { store.load(model.today, model.settings).logs.size }
    }

    @Test
    fun aNoteStaysWithTheBlocksItWasTypedFor() {
        val model = model()
        model.log(10 upTo 14, "work")
        model.log(20 upTo 24, "reading")
        val day = model.shownDay
        // The selection goes back to the work as the note's field goes away.
        model.select(10 upTo 14)
        model.annotate("Chapter 3", 20 upTo 24, null, day)
        assertEquals(setOf("Chapter 3"), (20..23).map { model.snapshot.cells[it].note }.toSet())
        assertEquals(setOf<String?>(null), (10..13).map { model.snapshot.cells[it].note }.toSet())
        // And with its day, when another shows by then.
        model.showDay(1)
        model.log(20 upTo 24, "reading")
        model.annotate("Chapter 4", 20 upTo 24, null, day)
        assertEquals(null, model.snapshot.cells[20].note)
        model.showToday()
        assertEquals("Chapter 4", model.snapshot.cells[20].note)
        // Even a day that no longer shows, which undo goes back to.
        model.showDay(-1)
        model.log(20 upTo 24, "reading")
        val past = model.shownDay
        model.showDay(-1)
        model.annotate("Chapter 5", 20 upTo 24, null, past)
        assertEquals(DayID.adding(-1, past), model.shownDay)
        model.showDay(1)
        assertEquals("Chapter 5", model.snapshot.cells[20].note)
        model.showToday()
        model.undo()
        assertEquals(past, model.shownDay)
        assertNull(model.snapshot.cells[20].note)
        // And with its view.
        model.showTrack(Track.BODY)
        model.log(20 upTo 24, "sitting")
        model.annotate("Chapter 6", 20 upTo 24, null, past, Track.ACTIVITY)
        assertNull(model.snapshot.cells[20].note)
        model.showTrack(Track.ACTIVITY)
        assertEquals("Chapter 6", model.snapshot.cells[20].note)
    }

    @Test
    fun aNoteGoesOnWhatReplacedItsActivity() {
        val model = model()
        model.log(10 upTo 14, "commute")
        model.toggle("podcast")
        model.select(10 upTo 14, "podcast")
        model.choose("reading")
        model.annotate("Chapter 3", 10 upTo 14, "podcast")
        assertEquals("Chapter 3", model.snapshot.cells[10].layer("reading")?.note)
        assertNull(model.snapshot.cells[10].layer("commute")?.note)
    }

    @Test
    fun aNewEditDropsWhatWasUndone() {
        val model = model()
        model.log(10 upTo 14, "work")
        model.undo()
        model.log(20 upTo 24, "reading")
        assertFalse(model.canRedo)
        // Nothing to take back when nothing changed.
        model.undo()
        model.log(30 upTo 32, null)
        assertFalse(model.canUndo)
    }

    @Test
    fun undoGoesBackToTheDayAndViewItWasMadeIn() {
        val model = model()
        model.showDay(-1)
        model.log(10 upTo 14, "work")
        model.showToday()
        model.showTrack(Track.BODY)
        model.undo()
        assertEquals(DayID.adding(-1, model.today), model.shownDay)
        assertEquals(Track.ACTIVITY, model.settings.track)
        assertEquals(emptyList(), model.blocks("work"))
    }

    @Test
    fun draggingAnEndResizes() {
        val model = model()
        model.log(10 upTo 14, "work")
        model.resize(8 upTo 12)
        assertEquals((8..11).toList(), model.blocks("work"))
        assertEquals(8 upTo 12, model.selection)
        model.undo()
        assertEquals((10..13).toList(), model.blocks("work"))
        assertEquals(10 upTo 14, model.selection)
    }

    @Test
    fun movingTakesTheSelectionAlong() {
        val model = model()
        model.log(10 upTo 12, "work")
        model.log(13 upTo 14, "reading")
        model.select(10 upTo 14)
        model.move(20)
        assertEquals(listOf(30, 31), model.blocks("work"))
        assertEquals(listOf(33), model.blocks("reading"))
        assertEquals(30 upTo 34, model.selection)
    }

    @Test
    fun addingStacksOnceAndACardIsChangedAlone() {
        val model = model()
        model.log(10 upTo 14, "commute")
        model.tool = Tool.ADD
        model.toggle("podcast")
        assertEquals(Tool.NORMAL, model.tool)
        assertEquals(listOf("commute", "podcast"), model.snapshot.cells[10].categoryIDs.sorted())

        model.select(10 upTo 14, "podcast")
        model.annotate("Episode 12")
        assertEquals("Episode 12", model.snapshot.cells[10].layer("podcast")?.note)
        assertNull(model.snapshot.cells[10].layer("commute")?.note)
        model.choose("reading")
        assertEquals("reading", model.selectedLayer)
        model.clear(10 upTo 14, "reading")
        assertEquals(listOf("commute"), model.snapshot.cells[10].categoryIDs)
        assertNull(model.selectedLayer)
    }

    // The routine and the schedule

    @Test
    fun changingTheScheduleLaysTheRoutineOutAgain() {
        val model = model(lunch)
        assertEquals(lunchRange.toList(), model.blocks("lunch"))
        model.log(10 upTo 12, "work")
        model.setSchedule(Schedule(clock(-5), schedule.bedMinute))
        // An hour more at the start: both keep their clock times.
        assertEquals(lunchRange.shifted(12).toList(), model.blocks("lunch"))
        assertEquals(listOf(22, 23), model.blocks("work"))
        assertNull(model.selection)
        assertFalse(model.canUndo)
        eventually(clock(-5)) { store.load(model.today, model.settings).schedule?.wakeMinute }
    }

    @Test
    fun whetherARoutineNotifiesMovesNothing() {
        val model = model(lunch)
        model.log(lunchRange, null)
        model.settings = model.settings.copy(templates = listOf(lunch.copy(notifies = true)))
        assertEquals(emptyList(), model.blocks("lunch"))
        assertTrue(model.canUndo)
        model.undo()
        assertEquals(lunchRange.toList(), model.blocks("lunch"))
        // Its length does.
        model.settings = model.settings.copy(templates = listOf(lunch.copy(length = 3)))
        assertEquals(listOf(72, 73, 74), model.blocks("lunch"))
        assertFalse(model.canUndo)
    }

    @Test
    fun aRoutineFollowsItsActivity() {
        val model = model(
            Template(
                id = "shower", categoryID = "shower", anchor = Template.Anchor.AFTER, afterCategoryID = "exercise",
                length = 3))
        model.log(80 upTo 86, "exercise")
        assertEquals(listOf(86, 87, 88), model.blocks("shower"))
        model.move(10)
        assertEquals(listOf(96, 97, 98), model.blocks("shower"))
        model.undo()
        model.undo()
        assertEquals(emptyList(), model.blocks("shower"))
    }

    @Test
    fun stoppingASleepShiftKeepsTodaysTimes() {
        val model = model()
        val target = Schedule(schedule.wakeMinute, clock(8))
        model.startSleepShift(SleepShift(schedule, model.today, stepMinutes = 30), target)
        val tonight = clock(9) + 30
        assertEquals(tonight.mod(Schedule.DAY_MINUTES), model.schedule.bedMinute)
        assertEquals(target, model.settings.schedule)
        model.stopSleepShift()
        assertNull(model.settings.sleepShift)
        assertEquals(tonight.mod(Schedule.DAY_MINUTES), model.settings.schedule.bedMinute)
        assertEquals(162, model.snapshot.status.schedule.awakeBlocks)
    }

    @Test
    fun aSleepShiftFromTomorrowMovesTheDaysAheadAlone() {
        val model = model(lunch)
        val tomorrow = DayID.adding(1, model.today)!!
        val dayAfter = DayID.adding(2, model.today)!!
        model.show(dayAfter)
        model.log(0 upTo 6, "exercise")
        val today = model.todayLog
        // An hour earlier to bed tomorrow, and up the morning after.
        model.startSleepShift(
            SleepShift(schedule, tomorrow, stepMinutes = 60), Schedule(clock(-5), clock(9)))
        assertEquals(schedule, model.schedule)
        assertEquals(today, model.todayLog)
        // The blocks selected would be others now, and both what's logged and the routine keep their clock times.
        assertNull(model.selection)
        assertEquals((12..17).toList(), model.blocks("exercise"))
        assertEquals(lunchRange.shifted(12).toList(), model.blocks("lunch"))
        assertFalse(model.canUndo)
        eventually(listOf(lunchRange.shifted(12))) {
            store.load(dayAfter, model.settings).logs.filter { it.categoryID == "lunch" }.map { it.range }
        }
    }

    @Test
    fun aSleepShiftThatMovesNoDayPlannedKeepsUndoAndTheSelection() {
        val model = model(lunch)
        model.log(10 upTo 14, "work")
        model.startSleepShift(
            SleepShift(schedule, DayID.adding(1, model.today)!!, stepMinutes = 60), Schedule(clock(-5), clock(9)))
        assertEquals(10 upTo 14, model.selection)
        assertTrue(model.canUndo)
        model.undo()
        assertEquals(emptyList(), model.blocks("work"))
        assertEquals(lunchRange.toList(), model.blocks("lunch"))
    }

    // Days

    @Test
    fun aDayAheadIsSavedOnceChanged() {
        val model = model(lunch)
        val tomorrow = DayID.adding(1, model.today)!!
        model.showDay(1)
        assertEquals(tomorrow, model.shownDay)
        assertEquals(lunchRange.toList(), model.blocks("lunch"))
        assertFalse(tomorrow in store.savedDays())
        model.log(0 upTo 6, "exercise")
        eventually(true) { tomorrow in store.savedDays() }
        // Straight back to it, saved or not yet.
        model.showToday()
        model.showDay(1)
        assertEquals((0..5).toList(), model.blocks("exercise"))
        // Its routine moves with the settings too.
        model.settings = model.settings.copy(templates = emptyList())
        assertEquals(emptyList(), model.blocks("lunch"))
        assertEquals((0..5).toList(), model.blocks("exercise"))
    }

    @Test
    fun theDayRollsOver() {
        val model = model(lunch)
        val day = model.today
        val yesterday = DayID.adding(-1, day)!!
        model.log(10 upTo 14, "work")
        // Waking 3 hours from now, the day so far is still yesterday's.
        model.setSchedule(Schedule(clock(3), clock(-6)))
        assertEquals(yesterday, model.today)
        assertTrue(model.isShowingToday)
        assertNull(model.selection)
        assertEquals(emptyList(), model.blocks("work"))
        // Going ahead to the day, it comes while it's shown.
        model.show(day)
        assertFalse(model.isShowingToday)
        model.setSchedule(schedule)
        assertEquals(day, model.today)
        assertTrue(model.isShowingToday)
        assertEquals((10..13).toList(), model.blocks("work"))
        assertEquals(lunchRange.toList(), model.blocks("lunch"))
    }

    @Test
    fun theDayBeforeKeepsItsScheduleWhenItsBack() {
        val today = AppSettings(schedule).dayID(Instant.now())
        val yesterday = DayID.adding(-1, today)!!
        val lived = Schedule(clock(-5), clock(9))
        store.save(DayLog(yesterday, lived.wakeMinute).add("work", 10 upTo 14, lived).plan(emptyList(), 0, lived))
        val saved = store.load(yesterday, AppSettings(schedule))
        assertEquals(lived, saved.schedule)
        val model = model(lunch)
        model.setSchedule(Schedule(clock(3), clock(-6)))
        assertEquals(yesterday, model.today)
        assertEquals(saved, model.todayLog)
        // The day gone back from has its routine laid out for its new times, and nothing is written over the other.
        eventually(clock(3)) { store.load(today, model.settings).schedule?.wakeMinute }
        assertEquals(saved, store.load(yesterday, model.settings))
    }

    // Saving

    @Test
    fun aModelOpenedRightAfterAnEditHasIt() {
        // As when the screen closes and opens again while the widget is still being drawn.
        DayModel.onChange = { Thread.sleep(300) }
        try {
            val model = model()
            model.log(10 upTo 14, "work")
            model.startTimer("reading")
            model.showTrack(Track.BODY)
            val reopened = DayModel(app)
            assertEquals(Track.BODY, reopened.settings.track)
            assertEquals(listOf("reading"), reopened.timers.map { it.categoryID })
            assertEquals(model.todayLog, reopened.todayLog)
        } finally {
            DayModel.onChange = {}
        }
    }

    @Test
    fun aChangeOfClockIsDealtWithOffTheMainThread() {
        val thread = AtomicReference<Thread>()
        DayModel.onChange = { thread.set(Thread.currentThread()) }
        try {
            store.save(AppSettings(schedule))
            ClockReceiver().let {
                app.registerReceiver(it, IntentFilter("changed"), Context.RECEIVER_NOT_EXPORTED)
                app.sendBroadcast(Intent("changed").setPackage(app.packageName))
            }
            shadowOf(Looper.getMainLooper()).idle()
            eventually(true) { thread.get() != null }
            assertNotEquals(Looper.getMainLooper().thread, thread.get())
            eventually(true) { "It's bedtime" in alarmTitles() }
        } finally {
            DayModel.onChange = {}
        }
    }

    @Test
    fun severalChangesDrawTheWidgetOnceAfterTheLast() {
        val drawn = AtomicInteger()
        val last = AtomicInteger()
        val model = model()
        DayModel.onChange = {
            drawn.incrementAndGet()
            last.set(store.load(model.today, model.settings).logs.size)
            Thread.sleep(200)
        }
        try {
            for (start in 0 until 40 step 4) model.log(start upTo start + 2, "work")
            eventually(10) { last.get() }
            assertTrue(drawn.get() <= 3, "Drawn ${drawn.get()} times")
        } finally {
            DayModel.onChange = {}
        }
    }

    // Timers

    @Test
    fun aTimerOverSeveralDaysIsLoggedOnEach() {
        val started = Instant.now().minus(26, ChronoUnit.HOURS)
        store.save(listOf(LiveTimer(id = "read", categoryID = "reading", startedAt = started)))
        val model = model()
        // As it runs.
        assertTrue(0 in model.blocks("reading"))
        model.stopTimer("read")
        assertEquals(emptyList(), model.timers)
        assertEquals((0..model.snapshot.status.currentIndex!!).toList(), model.blocks("reading"))
        assertEquals("reading", model.todayLog.sessions.single().categoryID)
        model.showDay(-1)
        val first = model.blocks("reading").first()
        assertTrue(first in 23..25, "Started at block $first")
        // On through the night, up to when the next day takes over.
        assertEquals(model.snapshot.cells.lastIndex, model.blocks("reading").last())
        assertTrue(model.snapshot.cells.size > schedule.awakeBlocks)
        // Undone on today, the only day of it that was shown.
        model.undo()
        assertTrue(model.isShowingToday)
        assertEquals(emptyList(), model.blocks("reading"))
        eventually(emptyList()) { store.loadTimers() }
    }

    @Test
    fun aDeletedTimerLogsNothing() {
        val started = Instant.now().minus(1, ChronoUnit.HOURS)
        store.save(listOf(LiveTimer(id = "read", categoryID = "reading", startedAt = started)))
        val model = model()
        model.startTimer("reading")
        assertEquals(1, model.timers.size, "One to an activity")
        model.deleteTimer("read")
        assertEquals(emptyList(), model.blocks("reading"))
        assertFalse(model.canUndo)
    }

    // Alarms

    @Suppress("DEPRECATION")
    @Test
    fun alarmsAreSetForWhatsComing() {
        val model = model(lunch.copy(notifies = true))
        val today = listOf(
            "Lunch", "Time to wind down", "It's bedtime", "30 minutes past bedtime", "2 hours past bedtime")
        eventually(today + today) { alarmTitles() }

        // Logged over, a routine has nothing to say today.
        model.log(lunchRange, "work")
        eventually(today.drop(1) + today) { alarmTitles() }

        model.settings = model.settings.copy(notifiesWindDown = false, notifiesBedtime = false)
        eventually(listOf<String?>("Lunch")) { alarmTitles() }
        model.settings = model.settings.copy(templates = emptyList())
        eventually(emptyList()) { alarmTitles() }

        model.countdownMinutes = 25
        model.startTimer("reading")
        assertEquals(listOf<String?>("Reading: time's up"), alarmTitles())
        assertNotEquals(0L, alarms.first().triggerAtMs)
        // Set again when the app opens, since closing it by force drops them.
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()!!
        app.getSystemService(AlarmManager::class.java).cancel(alarm.operation!!)
        eventually(1) { store.loadTimers().size }
        val reopened = DayModel(app)
        assertEquals(listOf<String?>("Reading: time's up"), alarmTitles())
        reopened.stopTimer(reopened.timers.single().id)
        eventually(emptyList()) { alarmTitles() }
    }

    /** Without leave to be exact, a reminder can come late. */
    @Test
    fun aReminderThatsLateStillComes() {
        val settings = AppSettings(
            schedule, templates = listOf(lunch.copy(notifies = true)), notifiesWindDown = false,
            notifiesBedtime = false)
        val today = DayLog(settings.dayID(Instant.now()), schedule.wakeMinute).plan(settings.templates, 0, schedule)
        val alarms = Alarms(app)
        alarms.plan(settings, today, null)
        assertEquals(listOf<String?>("Lunch"), alarmTitles())
        val late = settings.reminders(today, Instant.EPOCH).single().date.plusSeconds(60)
        repeat(2) {
            alarms.plan(settings, today, null, late)
            assertEquals(listOf<String?>("Lunch"), alarmTitles())
        }
        // Turned off since, it has nothing to say.
        alarms.plan(settings.copy(templates = emptyList()), today, null, late)
        assertEquals(emptyList(), alarmTitles())
    }

    @Test
    fun remindersKeepComingAfterDaysWithNone() {
        // On one day of the week alone, three days from now.
        val today = AppSettings(schedule).dayID(Instant.now())
        val weekday = DayID.weekday(DayID.adding(3, today)!!)!!
        store.save(
            AppSettings(
                schedule, templates = listOf(lunch.copy(notifies = true, weekdays = setOf(weekday))),
                notifiesWindDown = false, notifiesBedtime = false))
        // The app isn't opened again: only the alarms themselves set those after them.
        var now = Instant.now()
        repeat(3) {
            Alarms(app).planFromStore(now)
            if ("Lunch" in alarmTitles()) return
            val next = alarms.toList().singleOrNull() ?: fail("Nothing is set to look at the days after")
            assertNull(alarmTitles().single())
            @Suppress("DEPRECATION")
            now = Instant.ofEpochMilli(next.triggerAtMs)
        }
        fail("Lunch never came")
    }
}
