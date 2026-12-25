package dev.timeblock.app

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.timeblock.core.AppSettings
import dev.timeblock.core.DayID
import dev.timeblock.core.DayLog
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.LogStore
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant

/** What clicking an activity does: replace what the selected blocks hold, or add it to them (or take it off). */
enum class Tool { NORMAL, ADD }

/**
 * Today, the other day shown, and what's selected, as the Swift app's `AppModel`. Each day's logs are saved as a JSON
 * file in the app's own storage, under TimeBlock/Days as on Apple devices, written in the background one after
 * another. Edits can be undone and redone.
 */
class DayModel(application: Application) : AndroidViewModel(application) {
    private val store = LogStore(File(application.filesDir, "TimeBlock/Days"))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val saving = Dispatchers.IO.limitedParallelism(1)

    // Settings aren't saved yet: the standard day, 07:00 to 23:00, with the view switch kept until the app closes.
    var settings by mutableStateOf(AppSettings.standard)
        private set

    var now: Instant by mutableStateOf(Instant.now())
        private set

    /** Today's logs. */
    private var dayLog: DayLog by mutableStateOf(load(now))

    /** The logs of the day shown when it isn't today. */
    private var otherLog: DayLog? by mutableStateOf(null)

    /** Blocks picked out to log next, kept after logging them so another pick replaces it. */
    var selection by mutableStateOf<Span?>(null)
        private set

    /** The one activity of the selected blocks picked out, or null for all they hold. */
    var selectedLayer by mutableStateOf<String?>(null)
        private set

    var tool by mutableStateOf(Tool.NORMAL)

    val today: String get() = dayLog.day
    val shownDay: String get() = otherLog?.day ?: dayLog.day
    val isShowingToday: Boolean get() = otherLog == null

    /** What the screen shows: today now, or the other day gone to. */
    val snapshot: DaySnapshot by derivedStateOf {
        otherLog?.let { settings.snapshot(it, dayLog.day) } ?: settings.snapshot(now, dayLog)
    }

    /** Moves on to [at], loading its day when that's a new one. */
    fun tick(at: Instant = Instant.now()) {
        now = at
        if (settings.dayID(at) != dayLog.day) {
            val wasToday = isShowingToday
            dayLog = load(at)
            if (wasToday) select(null)
        }
    }

    // Other days

    /** Shows [day], any day at all. */
    fun show(day: String) {
        if (day == shownDay) return
        otherLog = if (day == dayLog.day) null else store.load(day, settings.schedule(day).wakeMinute)
        select(null)
    }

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
        edit { log, schedule ->
            log.set(range, categoryID, settings.track, schedule, settings.categories, layer)
        }
        if (layer != null) selectedLayer = categoryID
    }

    /** Adds [categoryID] to what the selected blocks hold, or takes it off where they all hold it. Adding is one go:
     *  the Add tool goes back to Normal after. */
    fun toggle(categoryID: String) {
        val range = selection ?: return
        edit { log, schedule -> log.toggle(categoryID, range, schedule, settings.categories) }
        if (selectedLayer == categoryID) selectedLayer = null
        tool = Tool.NORMAL
    }

    /** Writes [note] on the logged blocks selected (or the activity picked out of them), or takes it off with null. */
    fun annotate(note: String?) {
        val range = selection ?: return
        val layer = selectedLayer
        edit { log, schedule -> log.setNote(note, range, settings.track, schedule, settings.categories, layer) }
    }

    // Undo

    /** What an undo puts back: a day's logs, and the view and selection they were edited in. */
    private data class UndoPoint(val log: DayLog, val track: Track, val selection: Span?, val layer: String?)

    private val undoStack = mutableStateListOf<UndoPoint>()
    private val redoStack = mutableStateListOf<UndoPoint>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun undo() = step(undoStack, redoStack)

    fun redo() = step(redoStack, undoStack)

    /** Puts back the last point of [from], showing the day and view it changed in, and keeps the way back in [to]. */
    private fun step(from: MutableList<UndoPoint>, to: MutableList<UndoPoint>) {
        val point = from.removeLastOrNull() ?: return
        show(point.log.day)
        val log = log(point.log.day) ?: return
        val isSameTrack = settings.track == point.track
        to += UndoPoint(log, point.track, if (isSameTrack) selection else null, if (isSameTrack) selectedLayer else null)
        put(point.log)
        settings = settings.copy(track = point.track)
        select(point.selection, point.layer)
        save(point.log)
    }

    /** Makes a change to the logs of the day shown, given its schedule, which can be undone. */
    private fun edit(change: (DayLog, Schedule) -> DayLog) {
        val before = otherLog ?: dayLog
        val log = change(before, settings.schedule(before, dayLog.day))
        if (log == before) return
        put(log)
        undoStack += UndoPoint(before, settings.track, selection, selectedLayer)
        redoStack.clear()
        save(log)
    }

    /** The logs of [day], when it's today or the other day shown. */
    private fun log(day: String): DayLog? = if (day == dayLog.day) dayLog else otherLog?.takeIf { it.day == day }

    /** Takes [log] as its day's logs: today's, or the other day's shown. */
    private fun put(log: DayLog) {
        if (log.day == dayLog.day) dayLog = log else otherLog = log
    }

    private fun save(log: DayLog) {
        viewModelScope.launch(saving) { store.save(log) }
    }

    private fun load(at: Instant): DayLog = store.load(settings.dayID(at), settings.schedule(at).wakeMinute)
}
