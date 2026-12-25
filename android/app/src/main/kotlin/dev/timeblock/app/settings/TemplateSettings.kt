package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.Schedule
import dev.timeblock.core.Template
import dev.timeblock.core.Track
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.orderedWeekdays
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.templateSubtitle
import dev.timeblock.shared.toColor
import dev.timeblock.shared.weekdayName
import java.time.format.TextStyle

/** The routine: time pre-logged on the days it comes back on, such as meals and coffee. Each template picks an
 *  activity, a start, a length and its days, can notify when it starts, and can be paused or removed. */
@Composable
internal fun TemplateSettings(model: DayModel) {
    /** The id of the template whose editor is open. */
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val categories = model.settings.categories.associateBy { it.id }
    SettingsSection("Routine") {
        for (template in model.settings.templates) {
            key(template.id) {
                val isOpen = editing == template.id
                Column(Modifier.scrolledIntoView(isOpen)) {
                    TemplateRow(model, template, categories) { editing = if (isOpen) null else template.id }
                    if (isOpen) TemplateEditor(model, template, done = { editing = null })
                }
                RowDivider()
            }
        }
        ButtonRow("Add to Routine", Icons.Rounded.Add) { editing = model.addTemplate() }
    }
}

/** With [template] in place of the one it's an edit of; nothing when that one has been removed. */
private fun DayModel.save(template: Template) {
    settings = settings.copy(templates = settings.templates.map { if (it.id == template.id) template else it })
}

/** What it is and when, which opens its editor, and beside that a switch that pauses it. */
@Composable
private fun TemplateRow(
    model: DayModel, template: Template, categories: Map<String, BlockCategory>, open: () -> Unit,
) {
    val category = categories[template.categoryID]
    val name = category?.name ?: "Unknown activity"
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = open)
                .padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
                .heightIn(min = 40.dp)
                .alpha(if (template.isEnabled) 1f else 0.5f),
        ) {
            Icon(
                category?.let { symbolIcon(it.symbol) } ?: Icons.Rounded.QuestionMark, null,
                tint = category?.color?.toColor() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
                    if (template.notifies) {
                        Icon(
                            Icons.Rounded.Notifications, "Notifies when it starts",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    }
                }
                Caption(templateSubtitle(template, categories, model.todayLog, model.schedule))
            }
        }
        Switch(
            template.isEnabled, onCheckedChange = { model.save(template.copy(isEnabled = it)) },
            modifier = Modifier
                .padding(end = 16.dp)
                .semantics { contentDescription = name })
    }
}

/** Edits a template's activity, start, length, days and whether it notifies. */
@Composable
private fun TemplateEditor(model: DayModel, template: Template, done: () -> Unit) {
    val activities = model.settings.categories.filter { it.track == Track.ACTIVITY && !it.isRetired }
    // Today's logs and schedule: going back to a clock time starts it where it starts today.
    val schedule = model.schedule
    Column(Modifier.padding(start = 28.dp, end = 16.dp)) {
        LabeledRow("Activity") {
            ActivityButton(model, activities, template.categoryID, "Choose the activity") {
                model.save(template.copy(categoryID = it))
            }
        }
        // What it's counted from, and under it the time, so the time stays put whichever it is.
        MenuRow(
            "Starts", template.anchor,
            listOf(
                "At" to Template.Anchor.CLOCK, "After Waking" to Template.Anchor.WAKE,
                "Before Bed" to Template.Anchor.BED, "After Activity" to Template.Anchor.AFTER),
        ) {
            val following = model.todayLog.ends(template).firstOrNull()
            model.save(template.anchored(it, template.afterCategoryID, schedule, following))
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            if (template.anchor == Template.Anchor.AFTER) {
                ActivityButton(model, activities, template.afterCategoryID, "Choose the activity it starts after") {
                    model.save(template.anchored(Template.Anchor.AFTER, it, schedule))
                }
            }
            // The clock time it starts at, or how long after waking, before bed, or after the activity it follows.
            if (template.anchor == Template.Anchor.CLOCK) {
                TimeField("Starts", template.startMinute) { model.save(template.copy(startMinute = it)) }
            } else {
                // Up to a whole day.
                DurationPicker("Starts", template.offset, 0..Schedule.DAY_MINUTES - Schedule.BLOCK_MINUTES) {
                    model.save(template.copy(offset = it))
                }
            }
        }
        LabeledRow("Length") {
            // A block to 12 hours.
            DurationPicker("Length", template.length * Schedule.BLOCK_MINUTES, Schedule.BLOCK_MINUTES..12 * 60) {
                model.save(template.copy(length = it / Schedule.BLOCK_MINUTES))
            }
        }
        LabeledRow("Repeats") {
            Row(Modifier.widthIn(max = 336.dp)) {
                for (weekday in orderedWeekdays()) {
                    val isOn = weekday in template.weekdays
                    DayButton(weekday, isOn, Modifier.weight(1f)) {
                        val weekdays = if (isOn) template.weekdays - weekday else template.weekdays + weekday
                        model.save(template.copy(weekdays = weekdays))
                    }
                }
            }
        }
        SwitchRow("Notify", template.notifies, { model.save(template.copy(notifies = it)) })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Takes it out of the routine, and the blocks it pre-logged that are still to come.
            FormButton("Remove", isDestructive = true) {
                done()
                model.settings = model.settings.copy(
                    templates = model.settings.templates.filter { it.id != template.id })
            }
            FormButton("Done", onClick = done)
        }
    }
}

/** An activity, or a prompt to choose one; a tap opens the activities. */
@Composable
private fun ActivityButton(
    model: DayModel, activities: List<BlockCategory>, id: String?, help: String, choose: (String) -> Unit,
) {
    var showsActivities by remember { mutableStateOf(false) }
    val current = activities.firstOrNull { it.id == id }
    val gray = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClickLabel = help, role = Role.Button) { showsActivities = true },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .background(fieldColor, RoundedCornerShape(9.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(
                current?.let { symbolIcon(it.symbol) } ?: Icons.AutoMirrored.Rounded.Label, null,
                tint = current?.color?.toColor() ?: gray, modifier = Modifier.size(18.dp))
            Text(
                current?.name ?: "Choose Activity", Modifier.weight(1f, fill = false),
                color = if (current == null) gray else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge)
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = gray, modifier = Modifier.size(18.dp))
        }
    }
    if (showsActivities) {
        ActivityPicker(
            activities, model.settings.favorites, selected = id, close = { showsActivities = false }, choose = choose)
    }
}

/** A day of the week by its letter, filled in when it's one it comes back on. */
@Composable
private fun DayButton(weekday: Int, isOn: Boolean, modifier: Modifier, toggle: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .toggleable(isOn, role = Role.Checkbox) { toggle() }
            .semantics { contentDescription = weekdayName(weekday, TextStyle.FULL) },
    ) {
        Box(
            Modifier
                .size(32.dp)
                .background(if (isOn) MaterialTheme.colorScheme.primary else fieldColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                weekdayName(weekday, TextStyle.NARROW), style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
