package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.ActivitySearch
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/**
 * What the selected blocks can be logged as, in a sheet as on an iPhone: the tools and the times selected, the
 * activities, and the note. Picking an activity logs it and leaves the sheet open, so the blocks can be changed again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesSheet(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, range: Span, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = theme.backgroundTop,
        scrimColor = Color.Black.copy(alpha = 0.2f),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolPicker(model.tool, theme) { model.tool = it }
                Spacer(Modifier.weight(1f))
                Text(hint(snapshot, range, model.selectedLayer), color = theme.secondaryText, fontSize = 12.sp)
            }
            CategoryPalette(
                snapshot, theme, chosen(snapshot, range, model.selectedLayer),
                pick = { id ->
                    if (id != null && model.tool == Tool.ADD) model.toggle(id) else model.choose(id)
                },
            )
            // A new selection starts a new edit.
            key(range, model.selectedLayer) {
                NoteField(snapshot, theme, range, model.selectedLayer, model::annotate)
            }
        }
    }
}

/** The times selected, and the activity picked out of them: "08:00–08:30 Lunch". */
private fun hint(snapshot: DaySnapshot, range: Span, layer: String?): String {
    val schedule = snapshot.status.schedule
    val clock = { block: Int -> Schedule.clockText(schedule.clockMinute(block)) }
    val name = layer?.let { snapshot.categories[it] }?.let { " ${it.name}" } ?: ""
    return "${clock(range.lowerBound)}–${clock(range.upperBound)}$name"
}

/** The chips to show as picked: the activity picked out, or else the categories every selected block holds. */
private fun chosen(snapshot: DaySnapshot, range: Span, layer: String?): Set<String> {
    if (layer != null) return setOf(layer)
    val cells = range.clamped(Span(0, snapshot.cells.size)).map { snapshot.cells[it] }
    val first = cells.firstOrNull() ?: return emptySet()
    return cells.drop(1).fold(first.categoryIDs.toSet()) { shared, cell -> shared intersect cell.categoryIDs.toSet() }
}

