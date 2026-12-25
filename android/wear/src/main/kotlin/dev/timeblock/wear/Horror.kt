package dev.timeblock.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import dev.timeblock.core.Mood
import dev.timeblock.shared.animationClock
import dev.timeblock.shared.reducesMotion

/**
 * The clock the late night's looks move by (see [animationClock]). It stays at 0, a still frame, before it's that late,
 * under a page, while the watch is dimmed, and with the system's animations off.
 */
@Composable
internal fun horrorClock(mood: Mood, isCovered: Boolean): State<Double> =
    animationClock(mood >= Mood.DREAD && !isCovered && !LocalIsAmbient.current && !reducesMotion())
