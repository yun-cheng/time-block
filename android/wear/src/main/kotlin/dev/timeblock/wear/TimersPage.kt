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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.abs
import kotlin.math.floor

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

/** The timers going, each to stop or delete, and a new one to start, counting up or down from a length. */
@Composable
fun TimersPage(model: DayModel, theme: MoodTheme) {
    var now by remember { mutableStateOf(Instant.now()) }
    var isPicking by remember { mutableStateOf(false) }
    val askToNotify = rememberNotificationRequest()
    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    PageList {
        item { Heading("Timers", theme) }
        for (timer in model.timers) item(timer.id) { TimerRow(model, timer, now, theme) }
        item { RowButton("Start", theme, Icons.Rounded.PlayArrow, isPicked = true) { isPicking = true } }
        item {
            RowButton("Count up", theme, Icons.Rounded.Timer, isPicked = model.countdownMinutes == null) {
                model.countdownMinutes = null
            }
        }
        for (minutes in (model.countdownPresets + listOfNotNull(model.countdownMinutes)).distinct().sorted()) {
            item {
                RowButton(
                    CountdownLength.text(minutes), theme, Icons.Rounded.HourglassBottom,
                    isPicked = model.countdownMinutes == minutes,
                ) { model.countdownMinutes = minutes }
            }
        }
    }
    Page(isPicking, theme, { isPicking = false }) {
        ActivityList(model.snapshot, theme, "Start a timer") { id ->
            if (model.countdownMinutes != null) askToNotify()
            model.startTimer(id)
            isPicking = false
        }
    }
}

@Composable
private fun TimerRow(model: DayModel, timer: LiveTimer, now: Instant, theme: MoodTheme) {
    val category = model.todaySnapshot.categories[timer.categoryID]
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
                category?.name ?: timer.categoryID, color = theme.text, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                clock(remaining ?: timer.elapsed(now)), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = if (remaining != null && remaining < 0) theme.overtimeBlock else theme.text)
        }
        RoundButton(Icons.Rounded.Delete, "Delete without logging", theme, size = 36.dp) { model.deleteTimer(timer.id) }
        RoundButton(Icons.Rounded.Stop, "Stop and log", theme, size = 36.dp, fill = 0.28f) { model.stopTimer(timer.id) }
    }
}

/** "4:05", "1:04:05", and "−0:12" for a countdown past zero. */
internal fun clock(seconds: Double): String {
    val whole = abs(floor(seconds).toInt())
    val (hours, minutes) = whole / 3600 to whole / 60 % 60
    val rest = whole % 60
    val text = if (hours > 0) "%d:%02d:%02d".format(hours, minutes, rest) else "%d:%02d".format(minutes, rest)
    return if (seconds < 0 && whole > 0) "−$text" else text
}
