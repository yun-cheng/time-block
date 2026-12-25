package dev.timeblock.shared

import android.content.Context
import dev.timeblock.core.AppSettings
import dev.timeblock.core.DayLog
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.LiveTimer
import dev.timeblock.core.LogStore
import dev.timeblock.core.TimeBlockJson
import dev.timeblock.core.Track
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant

/**
 * What's saved, in the app's own storage under TimeBlock: the settings, the timers going, and a file for each day's
 * logs, all as the JSON the Apple apps write. The app writes them, and the widget, the alarms and the tile read them.
 */
class DayStore(context: Context) {
    private val directory = File(context.filesDir, "TimeBlock")
    private val logs = LogStore(File(directory, "Days"))
    private val settingsFile = File(directory, "settings.json")
    private val timersFile = File(directory, "timers.json")

    fun loadSettings(): AppSettings = read(settingsFile, AppSettings.serializer()) ?: AppSettings.standard

    fun save(settings: AppSettings) = write(settingsFile, AppSettings.serializer(), settings)

    fun loadTimers(): List<LiveTimer> = read(timersFile, ListSerializer(LiveTimer.serializer())) ?: emptyList()

    fun save(timers: List<LiveTimer>) = write(timersFile, ListSerializer(LiveTimer.serializer()), timers)

    /** The logs saved for [day], or an empty day. */
    fun load(day: String, settings: AppSettings): DayLog = logs.load(day, settings.schedule(day).wakeMinute)

    /** The logs of [day] with its routine laid out, as the app lays it out the first time it sees the day. */
    fun loadPlanned(day: String, settings: AppSettings): DayLog {
        val log = load(day, settings)
        return if (log.isPlanned) log else log.plan(settings.templates, 0, settings.schedule(day), settings.categories)
    }

    fun save(log: DayLog) = logs.save(log)

    fun savedDays(): List<String> = logs.savedDays()

    /** The day at [at] as saved, for what shows it without the app open: in [track], or else the app's view. */
    fun snapshot(at: Instant = Instant.now(), track: Track? = null): DaySnapshot = snapshots(listOf(at), track).single()

    /** The day at each of [times], for what's worked out ahead: read once for them all. */
    fun snapshots(times: List<Instant>, track: Track? = null): List<DaySnapshot> {
        val settings = loadSettings()
        val timers = loadTimers()
        val days = HashMap<String, DayLog>()
        return times.map { at ->
            val log = days.getOrPut(settings.dayID(at)) { loadPlanned(settings.dayID(at), settings) }
            settings.snapshot(at, log, track, timers = timers)
        }
    }

    /** What [file] holds, or null when there's none. One that can't be read is moved aside, so saving doesn't write
     *  over it. */
    private fun <T> read(file: File, serializer: KSerializer<T>): T? {
        val text = try {
            file.readText()
        } catch (_: IOException) {
            return null
        }
        return try {
            TimeBlockJson.decodeFromString(serializer, text)
        } catch (_: IllegalArgumentException) {
            file.renameTo(File(directory, "${file.name}.${Instant.now().epochSecond}.unreadable"))
            null
        }
    }

    /** Writes [file] whole, so it's never left half written. */
    private fun <T> write(file: File, serializer: KSerializer<T>, value: T) {
        directory.mkdirs()
        val temporary = File.createTempFile(file.name, ".saving", directory)
        temporary.writeText(TimeBlockJson.encodeToString(serializer, value))
        Files.move(
            temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
