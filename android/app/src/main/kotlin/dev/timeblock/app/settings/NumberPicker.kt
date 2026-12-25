package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.timeblock.core.Schedule
import kotlin.math.abs

/** Takes in the number being typed, if one is. A tap elsewhere doesn't leave a field on a touch screen, so what's
 *  around the fields [takesTyped] numbers as each tap starts: Start Shift has the minutes you typed just before it. */
internal class TypedNumber {
    var commit: (() -> Unit)? = null
}

internal val LocalTypedNumber = staticCompositionLocalOf { TypedNumber() }

/** Has a number being typed go in before whatever is tapped next does its work. */
internal fun Modifier.takesTyped(number: TypedNumber): Modifier = pointerInput(number) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        number.commit?.invoke()
    }
}

/**
 * A number typed, stepped with the arrow keys, or picked from the dropdown beside it: an hour or minutes of a time or a
 * length. It takes digits only, and a number goes in as it's typed; once you're done with it (Done, Tab or tapping
 * away), one past [range] comes back into it. Going into it selects the number, so what's typed replaces it.
 *
 * [unit] shows after the number, as "h" or "min". The dropdown and the arrow keys pick from [values], in order; when it
 * [snaps] only those go in, a number typed between them going to the nearest once you're done. It shows at least
 * [digits] digits, with zeros in front: 2 for "07".
 */
@Composable
internal fun NumberPicker(
    title: String, value: Int, range: IntRange, values: List<Int>, unit: String? = null, snaps: Boolean = false,
    digits: Int = 1, isEnabled: Boolean = true, onChange: (Int) -> Unit,
) {
    val format = { number: Int -> number.toString().padStart(digits, '0') }
    val maxDigits = maxOf(digits, range.last.toString().length)
    var field by remember { mutableStateOf(TextFieldValue(format(value))) }
    var isEditing by remember { mutableStateOf(false) }
    var isOpen by remember { mutableStateOf(false) }
    // Counts the times a typed number was taken in, each showing what's held again.
    var taken by remember { mutableIntStateOf(0) }
    val typedNumber = LocalTypedNumber.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun put(number: Int) {
        if (number != value) onChange(number)
    }

    /** The typed number, kept in range (and at the nearest of [values], when it snaps), or the one held. */
    fun typed(): Int {
        val kept = field.text.toIntOrNull()?.coerceIn(range) ?: return value
        return if (snaps) values.minByOrNull { abs(it - kept) } ?: kept else kept
    }

    fun commit() {
        put(typed())
        taken++
    }

    /** Goes to the next of the values up or down, from 21 to 25 or 20. */
    fun step(direction: Int) {
        val from = typed()
        put((if (direction > 0) values.firstOrNull { it > from } else values.lastOrNull { it < from }) ?: from)
        taken++
    }

    val latestCommit by rememberUpdatedState(::commit)
    val commitTyped = remember { { latestCommit() } }

    LaunchedEffect(value) { if (!isEditing) field = TextFieldValue(format(value)) }
    // After the tap that went into it has put the caret in, or the number taken in is held.
    LaunchedEffect(isEditing, taken) {
        val text = format(value)
        if (isEditing) {
            field = TextFieldValue(text, TextRange(0, text.length))
        } else if (taken > 0) {
            field = TextFieldValue(text)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            // Its editor closed with a number still typed in it.
            if (isEditing) commitTyped()
            if (typedNumber.commit === commitTyped) typedNumber.commit = null
        }
    }

    val shape = RoundedCornerShape(9.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        // One box, like a combo box: the number to type, and the dropdown inside it, at its end.
        Box(Modifier.height(48.dp)) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(vertical = 5.dp)
                    .background(fieldColor, shape)
                    .border(1.5.dp, if (isEditing) MaterialTheme.colorScheme.primary else Color.Transparent, shape))
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    field, onValueChange = { new ->
                        // Digits only, as many as the largest it can be has.
                        val text = new.text.filter { it in '0'..'9' }.take(maxDigits)
                        val isNew = text != field.text
                        field = if (text == new.text) new else TextFieldValue(text, TextRange(text.length))
                        val number = text.toIntOrNull()
                        if (isNew && isEditing && number != null && number in range && (!snaps || number in values)) {
                            put(number)
                        }
                    },
                    enabled = isEnabled, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End,
                        fontFeatureSettings = "tnum"),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        commit()
                        keyboard?.hide()
                    }),
                    decorationBox = { text ->
                        Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterEnd) { text() }
                    },
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .width((maxDigits * 10 + 4).dp)
                        .fillMaxHeight()
                        .semantics { contentDescription = title }
                        .onFocusChanged {
                            if (it.isFocused == isEditing) return@onFocusChanged
                            isEditing = it.isFocused
                            if (isEditing) {
                                typedNumber.commit = commitTyped
                            } else {
                                if (typedNumber.commit === commitTyped) typedNumber.commit = null
                                commit()
                            }
                        }
                        .onPreviewKeyEvent {
                            val direction = when (it.key) {
                                Key.DirectionUp -> 1
                                Key.DirectionDown -> -1
                                else -> return@onPreviewKeyEvent false
                            }
                            if (it.type == KeyEventType.KeyDown) step(direction)
                            true
                        })
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(enabled = isEnabled, role = Role.DropdownList) { isOpen = true }
                        .semantics { contentDescription = "Choose ${title.lowercase()}" },
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp))
                    ChoiceMenu(
                        isOpen, value, values.map { listOfNotNull(format(it), unit).joinToString(" ") to it },
                        close = { isOpen = false },
                        choose = {
                            put(it)
                            // Over a number still being typed.
                            field = TextFieldValue(format(it))
                        })
                }
            }
        }
        if (unit != null) {
            Text(
                unit, Modifier.padding(start = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Hours and minutes of a length, each typed or picked, like a countdown's: "1 h 30 min". The minutes go in blocks.
 *  [range] is the least and most it can be, in minutes. */
@Composable
internal fun DurationPicker(
    title: String, minutes: Int, range: IntRange, isEnabled: Boolean = true, onChange: (Int) -> Unit,
) {
    val set = { new: Int -> onChange(new.coerceIn(range)) }
    val hours = 0..range.last / 60
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberPicker("$title hours", minutes / 60, hours, hours.toList(), unit = "h", isEnabled = isEnabled) {
            set(it * 60 + minutes % 60)
        }
        NumberPicker(
            "$title minutes", minutes % 60, 0..59, blockMinutes, unit = "min", snaps = true, isEnabled = isEnabled,
        ) {
            set(minutes / 60 * 60 + it)
        }
    }
}

/** A time of day as its hour and minutes, each typed, stepped with the arrow keys (an hour, or a 5-minute block), or
 *  picked from the dropdown in its box: "[07 ⌄] : [30 ⌄]". Minutes typed between blocks go to the nearest once you're
 *  done with them. [minute] is minutes since midnight, on a block boundary. */
@Composable
internal fun TimeField(title: String, minute: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NumberPicker("$title hour", minute / 60, 0..23, (0..23).toList(), digits = 2) {
            onChange(it * 60 + minute % 60)
        }
        Text(":", color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberPicker("$title minutes", minute % 60, 0..59, blockMinutes, snaps = true, digits = 2) {
            onChange(minute / 60 * 60 + it)
        }
    }
}

/** The minutes blocks start at: 0, 5, … 55. */
internal val blockMinutes = (0 until 60 step Schedule.BLOCK_MINUTES).toList()
