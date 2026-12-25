package dev.timeblock.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import dev.timeblock.shared.MoodTheme

/** Whether the watch is dimmed on the wrist: pages step aside for the day, and nothing moves. */
val LocalIsAmbient = compositionLocalOf { false }

/** A screen over the one before it, swiped away to go back. It keeps its place while the watch is dimmed. */
@Composable
fun Page(isShown: Boolean, theme: MoodTheme, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(visible = isShown && !LocalIsAmbient.current, onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxSize()
                .moodBackground(theme),
        ) { content() }
    }
}

/** A list that the crown scrolls, its rows shrinking toward the round edges. It opens with its heading in sight and the
 *  first two rows on either side of the middle, where a round screen has room for them. */
@Composable
fun PageList(content: ScalingLazyListScope.() -> Unit) {
    val above = with(LocalDensity.current) { 26.dp.roundToPx() }
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = rememberScalingLazyListState(initialCenterItemIndex = 1, initialCenterItemScrollOffset = above),
        contentPadding = PaddingValues(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        content = content)
}

@Composable
fun Heading(text: String, theme: MoodTheme) {
    Text(
        text, color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 6.dp, start = 16.dp, end = 16.dp))
}

/** A few words of explanation between rows. */
@Composable
fun Caption(text: String, theme: MoodTheme, color: Color = theme.secondaryText) {
    Text(
        text, color = color, fontSize = 12.sp, textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
}

/** A row to tap: a symbol, a name, and what it's set to, beside the name or under it. The one picked is filled in. */
@Composable
fun RowButton(
    text: String, theme: MoodTheme, icon: ImageVector? = null, tint: Color = theme.text, value: String? = null,
    caption: String? = null, isPicked: Boolean = false, isEnabled: Boolean = true, modifier: Modifier = Modifier,
    longClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (isEnabled) 1f else 0.4f)
            .clip(RoundedCornerShape(24.dp))
            .background(theme.text.copy(alpha = if (isPicked) 0.28f else 0.1f))
            .combinedClickable(
                enabled = isEnabled, role = Role.Button, onLongClickLabel = longClickLabel, onLongClick = onLongClick,
                onClick = onClick)
            .semantics { selected = isPicked }
            .padding(horizontal = 14.dp, vertical = 5.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text, color = theme.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (caption != null) {
                Text(
                    caption, color = theme.secondaryText, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 4,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null) Text(value, color = theme.secondaryText, fontSize = 13.sp, maxLines = 1)
    }
}

/** A round button with just a symbol. */
@Composable
fun RoundButton(
    icon: ImageVector, description: String, theme: MoodTheme, modifier: Modifier = Modifier, size: Dp = 40.dp,
    fill: Float = 0.12f, isEnabled: Boolean = true, onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .alpha(if (isEnabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(theme.text.copy(alpha = fill))
            .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, description, tint = theme.text, modifier = Modifier.size(size * 0.5f))
    }
}
