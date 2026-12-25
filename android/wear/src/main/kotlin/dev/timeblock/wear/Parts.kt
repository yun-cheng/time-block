package dev.timeblock.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import dev.timeblock.shared.MoodTheme

/** The mood's colors behind everything. */
fun Modifier.moodBackground(theme: MoodTheme): Modifier =
    background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom)))

/** A screen over the one before it, swiped away to go back. */
@Composable
fun Page(isShown: Boolean, theme: MoodTheme, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(visible = isShown, onDismissRequest = onDismiss) {
        Box(
            Modifier
                .fillMaxSize()
                .moodBackground(theme),
        ) { content() }
    }
}

/** A list that the crown scrolls, its rows shrinking toward the round edges. */
@Composable
fun PageList(content: ScalingLazyListScope.() -> Unit) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        content = content)
}

@Composable
fun Heading(text: String, theme: MoodTheme) {
    Text(
        text, color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
}

/** A row to tap: a symbol, a name, and what it's set to. The one picked is filled in. */
@Composable
fun RowButton(
    text: String, theme: MoodTheme, icon: ImageVector? = null, tint: Color = theme.text, value: String? = null,
    isPicked: Boolean = false, isEnabled: Boolean = true, onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .alpha(if (isEnabled) 1f else 0.4f)
            .clip(CircleShape)
            .background(theme.text.copy(alpha = if (isPicked) 0.28f else 0.1f))
            .clickable(enabled = isEnabled, onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text, color = theme.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
            .clickable(enabled = isEnabled, onClick = onClick),
    ) {
        Icon(icon, description, tint = theme.text, modifier = Modifier.size(size * 0.5f))
    }
}
