package dev.timeblock.wear

import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PickerGroup
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.rememberPickerState
import androidx.wear.input.RemoteInputIntentHelper
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.CountdownLength
import dev.timeblock.core.RGB
import dev.timeblock.core.Schedule
import dev.timeblock.shared.IconCatalog
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor
import java.time.LocalDate
import kotlin.math.abs

private const val TEXT_KEY = "text"

/** Asks for some words with the watch's own input, by voice or keyboard, and gives [onText] what was said. */
@Composable
fun rememberTextInput(label: String, onText: (String) -> Unit): () -> Unit {
    val give by rememberUpdatedState(onText)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.let(RemoteInput::getResultsFromIntent)?.getCharSequence(TEXT_KEY)
        if (text != null) give(text.toString().trim())
    }
    return {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(
            intent, listOf(RemoteInput.Builder(TEXT_KEY).setLabel(label).build()))
        try {
            launcher.launch(intent)
        } catch (error: ActivityNotFoundException) {
            Log.e("TimeBlock", "This watch has no text input", error)
        }
    }
}

/** The system's pickers in the day's colors, on one flat color, which their wheels fade into. */
@Composable
private fun PickerPage(theme: MoodTheme, content: @Composable () -> Unit) {
    val button = theme.text.copy(alpha = 0.2f).compositeOver(theme.backgroundBottom)
    val colors = MaterialTheme.colorScheme.copy(
        background = theme.backgroundBottom, onBackground = theme.text, onSurface = theme.text,
        onSurfaceVariant = theme.secondaryText, primary = theme.text, primaryDim = theme.text,
        onPrimary = theme.backgroundBottom, primaryContainer = button, onPrimaryContainer = theme.text,
        surfaceContainerLow = button, surfaceContainer = button, surfaceContainerHigh = button,
        secondary = theme.text, secondaryDim = theme.secondaryText, tertiary = theme.text)
    MaterialTheme(colorScheme = colors) {
        Box(
            Modifier
                .fillMaxSize()
                .background(theme.backgroundBottom),
        ) { content() }
    }
}

/** A calendar's day, picked a wheel at a time. */
@Composable
fun DayPicker(date: LocalDate, theme: MoodTheme, from: LocalDate? = null, pick: (LocalDate) -> Unit) =
    PickerPage(theme) { DatePicker(date, pick, minValidDate = from) }

/** One wheel of numbers. */
class Wheel(val name: String, val values: List<Int>, val text: (Int) -> String = { "%02d".format(it) }) {
    /** Where the number nearest [value] is. */
    fun index(value: Int): Int = values.indices.minByOrNull { abs(values[it] - value) } ?: 0
}

/** Two wheels side by side, the one tapped turned by the crown, and a button that takes what they're on. */
@Composable
private fun WheelPage(
    title: String, first: Wheel, second: Wheel, start: Pair<Int, Int>, theme: MoodTheme, done: (Int, Int) -> Unit,
) {
    val wheels = listOf(first, second)
    val states = listOf(
        rememberPickerState(first.values.size, first.index(start.first), first.values.size > 3),
        rememberPickerState(second.values.size, second.index(start.second), second.values.size > 3))
    var turned by remember { mutableIntStateOf(0) }
    PickerPage(theme) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 18.dp, bottom = 8.dp),
        ) {
            Text(title, color = theme.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            PickerGroup(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                selectedPickerState = states[turned], autoCenter = false,
            ) {
                wheels.forEachIndexed { position, wheel ->
                    PickerGroupItem(
                        states[position], selected = turned == position, onSelected = { turned = position },
                        modifier = Modifier.size(76.dp, 120.dp),
                        contentDescription = {
                            "${wheel.name}, ${wheel.text(wheel.values[states[position].selectedOptionIndex])}"
                        },
                    ) { index, isTurned ->
                        Text(
                            wheel.text(wheel.values[index]), fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = if (isTurned) theme.text else theme.secondaryText)
                    }
                }
            }
            RoundButton(Icons.Rounded.Check, "Done", theme, fill = 0.28f) {
                done(first.values[states[0].selectedOptionIndex], second.values[states[1].selectedOptionIndex])
            }
        }
    }
}

