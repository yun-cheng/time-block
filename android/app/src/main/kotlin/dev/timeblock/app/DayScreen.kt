package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.core.blocksDurationText
import java.time.Instant
import java.time.ZoneId

/** Today: the counter, the grid, and a palette to log the blocks picked out on it. */
@Composable
fun DayScreen(model: DayModel, isDark: Boolean) {
    val snapshot = model.snapshot
    val theme = MoodTheme(snapshot.mood, isDark)
    val selection = model.selection
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(theme.backgroundTop, theme.backgroundBottom))),
    ) {
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Header(snapshot, theme, clockLabel(model.now))
            Spacer(Modifier.size(16.dp))
            BlockGrid(
                snapshot, theme, selection, model.selectedLayer,
                onSelect = { range, layer -> model.select(range, layer) },
                onDeselect = { model.select(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
            )
            Spacer(Modifier.size(16.dp))
            Palette(
                snapshot, theme, selection, model.selectedLayer,
                onPick = model::log,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Header(snapshot: DaySnapshot, theme: MoodTheme, clock: String) {
    val status = snapshot.status
    val horror = snapshot.mood >= Mood.UNEASY
    Text(
        "${snapshot.track.title} · $clock",
        color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                val left = status.blocksLeft
                Text(
                    if (left < 0) "−${-left}" else "$left",
                    color = if (snapshot.mood == Mood.CALM) theme.text else theme.accent,
                    fontSize = 64.sp, lineHeight = 64.sp,
                    fontWeight = if (horror) FontWeight.Black else FontWeight.Bold,
                    fontFamily = if (horror) FontFamily.Monospace else FontFamily.Default)
                Text(
                    "/${status.schedule.awakeBlocks}",
                    color = theme.secondaryText, fontSize = 23.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 3.dp, bottom = 8.dp))
            }
            Text(MoodCopy.caption(snapshot.mood), color = theme.secondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            MoodCopy.line(snapshot.mood)?.let { Text(it, color = theme.accent, fontSize = 13.sp) }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Stat("${status.schedule.awakeBlocks}", "usable", theme)
            Stat("${status.blocksUsed}", "used", theme)
            Stat("${snapshot.loggedCount}", "logged", theme)
            if (snapshot.unloggedCount > 0) Stat("${snapshot.unloggedCount}", "unlogged", theme)
        }
    }
}

@Composable
private fun Stat(value: String, label: String, theme: MoodTheme) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        Text(value, color = theme.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(label, color = theme.secondaryText, fontSize = 12.sp)
    }
}

/** The starred activities as chips. With blocks selected, tapping one logs them as it; Clear empties them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palette(
    snapshot: DaySnapshot, theme: MoodTheme, selection: Span?, selectedLayer: String?,
    onPick: (String?) -> Unit, modifier: Modifier = Modifier,
) {
    val cells = selection?.clamped(Span(0, snapshot.cells.size))?.map { snapshot.cells[it] } ?: emptyList()
    // The activity the whole selection holds (the one picked out, when there is one), shown as picked.
    val held = (selectedLayer ?: cells.firstOrNull()?.categoryID)?.takeIf { id ->
        cells.isNotEmpty() && cells.all { it.layer(id) != null }
    }
    Column(modifier) {
        // As high as the Clear button, whether it's there or not, so the chips stay put.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .heightIn(min = 34.dp),
        ) {
            Text(
                selection?.let { selectionLabel(snapshot, it) } ?: "Tap or drag blocks to log them",
                color = if (selection != null) theme.text else theme.secondaryText,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f))
            if (selection != null && cells.any { it.categoryID != null }) {
                Chip("Clear", null, theme, isSelected = false, isEnabled = true) { onPick(null) }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                // Room for the picked chip's ring, which the scrolling would cut off.
                .padding(4.dp)
                .alpha(if (selection != null) 1f else 0.55f),
        ) {
            for (category in snapshot.favorites) {
                Chip(category, theme, isSelected = category.id == held, isEnabled = selection != null) {
                    onPick(category.id)
                }
            }
        }
    }
}

/** "10:05–10:30 · 25m" */
private fun selectionLabel(snapshot: DaySnapshot, range: Span): String {
    val schedule = snapshot.status.schedule
    val start = Schedule.clockText(schedule.clockMinute(range.lowerBound))
    val end = Schedule.clockText(schedule.clockMinute(range.upperBound))
    return "$start–$end · ${blocksDurationText(range.count)}"
}

@Composable
private fun Chip(
    category: BlockCategory, theme: MoodTheme, isSelected: Boolean, isEnabled: Boolean, onClick: () -> Unit,
) {
    val color = theme.color(category)
    val filledText = if (theme.grade(category.color).luminance > 0.55) Color.Black else Color.White
    Chip(category.name, color, theme, isSelected, isEnabled, filledText, onClick)
}

/** A tappable capsule: neutral with a dot of [color] when not picked, filled with it and ringed when picked. */
@Composable
private fun Chip(
    name: String, color: Color?, theme: MoodTheme, isSelected: Boolean, isEnabled: Boolean,
    filledText: Color = theme.backgroundBottom, onClick: () -> Unit,
) {
    val fill = if (isSelected && color != null) color else theme.text.copy(alpha = 0.07f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            // A ring just outside the chip, so picking one doesn't move the rest.
            .drawBehind {
                if (isSelected && color != null) {
                    val out = 3.dp.toPx()
                    drawRoundRect(
                        color, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out),
                        CornerRadius(size.height / 2 + out), style = Stroke(1.5.dp.toPx()))
                }
            }
            .background(fill, CircleShape)
            .clickable(enabled = isEnabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (color != null) {
            Box(Modifier.size(8.dp).background(if (isSelected) filledText else color, CircleShape))
        }
        Text(
            name,
            color = if (isSelected) filledText else theme.text,
            fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "14:05" */
private fun clockLabel(at: Instant): String {
    val time = at.atZone(ZoneId.systemDefault())
    return Schedule.clockText(time.hour * 60 + time.minute)
}
