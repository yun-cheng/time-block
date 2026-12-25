package dev.timeblock.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.ActivitySearch
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.DaySnapshot
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/**
 * Picks what to log, as the Swift app's `CategoryPalette`: a search field over every category in the track, and under
 * it a list of Starred and the groups beside the chips. The chips are the starred categories (then Clear), or every
 * category in the group picked; while typing they're the matches from every group, and Done takes the best one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPalette(
    snapshot: DaySnapshot, theme: MoodTheme, chosen: Set<String>, pick: (String?) -> Unit,
    showsClear: Boolean = true,
    /** Stars an activity or takes its star off, from the menu a long press or right click on its chip opens. */
    toggleFavorite: ((String) -> Unit)? = null,
) {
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
        SearchField(
            query, theme, onChange = { query = it },
            onDone = { if (isSearching) shown.firstOrNull()?.let { choose(it.id) } },
            // Escape clears the search, then goes back to Starred, and only then closes what the palette is in.
            onEscape = {
                val isTaken = isSearching || groupID != null
                if (isSearching) query = "" else groupID = null
                isTaken
            })
        var chipsX by remember { mutableFloatStateOf(0f) }
        Row(
            // A line between them as tall as the taller, drawn since the chips can't say how tall they'll be ahead.
            Modifier.drawBehind {
                if (groups.size <= 1) return@drawBehind
                val x = chipsX - 11.dp.toPx()
                drawRect(theme.text.copy(alpha = 0.1f), Offset(x, 0f), Size(1.dp.toPx(), size.height))
            },
            horizontalArrangement = Arrangement.spacedBy(21.dp),
        ) {
            if (groups.size > 1) {
                Sidebar(groups, group, isLit = !isSearching, theme) {
                    query = ""
                    groupID = it?.id
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .onPlaced { chipsX = it.positionInParent().x },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    // Room for the picked chip's ring.
                    modifier = Modifier.padding(3.dp),
                ) {
                    for (category in shown) {
                        CategoryChip(
                            category, theme, isSelected = category.id in chosen,
                            isStarred = category in snapshot.favorites, toggleFavorite) { choose(category.id) }
                    }
                    if (!isSearching && showsClear) {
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
private fun SearchField(
    query: String, theme: MoodTheme, onChange: (String) -> Unit, onDone: () -> Unit, onEscape: () -> Boolean,
) {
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
            if (query.isEmpty()) {
                Text(
                    "Find an activity", Modifier.clearAndSetSemantics {}, color = theme.secondaryText,
                    fontSize = 14.sp)
            }
            BasicTextField(
                query, onChange,
                singleLine = true,
                textStyle = TextStyle(color = theme.text, fontSize = 14.sp),
                cursorBrush = SolidColor(theme.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    onDone()
                    defaultKeyboardAction(ImeAction.Done)
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Find an activity" }
                    .onPreviewKeyEvent { it.key == Key.Escape && it.type == KeyEventType.KeyDown && onEscape() })
        }
        if (query.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel, "Clear search", tint = theme.secondaryText,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onChange("") }
                    .padding(3.dp)
                    .size(16.dp))
        }
    }
}

/** Starred, then each group by its color. The one shown is lit in its color, and none is while searching, as search
 *  looks through them all. */
@Composable
private fun Sidebar(
    groups: List<CategoryGroup>, picked: CategoryGroup?, isLit: Boolean, theme: MoodTheme,
    pick: (CategoryGroup?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.width(IntrinsicSize.Max)) {
        SidebarRow("Starred", theme.text, isLit && picked == null, theme, onClick = { pick(null) }) {
            Icon(Icons.Rounded.Star, null, tint = theme.secondaryText, modifier = Modifier.size(11.dp))
        }
        for (group in groups) {
            val color = theme.grade(group.color).toColor()
            SidebarRow(group.name, color, isLit && group.id == picked?.id, theme, onClick = { pick(group) }) {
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
            .selectable(isLit, role = Role.Tab, onClick = onClick)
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
private fun CategoryChip(
    category: BlockCategory, theme: MoodTheme, isSelected: Boolean, isStarred: Boolean,
    toggleFavorite: ((String) -> Unit)?, onClick: () -> Unit,
) {
    var showsMenu by remember { mutableStateOf(false) }
    val filledText = if (theme.grade(category.color).luminance > 0.55) Color.Black else Color.White
    Box {
        Chip(
            category.name, symbolIcon(category.symbol), theme.color(category), theme, isSelected, filledText,
            onMenu = if (toggleFavorite != null) ({ showsMenu = true }) else null, onClick = onClick)
        if (toggleFavorite != null) {
            DropdownMenu(showsMenu, onDismissRequest = { showsMenu = false }) {
                DropdownMenuItem(
                    text = { Text(if (isStarred) "Unstar" else "Star") },
                    leadingIcon = { Icon(if (isStarred) Icons.Rounded.StarOutline else Icons.Rounded.Star, null) },
                    onClick = {
                        showsMenu = false
                        toggleFavorite(category.id)
                    })
            }
        }
    }
}

/** A name after its icon in a capsule, filled with [color] and ringed when it's picked. [onMenu] is for a long press or
 *  a right click. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Chip(
    name: String, icon: ImageVector, color: Color, theme: MoodTheme, isSelected: Boolean, filledText: Color,
    onMenu: (() -> Unit)? = null, onClick: () -> Unit,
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
            .combinedClickable(
                onLongClickLabel = if (onMenu != null) "More" else null, onLongClick = onMenu, onClick = onClick)
            .onSecondaryClick(onMenu)
            .semantics { selected = isSelected }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(icon, null, tint = if (isSelected) filledText else color, modifier = Modifier.size(15.dp))
        Text(
            name,
            color = if (isSelected) filledText else theme.secondaryText,
            fontSize = 13.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}
