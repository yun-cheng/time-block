package dev.timeblock.shared

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import dev.timeblock.core.AppSettings
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.CountdownLength
import dev.timeblock.core.DayID
import dev.timeblock.core.DayLog
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.LiveTimer
import dev.timeblock.core.Schedule
import dev.timeblock.core.SleepShift
import dev.timeblock.core.Span
import dev.timeblock.core.Template
import dev.timeblock.core.TimerSession
import dev.timeblock.core.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** What clicking an activity does: replace what the selected blocks hold, or add it to them (or take it off). */
enum class Tool { NORMAL, ADD }

/** A change to the blocks, made, undone or redone, for the screen to offer taking it back. Each is new. */
class BlockChange(val kind: Kind, val name: String) {
    enum class Kind { MADE, UNDONE, REDONE }
}

/**
 * The settings, today, the other day shown, the timers and what's selected, as the Swift app's `AppModel`. Everything
 * is saved as it changes, in the background one after another. Edits to the blocks can be undone and redone.
 */
class DayModel(application: Application) : AndroidViewModel(application) {
    // A model closed just before may still be saving, and what's read from before that would be saved over it.
    init {
        runBlocking { inBackground {}.join() }
    }

    private val store = DayStore(application)
    private val alarms = Alarms(application)
    private val preferences = application.getSharedPreferences("timers", Context.MODE_PRIVATE)

    var now: Instant by mutableStateOf(Instant.now())
        private set

    private var savedSettings by mutableStateOf(store.loadSettings())

    /** Changing them saves them, lays the routine out again when it or the day's times changed, and sets the
     *  reminders again. */
    var settings: AppSettings
        get() = savedSettings
        set(value) = change(value)

    /** Today's logs. */
    private var dayLog: DayLog by mutableStateOf(savedSettings.let { store.load(it.dayID(now), it) })

    /** The logs of the day shown when it isn't today: a past day, or one still to come. */
    private var otherLog: DayLog? by mutableStateOf(null)

    /** Blocks picked out to log next, kept after logging them so another pick replaces it. */
    var selection by mutableStateOf<Span?>(null)
        private set

    /** The one activity of the selected blocks picked out, or null for all they hold. */
    var selectedLayer by mutableStateOf<String?>(null)
        private set

    var tool by mutableStateOf(Tool.NORMAL)

    /** The timers going, which log their activities live. They're saved, so they carry on when the app quits. */
    var timers: List<LiveTimer> by mutableStateOf(store.loadTimers())
        private set

