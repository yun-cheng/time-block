package dev.timeblock.shared

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.timeblock.core.AppSettings
import dev.timeblock.core.DayID
import dev.timeblock.core.DayLog
import dev.timeblock.core.LiveTimer
import dev.timeblock.core.Reminder
import dev.timeblock.core.reminders
import java.time.Instant

/**
 * Says when a countdown gets to zero, even while the app is in front; the timer keeps counting past it. Says when the
 * day's reminders come too. Alarms can't be listed, so the reminders set are kept, to call off later, each as its time
 * and its id: "1766650200000 reminder-…".
 */
class Alarms(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val preferences = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    /** Sets the alarm for a countdown. */
    fun set(timer: LiveTimer, name: String, at: Instant) {
        val zero = timer.zeroDate ?: return
        val minutes = ((timer.countdown ?: return) / 60).toInt()
        if (zero <= at) return
        schedule(timer.id, zero, "$name: time's up", "$minutes min done. The timer keeps going until you stop it.")
    }

    fun cancel(id: String) {
        val pending = PendingIntent.getBroadcast(context, 0, intent(id), flags or PendingIntent.FLAG_NO_CREATE) ?: return
        manager.cancel(pending)
        pending.cancel()
    }

    /** Sets the reminders [today] and [tomorrow] have coming, in place of the ones set before. Tomorrow's are set
     *  ahead, for a day the app isn't opened. */
    fun plan(settings: AppSettings, today: DayLog, tomorrow: DayLog?, after: Instant = Instant.now()) {
        val all = listOfNotNull(today, tomorrow).flatMap { settings.reminders(it, Instant.EPOCH) }
        val reminders = all.filter { it.date > after }
        val ids = reminders.map { it.id }.toMutableSet()
        val planned = reminders.map { entry(it.id, it.date) }.toMutableSet()
        // Without leave to be exact, one whose time has come may not have been shown yet: it's still to be.
        val due = all.filter { it.date <= after }.map { entry(it.id, it.date) }.toSet()
        for (old in preferences.getStringSet(PLANNED, emptySet()).orEmpty()) {
            val id = old.substringAfter(' ')
            if (id !in ids) if (old in due) planned += old else cancel(id)
        }
        for (reminder in reminders) schedule(reminder.id, reminder.date, reminder.title, reminder.body)
        // A day with nothing to say, as at the weekend, still sets the days after it, with an alarm that shows nothing.
        val isQuiet = tomorrow != null && reminders.none { it.id.startsWith("${Reminder.ID_PREFIX}${tomorrow.day}-") }
        if (isQuiet && settings.templates.any { it.notifies && it.isEnabled && it.weekdays.isNotEmpty() }) {
            DayID.instant(settings.schedule(tomorrow.day).wakeMinute, tomorrow.day)?.let {
                planned += entry(NEXT, it)
                schedule(NEXT, it)
            }
        }
        preferences.edit().putStringSet(PLANNED, planned).apply()
    }

    private fun entry(id: String, at: Instant) = "${at.toEpochMilli()} $id"

    /** Sets everything again from what's saved, as after a restart. */
    fun planFromStore(now: Instant = Instant.now()) {
        val store = DayStore(context)
        val settings = store.loadSettings()
        val today = settings.dayID(now)
        val tomorrow = DayID.adding(1, today)
        plan(
            settings, store.loadPlanned(today, settings), tomorrow?.let { store.loadPlanned(it, settings) }, now)
        val names = settings.categories.associate { it.id to it.name }
        for (timer in store.loadTimers()) set(timer, names[timer.categoryID] ?: timer.categoryID, now)
    }

    private fun schedule(id: String, at: Instant, title: String? = null, body: String? = null) {
        val intent = intent(id).putExtra(TITLE, title).putExtra(BODY, body)
        val pending = PendingIntent.getBroadcast(context, 0, intent, flags or PendingIntent.FLAG_UPDATE_CURRENT)
        // Without leave to be exact, as near as the system allows.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
        }
    }

    /** Told apart by its data, since extras don't count when pending intents are matched. */
    private fun intent(id: String) = Intent(context, AlarmReceiver::class.java)
        .setData(Uri.fromParts("timeblock", id, null))

    private val flags get() = PendingIntent.FLAG_IMMUTABLE

    companion object {
        internal const val TITLE = "title"
        internal const val BODY = "body"
        private const val PLANNED = "planned"

        /** The alarm that only sets the ones after it. */
        private const val NEXT = "${Reminder.ID_PREFIX}next"
        private const val CHANNEL = "reminders"

        /** Shows a notification that opens the app. */
        internal fun notify(context: Context, id: String, title: String, body: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Reminders and timers", NotificationManager.IMPORTANCE_HIGH))
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
            NotificationManagerCompat.from(context).notify(
                id, 0,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setContentIntent(open)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .build())
        }
    }
}

/** Shows what an alarm was set to say. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.schemeSpecificPart ?: return
        intent.getStringExtra(Alarms.TITLE)?.let {
            Alarms.notify(context, id, it, intent.getStringExtra(Alarms.BODY) ?: "")
        }
        // Each reminder sets the ones after it, so they keep coming on days the app isn't opened.
        if (id.startsWith(Reminder.ID_PREFIX)) inBackground { Alarms(context).planFromStore() }
    }
}

/** Sets the alarms again after a restart, an update, or a change of clock or time zone. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        inBackground {
            Alarms(context).planFromStore()
            DayModel.onChange(context.applicationContext)
        }
    }
}

/** Does [work] with the app's own saving, which the system waits for: reading the day and drawing it would hold up the
 *  screen, and alarms set from before a change would be set over those set after it. */
private fun BroadcastReceiver.inBackground(work: () -> Unit) {
    val pending = goAsync()
    DayModel.inBackground {
        try {
            work()
        } finally {
            pending.finish()
        }
    }
}
