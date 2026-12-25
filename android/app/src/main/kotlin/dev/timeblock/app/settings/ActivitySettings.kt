package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.timeblock.core.ActivitySearch
import dev.timeblock.core.BlockCategories
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.Track
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.hexColor
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/** What's expanded while the removed activities show; no group has it as its id. */
private const val REMOVED_ID = "removed"

/** How far a group's activities sit in from it. */
private val indent = 22.dp

/**
 * The current view's whole library: star activities for the palette, edit any activity or group (built-in ones too,
 * with a way back), add your own, or remove activities (listed under Removed to put back). Starred ones aren't listed
 * apart: the palette shows them, and unstars them too. Editors open in the list.
 */
@Composable
internal fun ActivitySettings(model: DayModel) {
    /** The id of the activity whose editor is open. */
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    /** The id of the group whose editor is open, apart from activities' since Work is both. */
    var editingGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    /** The id of the group showing its activities: one at a time. */
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    val settings = model.settings
    val track = settings.track
    val all = settings.categories.filter { it.track == track && !it.isRetired }
    val focus = LocalFocusManager.current

    // An activity moved to another group takes its open editor along: show that group (the editor scrolls itself into
    // view there).
    val editedIn = editing?.let { id -> all.firstOrNull { it.id == id }?.group?.id }
    var wasEditedIn by remember { mutableStateOf(editedIn) }
    LaunchedEffect(editedIn) {
        if (editedIn != null && wasEditedIn != null && editedIn != wasEditedIn) expanded = editedIn
        wasEditedIn = editedIn
    }

    val row = @Composable { category: BlockCategory, isIndented: Boolean ->
        key(category.id) {
            val isOpen = editing == category.id
            Column(
                Modifier
                    .scrolledIntoView(isOpen)
                    .padding(start = if (isIndented) indent else 0.dp),
            ) {
                ActivityRow(model, category) { editing = if (isOpen) null else category.id }
                if (isOpen) ActivityEditor(model, category, done = { editing = null })
            }
        }
    }
    val open = { id: String -> expanded = if (expanded == id) null else id }

    SettingsSection(if (track == Track.ACTIVITY) "Activities" else "${track.title} Activities") {
        ClearableField(
            query, { query = it }, "Search", Modifier
                .fillMaxWidth()
                .padding(8.dp),
            prompt = "Search ${all.size} activities", isSearch = true, onDone = { focus.clearFocus() })
        if (query.isNotBlank()) {
            for (category in ActivitySearch.results(query, all)) row(category, false)
        } else if (track == Track.ACTIVITY) {
            for (group in settings.groups) {
                key(group.id) {
                    val members = all.filter { it.group?.id == group.id }
                    val isExpanded = expanded == group.id
                    // Opening it closes the one open before, which may pull it up out of sight.
                    Column(Modifier.scrolledIntoView(isExpanded)) {
                        GroupRow(
                            group, members.size, isExpanded, open = { open(group.id) },
                            edit = { editingGroup = if (editingGroup == group.id) null else group.id })
                        if (editingGroup == group.id) {
                            GroupEditor(
                                model, group, canRemove = !group.isBuiltIn && members.isEmpty(),
                                done = { editingGroup = null })
                        }
                    }
                    if (isExpanded) {
                        for (category in members) row(category, true)
                        ButtonRow("New Activity", Icons.Rounded.Add, Modifier.padding(start = indent)) {
                            editing = model.addActivity(track, group)
                        }
                    }
                }
                RowDivider()
            }
            ButtonRow("New Group", Icons.Rounded.CreateNewFolder) {
                val id = model.addGroup()
                expanded = id
                editingGroup = id
            }
            RemovedList(model, track, expanded == REMOVED_ID, open = { open(REMOVED_ID) })
        } else {
            for (category in all) row(category, false)
            ButtonRow("New Activity", Icons.Rounded.Add) { editing = model.addActivity(track) }
            RemovedList(model, track, expanded == REMOVED_ID, open = { open(REMOVED_ID) })
        }
    }
}