    private var countdown by mutableStateOf(preferences.getInt("countdownMinutes", 0).takeIf { it > 0 })
    private var presets by mutableStateOf(
        preferences.getString("countdownPresets", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
            ?: CountdownLength.standardPresets)
    private var defaultLength by mutableStateOf(preferences.getInt("countdownDefault", CountdownLength.STANDARD))

    /** What new timers count down from, in minutes, or null to count up. */
    var countdownMinutes: Int?
        get() = countdown
        set(value) {
            countdown = value
            preferences.edit { putInt("countdownMinutes", value ?: 0) }
        }

    /** The countdown lengths to pick in a click, in minutes, shortest first: 30 and 60 to start, and any starred. */
    var countdownPresets: List<Int>
        get() = presets
        set(value) {
            presets = value
            preferences.edit { putString("countdownPresets", value.joinToString(",")) }
        }

    /** What a countdown is set to each time the timer dialog opens, in minutes. */
    var countdownDefault: Int
        get() = defaultLength
        set(value) {
            defaultLength = value
            preferences.edit { putInt("countdownDefault", value) }
        }

    val today: String get() = dayLog.day
    val shownDay: String get() = otherLog?.day ?: dayLog.day
    val isShowingToday: Boolean get() = otherLog == null

    /** Today's schedule, which a sleep shift moves day by day. */
    val schedule: Schedule get() = settings.schedule(dayLog.day)

    /** What the screen shows: today now, or the other day gone to. */
    val snapshot: DaySnapshot by derivedStateOf {
        otherLog?.let { settings.snapshot(it, dayLog.day) } ?: todaySnapshot
    }

    /** Today now, whichever day is shown. */
    val todaySnapshot: DaySnapshot by derivedStateOf { settings.snapshot(now, dayLog, timers = timers) }

    /** The logs of the day shown today, for what's counted from its activities. */
    val todayLog: DayLog get() = dayLog

    /** The logs still being saved, so a day gone back to right after an edit isn't read from before it. */
    private val unsaved = ConcurrentHashMap<String, DayLog>()

    init {
        val ended = savedSettings.endingSleepShiftIfDone(dayLog.day)
        if (ended != savedSettings) {
            savedSettings = ended
            saveSettings()
        }
        planDayIfNeeded()
        keepTodaysSchedule()
        planReminders()
        // Closed by force, the app loses its alarms.
        for (timer in timers) setAlarm(timer)
        changed()
    }

    /** Moves on to [at], as each minute starts and when the app comes back, loading its day when that's a new one. */
    fun tick(at: Instant = Instant.now()) {
        now = at
        loadDayIfNeeded()
    }

    private fun change(value: AppSettings) {
        val old = savedSettings
        if (value == old) return
        savedSettings = value
        val scheduleChanged = value.schedule(dayLog.day) != old.schedule(dayLog.day)
        // Block indexes count from wake time, so a selection would point at other times.
        if (shownDay >= dayLog.day && value.schedule(shownDay) != old.schedule(shownDay)) select(null)
        val day = dayLog.day
        loadDayIfNeeded()
        // A shift that's there already is over, so changing the schedule later doesn't start it again.
        savedSettings = savedSettings.endingSleepShiftIfDone(dayLog.day)
        saveSettings()
        // Templates are clock times: moving the wake time moves their blocks too. Whether one notifies moves none, and
        // laying them out again would bring back blocks of it cleared, and take away undo.
        val templatesChanged = layouts(savedSettings.templates) != layouts(old.templates)
        if (templatesChanged || savedSettings.schedule != old.schedule || savedSettings.sleepShift != old.sleepShift) {
            // A later wake time can put you back on the day before, which was lived on the old one and keeps it. A
            // sleep shift can move days ahead and leave today as it is.
            replan(isTodayToo = (templatesChanged || scheduleChanged) && dayLog.day >= day) {
                templatesChanged || savedSettings.schedule(it) != old.schedule(it)
            }
        }
        planReminders()
        changed()
    }

    // Other days

    /** Shows [day], any day at all. */
    fun show(day: String) {
        loadDayIfNeeded()
        if (day == shownDay) return
        otherLog = if (day == dayLog.day) null else load(day)
        select(null)
    }

    /** The saved logs of a day other than today. A day still to come has its templates laid out, the way it will when
     *  it comes, but that's only saved once it's changed. */
    private fun load(day: String): DayLog {
        val log = saved(day)
        if (day <= dayLog.day || log.isPlanned) return log
        return log.plan(settings.templates, 0, schedule(log), settings.categories)
    }

    /** The logs saved for [day], or about to be. */
    private fun saved(day: String): DayLog = unsaved[day] ?: store.load(day, settings)

    /** Shows the day [offset] days from the one shown. */
    fun showDay(offset: Int) {
        DayID.adding(offset, shownDay)?.let(::show)
    }

    fun showToday() = show(dayLog.day)

    fun showTrack(track: Track) {
        if (track == settings.track) return
        settings = settings.copy(track = track)
        select(null)
    }

    // Selecting and editing

    fun select(range: Span?, layer: String? = null) {
        selection = range
        selectedLayer = if (range == null) null else layer
    }

    /** Logs the selection as [categoryID] alone, or clears it with null, keeping it selected. With one activity picked
     *  out, only it is replaced, and the new one is picked out in its place. */
    fun choose(categoryID: String?) {
        val range = selection ?: return
        val layer = selectedLayer
        set(range, categoryID, layer)
        if (layer != null) selectedLayer = categoryID
    }

    /** Clears [range], or just [layer] of it. */
    fun clear(range: Span, layer: String? = null) {
        set(range, null, layer)
        if (layer != null && layer == selectedLayer) selectedLayer = null
    }

    private fun set(range: Span, categoryID: String?, layer: String?) {
        val name = if (layer == null) {
            if (categoryID == null) "Clear Blocks" else "Log Blocks"
        } else {
            if (categoryID == null) "Remove Activity" else "Replace Activity"
        }
        edit(name) { log, schedule ->
            log.set(range, categoryID, settings.track, schedule, settings.categories, layer)
        }
    }

    /** Adds [categoryID] to what the selected blocks hold, or takes it off where they all hold it. Adding is one go:
     *  the Add tool goes back to Normal after. */
    fun toggle(categoryID: String) {
        val range = selection ?: return
        val log = log(shownDay) ?: return
        val isHeld = log.holds(categoryID, range, schedule(log))
        edit(if (isHeld) "Remove Activity" else "Add Activity") { day, schedule ->
            day.toggle(categoryID, range, schedule, settings.categories)
        }
        if (selectedLayer == categoryID) selectedLayer = null
        tool = Tool.NORMAL
    }

    /** Writes [note] on the logged blocks of [range], or on [layer] of them, or takes it off with null: those selected,
     *  or those it was typed for, when the selection, the day or the view has moved on since. */
    fun annotate(
        note: String?, range: Span? = selection, layer: String? = selectedLayer, day: String = shownDay,
        track: Track = settings.track,
    ) {
        if (range == null) return
        edit(if (note == null) "Remove Note" else "Edit Note", day, track) { log, schedule ->
            // The activity it was typed for has been replaced: it goes on the one picked out in its place.
            val new = selectedLayer?.takeIf {
                layer != null && selection == range && isShown(day, track) && !log.holds(layer, range, schedule)
            }
            log.setNote(note, range, track, schedule, settings.categories, new ?: layer)
        }
    }

    /** Whether [day] shows, in the view [track], so the selection is of its blocks. */
    private fun isShown(day: String, track: Track): Boolean = day == shownDay && track == settings.track

    /** Moves the ends of the selected run of one activity to [to], and the selection with them. */
    fun resize(to: Span) {
        val range = selection ?: return
        val layer = selectedLayer
        edit("Resize Blocks") { log, schedule ->
            log.resize(range, to, settings.track, schedule, settings.categories, layer)
        }
        select(to, layer)
    }

    /** Moves what's selected [offset] blocks along, and the selection with it. */
    fun move(offset: Int) {
        val range = selection ?: return
        val layer = selectedLayer
        edit("Move Blocks") { log, schedule ->
            log.move(range, offset, settings.track, schedule, settings.categories, layer)
        }
        select(range.shifted(offset), layer)
    }

    // Undo

    /** What an undo puts back: a day's logs, and the view and selection they were edited in. */
    private data class UndoPoint(
        val name: String, val log: DayLog, val track: Track, val selection: Span?, val layer: String?,
    )

    private val undoStack = mutableStateListOf<UndoPoint>()
    private val redoStack = mutableStateListOf<UndoPoint>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** The last change to the blocks. */
    var lastChange: BlockChange? by mutableStateOf(null)
        private set

    fun undo() = step(undoStack, redoStack, BlockChange.Kind.UNDONE)

    fun redo() = step(redoStack, undoStack, BlockChange.Kind.REDONE)

    /** Puts back the last point of [from], showing the day and view it changed in, and keeps the way back in [to]. */
    private fun step(from: MutableList<UndoPoint>, to: MutableList<UndoPoint>, kind: BlockChange.Kind) {
        loadDayIfNeeded()
        val point = from.lastOrNull() ?: return
        from.removeAt(from.lastIndex)
        show(point.log.day)
        val log = log(point.log.day) ?: return
        val isSameTrack = settings.track == point.track
        to += UndoPoint(
            point.name, log, point.track, if (isSameTrack) selection else null, if (isSameTrack) selectedLayer else null)
        put(point.log)
        settings = settings.copy(track = point.track)
        select(point.selection, point.layer)
        lastChange = BlockChange(kind, point.name)
        save(point.log)
    }

    /** Makes a change to the logs of [day], given its schedule, in [track], which can be undone as [name]. */
    private fun edit(
        name: String, day: String = shownDay, track: Track = settings.track, change: (DayLog, Schedule) -> DayLog,
    ) {
        loadDayIfNeeded()
        val before = log(day) ?: load(day)
        val schedule = schedule(before)
        var log = change(before, schedule)
        // What starts after an activity follows it over the blocks still to come; a day that's over stays as it was.
        firstBlockToCome(log)?.let { log = log.follow(settings.templates, it, before, schedule, settings.categories) }
        if (log == before) return
        put(log)
        val isShown = isShown(day, track)
        undoStack += UndoPoint(
            name, before, track, if (isShown) selection else null, if (isShown) selectedLayer else null)
        redoStack.clear()
        lastChange = BlockChange(BlockChange.Kind.MADE, name)
        save(log)
    }

    /** The block after now on today, the first on a day still to come, and none on a day that's over. */
    private fun firstBlockToCome(log: DayLog): Int? {
        if (log.day > dayLog.day) return 0
        if (log.day != dayLog.day) return null
        return firstBlockToCome
    }

    /** The block after now, today. */
    private val firstBlockToCome: Int get() = todaySnapshot.status.currentIndex?.let { it + 1 } ?: 0

    /** The schedule of a day: today's and those to come follow the settings, and past days keep their own. */
    private fun schedule(log: DayLog): Schedule = settings.schedule(log, dayLog.day)

    /** The logs of [day], when it's today or the other day shown. */
    private fun log(day: String): DayLog? = if (day == dayLog.day) dayLog else otherLog?.takeIf { it.day == day }

    /** Takes [log] as its day's logs, when it's today or the other day shown. */
    private fun put(log: DayLog) {
        if (log.day == dayLog.day) dayLog = log else if (log.day == otherLog?.day) otherLog = log
        planReminders()
    }

    // Timers

    /** Starts a timer of an activity, counting as [countdownMinutes] says, unless the activity has one going already. */
    fun startTimer(categoryID: String) {
        now = Instant.now()
        if (timers.any { it.categoryID == categoryID }) return
        val timer = LiveTimer(
            categoryID = categoryID, countdown = countdownMinutes?.let { it * 60.0 }, startedAt = now)
        put(timers + timer)
        setAlarm(timer)
    }

    private fun setAlarm(timer: LiveTimer) = alarms.set(
        timer, settings.categories.firstOrNull { it.id == timer.categoryID }?.name ?: timer.categoryID, now)

    /** Stops a timer, logging what it ran. */
    fun stopTimer(id: String) {
        now = Instant.now()
        val timer = timers.firstOrNull { it.id == id } ?: return
        deleteTimer(id)
        record(timer.session(now))
    }

    /** Drops a timer without logging what it ran. */
    fun deleteTimer(id: String) {
        put(timers.filter { it.id != id })
        // After anything setting the alarms again from the timers saved before.
        write { alarms.cancel(id) }
    }

    private fun put(timers: List<LiveTimer>) {
        this.timers = timers
        write { store.save(timers) }
        changed()
    }

    /** Logs a stretch a timer ran on each day it ran on, unless it was too short to mean it. */
    private fun record(session: TimerSession) {
        if (session.duration < TimerSession.SHORTEST) return
        loadDayIfNeeded()
        val last = settings.dayID(session.end)
        val days = generateSequence(settings.dayID(session.start)) { DayID.adding(1, it) }
        for (day in days.takeWhile { it <= last }) {
            if (log(day) != null) {
                edit("Stop Timer", day) { log, schedule -> log.record(session, schedule) }
            } else {
                val log = saved(day)
                save(log.record(session, schedule(log)))
            }
        }
    }

    // Settings

    /** Stars a category, adding it to the palette, or unstars it. */
    fun toggleFavorite(id: String) {
        val favorites = settings.favorites
        settings = settings.copy(favorites = if (id in favorites) favorites - id else favorites + id)
    }

    /** Adds an activity of your own to [track] (in [group], for Activity) and returns its id. It isn't starred: it's a
     *  search away until you star it. */
    fun addActivity(track: Track, group: CategoryGroup = CategoryGroup.life): String {
        val category = BlockCategory.new(track, group)
        settings = settings.copy(customCategories = settings.customCategories + category)
        return category.id
    }

    /** Adds a group of your own, in the next of its colors, and returns its id. */
    fun addGroup(): String {
        val colors = CategoryGroup.ownColors
        val group = CategoryGroup.new(colors[settings.customGroups.size % colors.size])
        settings = settings.copy(customGroups = settings.customGroups + group)
        return group.id
    }

    /** Removes a group of your own, once nothing is in it (but activities you removed, which fall back to Life). */
    fun removeGroup(id: String) {
        if (settings.categories.any { it.group?.id == id && !it.isRetired }) return
        settings = settings.copy(customGroups = settings.customGroups.filter { it.id != id })
    }

    /** Adds a template, Lunch at 12:00 for 30 minutes every day to start with, and returns its id. */
    fun addTemplate(): String {
        val activities = settings.categories.filter { it.track == Track.ACTIVITY && !it.isRetired }
        val category = activities.firstOrNull { it.id == "lunch" } ?: activities.firstOrNull()
        val template = Template(categoryID = category?.id ?: "lunch", startMinute = 12 * 60, length = 6)
        settings = settings.copy(templates = settings.templates + template)
        return template.id
    }

    /** Starts moving today's schedule to [target] a step at a time, or changes the shift under way. */
    fun startSleepShift(shift: SleepShift, target: Schedule) {
        settings = settings.copy(schedule = target, sleepShift = shift)
    }

    /** Sets today's times. A sleep shift carries on from them toward its target, from tomorrow night, or ends if
     *  they're there already. */
    fun setSchedule(today: Schedule) {
        val target = settings.schedule
        val rebased = settings.sleepShift?.rebased(today, dayLog.day, target)
        settings = if (rebased == null || rebased.stepCount(target) == 0) {
            settings.copy(schedule = today, sleepShift = null)
        } else {
            settings.copy(sleepShift = rebased)
        }
    }

    /** Where a sleep shift has got to by this morning, or your schedule without one: what a new or edited shift moves
     *  on from, tonight's bedtime first. */
    val shiftPosition: Schedule
        get() = settings.sleepShift?.position(dayLog.day, settings.schedule) ?: settings.schedule

    /** Carries a sleep shift on from this morning with its next step on the night of [day]: tonight takes it, or a
     *  later night holds the steps back. */
    fun resumeSleepShift(day: String) {
        val shift = settings.sleepShift ?: return
        settings = settings.copy(sleepShift = shift.resumed(dayLog.day, day, settings.schedule))
    }

    /** Stops a sleep shift where it's got to: today's schedule becomes the one you keep. */
    fun stopSleepShift() {
        settings = settings.copy(schedule = schedule, sleepShift = null)
    }

    // The day

    /** Switches to the next day's logs once the day rolls over. The screen moves on with it when it shows today. */
    private fun loadDayIfNeeded() {
        // The clock's own time: just back in front, the app hasn't had its next minute yet.
        val at = Instant.now()
        val day = settings.dayID(at)
        if (day == dayLog.day) return
        now = at
        // Back on the day before, as when flying west or waking later, that day keeps the schedule it was lived on.
        val isBack = day < dayLog.day
        dayLog = saved(day)
        if (otherLog == null) select(null)
        // The day you went ahead to has come.
        if (otherLog?.day == day) otherLog = null
        planDayIfNeeded()
        if (!isBack) keepTodaysSchedule()
        val ended = savedSettings.endingSleepShiftIfDone(day)
        if (ended != savedSettings) {
            savedSettings = ended
            saveSettings()
        }
        planReminders()
        changed()
    }

    /** Keeps today's schedule with its logs, so the day keeps its length once it's over. */
    private fun keepTodaysSchedule() {
        if (dayLog.schedule == schedule) return
        dayLog = dayLog.rebased(schedule)
        save(dayLog)
    }

    /** Lays the day's templates out the first time it's seen, the whole day, so a lunch you didn't change counts as
     *  lunch even when the app opens after it. */
    private fun planDayIfNeeded() {
        if (dayLog.isPlanned) return
        dayLog = dayLog.plan(settings.templates, 0, schedule, settings.categories)
        save(dayLog)
    }

    /** The templates as far as where their blocks go: all of each but whether it notifies. */
    private fun layouts(templates: List<Template>): List<Template> = templates.map { it.copy(notifies = false) }

    /** Lays changed templates out again over the blocks still to come, today's when [isTodayToo] and those of the days
     *  ahead already planned that [isChanged] picks; what's already happened stays. Edits from before can't be undone
     *  after it: putting their logs back would take the new plan away too. */
    private fun replan(isTodayToo: Boolean, isChanged: (String) -> Boolean) {
        // With those still being saved, such as the day just gone back from.
        val ahead = (store.savedDays() + unsaved.keys).distinct().filter { it > dayLog.day && isChanged(it) }
        if (isTodayToo || ahead.isNotEmpty()) {
            undoStack.clear()
            redoStack.clear()
        }
        if (isTodayToo) {
            dayLog = dayLog.plan(settings.templates, firstBlockToCome, schedule, settings.categories)
            save(dayLog)
        }
        for (day in ahead) {
            val log = saved(day)
            if (log.isPlanned) save(log.plan(settings.templates, 0, schedule(log), settings.categories))
        }
        otherLog?.takeIf { it.day > dayLog.day && isChanged(it.day) }?.let { otherLog = load(it.day) }
    }

    private fun planReminders() {
        val settings = settings
        val today = dayLog
        val other = otherLog
        write {
            val tomorrow = DayID.adding(1, today.day)
            alarms.plan(
                settings, today, tomorrow?.let { day -> other?.takeIf { it.day == day } ?: store.loadPlanned(day, settings) })
        }
    }

    // Saving

    private fun saveSettings() {
        val settings = savedSettings
        write { store.save(settings) }
    }

    private fun save(log: DayLog) {
        unsaved[log.day] = log
        write {
            store.save(log)
            unsaved.remove(log.day, log)
        }
        if (log.day == dayLog.day) changed()
    }

    /** Tells what shows the day outside the app that it's changed, once it's saved: once for changes that come faster
     *  than it's drawn. */
    private fun changed() {
        val change = changes.incrementAndGet()
        write { if (change == changes.get()) onChange(getApplication<Application>()) }
    }

    /** Runs [work] in the background after everything before it, carrying on when the screen closes. */
    private fun write(work: () -> Unit) {
        inBackground {
            try {
                work()
            } catch (error: IOException) {
                Log.e("TimeBlock", "Couldn't save", error)
            }
        }
    }

    companion object {
        /** Draws the widget or tile again; each app sets its own. */
        var onChange: (Context) -> Unit = {}

        /** How many times the day has changed for what shows it outside the app. */
        private val changes = AtomicInteger()

        @OptIn(ExperimentalCoroutinesApi::class)
        private val saving = CoroutineScope(Dispatchers.IO.limitedParallelism(1))

        /** Runs [work] off the main thread once everything before it is saved, so what it reads is the latest. */
        internal fun inBackground(work: () -> Unit): Job = saving.launch { work() }
    }
}
