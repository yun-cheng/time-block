package dev.timeblock.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.timeblock.core.DaySnapshot
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/** Picks an activity (or posture): the starred ones, then the groups, each opening to all it holds. With a [tool],
 *  its first row switches between replacing what the blocks hold and adding to it. */
@Composable
fun ActivityList(
    snapshot: DaySnapshot, theme: MoodTheme, title: String, tool: Tool? = null, setTool: (Tool) -> Unit = {},
    pick: (String) -> Unit,
) {
    var openID by remember { mutableStateOf<String?>(null) }
    val categories = snapshot.trackCategories
    val groups = categories.mapNotNull { it.group }.distinctBy { it.id }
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
        for (category in snapshot.favorites) {
            item {
                RowButton(category.name, theme, symbolIcon(category.symbol), theme.color(category)) {
                    pick(category.id)
                }
            }
        }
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
            for (category in categories.filter { it.group?.id == group.id }) {
                item {
                    RowButton(category.name, theme, symbolIcon(category.symbol), theme.color(category)) {
                        pick(category.id)
                    }
                }
            }
        }
    }
}
