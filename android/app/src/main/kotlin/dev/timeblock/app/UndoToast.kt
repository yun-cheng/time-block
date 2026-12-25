package dev.timeblock.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.shared.BlockChange
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import kotlinx.coroutines.delay

/** Offers to take back the last change to the blocks, or put back the one just undone, for a few seconds after it, or
 *  as long as the mouse is on it. */
@Composable
fun UndoToast(model: DayModel, theme: MoodTheme, modifier: Modifier = Modifier) {
    val change = model.lastChange
    // What's changed already when the screen opens, or turns, isn't news.
    var seen by remember { mutableStateOf(change) }
    var isShown by remember { mutableStateOf(false) }
    val hovering = remember { MutableInteractionSource() }
    val isHovered by hovering.collectIsHoveredAsState()
    LaunchedEffect(change, isHovered) {
        if (change === seen && !isShown) return@LaunchedEffect
        isShown = true
        if (isHovered) return@LaunchedEffect
        delay(if (change === seen) 2_000 else 5_000)
        seen = change
        isShown = false
    }
    AnimatedVisibility(
        isShown && change != null, modifier,
        enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
    ) {
        if (change == null) return@AnimatedVisibility
        val isRedo = change.kind == BlockChange.Kind.UNDONE
        val shape = CircleShape
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(12.dp)
                .shadow(8.dp, shape)
                .background(theme.backgroundTop, shape)
                .border(1.dp, theme.text.copy(alpha = 0.15f), shape)
                .clip(shape)
                .hoverable(hovering)
                .clickable { if (isRedo) model.redo() else model.undo() }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .heightIn(min = 44.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            Icon(
                if (isRedo) Icons.AutoMirrored.Rounded.Redo else Icons.AutoMirrored.Rounded.Undo, null,
                tint = theme.text, modifier = Modifier.size(18.dp))
            Text(
                "${if (isRedo) "Redo" else "Undo"} ${change.name}",
                color = theme.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