/** A group's color, name and size, which open it to show its activities, and a button for its editor. */
@Composable
private fun GroupRow(group: CategoryGroup, count: Int, isExpanded: Boolean, open: () -> Unit, edit: () -> Unit) {
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Disclosure(count, isExpanded, Modifier.weight(1f), open) {
            Box(
                Modifier
                    .size(12.dp)
                    .background(group.color.toColor(), CircleShape))
            Text(group.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
        IconButton(edit) {
            Icon(
                Icons.Rounded.Edit, "Edit Group ${group.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp))
        }
    }
}

/** A row that opens to show what's under it (closing whatever was open), with how many that is. */
@Composable
private fun Disclosure(
    count: Int, isExpanded: Boolean, modifier: Modifier = Modifier, open: () -> Unit,
    label: @Composable RowScope.() -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .clickable(role = Role.Button, onClick = open)
            .semantics { stateDescription = if (isExpanded) "Expanded" else "Collapsed" }
            .padding(start = 12.dp, end = 12.dp)
            .heightIn(min = 48.dp),
    ) {
        Icon(
            Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .rotate(if (isExpanded) 90f else 0f))
        label()
        Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Opens to the view's removed activities, each with a way back. Not there when none are removed. */
@Composable
private fun RemovedList(model: DayModel, track: Track, isExpanded: Boolean, open: () -> Unit) {
    val removed = model.settings.categories.filter { it.track == track && it.isRemoved }
    if (removed.isEmpty()) return
    val gray = MaterialTheme.colorScheme.onSurfaceVariant
    RowDivider()
    Disclosure(
        removed.size, isExpanded, Modifier
            .fillMaxWidth()
            .scrolledIntoView(isExpanded), open,
    ) {
        Icon(Icons.Rounded.Delete, null, tint = gray, modifier = Modifier.size(18.dp))
        Text("Removed", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
    if (!isExpanded) return
    for (category in removed) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 16.dp + indent, end = 8.dp),
        ) {
            Icon(symbolIcon(category.symbol), null, tint = category.color.toColor(), modifier = Modifier.size(20.dp))
            Text(category.name, Modifier.weight(1f), color = gray, style = MaterialTheme.typography.bodyLarge)
            FormButton("Put Back", Modifier.semantics { contentDescription = "Put Back ${category.name}" }) {
                model.settings = model.settings.restoring(category.id)
            }
        }
    }
}

/** An activity, which opens its editor, and its star. */
@Composable
private fun ActivityRow(model: DayModel, category: BlockCategory, open: () -> Unit) {
    val isStarred = category.id in model.settings.favorites
    Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = open)
                .padding(start = 16.dp, end = 8.dp)
                .heightIn(min = 48.dp),
        ) {
            Icon(symbolIcon(category.symbol), null, tint = category.color.toColor(), modifier = Modifier.size(20.dp))
            Text(category.name, style = MaterialTheme.typography.bodyLarge)
        }
        IconButton({ model.toggleFavorite(category.id) }) {
            Icon(
                if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                "${if (isStarred) "Unstar" else "Star"} ${category.name}",
                tint = if (isStarred) hexColor(0xF5B301) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The name of an activity or group, going in as it's typed. One left empty goes back to the [builtIn] one, or to what
 * it was before (shown as the empty field's prompt): [keep] is given it once you're done with the field.
 */
@Composable
private fun NameField(
    name: String, title: String, builtIn: String?, modifier: Modifier, current: () -> String?, save: (String) -> Unit,
) {
    val before = remember { name }
    val focus = LocalFocusManager.current
    // Read afresh, since an editor closes with the name it had when it was last drawn.
    val keepName = { if (current()?.isBlank() == true) save(builtIn ?: before.ifBlank { "Untitled" }) }
    ClearableField(
        name, save, title, modifier, prompt = builtIn ?: before.ifBlank { title }, onBlur = keepName,
        onDone = {
            keepName()
            focus.clearFocus()
        })
    DisposableEffect(Unit) { onDispose(keepName) }
}

/** Renames and recolors a group. A built-in one can go back to how it came; one of your own can be removed once it's
 *  empty. */
@Composable
private fun GroupEditor(model: DayModel, group: CategoryGroup, canRemove: Boolean, done: () -> Unit) {
    var picksColor by remember { mutableStateOf(false) }
    // As it is now; one that has been removed stays so.
    val current = { model.settings.groups.firstOrNull { it.id == group.id } }
    val save = { change: (CategoryGroup) -> CategoryGroup ->
        current()?.let { model.settings = model.settings.saving(change(it)) }
        Unit
    }
    Column(Modifier.padding(start = 28.dp, end = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NameField(
                group.name, "Group name", CategoryGroup.builtIn.firstOrNull { it.id == group.id }?.name,
                Modifier.weight(1f), current = { current()?.name }, save = { name -> save { it.copy(name = name) } })
            Swatch(group.color.toColor(), "Color") { picksColor = true }
        }
        Row(Modifier.fillMaxWidth()) {
            if (canRemove) {
                FormButton("Remove Group", isDestructive = true) {
                    done()
                    model.removeGroup(group.id)
                }
            }
            if (model.settings.isEdited(group.id)) {
                // Puts back the built-in name and color.
                FormButton("Reset") { model.settings = model.settings.reset(group.id) }
            }
            Spacer(Modifier.weight(1f))
            FormButton("Done", onClick = done)
        }
    }
    if (picksColor) {
        ColorPicker(group.color, close = { picksColor = false }) { color -> save { it.copy(color = color) } }
    }
}

/** Edits the name, group and icon of an activity (the color, for a posture). A built-in one can go back to how it
 *  came. */
@Composable
private fun ActivityEditor(model: DayModel, category: BlockCategory, done: () -> Unit) {
    var picksIcon by remember { mutableStateOf(false) }
    var picksColor by remember { mutableStateOf(false) }
    // Read through `categories`, which has your edits and the activity's group as it is now. Whether it's removed is
    // kept apart from it.
    val current = { model.settings.categories.firstOrNull { it.id == category.id }?.copy(isRemoved = false) }
    val save = { change: (BlockCategory) -> BlockCategory ->
        current()?.let { model.settings = model.settings.saving(change(it)) }
        Unit
    }
    Column(Modifier.padding(start = 28.dp, end = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(fieldColor)
                    .clickable(role = Role.Button) { picksIcon = true }
                    .semantics { contentDescription = "Choose Icon" },
            ) {
                Icon(
                    symbolIcon(category.symbol), null, tint = category.color.toColor(),
                    modifier = Modifier.size(22.dp))
            }
            NameField(
                category.name, "Name", BlockCategories.defaults.firstOrNull { it.id == category.id }?.name,
                Modifier.weight(1f), current = { current()?.name }, save = { name -> save { it.copy(name = name) } })
        }
        val group = category.group
        if (group != null) {
            val groups = model.settings.groups
            MenuRow("Group", group.id, groups.map { it.name to it.id }) { id ->
                save { it.withGroup(groups.firstOrNull { group -> group.id == id }) }
            }
        } else {
            LabeledRow("Color") { Swatch(category.color.toColor(), "Color") { picksColor = true } }
        }
        Row(Modifier.fillMaxWidth()) {
            // Takes it out of the palette, search and this list; blocks logged with it keep it.
            FormButton("Remove", isDestructive = true) {
                done()
                model.settings = model.settings.removing(category.id)
            }
            if (model.settings.isEdited(category.id)) {
                // Puts back the built-in name, group and icon.
                FormButton("Reset") { model.settings = model.settings.reset(category.id) }
            }
            Spacer(Modifier.weight(1f))
            FormButton("Done", onClick = done)
        }
    }
    if (picksIcon) {
        IconPicker(category.symbol, category.color.toColor(), close = { picksIcon = false }) { symbol ->
            save { it.copy(symbol = symbol) }
        }
    }
    if (picksColor) {
        ColorPicker(category.color, close = { picksColor = false }) { color -> save { it.copy(color = color) } }
    }
}
