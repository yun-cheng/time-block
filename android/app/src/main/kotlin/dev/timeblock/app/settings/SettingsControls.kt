package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.timeblock.shared.hexColor

/** The settings' own colors, a quiet grouped form's: gray behind, its sections a step lighter, and the app's blue for
 *  what can be pressed. */
internal fun settingsColors(isDark: Boolean): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = hexColor(0x7DA2FF), onPrimary = hexColor(0x0B1530),
        primaryContainer = hexColor(0x2F4A8A), onPrimaryContainer = Color.White,
        secondaryContainer = hexColor(0x3A4A70), onSecondaryContainer = Color.White,
        background = hexColor(0x17181C), onBackground = hexColor(0xEDEDED),
        surface = hexColor(0x24262B), onSurface = hexColor(0xEDEDED),
        surfaceVariant = hexColor(0x34363C), onSurfaceVariant = hexColor(0xA6A8AE),
        surfaceContainer = hexColor(0x2C2E34), surfaceContainerHigh = hexColor(0x2C2E34),
        surfaceContainerHighest = hexColor(0x3A3C42), outline = hexColor(0x7C7F86),
        outlineVariant = hexColor(0x3A3C42), error = hexColor(0xFF7A70), onError = hexColor(0x3A0805))
} else {
    lightColorScheme(
        primary = hexColor(0x2456D6), onPrimary = Color.White,
        primaryContainer = hexColor(0xDCE5FF), onPrimaryContainer = hexColor(0x0B1F52),
        secondaryContainer = hexColor(0xDCE5FF), onSecondaryContainer = hexColor(0x0B1F52),
        background = hexColor(0xF1F1EE), onBackground = hexColor(0x1D1D1F),
        surface = Color.White, onSurface = hexColor(0x1D1D1F),
        surfaceVariant = hexColor(0xE8E8E5), onSurfaceVariant = hexColor(0x66686D),
        surfaceContainer = Color.White, surfaceContainerHigh = hexColor(0xFAFAF8),
        surfaceContainerHighest = hexColor(0xE8E8E5), outline = hexColor(0x8A8C91),
        outlineVariant = hexColor(0xE2E2DF), error = hexColor(0xC4281C), onError = Color.White)
}

/** What a field or button is drawn on, a little darker than the section it's in. */
internal val fieldColor: Color @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)

/** A titled group of rows in a rounded box, with a [footer] under it when there's something to say. */
@Composable
internal fun SettingsSection(title: String, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 16.dp, bottom = 6.dp)
                .semantics { heading() })
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface),
            content = content)
        if (footer != null) Caption(footer, Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp))
    }
}

/** The line between two rows of a section. */
@Composable
internal fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** The room a row has around it. */
internal fun Modifier.rowPadding(): Modifier = padding(horizontal = 16.dp)

/** Small gray words under a title or a section. */
@Composable
internal fun Caption(
    text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(text, modifier, color = color, style = MaterialTheme.typography.bodySmall)
}

/** A name with what it's set to at the end of the row, or under the name where there isn't room for both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabeledRow(
    title: String, modifier: Modifier = Modifier, isEnabled: Boolean = true, content: @Composable () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (isEnabled) 1f else 0.4f),
    ) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            Text(title, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
        content()
    }
}

/** A switch with its name, and a [caption] under that. The whole row turns it. */
@Composable
internal fun SwitchRow(
    title: String, isOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, caption: String? = null,
    isEnabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isOn, enabled = isEnabled, role = Role.Switch, onValueChange = onChange)
            .then(modifier)
            .heightIn(min = 48.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .padding(end = 12.dp)
                .alpha(if (isEnabled) 1f else 0.4f),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (caption != null) Caption(caption)
        }
        Switch(isOn, onCheckedChange = null, enabled = isEnabled)
    }
}

