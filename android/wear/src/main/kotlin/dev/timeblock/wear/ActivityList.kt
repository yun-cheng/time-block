package dev.timeblock.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.timeblock.core.ActivitySearch
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.DaySnapshot
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/**
 * Picks an activity (or posture): a search, the starred ones, then the groups, each opening to all it holds. A long
 * press on one stars it. With a [tool], its first row switches between replacing what the blocks hold and adding to it.
 */
@Composable
fun ActivityList(
    snapshot: DaySnapshot, theme: MoodTheme, title: String, toggleFavorite: (String) -> Unit,
    chosen: Set<String> = emptySet(), tool: Tool? = null, setTool: (Tool) -> Unit = {},
    /** What an activity that can't be picked says, or null for one that can. */
    unavailable: (String) -> String? = { null }, clear: (() -> Unit)? = null, pick: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var openID by remember { mutableStateOf<String?>(null) }
    var pressed by remember { mutableStateOf<BlockCategory?>(null) }
    var showsStar by remember { mutableStateOf(false) }
    val search = rememberTextInput("Find an activity") { query = it }
    val categories = snapshot.trackCategories
    val groups = categories.mapNotNull { it.group }.distinctBy { it.id }
    val row = @Composable { category: BlockCategory ->
        val reason = unavailable(category.id)
        RowButton(
            category.name, theme, symbolIcon(category.symbol), theme.color(category), caption = reason,
            isPicked = category.id in chosen, isEnabled = reason == null, longClickLabel = "More",
            onLongClick = {
                pressed = category
                showsStar = true
            },
        ) { pick(category.id) }
    }
    PageList {
        item { Heading(title, theme) }
        if (tool != null) {
            item {
                RowButton(
                    if (tool == Tool.ADD) "Add" else "Normal", theme,
                    if (tool == Tool.ADD) Icons.Rounded.AddCircle else Icons.Rounded.NearMe,
                    isPicked = tool == Tool.ADD,
                ) { setTool(if (tool == Tool.ADD) Tool.NORMAL else Tool.ADD) }
            }
        }
        item {
            RowButton(
                query.ifEmpty { "Find an activity" }, theme, Icons.Rounded.Search, theme.secondaryText,
                onClick = search)
        }
        if (query.isNotEmpty()) {
            val found = ActivitySearch.results(query, categories).take(30)
            if (found.isEmpty()) item { Caption("Nothing matches “$query”.", theme) }
            for (category in found) item { row(category) }
            item { RowButton("Clear search", theme, Icons.Rounded.Cancel, theme.secondaryText) { query = "" } }
            return@PageList
        }
        // The starred ones, and what the blocks hold that isn't.
        for (category in snapshot.favorites + categories.filter { it.id in chosen && it !in snapshot.favorites }) {
            item { row(category) }
        }
        if (clear != null) item { RowButton("Clear", theme, symbolIcon("eraser")) { clear() } }
        if (groups.isNotEmpty()) item { Heading("Groups", theme) }
        for (group in groups) {
            val isOpen = group.id == openID
            item {
                RowButton(
                    group.name, theme, if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    theme.grade(group.color).toColor(), isPicked = isOpen,
                ) { openID = if (isOpen) null else group.id }
            }
            if (!isOpen) continue
            for (category in categories.filter { it.group?.id == group.id }) item { row(category) }
        }
    }
    Page(showsStar, theme, { showsStar = false }) {
        val category = pressed ?: return@Page
        val isStarred = category in snapshot.favorites
        PageList {
            item { Heading(category.name, theme) }
            item {
                RowButton(
                    if (isStarred) "Unstar" else "Star", theme,
                    if (isStarred) Icons.Rounded.StarOutline else Icons.Rounded.Star,
                ) {
                    showsStar = false
                    toggleFavorite(category.id)
                }
            }
        }
    }
}
