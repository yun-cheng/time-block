package dev.timeblock.wear

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.timeblock.core.Mood
import dev.timeblock.shared.MoodTheme
import kotlinx.coroutines.delay

/** Stable pseudo-random value from 0 up to 1, the phone's, so the same blocks drip on both. */
internal fun noise(a: Int, b: Int = 0): Double {
    var x = ((a.toLong() * 73_856_093L) xor (b.toLong() * 19_349_663L)).toULong() + 0x9E37_79B9_7F4A_7C15uL
    x = (x xor (x shr 30)) * 0xBF58_476D_1CE4_E5B9uL
    x = (x xor (x shr 27)) * 0x94D0_49BB_1331_11EBuL
    x = x xor (x shr 31)
    return (x shr 11).toDouble() / (1L shl 53).toDouble()
}

/**
 * The clock the late night's looks move by, in seconds, at 15 fps. Read it only while drawing. It stays at 0, a still
 * frame, before it's that late, under a page, while the watch is dimmed, and with the system's animations off.
 */
@Composable
internal fun horrorClock(mood: Mood, isCovered: Boolean): State<Double> {
    val context = LocalContext.current
    val isOff = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val isStill = isOff || isCovered || LocalIsAmbient.current || mood < Mood.DREAD
    if (isStill) return remember { mutableDoubleStateOf(0.0) }
    return produceState(0.0) {
        while (true) {
            withFrameNanos { value = it / 1e9 % 10_000 }
            delay(1000L / 15)
        }
    }
}

/** The mood's colors behind everything. Past bedtime the edges close in, then come scanlines and, with [time], a
 *  flicker. */
fun Modifier.moodBackground(theme: MoodTheme, time: State<Double>? = null): Modifier = drawBehind {
    val mood = theme.mood
    drawRect(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom)))
    if (mood >= Mood.UNEASY) {
        drawRect(
            Brush.radialGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = if (mood == Mood.UNEASY) 0.45f else 0.75f)),
                radius = maxOf(size.width, size.height, 1f) * 0.75f))
    }
    if (mood == Mood.NIGHTMARE) {
        val line = 1.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawRect(Color.White.copy(alpha = 0.035f), Offset(0f, y), Size(size.width, line))
            y += 3 * line
        }
    }
    val now = time?.value ?: 0.0
    if (now > 0 && mood >= Mood.DREAD && noise((now * 12).toInt(), 42) < if (mood == Mood.NIGHTMARE) 0.08 else 0.04) {
        drawRect(Color.Black.copy(alpha = 0.35f))
    }
}
