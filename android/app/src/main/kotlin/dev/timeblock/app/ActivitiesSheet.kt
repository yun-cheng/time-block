package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.NearMe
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Schedule
import dev.timeblock.core.Span
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.Tool

/**
 * What the selected blocks can be logged as, in a sheet as on an iPhone: the tools and the times selected, the
 * activities, and the note. Picking an activity logs it and leaves the sheet open, so the blocks can be changed again.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActivitiesSheet(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, range: Span, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = theme.backgroundTop,
        scrimColor = Color.Black.copy(alpha = 0.2f),
    ) {
        val keyboard = LocalWindowInfo.current.keyboardModifiers
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                // Undo and the day's other shortcuts work as they do with it closed.
                .sheetKeys(onDismiss) { (it.isCtrlPressed || it.isMetaPressed) && handleKey(it, model) {} }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                ToolPicker(model.tool, theme) { model.tool = it }
                Text(hint(snapshot, range, model.selectedLayer), color = theme.secondaryText, fontSize = 12.sp)
            }
            CategoryPalette(
                snapshot, theme, chosen(snapshot, range, model.selectedLayer),
                pick = { id ->
                    // Holding Ctrl adds as the Add tool does.
                    val isAdding = model.tool == Tool.ADD || keyboard.isCtrlPressed || keyboard.isMetaPressed
                    if (id != null && isAdding) model.toggle(id) else model.choose(id)
                },
                toggleFavorite = model::toggleFavorite,
            )
            // A new selection starts a new edit.
            key(range, model.selectedLayer) {
                val layer = remember { model.selectedLayer }
                val day = remember { model.shownDay }
                val track = remember { model.settings.track }
                NoteField(snapshot, theme, range, layer) { model.annotate(it, range, layer, day, track) }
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
                    .selectable(isPicked, role = Role.RadioButton) { pick(option) }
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
    var shown by remember { mutableStateOf(note) }
    // Undone, or written elsewhere: what's shown goes along, unless it's being changed, or it would be saved again.
    if (shown != note) {
        if (text.trim() == (shown ?: "")) text = note ?: ""
        shown = note
    }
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
            val prompt = if (isMixed) "Several notes" else "Add a note"
            if (text.isEmpty()) {
                Text(prompt, Modifier.clearAndSetSemantics {}, color = theme.secondaryText, fontSize = 14.sp)
            }
            BasicTextField(
                text, { text = it },
                singleLine = true,
                textStyle = TextStyle(color = theme.text, fontSize = 14.sp),
                cursorBrush = SolidColor(theme.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    commit.value()
                    defaultKeyboardAction(ImeAction.Done)
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = prompt })
        }
    }
}