/** Normal and Add side by side, the one picked filled in. */
@Composable
private fun ToolPicker(tool: Tool, theme: MoodTheme, pick: (Tool) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(7.dp))
            .padding(2.dp),
    ) {
        for (option in Tool.entries) {
            val isPicked = option == tool
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (isPicked) theme.text else Color.Transparent)
                    .clickable { pick(option) }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                val color = if (isPicked) theme.backgroundBottom else theme.secondaryText
                Icon(
                    if (option == Tool.NORMAL) Icons.Rounded.NearMe else Icons.Rounded.AddCircle, null,
                    tint = color, modifier = Modifier.size(15.dp))
                Text(
                    if (option == Tool.NORMAL) "Normal" else "Add",
                    color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Picks what to log, as the Swift app's `CategoryPalette`: a search field over every category in the track, and under
 * it a list of Starred and the groups beside the chips. The chips are the starred categories (then Clear), or every
 * category in the group picked; while typing they're the matches from every group, and Done takes the best one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPalette(snapshot: DaySnapshot, theme: MoodTheme, chosen: Set<String>, pick: (String?) -> Unit) {
    var query by remember { mutableStateOf("") }
    var groupID by remember { mutableStateOf<String?>(null) }
    val categories = snapshot.trackCategories
    val isSearching = query.isNotBlank()
    val groups = categories.mapNotNull { it.group }.distinctBy { it.id }
    val group = groups.firstOrNull { it.id == groupID }
    val shown = when {
        isSearching -> ActivitySearch.results(query, categories).take(30)
        group != null -> categories.filter { it.group?.id == group.id }
        else -> snapshot.favorites + categories.filter { it.id in chosen && it !in snapshot.favorites }
    }
    val choose = { id: String? ->
        query = ""
        pick(id)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SearchField(query, theme, onChange = { query = it }, onDone = { shown.firstOrNull()?.let { choose(it.id) } })
        Row(Modifier.height(IntrinsicSize.Min)) {
            if (groups.size > 1 && !isSearching) {
                Sidebar(groups, group, theme) {
                    query = ""
                    groupID = it?.id
                }
                Box(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(theme.text.copy(alpha = 0.1f)))
            }
            Column(Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    // Room for the picked chip's ring.
                    modifier = Modifier.padding(3.dp),
                ) {
                    for (category in shown) {
                        CategoryChip(category, theme, isSelected = category.id in chosen) { choose(category.id) }
                    }
                    if (!isSearching) {
                        Chip("Clear", symbolIcon("eraser"), theme.text, theme, isSelected = false, theme.backgroundBottom) {
                            choose(null)
                        }
                    }
                }
                if (isSearching && shown.isEmpty()) {
                    Text("Nothing matches “$query”.", color = theme.secondaryText, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, theme: MoodTheme, onChange: (String) -> Unit, onDone: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Icon(Icons.Rounded.Search, null, tint = theme.secondaryText, modifier = Modifier.size(16.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Find an activity", color = theme.secondaryText, fontSize = 14.sp)
            BasicTextField(
                query, onChange,
                singleLine = true,
                textStyle = TextStyle(color = theme.text, fontSize = 14.sp),
                cursorBrush = SolidColor(theme.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth())
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel, "Clear search", tint = theme.secondaryText,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onChange("") })
        }
    }
}

/** Starred, then each group by its color. The one shown is lit in its color. */
@Composable
private fun Sidebar(groups: List<CategoryGroup>, picked: CategoryGroup?, theme: MoodTheme, pick: (CategoryGroup?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.width(IntrinsicSize.Max)) {
        SidebarRow("Starred", theme.text, picked == null, theme, onClick = { pick(null) }) {
            Icon(Icons.Rounded.Star, null, tint = theme.secondaryText, modifier = Modifier.size(11.dp))
        }
        for (group in groups) {
            val color = theme.grade(group.color).toColor()
            SidebarRow(group.name, color, group.id == picked?.id, theme, onClick = { pick(group) }) {
                Box(
                    Modifier
                        .size(9.dp)
                        .background(color, CircleShape))
            }
        }
    }
}

@Composable
private fun SidebarRow(
    name: String, tint: Color, isLit: Boolean, theme: MoodTheme, onClick: () -> Unit, mark: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(tint.copy(alpha = if (isLit) 0.22f else 0f))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        Box(Modifier.width(11.dp), contentAlignment = Alignment.Center) { mark() }
        Text(
            name, color = if (isLit) theme.text else theme.secondaryText, fontSize = 14.sp,
            fontWeight = if (isLit) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

/** A category as a chip: neutral with only the icon in color, or filled with the color and ringed when picked. */
@Composable
private fun CategoryChip(category: BlockCategory, theme: MoodTheme, isSelected: Boolean, onClick: () -> Unit) {
    val filledText = if (theme.grade(category.color).luminance > 0.55) Color.Black else Color.White
    Chip(category.name, symbolIcon(category.symbol), theme.color(category), theme, isSelected, filledText, onClick)
}

@Composable
private fun Chip(
    name: String, icon: ImageVector, color: Color, theme: MoodTheme, isSelected: Boolean, filledText: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            // A ring just outside the chip, so picking one doesn't move the rest.
            .drawBehind {
                if (isSelected) {
                    val out = 3.dp.toPx()
                    drawRoundRect(
                        color, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out),
                        CornerRadius(size.height / 2 + out), style = Stroke(1.5.dp.toPx()))
                }
            }
            .clip(CircleShape)
            .background(if (isSelected) color else theme.text.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, null, tint = if (isSelected) filledText else color, modifier = Modifier.size(15.dp))
        Text(
            name,
            color = if (isSelected) filledText else theme.secondaryText,
            fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A one-line note for the logged blocks selected (or the activity picked out of them). It is saved on Done and when
 * the field goes away; there is none to edit while nothing selected is logged.
 */
@Composable
private fun NoteField(
    snapshot: DaySnapshot, theme: MoodTheme, range: Span, layer: String?, save: (String?) -> Unit,
) {
    val logged = range.clamped(Span(0, snapshot.cells.size)).mapNotNull { index ->
        val cell = snapshot.cells[index]
        if (layer != null) cell.layer(layer) else cell.layers.lastOrNull()
    }
    if (logged.isEmpty()) return
    val notes = logged.map { it.note }.toSet()
    val note = notes.singleOrNull()
    val isMixed = notes.size > 1
    var text by remember { mutableStateOf(note ?: "") }
    val commit = rememberUpdatedState {
        val trimmed = text.trim()
        // Leaving a mixed field empty keeps the notes it had.
        if (trimmed != (note ?: "") && !(isMixed && trimmed.isEmpty())) save(trimmed.ifEmpty { null })
    }
    DisposableEffect(Unit) { onDispose { commit.value() } }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.AutoMirrored.Rounded.Comment, null, tint = theme.secondaryText, modifier = Modifier.size(16.dp))
        Box(
            Modifier
                .weight(1f)
                .background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 7.dp),
        ) {
            if (text.isEmpty()) {
                Text(if (isMixed) "Several notes" else "Add a note", color = theme.secondaryText, fontSize = 14.sp)
            }
            BasicTextField(
                text, { text = it },
                singleLine = true,
                textStyle = TextStyle(color = theme.text, fontSize = 14.sp),
                cursorBrush = SolidColor(theme.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit.value() }),
                modifier = Modifier.fillMaxWidth())
        }
    }
}
