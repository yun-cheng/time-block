package dev.timeblock.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.ToggleOff
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import dev.timeblock.core.Schedule
import dev.timeblock.core.Template
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.orderedWeekdays
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.templateSubtitle
import dev.timeblock.shared.weekdayName
import dev.timeblock.shared.weekdaysText
import java.time.format.TextStyle

/** With [template] in place of the one it's an edit of; nothing when that one has been removed. */
private fun DayModel.save(template: Template) {
    settings = settings.copy(templates = settings.templates.map { if (it.id == template.id) template else it })
}

/** The routine: time pre-logged on the days it comes back on. Each opens its editor, with a switch that pauses it. */
@Composable
fun RoutinePage(model: DayModel, theme: MoodTheme) {
    /** The id of the template whose editor is open. */
    var editing by remember { mutableStateOf<String?>(null) }
    val categories = model.settings.categories.associateBy { it.id }
    PageList {
        item { Heading("Routine", theme) }
        for (template in model.settings.templates) {
            item(template.id) {
                val category = categories[template.categoryID]
                val name = category?.name ?: "Unknown activity"
                Row(
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RowButton(
                        name, theme, category?.let { symbolIcon(it.symbol) } ?: Icons.Rounded.QuestionMark,
                        category?.let(theme::color) ?: theme.secondaryText,
                        caption = templateSubtitle(template, categories, model.todayLog, model.schedule),
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (template.isEnabled) 1f else 0.5f),
                    ) { editing = template.id }
                    RoundButton(
                        if (template.isEnabled) Icons.Rounded.ToggleOn else Icons.Rounded.ToggleOff,
                        "$name, ${if (template.isEnabled) "On" else "Off"}", theme, size = 48.dp, fill = 0f,
                    ) { model.save(template.copy(isEnabled = !template.isEnabled)) }
                }
            }
        }
        item { RowButton("Add to Routine", theme, Icons.Rounded.Add) { editing = model.addTemplate() } }
    }
    Page(editing != null, theme, { editing = null }) {
        val template = model.settings.templates.firstOrNull { it.id == editing } ?: return@Page
        TemplateEditor(model, template, theme) { editing = null }
    }
}

/** Edits a template's activity, start, length, days and whether it notifies. */
@Composable
private fun TemplateEditor(model: DayModel, template: Template, theme: MoodTheme, close: () -> Unit) {
    val askToNotify = rememberNotificationRequest()
    // Today's logs and schedule: going back to a clock time starts it where it starts today.
    val schedule = model.schedule
    PageList {
        item { Heading("Routine", theme) }
        item {
            ActivityRow(model, "Activity", template.categoryID, theme) { model.save(template.copy(categoryID = it)) }
        }
        item {
            ChoiceRow(
                "Starts", template.anchor,
                listOf(
                    "At" to Template.Anchor.CLOCK, "After Waking" to Template.Anchor.WAKE,
                    "Before Bed" to Template.Anchor.BED, "After Activity" to Template.Anchor.AFTER),
                theme,
            ) {
                val following = model.todayLog.ends(template).firstOrNull()
                model.save(template.anchored(it, template.afterCategoryID, schedule, following))
            }
        }
        if (template.anchor == Template.Anchor.AFTER) {
            item {
                ActivityRow(model, "After Activity", template.afterCategoryID, theme) {
                    model.save(template.anchored(Template.Anchor.AFTER, it, schedule))
                }
            }
        }
        item {
            when (template.anchor) {
                Template.Anchor.CLOCK -> TimeRow("At", template.startMinute, theme) {
                    model.save(template.copy(startMinute = it))
                }
                // How long after waking, before bed, or after the activity it follows, up to a whole day.
                else -> LengthRow(
                    when (template.anchor) {
                        Template.Anchor.WAKE -> "After Waking"
                        Template.Anchor.BED -> "Before Bed"
                        else -> "After it ends"
                    },
                    template.offset, 0..Schedule.DAY_MINUTES - Schedule.BLOCK_MINUTES, theme,
                ) { model.save(template.copy(offset = it)) }
            }
        }
        item {
            // A block to 12 hours.
            LengthRow(
                "Length", template.length * Schedule.BLOCK_MINUTES, Schedule.BLOCK_MINUTES..12 * 60, theme,
            ) { model.save(template.copy(length = it / Schedule.BLOCK_MINUTES)) }
        }
        item { WeekdaysRow(template.weekdays, theme) { model.save(template.copy(weekdays = it)) } }
        item {
            SwitchRow("Notify", template.notifies, theme) {
                if (it) askToNotify()
                model.save(template.copy(notifies = it))
            }
        }
        item {
            // Takes it out of the routine, and the blocks it pre-logged that are still to come.
            RowButton("Remove", theme, Icons.Rounded.Delete) {
                close()
                model.settings = model.settings.copy(
                    templates = model.settings.templates.filter { it.id != template.id })
            }
        }
        item { RowButton("Done", theme, Icons.Rounded.Check, onClick = close) }
    }
}

/** The days it comes back on, which open a list to turn each on or off. */
@Composable
private fun WeekdaysRow(weekdays: Set<Int>, theme: MoodTheme, set: (Set<Int>) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    RowButton("Repeats", theme, caption = weekdaysText(weekdays)) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        PageList {
            item { Heading("Repeats", theme) }
            for (weekday in orderedWeekdays()) {
                item {
                    SwitchRow(weekdayName(weekday, TextStyle.FULL), weekday in weekdays, theme) {
                        set(if (it) weekdays + weekday else weekdays - weekday)
                    }
                }
            }
        }
    }
}

/** An activity, or a prompt to choose one, which opens the activities. They're the Activity view's, whichever shows. */
@Composable
private fun ActivityRow(model: DayModel, name: String, id: String?, theme: MoodTheme, choose: (String) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val category = model.settings.categories.firstOrNull { it.id == id }
    RowButton(
        name, theme, category?.let { symbolIcon(it.symbol) } ?: Icons.AutoMirrored.Rounded.Label,
        category?.let(theme::color) ?: theme.secondaryText, caption = category?.name ?: "Choose Activity",
    ) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        val activities = remember(model.settings) { model.activitySnapshot() }
        ActivityList(activities, theme, name, model::toggleFavorite, setOfNotNull(id)) {
            isOpen = false
            choose(it)
        }
    }
}
