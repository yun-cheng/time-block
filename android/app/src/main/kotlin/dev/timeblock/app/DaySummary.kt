package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.blocksDurationText
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/** What the block in progress holds, or that it's unlogged, or that it's time to sleep. */
@Composable
fun NowChip(snapshot: DaySnapshot, theme: MoodTheme) {
    val category = snapshot.currentCategory
    when {
        snapshot.currentCell?.isOvertime == true -> IconLabel("Go to sleep", symbolIcon("moon.zzz.fill"), theme.accent)
        category != null -> IconLabel(category.name, symbolIcon(category.symbol), theme.color(category))
        else -> IconLabel("Unlogged", symbolIcon("questionmark.square.dashed"), theme.secondaryText)
    }
}

/** A symbol before a name, as SwiftUI's `Label`. */
@Composable
fun IconLabel(text: String, icon: ImageVector, color: Color, fontSize: TextUnit = 13.sp) {
    val iconSize = with(LocalDensity.current) { (fontSize * 1.25f).toDp() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(iconSize))
        Text(text, color = color, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The day so far as one bar split like the legend, then unlogged time, then time taken from sleep. */
@Composable
fun StoryBar(snapshot: DaySnapshot, theme: MoodTheme) {
    val segments = snapshot.legendTotals.map { it.blocks to theme.grade(it.color).toColor() } +
        listOf(snapshot.unloggedCount to theme.unloggedBlock, snapshot.pastOvertimeCount to theme.overtimeBlock)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        for ((blocks, color) in segments.filter { it.first > 0 }) {
            Box(
                Modifier
                    .weight(blocks.toFloat())
                    .height(10.dp)
                    .background(color, RoundedCornerShape(3.dp)))
        }
    }
}

/** Where the day went: "Work 5h 10m" in Activity, "Sitting 6h" in Body. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(snapshot: DaySnapshot, theme: MoodTheme, limit: Int) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (total in snapshot.legendTotals.take(limit)) {
            Row(
                Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(theme.grade(total.color).toColor(), RoundedCornerShape(2.dp)))
                Text(total.name, color = theme.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(blocksDurationText(total.blocks), color = theme.secondaryText, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