/** A clock time, which opens wheels to set it a block at a time. */
@Composable
fun TimeRow(name: String, minute: Int, theme: MoodTheme, set: (Int) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    RowButton(name, theme, value = Schedule.clockText(minute)) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        WheelPage(
            name, Wheel("Hours", (0..23).toList()), Wheel("Minutes", (0..55 step Schedule.BLOCK_MINUTES).toList()),
            minute / 60 to minute % 60, theme,
        ) { hours, minutes ->
            isOpen = false
            set(hours * 60 + minutes)
        }
    }
}

/** A length of time in [range], which opens wheels to set it, by [step] minutes. [none] names no time at all. */
@Composable
fun LengthRow(
    name: String, minutes: Int, range: IntRange, theme: MoodTheme, none: String? = null, isEnabled: Boolean = true,
    step: Int = Schedule.BLOCK_MINUTES, set: (Int) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val text = if (minutes == 0 && none != null) none else CountdownLength.text(minutes)
    RowButton(name, theme, caption = text, isEnabled = isEnabled) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        WheelPage(
            name, Wheel("Hours", (0..range.last / 60).toList()) { "${it}h" },
            Wheel("Minutes", (0..59 step step).toList()) { "${it}m" }, minutes / 60 to minutes % 60, theme,
        ) { hours, rest ->
            isOpen = false
            set((hours * 60 + rest).coerceIn(range))
        }
    }
}

/** What's picked out of a few [options], which opens a list of them. */
@Composable
fun <T> ChoiceRow(name: String, picked: T, options: List<Pair<String, T>>, theme: MoodTheme, choose: (T) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    RowButton(name, theme, caption = options.firstOrNull { it.second == picked }?.first ?: "$picked") { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        PageList {
            item { Heading(name, theme) }
            for ((text, option) in options) {
                item {
                    RowButton(text, theme, isPicked = option == picked) {
                        isOpen = false
                        choose(option)
                    }
                }
            }
        }
    }
}

/** An activity's icon, which opens the ones to pick from, found by voice or keyboard as `IconCatalog` finds them. */
@Composable
fun IconRow(symbol: String, color: Color, theme: MoodTheme, choose: (String) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    RowButton("Icon", theme, symbolIcon(symbol), color) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        var query by remember { mutableStateOf("") }
        val icons = remember(query) { IconCatalog.results(query) }
        val search = rememberTextInput("Search icons") { query = it }
        PageList {
            item { Heading("Choose Icon", theme) }
            item {
                RowButton("Search icons", theme, Icons.Rounded.Search, caption = query.ifEmpty { null }, onClick = search)
            }
            if (icons.isEmpty()) item { Caption("No icon named “$query”", theme) }
            for (row in icons.chunked(4)) {
                item {
                    ChipRow(row) { icon ->
                        Chip(IconCatalog.name(icon), theme, isPicked = icon == symbol, onClick = {
                            isOpen = false
                            choose(icon)
                        }) { Icon(symbolIcon(icon), null, tint = color, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }
    }
}

/** A color, which opens the ones to pick from: the groups' own, as there's no color picker on a watch. */
@Composable
fun ColorRow(color: RGB, theme: MoodTheme, choose: (RGB) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    RowButton("Color", theme, Icons.Rounded.Circle, color.toColor()) { isOpen = true }
    Page(isOpen, theme, { isOpen = false }) {
        val colors = CategoryGroup.builtIn.map { it.color } + CategoryGroup.ownColors
        PageList {
            item { Heading("Color", theme) }
            for (row in colors.withIndex().chunked(4)) {
                item {
                    ChipRow(row) { (index, option) ->
                        Chip("Color ${index + 1}", theme, isPicked = option == color, onClick = {
                            isOpen = false
                            choose(option)
                        }) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .background(option.toColor(), CircleShape))
                        }
                    }
                }
            }
        }
    }
}

/** A row of a few things to pick from, side by side. */
@Composable
private fun <T> ChipRow(options: List<T>, content: @Composable (T) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth(),
    ) { for (option in options) content(option) }
}

@Composable
private fun Chip(
    name: String, theme: MoodTheme, isPicked: Boolean, onClick: () -> Unit, mark: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(theme.text.copy(alpha = if (isPicked) 0.28f else 0.1f))
            .selectable(isPicked, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) { mark() }
}

/** Something on or off, which a tap turns over. */
@Composable
fun SwitchRow(
    name: String, isOn: Boolean, theme: MoodTheme, isEnabled: Boolean = true, caption: String? = null,
    set: (Boolean) -> Unit,
) = RowButton(
    name, theme, value = if (isOn) "On" else "Off", caption = caption, isPicked = isOn, isEnabled = isEnabled,
) { set(!isOn) }
