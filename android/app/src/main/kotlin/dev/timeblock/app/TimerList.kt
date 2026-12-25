package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.LiveTimer
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.math.abs

/** Opens the timer dialog, beside what's on now. */
@Composable
fun StartTimerButton(theme: MoodTheme, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
    ) { IconLabel("Start Timer", symbolIcon("stopwatch"), theme.secondaryText) }
}

/** "4:07", "1:02:03", or "−2:13" past zero. */
fun timerClock(seconds: Double): String {
    val whole = abs(seconds).toLong()
    val sign = if (seconds <= -1) "−" else ""
    val hours = whole / 3600
    val minutes = whole / 60 % 60
    return if (hours > 0) "%s%d:%02d:%02d".format(sign, hours, minutes, whole % 60)
    else "%s%d:%02d".format(sign, minutes, whole % 60)
}

/** The timers going, each with its activity, its time (counting up, or down and then on past zero, in the accent
 *  color) and buttons to stop it and to delete it, which asks first. The times go on each second. */
@Composable
fun TimerList(model: DayModel, categories: Map<String, BlockCategory>, theme: MoodTheme) {
    var deletingID by rememberSaveable { mutableStateOf<String?>(null) }
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1000 - System.currentTimeMillis() % 1000)
            value = Instant.now()
        }
    }
    val name = { timer: LiveTimer -> categories[timer.categoryID]?.name ?: timer.categoryID }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (timer in model.timers) {
            TimerRow(
                timer, name(timer), categories[timer.categoryID], maxOf(now, timer.startedAt), theme,
                stop = { model.stopTimer(timer.id) }, delete = { deletingID = timer.id })
        }
    }
    model.timers.firstOrNull { it.id == deletingID }?.let { timer ->
        AlertDialog(
            onDismissRequest = { deletingID = null },
            title = { Text("Delete the ${name(timer)} timer?") },
            text = { Text("The ${timerClock(timer.elapsed(now))} it has run won't be logged.") },
            confirmButton = {
                TextButton({
                    deletingID = null
                    model.deleteTimer(timer.id)
                }) { Text("Delete", color = Color(0xFFE5484D)) }
            },
            dismissButton = { TextButton({ deletingID = null }) { Text("Cancel") } })
    }
}

@Composable
private fun TimerRow(
    timer: LiveTimer, name: String, category: BlockCategory?, now: Instant, theme: MoodTheme,
    stop: () -> Unit, delete: () -> Unit,
) {
    val remaining = timer.remaining(now)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(7.dp))
            .padding(start = 8.dp, end = 2.dp),
    ) {
        Box(Modifier.weight(1f)) {
            IconLabel(name, symbolIcon(category?.symbol ?: "questionmark"), category?.let(theme::color) ?: theme.text)
        }
        Icon(
            if (timer.countdown == null) Icons.Rounded.Timer else Icons.Rounded.HourglassBottom,
            timer.countdown?.let { "Counting down from ${it.toInt() / 60} min" } ?: "Counting up",
            tint = theme.secondaryText, modifier = Modifier.size(15.dp))
        Text(
            timerClock(remaining ?: timer.elapsed(now)),
            color = if (remaining != null && remaining < 0) theme.accent else theme.text,
            fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
        TimerButton(Icons.Rounded.Stop, "Stop the $name timer", theme, stop)
        TimerButton(Icons.Rounded.Delete, "Delete the $name timer", theme, delete)
    }
}

@Composable
private fun TimerButton(icon: ImageVector, description: String, theme: MoodTheme, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) { Icon(icon, description, tint = theme.text, modifier = Modifier.size(20.dp)) }
}
