package dev.timeblock.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.app.settings.SettingsPanel
import dev.timeblock.app.settings.settingsColors
import dev.timeblock.core.DaySnapshot
import dev.timeblock.core.Mood
import dev.timeblock.core.Track
import dev.timeblock.shared.DayModel
import dev.timeblock.shared.MoodCopy
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.animationClock
import dev.timeblock.shared.moodBackground
import dev.timeblock.shared.reducesMotion

/** How wide the window must be for the settings to go beside the day rather than in a sheet over it. */
private val roomForSettings = 720.dp

/** How wide the settings are beside the day: enough for a name and a length on one line. */
private val panelWidth = 392.dp

/**
 * The window, as the Swift app's `MainWindow`: the day filling it, with the settings beside it where there's room (a
 * tablet's) and in a sheet over it where there isn't (a phone's), and what shows over the day: the activities for the
 * selected blocks, the timer dialog, and the offer to undo.
 */
@Composable
fun DayScreen(model: DayModel, isDark: Boolean) {
    val snapshot = model.snapshot
    val theme = remember(snapshot.mood, isDark) { MoodTheme(snapshot.mood, isDark) }
    var showsSettings by rememberSaveable { mutableStateOf(false) }
    var showsActivities by rememberSaveable { mutableStateOf(false) }
    var showsTimerDialog by rememberSaveable { mutableStateOf(false) }
    KeepShownDay(model)
    LaunchedEffect(model.selection == null) { if (model.selection == null) showsActivities = false }
    BackHandler(showsSettings || model.selection != null) {
        if (showsSettings) showsSettings = false else model.select(null)
    }
    val time = animationClock(snapshot.mood >= Mood.DREAD && !reducesMotion())

    // The day sets its own type; Material's lines are further apart.
    DayTheme(theme, isDark) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hasRoom = maxWidth >= roomForSettings
            val isBeside = hasRoom && showsSettings
            Box(
                Modifier
                    .fillMaxSize()
                    .moodBackground(theme, time))
            Row {
                val sides = if (isBeside) WindowInsetsSides.Start else WindowInsetsSides.Horizontal
                DayPane(
                    model, snapshot, theme, time, showsSettings,
                    toggleSettings = { showsSettings = !showsSettings },
                    openActivities = { showsActivities = true },
                    openTimerDialog = { showsTimerDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(sides + WindowInsetsSides.Vertical)))
                if (isBeside) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .background(theme.text.copy(alpha = 0.12f))
                            .width(1.dp))
                    Box(
                        Modifier
                            .background(settingsColors(isDark).background)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical)),
                    ) {
                        SettingsPanel(
                            model, isDark,
                            Modifier
                                .width(panelWidth)
                                .fillMaxHeight())
                    }
                }
            }
            if (showsSettings && !hasRoom) SettingsSheet(model, isDark) { showsSettings = false }
        }
        val selection = model.selection
        if (showsActivities && selection != null) {
            ActivitiesSheet(model, snapshot, theme, selection, onDismiss = { showsActivities = false })
        }
        if (showsTimerDialog) TimerDialog(model, theme, onDismiss = { showsTimerDialog = false })
    }
}

@Composable
private fun DayTheme(theme: MoodTheme, isDark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme(theme, isDark)) {
        CompositionLocalProvider(LocalTextStyle provides TextStyle.Default, content = content)
    }
}

/** The system's own controls (menus, dialogs, the calendar) in the day's colors. */
private fun colorScheme(theme: MoodTheme, isDark: Boolean) =
    (if (isDark || theme.mood >= Mood.UNEASY) darkColorScheme() else lightColorScheme()).run {
        val text = theme.text.compositeOver(theme.backgroundTop)
        val raised = theme.text.copy(alpha = 0.05f).compositeOver(theme.backgroundTop)
        copy(
            primary = text, onPrimary = theme.backgroundBottom, surface = theme.backgroundTop, onSurface = text,
            onSurfaceVariant = theme.secondaryText.copy(alpha = 0.7f).compositeOver(theme.backgroundTop),
            surfaceContainerLow = theme.backgroundTop, surfaceContainer = raised, surfaceContainerHigh = raised)
    }

/** Goes back to the day shown when the system closed the app in the background and it's opened again. */
@Composable
private fun KeepShownDay(model: DayModel) {
    // Empty for today, so another day's opening shows its own today.
    var shown by rememberSaveable { mutableStateOf("") }
    remember { model.apply { if (shown.isNotEmpty() && shown != shownDay) show(shown) } }
    val day = if (model.isShowingToday) "" else model.shownDay
    LaunchedEffect(day) { shown = day }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(model: DayModel, isDark: Boolean, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = settingsColors(isDark).background,
    ) {
        SettingsPanel(
            model, isDark,
            Modifier
                .fillMaxSize()
                .sheetKeys(onDismiss))
    }
}

/**
 * The day, as the Swift app's `DayView` lays it out: the day picker and the clock, the counter beside the view switch
 * and stats, the grid, then what's logged now, the timers and the day's story. It's one column as wide as the blocks,
 * which are as big as the window has room for, and it scrolls when that's too short. In a window wide and low, such as
 * a phone on its side, the blocks go beside the rest.
 */
