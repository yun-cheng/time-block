package dev.timeblock.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.timeblock.core.CountdownLength
import dev.timeblock.core.Schedule
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon

/**
 * Starts a timer: whether it counts down, a countdown's length, and the activity to time, picked from a sheet. The
 * length is typed, picked or set with blocks, and can be starred to pick in a tap or made what countdowns start at;
 * counting up, there's no length to set. Start starts it, and the dialog closes then, or on Cancel, Back or a tap off
 * it. It scrolls in a window too short for it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimerDialog(model: DayModel, theme: MoodTheme, onDismiss: () -> Unit) {
    // The countdown's length, kept while counting up so counting down goes back to it.
    var length by rememberSaveable { mutableIntStateOf(model.countdownDefault) }
    // Whether the blocks show an hour as one block, for lengths past the three hours of five-minute blocks.
    var showsHours by rememberSaveable { mutableStateOf(model.countdownDefault > COUNTDOWN_BLOCK_HOURS * 60) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var showsActivities by rememberSaveable { mutableStateOf(false) }
    var isNew by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        // Each time it opens, a countdown starts at the default.
        if (isNew && model.countdownMinutes != null) model.countdownMinutes = length
        isNew = false
    }
    val setLength = { minutes: Int ->
        length = minutes.coerceIn(1, CountdownLength.LONGEST)
        model.countdownMinutes = length
    }
    val minutes = model.countdownMinutes
    val isGoing = model.timers.any { it.categoryID == chosen }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 460.dp)
                .background(theme.text.copy(alpha = 0.04f).compositeOver(theme.backgroundBottom), shape)
                .border(1.dp, theme.text.copy(alpha = 0.28f), shape)
                .clip(shape)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
        ) {
            CountPicker(minutes != null, theme) { model.countdownMinutes = if (it) length else null }
            if (minutes != null) {
                LengthFields(length, theme, setLength)
                LengthBlocks(minutes, showsHours, theme, { showsHours = !showsHours }, setLength)
                Presets(model, minutes, theme, setLength)
            } else {
                Text("It counts up from zero until you stop it.", color = theme.secondaryText, fontSize = 13.sp)
            }
            HorizontalDivider(color = theme.text.copy(alpha = 0.12f))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Activity", color = theme.secondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                ActivityButton(model, chosen, theme) { showsActivities = true }
                if (isGoing) Text("Has a timer going", color = theme.secondaryText, fontSize = 12.sp)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onDismiss) { Text("Cancel") }
                Button(
                    enabled = chosen != null && !isGoing,
                    onClick = {
                        chosen?.let(model::startTimer)
                        onDismiss()
                    },
                ) { Text("Start") }
            }
        }
        if (showsActivities) {
            TimedActivitySheet(model, chosen, theme, onDismiss = { showsActivities = false }) {
                chosen = it
                showsActivities = false
            }
        }
    }
}

/** The activities, to pick the one to time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimedActivitySheet(
    model: DayModel, chosen: String?, theme: MoodTheme, onDismiss: () -> Unit, pick: (String?) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = theme.backgroundTop,
    ) {
        Box(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
        ) {
            CategoryPalette(
                model.snapshot, theme, setOfNotNull(chosen), pick, showsClear = false,
                toggleFavorite = model::toggleFavorite)
        }
    }
}

/** Counting down or up, both named, the one picked filled in, like the tools over the activities. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CountPicker(isCountingDown: Boolean, theme: MoodTheme, pick: (Boolean) -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(8.dp))
                .padding(2.dp),
        ) {
            for (isDown in listOf(true, false)) {
                val isPicked = isDown == isCountingDown
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPicked) theme.text else Color.Transparent)
                        .selectable(isPicked, role = Role.RadioButton) { pick(isDown) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    IconLabel(
                        if (isDown) "Count Down" else "Count Up",
                        if (isDown) Icons.Rounded.HourglassBottom else Icons.Rounded.Timer,
                        if (isPicked) theme.backgroundBottom else theme.secondaryText)
                }
            }
        }
    }
}

/** The length's hours and minutes, typed or picked, and its blocks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LengthFields(length: Int, theme: MoodTheme, set: (Int) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        NumberPicker("Hours", "h", length / 60, 0..CountdownLength.LONGEST / 60, 1, theme) { set(it * 60 + length % 60) }
        NumberPicker("Minutes", "min", length % 60, 0..59, Schedule.BLOCK_MINUTES, theme) { set(length / 60 * 60 + it) }
        Text("${CountdownLength.blocks(length)} blocks", color = theme.secondaryText, fontSize = 12.sp)
    }
}

/** A number in a box, to type or to pick from the list the arrow at its end opens, every [step] of [range]. The up and
 *  down keys step it. */
