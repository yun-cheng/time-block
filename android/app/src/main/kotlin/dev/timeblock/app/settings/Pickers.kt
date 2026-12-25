package dev.timeblock.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.timeblock.core.ActivitySearch
import dev.timeblock.core.BlockCategory
import dev.timeblock.core.CategoryGroup
import dev.timeblock.core.RGB
import dev.timeblock.shared.IconCatalog
import dev.timeblock.shared.symbolIcon
import dev.timeblock.shared.toColor

/** A dialog over the settings, where the Swift ones open a popover. */
@Composable
private fun PickerDialog(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close) {
        Surface(
            shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .imePadding()
                .widthIn(max = 440.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** The activities to choose one from: the starred ones, then each group's, or those a search finds, best first. */
@Composable
internal fun ActivityPicker(
    activities: List<BlockCategory>, favorites: List<String>, selected: String?, close: () -> Unit,
    choose: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val pick = { id: String ->
        close()
        choose(id)
    }
    val found = ActivitySearch.results(query, activities)
    val sections = if (query.isNotBlank()) {
        listOf(null to found)
    } else {
        listOf("Starred" to activities.filter { it.id in favorites }) +
            activities.groupBy { it.group?.name ?: "" }.toList()
    }
    PickerDialog(close) {
        ClearableField(
            query, { query = it }, "Find an activity", Modifier.fillMaxWidth(), isSearch = true,
            onDone = { found.firstOrNull()?.let { pick(it.id) } })
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .height(380.dp)) {
            for ((title, members) in sections) {
                if (members.isEmpty()) continue
                if (title != null) {
                    item {
                        Text(
                            title, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier
                                .padding(start = 8.dp, top = 12.dp, bottom = 4.dp)
                                .semantics { heading() })
                    }
                }
                items(members) { category -> ActivityChoice(category, category.id == selected) { pick(category.id) } }
            }
            if (query.isNotBlank() && found.isEmpty()) {
                item { Caption("Nothing matches “$query”.", Modifier.padding(8.dp)) }
            }
        }
    }
}

@Composable
private fun ActivityChoice(category: BlockCategory, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 8.dp)
            .heightIn(min = 48.dp),
    ) {
        Icon(symbolIcon(category.symbol), null, tint = category.color.toColor(), modifier = Modifier.size(20.dp))
        Text(category.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (isSelected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
    }
}

/** The icons to choose from (see [IconCatalog]), in the activity's [color]. */
@Composable
internal fun IconPicker(selected: String, color: Color, close: () -> Unit, choose: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val icons = remember(query) { IconCatalog.results(query) }
    val pick = { symbol: String ->
        close()
        choose(symbol)
    }
    PickerDialog(close) {
        ClearableField(
            query, { query = it }, "Search icons", Modifier.fillMaxWidth(), isSearch = true,
            onDone = { icons.firstOrNull()?.let(pick) })
        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)) {
            LazyVerticalGrid(GridCells.Adaptive(48.dp)) {
                items(icons) { symbol ->
                    val isSelected = symbol == selected
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) color else Color.Transparent)
                            .clickable(role = Role.Button) { pick(symbol) }
                            .semantics {
                                contentDescription = symbol
                                this.selected = isSelected
                            },
                    ) {
                        Icon(
                            symbolIcon(symbol), null, tint = if (isSelected) Color.White else color,
                            modifier = Modifier.size(24.dp))
                    }
                }
            }
            if (icons.isEmpty()) {
                Text(
                    "No icon named “$query”", Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A color from the groups' own, or any other by its hue, saturation and brightness, as Android has no color picker to
 *  open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorPicker(color: RGB, close: () -> Unit, choose: (RGB) -> Unit) {
    val start = remember { hsv(color) }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var saturation by remember { mutableFloatStateOf(start[1]) }
    var brightness by remember { mutableFloatStateOf(start[2]) }
    val mixed = Color.hsv(hue.coerceIn(0f, 360f), saturation, brightness)
    PickerDialog(close) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(mixed, RoundedCornerShape(10.dp)))
            FlowRow {
                for (swatch in CategoryGroup.builtIn.map { it.color } + CategoryGroup.ownColors) {
                    Swatch(swatch.toColor(), "Color #%06X".format(swatch.hex)) {
                        val (h, s, v) = hsv(swatch)
                        hue = h
                        saturation = s
                        brightness = v
                    }
                }
            }
            ColorSlider("Hue", hue, 0f..360f) { hue = it }
            ColorSlider("Saturation", saturation, 0f..1f) { saturation = it }
            ColorSlider("Brightness", brightness, 0f..1f) { brightness = it }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            FormButton("Cancel", onClick = close)
            FormButton("Done", isProminent = true) {
                close()
                choose(RGB(mixed.red.toDouble(), mixed.green.toDouble(), mixed.blue.toDouble()))
            }
        }
    }
}

@Composable
private fun ColorSlider(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit,
) {
    Column {
        Caption(title)
        Slider(value, onChange, Modifier.semantics { contentDescription = title }, valueRange = range)
    }
}

/** A round button filled with a color, called [title]. */
@Composable
internal fun Swatch(color: Color, title: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = title },
    ) {
        Box(
            Modifier
                .size(28.dp)
                .background(color, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
    }
}

/** Hue from 0 to 360, then saturation and brightness from 0 to 1. */
private fun hsv(color: RGB): FloatArray =
    FloatArray(3).also { android.graphics.Color.colorToHSV(color.hex or (0xFF shl 24), it) }
