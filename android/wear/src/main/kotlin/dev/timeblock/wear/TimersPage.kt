package dev.timeblock.wear

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import dev.timeblock.core.CountdownLength
import dev.timeblock.core.LiveTimer
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.delay

/** Asks to show notifications, on the versions of Android that need asking. */
@Composable
fun rememberNotificationRequest(): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** The timers going, each to stop or delete, and a new one to start, counting up, or down from a length: a starred one,
 *  or any other from the wheels. */
@Composable
fun TimersPage(model: DayModel, theme: MoodTheme) {
    var now by remember { mutableStateOf(Instant.now()) }
    // The countdown's length, kept while counting up so counting down goes back to it.
    var length by remember { mutableIntStateOf(model.countdownDefault) }
    var isPicking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LiveTimer?>(null) }
    var pressed by remember { mutableStateOf<Int?>(null) }
    val askToNotify = rememberNotificationRequest()
    // Each time it opens, a countdown starts at the default.
    LaunchedEffect(Unit) { if (model.countdownMinutes != null) model.countdownMinutes = length }
    val isAmbient = LocalIsAmbient.current
    LaunchedEffect(isAmbient) {
        while (!isAmbient) {
            now = Instant.now()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    val setLength = { minutes: Int ->
        length = minutes
        model.countdownMinutes = minutes
    }
    val minutes = model.countdownMinutes
    PageList {
        item { Heading("Timers", theme) }
        for (timer in model.timers) {
            item(timer.id) { TimerRow(model, timer, maxOf(now, timer.startedAt), theme) { deleting = timer } }
        }
        item { RowButton("Start Timer", theme, Icons.Rounded.PlayArrow, isPicked = true) { isPicking = true } }
        item {
            RowButton("Count Down", theme, Icons.Rounded.HourglassBottom, isPicked = minutes != null) {
                model.countdownMinutes = length
            }
        }
        item {
            RowButton("Count Up", theme, Icons.Rounded.Timer, isPicked = minutes == null) {
                model.countdownMinutes = null
            }
        }
        if (minutes == null) {
            item { Caption("It counts up from zero until you stop it.", theme) }
            return@PageList
        }
        item { LengthRow("Length", minutes, 1..CountdownLength.LONGEST, theme, step = 1, set = setLength) }
        for (preset in model.countdownPresets) {
            item {
                RowButton(
                    CountdownLength.text(preset), theme, Icons.Rounded.Star, isPicked = preset == minutes,
                    longClickLabel = "More", onLongClick = { pressed = preset },
                ) { setLength(preset) }
            }
        }
        if (minutes !in model.countdownPresets) {
            item {
                RowButton("Star", theme, Icons.Rounded.StarOutline, caption = CountdownLength.text(minutes)) {
                    model.countdownPresets = (model.countdownPresets + minutes).sorted()
                }
            }
        }
        if (minutes != model.countdownDefault) {
            item {
                RowButton("Set as Default", theme, Icons.Rounded.CheckCircle, caption = CountdownLength.text(minutes)) {
                    model.countdownDefault = minutes
                }
            }
        }
    }
    Page(isPicking, theme, { isPicking = false }) {
        val going = model.timers.map { it.categoryID }.toSet()
        ActivityList(
            model.snapshot, theme, "Start Timer", model::toggleFavorite,
            unavailable = { id -> "Has a timer going".takeIf { id in going } },
        ) { id ->
            if (model.countdownMinutes != null) askToNotify()
            model.startTimer(id)
            isPicking = false
        }
    }
    Page(pressed != null, theme, { pressed = null }) {
        val preset = pressed ?: return@Page
        PageList {
            item { Heading(CountdownLength.text(preset), theme) }
            item {
                RowButton("Unstar", theme, Icons.Rounded.StarOutline) {
                    model.countdownPresets -= preset
                    pressed = null
                }
            }
            if (preset != model.countdownDefault) {
                item {
                    RowButton("Set as Default", theme, Icons.Rounded.CheckCircle) {
                        model.countdownDefault = preset
                        pressed = null
                    }
                }
            }
        }
    }
    Page(deleting != null, theme, { deleting = null }) {
        val timer = deleting ?: return@Page
        PageList {
            item { Heading("Delete the ${name(model, timer)} timer?", theme) }
            item { Caption("The ${clock(timer.elapsed(now))} it has run won't be logged.", theme) }
            item {
                RowButton("Delete", theme, Icons.Rounded.Delete) {
                    deleting = null
                    model.deleteTimer(timer.id)
                }
            }
            item { RowButton("Cancel", theme, Icons.Rounded.Cancel) { deleting = null } }
        }
    }
}

private fun name(model: DayModel, timer: LiveTimer): String =
    model.todaySnapshot.categories[timer.categoryID]?.name ?: timer.categoryID

@Composable
private fun TimerRow(model: DayModel, timer: LiveTimer, now: Instant, theme: MoodTheme, delete: () -> Unit) {
    val category = model.todaySnapshot.categories[timer.categoryID]
    val name = name(model, timer)
    val remaining = timer.remaining(now)
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (category != null) {
            Icon(symbolIcon(category.symbol), null, tint = theme.color(category), modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                name, color = theme.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(
                clock(remaining ?: timer.elapsed(now)), fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (remaining != null && remaining < 0) theme.accent else theme.text)
        }
        RoundButton(Icons.Rounded.Delete, "Delete the $name timer", theme, onClick = delete)
        RoundButton(Icons.Rounded.Stop, "Stop the $name timer", theme, fill = 0.28f) { model.stopTimer(timer.id) }
    }
}

/** "4:05", "1:04:05", and "−0:12" for a countdown past zero, as on the phone. */
internal fun clock(seconds: Double): String {
    val whole = abs(seconds).toLong()
    val (hours, minutes) = whole / 3600 to whole / 60 % 60
    val rest = whole % 60
    val text = if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest) else "%d:%02d".format(minutes, rest)
    return if (seconds <= -1) "−$text" else text
}
