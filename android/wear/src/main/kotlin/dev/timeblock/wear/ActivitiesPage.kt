package dev.timeblock.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Track
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/** Today in the Activity view whichever is shown, for its activities. */
internal fun DayModel.activitySnapshot(): DaySnapshot = settings.snapshot(now, todayLog, Track.ACTIVITY)

/** What's expanded while the removed activities show; no group has it as its id. */
private const val REMOVED_ID = "removed"

/** The current view's whole library: each activity opens to star, rename, regroup or remove it or change its icon, and
 *  each group to change its name and color. */
@Composable
fun ActivitiesPage(model: DayModel, theme: MoodTheme) {
    var expanded by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    var editingGroup by remember { mutableStateOf<String?>(null) }
    val settings = model.settings
    val track = settings.track
    val all = settings.categories.filter { it.track == track && !it.isRetired }
    val removed = settings.categories.filter { it.track == track && it.isRemoved }
    val row = @Composable { category: BlockCategory ->
        RowButton(category.name, theme, symbolIcon(category.symbol), theme.color(category)) { editing = category.id }
    }
    PageList {
        item { Heading(if (track == Track.ACTIVITY) "Activities" else "${track.title} Activities", theme) }
        if (track == Track.ACTIVITY) {
            for (group in settings.groups) {
                val isOpen = expanded == group.id
                val members = all.filter { it.group?.id == group.id }
                item {
                    RowButton(
                        group.name, theme, if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        theme.grade(group.color).toColor(), value = "${members.size}", isPicked = isOpen,
                    ) { expanded = if (isOpen) null else group.id }
                }
                if (!isOpen) continue
                for (category in members) item { row(category) }
                item {
                    RowButton("New Activity", theme, Icons.Rounded.Add) { editing = model.addActivity(track, group) }
                }
                item { RowButton("Edit Group", theme, Icons.Rounded.Edit) { editingGroup = group.id } }
            }
            item {
                RowButton("New Group", theme, Icons.Rounded.CreateNewFolder) {
                    val id = model.addGroup()
                    expanded = id
                    editingGroup = id
                }
            }
        } else {
            for (category in all) item { row(category) }
            item { RowButton("New Activity", theme, Icons.Rounded.Add) { editing = model.addActivity(track) } }
        }
        if (removed.isEmpty()) return@PageList
        val isOpen = expanded == REMOVED_ID
        item {
            RowButton("Removed", theme, Icons.Rounded.Delete, value = "${removed.size}", isPicked = isOpen) {
                expanded = if (isOpen) null else REMOVED_ID
            }
        }
        if (!isOpen) return@PageList
        for (category in removed) {
            item {
                RowButton(
                    category.name, theme, symbolIcon(category.symbol), theme.color(category), caption = "Put Back",
                ) { model.settings = model.settings.restoring(category.id) }
            }
        }
    }
    Page(editing != null, theme, { editing = null }) {
        val category = settings.categories.firstOrNull { it.id == editing } ?: return@Page
        ActivityEditor(model, category, theme) { editing = null }
    }
    Page(editingGroup != null, theme, { editingGroup = null }) {
        val group = settings.groups.firstOrNull { it.id == editingGroup } ?: return@Page
        GroupEditor(model, group, canRemove = !group.isBuiltIn && all.none { it.group?.id == group.id }, theme) {
            editingGroup = null
        }
    }
}

/** Stars, renames, regroups or removes an activity, or changes its icon (or the color, of a posture). A built-in one
 *  can go back to how it came. */
@Composable
private fun ActivityEditor(model: DayModel, category: BlockCategory, theme: MoodTheme, close: () -> Unit) {
    // Whether it's removed is kept apart from the activity.
    val save = { new: BlockCategory -> model.settings = model.settings.saving(new.copy(isRemoved = false)) }
    val rename = rememberTextInput("Name") { name -> if (name.isNotEmpty()) save(category.copy(name = name)) }
    val isStarred = category.id in model.settings.favorites
    PageList {
        item { Heading(category.name, theme) }
        item { RowButton("Name", theme, Icons.Rounded.Edit, caption = category.name, onClick = rename) }
        item {
            RowButton(
                if (isStarred) "Unstar" else "Star", theme,
                if (isStarred) Icons.Rounded.StarOutline else Icons.Rounded.Star,
            ) { model.toggleFavorite(category.id) }
        }
        val group = category.group
        if (group != null) {
            val groups = model.settings.groups
            item {
                ChoiceRow("Group", group.id, groups.map { it.name to it.id }, theme) { id ->
                    save(category.withGroup(groups.firstOrNull { it.id == id }))
                }
            }
        } else {
            item { ColorRow(category.color, theme) { save(category.copy(color = it)) } }
        }
        item { IconRow(category.symbol, theme.color(category), theme) { save(category.copy(symbol = it)) } }
        if (model.settings.isEdited(category.id)) {
            // Puts back the built-in name, group and icon.
            item {
                RowButton("Reset", theme, Icons.Rounded.Restore) {
                    model.settings = model.settings.reset(category.id)
                }
            }
        }
        item {
            // Takes it out of the palette, search and the list; blocks logged with it keep it.
            RowButton("Remove", theme, Icons.Rounded.Delete) {
                close()
                model.settings = model.settings.removing(category.id)
            }
        }
        item { RowButton("Done", theme, Icons.Rounded.Check, onClick = close) }
    }
}

/** Changes a group's name and color. A built-in one can go back to how it came; one of your own can be removed once it's empty. */
@Composable
private fun GroupEditor(
    model: DayModel, group: CategoryGroup, canRemove: Boolean, theme: MoodTheme, close: () -> Unit,
) {
    val rename = rememberTextInput("Group name") { name ->
        if (name.isNotEmpty()) model.settings = model.settings.saving(group.copy(name = name))
    }
    PageList {
        item { Heading(group.name, theme) }
        item { RowButton("Group name", theme, Icons.Rounded.Edit, caption = group.name, onClick = rename) }
        item { ColorRow(group.color, theme) { model.settings = model.settings.saving(group.copy(color = it)) } }
        if (model.settings.isEdited(group.id)) {
            // Puts back the built-in name and color.
            item {
                RowButton("Reset", theme, Icons.Rounded.Restore) { model.settings = model.settings.reset(group.id) }
            }
        }
        if (canRemove) {
            item {
                RowButton("Remove Group", theme, Icons.Rounded.Delete) {
                    close()
                    model.removeGroup(group.id)
                }
            }
        }
        item { RowButton("Done", theme, Icons.Rounded.Check, onClick = close) }
    }
}