/** A choice from a menu, each of [options] a name and its value. The whole row opens it. */
@Composable
internal fun <T> MenuRow(
    title: String, selection: T, options: List<Pair<String, T>>, modifier: Modifier = Modifier, choose: (T) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.DropdownList) { isOpen = true }
            .then(modifier)
            .heightIn(min = 48.dp),
    ) {
        Text(
            title, Modifier
                .weight(1f)
                .padding(end = 12.dp),
            style = MaterialTheme.typography.bodyLarge)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    options.firstOrNull { it.second == selection }?.first ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                Icon(
                    Icons.Rounded.UnfoldMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp))
            }
            ChoiceMenu(isOpen, selection, options, close = { isOpen = false }, choose = choose)
        }
    }
}

/** The menu a [MenuRow] or a number's ⌄ opens, what's chosen now checked. */
@Composable
internal fun <T> ChoiceMenu(
    isOpen: Boolean, selection: T, options: List<Pair<String, T>>, close: () -> Unit, choose: (T) -> Unit,
) {
    DropdownMenu(isOpen, onDismissRequest = close) {
        for ((name, value) in options) {
            val isChosen = value == selection
            DropdownMenuItem(
                text = { Text(name) },
                onClick = {
                    close()
                    choose(value)
                },
                trailingIcon = if (isChosen) {
                    { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }
                } else null,
                modifier = Modifier.semantics { selected = isChosen })
        }
    }
}

/** One of a few choices, side by side after their name. */
@Composable
internal fun <T> SegmentedRow(title: String, selection: T, options: List<Pair<String, T>>, choose: (T) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(title, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            options.forEachIndexed { index, (name, value) ->
                SegmentedButton(
                    selected = value == selection, onClick = { choose(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size), icon = {},
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(name, maxLines = 1)
                }
            }
        }
    }
}

/** A button among a row's others, in words. */
@Composable
internal fun FormButton(
    text: String, modifier: Modifier = Modifier, isEnabled: Boolean = true, isDestructive: Boolean = false,
    isProminent: Boolean = false, onClick: () -> Unit,
) {
    TextButton(
        onClick, modifier.heightIn(min = 48.dp), enabled = isEnabled,
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = if (isDestructive) {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.textButtonColors()
        },
    ) {
        Text(text, fontWeight = if (isProminent) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** A row that's a button, such as New Group, with its icon. */
@Composable
internal fun ButtonRow(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .then(modifier)
            .rowPadding()
            .heightIn(min = 48.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A line of text to type in, with a button that clears it to type another. Escape clears it too, before it
 *  closes a dialog. */
@Composable
internal fun ClearableField(
    text: String, onChange: (String) -> Unit, title: String, modifier: Modifier = Modifier, prompt: String = title,
    isSearch: Boolean = false, onBlur: () -> Unit = {}, onDone: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(fieldColor)
            .heightIn(min = 48.dp),
    ) {
        if (isSearch) {
            Icon(
                Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(20.dp))
        }
        BasicTextField(
            text, onChange, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = if (isSearch) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                imeAction = if (isSearch) ImeAction.Search else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }, onSearch = { onDone() }),
            decorationBox = { field ->
                Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                    if (text.isEmpty()) {
                        Text(
                            prompt, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            style = MaterialTheme.typography.bodyLarge)
                    }
                    field()
                }
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .semantics { contentDescription = title }
                .onFocusChanged {
                    if (isFocused && !it.isFocused) onBlur()
                    isFocused = it.isFocused
                }
                .onPreviewKeyEvent {
                    val clears = it.key == Key.Escape && isSearch && text.isNotEmpty()
                    if (clears && it.type == KeyEventType.KeyDown) onChange("")
                    clears
                })
        if (text.isNotEmpty()) {
            IconButton({
                onChange("")
                focus.requestFocus()
            }) {
                Icon(
                    Icons.Rounded.Cancel, if (isSearch) "Clear search" else "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Scrolls the settings to show this once [isShown]: a group just opened, or a row whose editor opened near the bottom
 *  or moved along with its activity to another group. */
@Composable
internal fun Modifier.scrolledIntoView(isShown: Boolean): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(isShown) {
        if (!isShown) return@LaunchedEffect
        // Once the rows have laid out around it.
        withFrameNanos {}
        requester.bringIntoView()
    }
    return bringIntoViewRequester(requester)
}