@Composable
private fun DayPane(
    model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, time: State<Double>, showsSettings: Boolean,
    toggleSettings: () -> Unit, openActivities: () -> Unit, openTimerDialog: () -> Unit, modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    // The day has the keyboard from the start, and again when blocks are selected.
    LaunchedEffect(model.selection) { focus.requestFocus() }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    BoxWithConstraints(
        modifier
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .onKeyEvent { handleKey(it, model, openActivities) }
            .focusRequester(focus)
            // Not focusable(), which would have a screen reader stop at the day as a whole.
            .focusTarget()
            // A tap anywhere off the blocks drops the selection.
            .pointerInput(model) {
                detectTapGestures {
                    focus.requestFocus()
                    model.select(null)
                }
            },
    ) {
        val metrics = remember(snapshot) { GridMetrics(snapshot) }
        val padding = if (maxWidth < 360.dp) 14.dp else 22.dp
        val scroll = rememberScrollState()
        val labelMargin = with(LocalDensity.current) { 6.dp.toPx() }
        val grid = @Composable { side: Dp ->
            BlockGrid(
                model, snapshot, theme, side, time, scrolls = scroll.maxValue in 1 until Int.MAX_VALUE,
                labelBounds = { bounds?.let { Rect(it.left + labelMargin, it.top, it.right - labelMargin, it.bottom) } },
            ) { edit, range, isStill -> SelectionLabel(edit, theme, range, openActivities.takeIf { isStill }) }
        }
        val header = @Composable {
            Column {
                TopLine(model, snapshot, theme, showsSettings, toggleSettings)
                Header(model, snapshot, theme, time)
            }
            MoodCopy.line(snapshot.mood)?.let {
                Text(
                    it, color = theme.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace)
            }
        }
        val footer = @Composable { Footer(model, snapshot, theme, openTimerDialog) }

        if (maxWidth > maxHeight && maxHeight < 560.dp && maxWidth >= 560.dp) {
            val side = minOf(
                metrics.sideFitting(maxWidth * 0.55f), metrics.sideFittingHeight(maxHeight - 24.dp)).coerceAtLeast(14.dp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(padding * 1.5f, Alignment.CenterHorizontally),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = padding),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                ) {
                    header()
                    footer()
                }
                Box(
                    Modifier
                        .verticalScroll(scroll)
                        .padding(vertical = 12.dp),
                ) { grid(side) }
            }
        } else {
            // As big as fits across, and smaller, down to the Swift app's own size, for the whole day to fit in the
            // height; what's around the blocks takes about this much.
            val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val timers = if (model.isShowingToday) model.timers.size else 0
            val rest = 250.dp * scale + 48.dp * timers + if (MoodCopy.line(snapshot.mood) != null) 34.dp * scale else 0.dp
            val widest = metrics.sideFitting(maxWidth - padding * 2).coerceIn(8.dp, 40.dp)
            val side = metrics.sideFittingHeight(maxHeight - rest).coerceIn(minOf(widest, 20.dp), widest)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(metrics.width(side)),
                ) {
                    header()
                    grid(side)
                    footer()
                }
            }
        }
        UndoToast(model, theme, Modifier.align(Alignment.BottomCenter))
    }
}

/** What's logged now with a button to start a timer, the timers going, and the day's story. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Footer(model: DayModel, snapshot: DaySnapshot, theme: MoodTheme, openTimerDialog: () -> Unit) {
    if (!snapshot.status.isOver && !snapshot.status.isAhead) {
        FlowRow(
            horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            NowChip(snapshot, theme)
            StartTimerButton(theme, openTimerDialog)
        }
        if (model.timers.isNotEmpty()) TimerList(model, snapshot.categories, theme)
    }
    StoryBar(snapshot, theme)
    Legend(snapshot, theme, limit = 4)
}

/** The keys of a sheet over the day, which has the keyboard once it opens: Escape [close]s it, as it does a dialog, and
 *  others go to [onKey]. */
@Composable
internal fun Modifier.sheetKeys(close: () -> Unit, onKey: (KeyEvent) -> Boolean = { false }): Modifier {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return onKeyEvent {
        if (it.key != Key.Escape) return@onKeyEvent onKey(it)
        if (it.type == KeyEventType.KeyDown) close()
        true
    }
        .focusRequester(focus)
        .focusTarget()
}

/** The Mac app's keys, with Ctrl for ⌘: Delete clears the selection, Enter opens its activities, Escape drops it, and
 *  Ctrl+Z, Ctrl+Shift+Z, Ctrl+[, Ctrl+], Ctrl+T, Ctrl+1 and Ctrl+2 undo, redo, change day and change view. */
internal fun handleKey(event: KeyEvent, model: DayModel, openActivities: () -> Unit): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.isCtrlPressed || event.isMetaPressed) {
        when (event.key) {
            Key.Z -> if (event.isShiftPressed) model.redo() else model.undo()
            Key.LeftBracket -> model.showDay(-1)
            Key.RightBracket -> model.showDay(1)
            Key.T -> model.showToday()
            Key.One -> model.showTrack(Track.ACTIVITY)
            Key.Two -> model.showTrack(Track.BODY)
            else -> return false
        }
        return true
    }
    val selection = model.selection ?: return false
    when (event.key) {
        Key.Delete, Key.Backspace -> model.clear(selection, model.selectedLayer)
        Key.Enter, Key.NumPadEnter -> openActivities()
        Key.Escape -> model.select(null)
        else -> return false
    }
    return true
}