@Composable
private fun NumberPicker(
    title: String, unit: String, value: Int, range: IntRange, step: Int, theme: MoodTheme, set: (Int) -> Unit,
) {
    var text by remember { mutableStateOf("$value") }
    var isFocused by remember { mutableStateOf(false) }
    var showsList by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // What's typed stays as it is until it's out of range or done with.
    LaunchedEffect(value, isFocused) { if (!isFocused || text.toIntOrNull() != value) text = "$value" }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.background(theme.text.copy(alpha = 0.07f), RoundedCornerShape(8.dp)),
    ) {
        BasicTextField(
            text,
            { typed ->
                text = typed.filter { it.isDigit() }.take(2)
                text.toIntOrNull()?.let { set(it.coerceIn(range)) }
            },
            singleLine = true,
            textStyle = TextStyle(
                color = theme.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
            cursorBrush = SolidColor(theme.text),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier
                .semantics { contentDescription = title }
                .onFocusChanged { isFocused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    val by = when (event.key) {
                        Key.DirectionUp -> step
                        Key.DirectionDown -> -step
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) set((value + by).coerceIn(range))
                    true
                }
                .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                .width(34.dp * LocalDensity.current.fontScale))
        Text(unit, color = theme.secondaryText, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
        Box {
            Icon(
                Icons.Rounded.ExpandMore, "Pick the ${title.lowercase()}", tint = theme.secondaryText,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showsList = true }
                    .padding(horizontal = 6.dp, vertical = 10.dp)
                    .size(20.dp))
            DropdownMenu(showsList, onDismissRequest = { showsList = false }) {
                for (number in range step step) {
                    DropdownMenuItem(
                        text = {
                            Text("$number", fontWeight = if (number == value) FontWeight.Bold else FontWeight.Normal)
                        },
                        onClick = {
                            showsList = false
                            set(number)
                        })
                }
            }
        }
    }
}

@Composable
private fun LengthBlocks(
    minutes: Int, showsHours: Boolean, theme: MoodTheme, toggleHours: () -> Unit, set: (Int) -> Unit,
) {
    val isLong = minutes > COUNTDOWN_BLOCK_HOURS * 60
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CountdownBlocks(minutes, showsHours || isLong, theme, set)
        // Past three hours only hours fit, so there's nothing fewer to show.
        if (!isLong) {
            ActionLabel(
                if (showsHours) "Fewer Hours" else "More Hours",
                if (showsHours) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, theme.secondaryText, toggleHours)
        }
    }
}

/** The starred lengths; and for a length that isn't starred or the default, buttons to make it so. A long press or a
 *  right click on a starred one opens a menu to unstar it or make it the default. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Presets(model: DayModel, minutes: Int, theme: MoodTheme, set: (Int) -> Unit) {
    var menuFor by remember { mutableStateOf<Int?>(null) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        // Room for the picked chip's ring.
        modifier = Modifier.padding(3.dp),
    ) {
        for (preset in model.countdownPresets) {
            Box {
                Chip(
                    CountdownLength.text(preset), Icons.Rounded.HourglassBottom, theme.text, theme, preset == minutes,
                    theme.backgroundBottom, onMenu = { menuFor = preset }) { set(preset) }
                DropdownMenu(menuFor == preset, onDismissRequest = { menuFor = null }) {
                    DropdownMenuItem(
                        text = { Text("Unstar") }, leadingIcon = { Icon(Icons.Rounded.StarOutline, null) },
                        onClick = {
                            menuFor = null
                            model.countdownPresets -= preset
                        })
                    if (preset != model.countdownDefault) {
                        DropdownMenuItem(
                            text = { Text("Set as Default") }, leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                            onClick = {
                                menuFor = null
                                model.countdownDefault = preset
                            })
                    }
                }
            }
        }
        if (minutes !in model.countdownPresets) {
            ActionLabel("Star", Icons.Rounded.Star, theme.accent) {
                model.countdownPresets = (model.countdownPresets + minutes).sorted()
            }
        }
        if (minutes != model.countdownDefault) {
            ActionLabel("Set as Default", Icons.Rounded.CheckCircle, theme.accent) { model.countdownDefault = minutes }
        }
    }
}

/** A small button drawn as just its icon and name. */
@Composable
private fun ActionLabel(text: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) { IconLabel(text, icon, color, 12.sp) }
}

/** The activity to time, or a prompt to choose one; a tap opens the activities. */
@Composable
private fun ActivityButton(model: DayModel, chosen: String?, theme: MoodTheme, onClick: () -> Unit) {
    val category = chosen?.let { model.snapshot.categories[it] }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(theme.text.copy(alpha = 0.07f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Icon(
            category?.let { symbolIcon(it.symbol) } ?: Icons.AutoMirrored.Rounded.Label, null,
            tint = category?.let(theme::color) ?: theme.secondaryText, modifier = Modifier.size(18.dp))
        Text(
            category?.name ?: "Choose Activity", color = if (category == null) theme.secondaryText else theme.text,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.ExpandMore, null, tint = theme.secondaryText, modifier = Modifier.size(16.dp))
    }
}
