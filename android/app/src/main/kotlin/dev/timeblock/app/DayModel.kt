package dev.timeblock.app

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.timeblock.core.AppSettings
import dev.timeblock.core.DayLog
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.LogStore
import dev.timeblock.core.Span
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant

/**
 * Today and what's selected on it. Each day's logs are saved as a JSON file in the app's own storage, under
 * TimeBlock/Days as on Apple devices, written in the background one after another.
 */
class DayModel(application: Application) : AndroidViewModel(application) {
    private val store = LogStore(File(application.filesDir, "TimeBlock/Days"))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val saving = Dispatchers.IO.limitedParallelism(1)

    // Settings aren't saved yet: the standard day, 07:00 to 23:00.
    var settings by mutableStateOf(AppSettings.standard)
        private set

    var now: Instant by mutableStateOf(Instant.now())
        private set

    var log: DayLog by mutableStateOf(load(now))
        private set

    /** Blocks picked out to log next, kept after logging them so another pick replaces it. */
    var selection by mutableStateOf<Span?>(null)
        private set

    /** The one activity of the selected blocks picked out, or null for all they hold. */
    var selectedLayer by mutableStateOf<String?>(null)
        private set

    val snapshot: DaySnapshot by derivedStateOf { settings.snapshot(now, log) }

    /** Moves on to [at], loading its day when that's a new one. */
    fun tick(at: Instant = Instant.now()) {
        now = at
        val day = settings.dayID(at)
        if (day != log.day) {
            log = load(at)
            select(null)
        }
    }

    fun select(range: Span?, layer: String? = null) {
        selection = range
        selectedLayer = if (range == null) null else layer
    }

    /** Logs the selection as [categoryID] alone, or clears it with null. With one activity picked out, only it is
     *  replaced, and the new one is picked out in its place. */
    fun log(categoryID: String?) {
        val range = selection ?: return
        val layer = selectedLayer
        update(log.set(range, categoryID, snapshot.track, settings.schedule(now), settings.categories, layer))
        if (layer != null) selectedLayer = categoryID
        if (categoryID == null) select(null)
    }

    private fun update(day: DayLog) {
        log = day
        viewModelScope.launch(saving) { store.save(day) }
    }

    private fun load(at: Instant): DayLog = store.load(settings.dayID(at), settings.schedule(at).wakeMinute)
}
