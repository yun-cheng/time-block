# Time Block — Project Plan

> A clock that shows your waking day as 5‑minute blocks, so you can *see* time passing,
> log what each block went to, and get gently (then not so gently) pushed to bed on time.

---

## 1. Core concept

- **1 block = 5 minutes.** 1 hour = 12 blocks, a full 24 h day = 288 blocks.
- The grid only shows your **awake window** (wake time → bedtime). Example: 07:00 → 23:00 = 16 h = **192 blocks**.
- Each block is in one of these states:
  | State | Look |
  |---|---|
  | Future, empty | faint outline |
  | Future, pre‑logged (meal, meeting…) | hollow / dimmed category color |
  | Past, logged | solid category color |
  | Past, unlogged | grey |
  | Current | pulsing / highlighted |
- **Counter:** big number = blocks left until bedtime over the day's usable total (e.g. `47/192`), small line = blocks used / logged today.
- **After bedtime the counter goes negative** (`−6`, `−14`…) and the UI degrades into "horror mode" (see §3.5).

### The "day" is wake‑to‑sleep, not midnight‑to‑midnight
If you're still up at 01:30, that is still *today*, 2.5 h past bedtime → `−30`. The day rolls over at a cutoff two hours before wake time (05:00 for a 07:00 wake).

---

## 2. Platforms & architecture

**Stack:** Swift 6, SwiftUI, WidgetKit, App Intents, EventKit; logs saved as one JSON file per day. (Xcode 26.5 / macOS 26 on this machine.)

```
TimeBlockPackage/          shared Swift package
├── TimeBlockKit           models, block math, schedule logic, settings, sample data (pure Foundation)
├── TimeBlockUI            SwiftUI views shared by app, widget and watch: grid, ring, counter, themes
└── TimeBlockPrototype     M0 playground: time slider + widget previews; `--render` writes PNGs

TimeBlock.xcodeproj        depends on TimeBlockPackage; source folders sync automatically
├── TimeBlockApp/          Mac app: day window with a settings panel (⌘,), menu bar extra
├── TimeBlockShared/       the model behind the app and the watch app
├── TimeBlockWidget/       WidgetKit extension (small / medium / large), view picked per widget
├── TimeBlockWatch/        watch app, a scheme of its own: not embedded in the iPhone app yet
├── TimeBlockWatchWidget/  its complications
├── TimeBlockWidgetShared/ the timeline behind the widget and the complications
└── Config/                entitlements, widget Info.plist

Android in a Gradle project of its own (below)
```

- App + widget share data through an **App Group** container (settings and day logs live there).
  - The group is `<team ID>.dev.timeblock`, signed with the team in Xcode (a free Apple ID works; no provisioning
    profile needed on macOS). The code reads the group's name from the build's entitlements. A build with no team runs
    without it: logs stay in the app's own container, and the widget shows the default 07:00–23:00 schedule with no logs.
  - The first signed launch copies settings and logs an unsigned build saved into the group.
- Cross‑device sync (Mac ↔ iPhone ↔ Watch ↔ Android) in M10, on a backend that works off Apple devices too:
  CloudKit is out once Android is in (§4, Sync).
- Widget refresh: precompute a **timeline entry every 5 minutes** for the rest of the day (entries don't count against WidgetKit's reload budget). App calls `WidgetCenter.reloadAllTimelines()` whenever a log changes.

### Platform constraints to design around
1. **Widgets can't take text input.** They support buttons/toggles via App Intents only. So:
   - Widget = glanceable view + 1‑tap buttons ("log now as last category", "same as before").
   - Real logging = menu bar popover + main app.
2. **Apple doesn't allow third‑party watch faces.** "Become an Apple Watch screen" will be: complications on any face, a Smart Stack widget, and a full‑screen watch app. Not a replacement clock face.

### Android (M9)
Native rather than cross‑platform: Kotlin and Jetpack Compose, in a Gradle project beside the Xcode one. The grid,
the widget and notifications at exact times are each platform's own anyway, and Compose is close enough to SwiftUI
for the views to port nearly one for one.

```
android/                   Gradle project
├── core                   TimeBlockKit in Kotlin: models, block math, routines, sleep shift, reminders
├── app                    Compose app: the day, editing, timers, settings
└── widget                 Glance widget, the grid drawn as a bitmap
fixtures/                  saved JSON both cores read: swift/ as the Apple apps write it, kotlin/ as Android does
```

- The logic is ported, not shared: about 2,500 lines with no UI or Apple APIs, so it goes over almost line by line.
  The Swift SDK for Android could run TimeBlockKit as it is, but calling Swift from Kotlin is still young, and it
  brings Foundation into the app. The Kotlin core is immutable where the Swift one has `mutating` methods: each edit
  gives a new `DayLog` or `AppSettings`. The two copies are kept the same by the same tests, ported one for one, and
  by `fixtures/`: each core reads the days, settings and timers the other writes (dates as Swift writes them, seconds
  since 2001), which sync needs too.
- Constraints:
  1. Widgets can't draw freely, so the grid is drawn into a bitmap. They refresh every 30 minutes at most on their
     own; updates set for block boundaries keep the count current, at some cost in battery.
  2. Notifications at exact times (routines, bedtime, countdowns) need the alarms permission from Android 12 on,
     asked for when one is first turned on.
  3. A timer is only its start time, so nothing has to run while it goes; an ongoing notification showing it is
     an extra.
  4. No menu bar and no window kept on top: an ongoing notification with the counter stands in.
- Order: the Kotlin core and `fixtures/` (done), then the day and editing (started: today's grid, selecting by tap,
  double tap or drag, logging and clearing from the starred activities, saved per day), then timers and
  notifications, then the widget. Left of the day: other days, settings saved and edited (the day is 07:00 to 23:00
  until then), stacked activities drawn as cards and their editing tools (add, resize, move, notes), search beyond
  the starred, the floating label, icons for the SF Symbol names, the horror effects past bedtime, and the Body
  track. Sync comes after (§4, Sync): its records are a layer beside `DayLog`, the same in either language, so the
  port doesn't wait on them.

---

## 3. Features

### 3.1 Day grid & counter (MVP)
- Rows = clock hours (12 blocks per row), columns = 5‑min slots. Large widget shows the full awake day (~16 rows).
- Rows always line up with the clock: waking at 08:30 starts halfway along the "08" row; a 23:30 bedtime ends halfway along "23".
- Wider gaps mark the time (Settings ▸ Grid, used by the widget too): along each row every 10, 15, 20 or 30
  minutes (30 by default, or none), and between rows every 3, 6 or 12 hours on the clock, or at the hours nearest
  to 2–6 equal parts of the waking day (none by default). Minute numbers above the columns, every 10–30 minutes,
  are off by default; the hour numbers stand for :00. Clicks over a wider gap go to the nearer block.
- Counter shows blocks left over the day's usable total, e.g. `92/192`.
- Medium widget: current hour ± a few hours. Small widget: counter + a ring/mini‑bar.

### 3.2 Logging
- The window's grid starts in a look‑only state: hovering a block shows its time and contents, and outlines the
  whole run it belongs to (one activity, or one unlogged gap) with its range and length. The label always sits just
  above the run's first block (on the top row it floats over what's above the grid) and follows the pointer across,
  kept inside the day view.
- **Select, then pick:** click selects a run, double‑click a single block, drag an exact range. While blocks are
  selected the label stays on them, where the selection was made, whatever the pointer does, with a round **+**
  beside it (the edit symbol, a pencil on a square, when any of them is logged; hidden while dragging). Clicking it,
  or Return, opens a popup with the Normal/Add tools, the times selected, the activity chips and the note field.
  Clicking a chip logs the selection (Clear empties it) and keeps it selected, with the popup open; the chip of the
  selection's activity is lit. Clicking off the blocks deselects and closes it. Nothing for logging sits under the
  grid, so the window is the day alone until you select.
- **Drag the ends:** a selection that is all one activity gets a round handle at each end, on the first block's
  top-left corner and the last block's bottom-right (the card's corners, for one card of a stack, which stays spread
  while it's dragged), like the ends of selected text (resize cursor on hover).
  Dragging one moves that end, previewed as the result (see below); letting go logs it, keeping the note, and the
  selection follows. A still click on a handle is an ordinary click.
- **Drag to move:** dragging from inside a selection that holds anything logged moves it, by whole blocks and
  no further than either end of the day (open hand over it, closed while moving), previewed as the result. Letting
  go moves everything in it, gaps and notes included, over what was there, clears what it left, and the selection
  follows. A still click inside still deselects; a selection with nothing logged is dragged to select afresh, as
  before.
- **Previews show the result:** while an end or a selection is dragged, the blocks it would change are
  drawn as they'd end up, like an event in Calendar: blocks taken in in the activity's own color, blocks let go
  empty, and what it would land on gone. A white outline marks the blocks it's put on. (Dashed outlines are only
  ever planned blocks from a calendar.)
- **Right-click to clear:** a logged block's menu has Clear Blocks, emptying its run, or the selection
  when the block is in it. Unlogged blocks have no menu. Delete (or Edit ▸ Delete) empties the selection and
  keeps it selected: selecting blocks gives the grid the keyboard.
- **Undo and redo:** every change to the blocks (logging, clearing, moving, resizing, notes, logging from the menu
  bar) goes on the window's undo stack, named in Edit (Undo Move Blocks …). Undo puts the day back as it was, in
  the view and on the day it changed in, with the selection it had. The stack is cleared when templates or the
  schedule change (putting old logs back would undo the new plan too).
- **Undo offered after each change:** a capsule at the bottom of the window names it (Undo Move Blocks) for a few
  seconds, or Redo after an undo, with the other as an icon when there's one; it stays while pointed at. Undo and Redo
  also stand beside Settings in the day's top corner, greyed out with nothing to undo or redo, their tooltips naming
  the change.
- **The window's buttons sit in the day, each where it belongs,** not in a toolbar, which folded what didn't fit into
  a » menu, nor in a row of their own: ‹ the date › and the time on the day's top line, the view switch over the stats
  it counts, Start Timer beside what's on now, and Undo, Redo and Settings as icons in the top corner. They're drawn
  in the day's colors, plain text that lights up under the pointer. Only Keep on Top is in the slim title bar, where
  it stays put in the compact window too.
- **One column as wide as the blocks:** the counter, stats, timers, story bar and legend take the grid's width (its
  hour labels in), so their edges line up with it however wide the window is; the extra room is left either side.
- **Nothing moves going between days** but what changed: another day's share logged is the counter's size, the header
  hangs from the top whatever stats a day has, and the date takes the room of the month's longest, so ‹ › stay put.
- **The timer over the day:** Start Timer opens a dialog over the dimmed day; a click beside it closes it. It sits in
  the middle of the window, as wide as the day's column, and scrolls when the window is too short; the countdown's block
  count goes under its length when the two don't fit in a row. It's drawn a little lighter than the day, with a clear
  edge, to stand off it.
- **The window as wide as the day, the settings beside it:** the window keeps to the day's width (and the settings',
  when they show), so only its height can be changed; it follows the grid when its gaps change. The day fills it edge
  to edge, its colors reaching the window's edges, not a rounded card on the window's grey. The settings always sit to
  the right of the day, past the window's edge while they're hidden: showing them only widens the window over them,
  and hiding them narrows it again, in one animation, so nothing else moves. (They were a dialog over the day for a
  while, then SwiftUI's inspector, which slid in and out and left the day jumping to the middle of the window as it
  narrowed.)
- **Several at once:** a block can hold more than one activity in a view (Commute and Podcast). Two tools above the
  activities, as in a photo editor, say what clicking one does, and the pointer shows which is on: **Normal** (the
  arrow) replaces what the blocks hold; **Add** (the add pointer, an arrow with a green plus) adds it to what
  the selection holds, or takes it off when every selected block holds it, then goes back to Normal.
  Holding ⌘ adds too, while it's held. Every activity all the selected blocks hold is lit.
  - **Drawn as a stack:** cards of one size, the one in front at the bottom-right, each under it a step up and to
    the left (three at most drawn). In front is what breaks into the rest: the activity whose unbroken stretch is
    shortest (the toilet in a morning of work, a podcast on a commute, dinner on an evening of TV), then the one
    starting later, then the one logged last. A stretch is measured whole, so two activities keep one order in
    every block they share.
  - **Pick one of a stack:** under the pointer (and while one of them is selected) the cards spread a little past
    the block so each can be clicked. A click selects that activity's run through the stack (its layer), outlined on
    its card, and its chip alone is lit. Logging replaces just that activity (the new one joins the rest), Clear and
    Delete take it off, notes go on it, and moving or dragging its ends moves it alone, onto what the blocks it lands
    on hold. Dragging or double‑clicking still selects everything the blocks hold.
  - Pointing at or clicking a logged block picks out its activity's whole run (the card's, or the one on top),
    through blocks where others are stacked on it as well; when others share any of those blocks, it's that activity
    alone, outlined on its card in them. Right-click ▸ Clear Blocks clears the same. Blocks holding the same
    activities make a run (dragging or double‑clicking selects everything they hold), and the hover label names them
    all (`Lunch + Social`). Each activity counts its full time in the totals, so they can add up to more than the
    day. A run of one activity alone, or one activity picked out of a stack, has handles.
- No pick‑then‑paint brush: dragging selects, and the popup logs what's selected, so there's one way to log.
- Logging splits the runs it covers and joins neighbours of the same activity; each view (track) is edited apart.
- **Timers (live logging):** besides logging blocks before or after, start a timer of an activity and its blocks fill in
  as it runs, any block it touches, alongside what they hold, so several timers running at once stack like any other
  layers (one timer per activity). A timer counts up from zero or down from a length (Pomodoro, 25 min), which notifies
  at zero with a sound and counts on past it in the accent color until stopped. There's no pause: stop logs what it ran,
  and delete, once confirmed, drops it unlogged; a run under 10 seconds was a slip and logs nothing. Each run's exact
  times are kept with the day (`sessions`), and hovering its blocks shows them (`⏱ 10:03–10:31`). Timers are saved
  beside the settings, so they carry on through a quit, and the widget draws their blocks too. In the window Start
  Timer, beside what's on now, opens one dialog over the day (the compact day and the menu bar panel have it too): Count
  Down or Count Up on top, both named, the one picked filled in, then the countdown, its length typed or picked in hours
  and minutes, set on blocks like the day's (a row an hour up to 3 hours, or past that an hour to a big block over a row
  of minutes, up to 24) or picked from starred lengths (30 min and 1 h to start), starting at a default, 30 min to
  start; counting up, the length hides. Then an Activity row whose button opens the activities, over Cancel and Start.
  Start starts it and closes the dialog, and the timers going are listed under the grid, below the current activity. An
  earlier version took two steps, with system tabs and then a switch for up and down, which felt heavy or unclear.
  Timers replaced the menu bar's one‑click "Now" logging.
- Optional note per block range ("Wrote PLAN.md"): written on the selected logged blocks, shown on hover. A noted
  stretch is its own run; giving a whole run another activity keeps its note.
- **Little text on screen:** the popup names the selected times ("08:00–08:30"), and nothing else explains itself.
  Settings sections have no explaining footers. How things work is in the README and tooltips.
- Optional nudge notification: "3 blocks unlogged — what were you doing?"
- **Any day, like a calendar:** every day is kept, one file each. On the day's top line, as in Calendar, ‹ › go back and
  forth a day, with Today beside them to come back (Go ▸ Previous Day ⌘[, Next Day ⌘], Today ⌘T), and the date between
  them (always the date, "Sat 24 Oct") picks any day from a calendar. The window leaves its title out of the title bar.
  Every day is edited like today: fill in a day you forgot to log, or pre‑log one ahead.
  - A past day is over: every block has passed, it runs to bedtime or to the last block logged after it, and it has no
    counter, "now" or horror: where the counter would be, how much of it was logged. It keeps the schedule saved with
    it, so it keeps its length when the schedule changes later (days saved before that take the settings').
  - A day ahead has no block started, shows how much of it is planned, and follows the settings' schedule (sleep
    shift included), its blocks keeping their clock times. Its templates are laid out when it's opened, and saved
    with it once it's changed; a saved day ahead is planned again when templates or the schedule change, like
    today's blocks still to come.
  - The menu bar and widgets stay on today, and the window moves on to the new day when it showed today (or the
    day ahead it showed has come).
- **Keep on top:** the pin in the window's title bar (Window ▸ Keep on Top, ⌥⌘P) floats the window over other apps'
  windows, on every Space, and shrinks it to fit a compact day: the counter and clock on one line, the blocks at 15 pt
  instead of 20, and the timers, with Start Timer as just its stopwatch at the end of the counter's line. The other
  buttons, stats, story bar, legend and settings are left out; logging works as in the whole day. The timer dialog
  fits in the compact day: closer to its edges and tighter inside, Count Down and Count Up losing their icons and the
  Activity row wrapping when there's no room. The menu bar panel shows the same compact day, with Start Timer too. The
  pin again (or Settings) brings the whole day back, at its old height.
  - The title bar is a slim toolbar with just the pin, in the compact window too, to drag it by, close it and unpin
    it. The app sizes the window to the compact day itself, keeping its top left corner, since SwiftUI doesn't shrink
    it. A full‑screen window leaves full screen first.

### 3.2a Smart suggestions for unlogged blocks
Past blocks you didn't log stay **grey**, but carry a *hint* so back‑filling is one tap ("Confirm: 08:10–08:40 Commute?").
Signals, all processed on‑device:
| Signal | Where | Hints |
|---|---|---|
| Location visits / movement (Core Location `CLVisit`, significant changes) | iPhone / Watch (M8) | Home, Work, Commute/Traffic, Outdoor, Gym, named places |
| Mac activity: idle vs active, frontmost app | Mac (from M2) | Away from Mac, Coding, Browsing, Video call, Screen time |
| Calendar event at that time | all | Meeting / event name |
| Your own history (same time, same weekday) | all | "Usually Lunch at this time" |
- User can name places ("Home", "Office", "Gym") and map each place → category.
- Suggestions are never auto‑committed; grey + hint until confirmed.
- Note: Macs have no GPS, so location‑based hints really arrive with the iPhone/Watch app; the Mac uses activity signals instead.

### 3.3 Activities, groups & colors
Log as finely as you like; read the day by group. A built-in library of ~170 detailed **activities** (Breakfast,
Lunch, Email, Gym, Metro…) each belongs to a **group**, and every activity in a group shares the group's color, so
a day still reads as a story at a glance. Groups follow how time-use research (the American Time Use Survey) and
time-logging coaches split a day, with plain names:
| Group | Hue | Examples |
|---|---|---|
| Work | blue | Work, Deep work, Meeting, Email, Coding, Paperwork |
| Learn | purple | Study, Reading, Class, Language, Journaling |
| Health | green | Exercise, Gym, Walk, Outdoors, Yoga, Doctor |
| People | pink | Friends, Family, Partner, Kids, Call, Party |
| Life | orange | Breakfast, Lunch, Dinner, Coffee, Cooking, Chores, Shower, Errands |
| Transit | teal | Commute, Driving, Bus, Metro, Flight |
| Leisure | yellow | Rest, Nap, TV and shows, Gaming, Hobby, Café |
| Drift | muted plum | Doomscroll, Social media, Videos, Procrastinating |
- Grey = unlogged, red = taken from sleep. Leisure is rest you chose; Drift is time that slipped away.
- **Starred** activities make up the palette, listed by group (no manual order); common ones are starred out
  of the box. A search field across the top finds any other by name, by other words ("meal" finds Lunch, "slack"
  finds Work chat) or by group, always in every group; Return logs the best match. Beside the chips, a list of
  Starred and the groups, each with its color dot, shows all of a group's activities, lit in its color while shown
  (a sidebar, after a row of group tabs wrapped untidily). Right-click a chip, or star it in Settings' library, to
  star or unstar.
- Summaries (legend, story bar) report time per **group** ("Life 2h 10m"), not per activity.
- Your own activities pick a name, group and SF Symbol, and your own groups a name and color; they follow the
  built-in groups. Built-in activities and groups can be edited the same way, saved as edits over the originals
  so Reset brings them back. The Body view keeps its five postures, each its own color.
- Settings' library opens one group at a time. An activity moved to another group takes its open editor along,
  opening that group. A name left empty goes back to the built-in one (or, for your own, to what it was), so
  nothing ends up nameless.
- Built-in activities are **retired** rather than removed (so far Meal, replaced by Breakfast/Lunch/Dinner/Snack,
  and the vague Screen time): blocks already logged keep their name and color, but they leave search, the
  library and the palette. Ids of built-ins never change, since logs refer to them.
- Removing an activity (built-in or your own, or a posture) retires it the same way, so logs never lose a name.
  Settings lists the removed ones under Removed to put back; they keep their star meanwhile.

### 3.4 Pre‑logging
- **Recurring templates** (Settings ▸ Routine): "Breakfast 08:00, 6 blocks, every day", "Coffee 15:00, 2 blocks,
  weekdays". Each picks an activity, a start, a length and its days, and can be paused. The activity is picked from
  the same palette as a timer's (starred, by group, or searched), in a popover. The start is a clock time, or minutes
  after waking or before bed, counted from each day's own times, so a sleep shift or a lie-in carries it along. After
  waking and before bed start at 30 minutes; going back to a clock time keeps where it starts today. It can also start
  minutes after an activity, picked from the same palette (a shower after exercise): after each time that day the
  activity is logged or pre‑logged, touching runs of it counting as one time, and not at all on a day without it.
  Templates that pre‑log the activity it follows are laid out first.
- **Notify** (off to start, a switch in the template's editor, and a bell on its row when on): a notification as it
  starts, each time, at the first of its blocks still pre‑logged (`Lunch`, "12:10–12:30, from your routine." when a
  meeting took its first ten minutes), and none when you logged over all of it. Today's and tomorrow's notifications
  are set again whenever their logs or the settings change, tomorrow's ahead for a day the app doesn't run (an
  iPhone's app sleeps in the background).
- Pre‑logged blocks render hollow in the future, auto‑turn solid when time passes (user can override after the fact).
- A day's templates are laid out once, the first time the app sees that day (the whole day, so a lunch you didn't
  change counts even when the app opens after it; the widget lays them out the same way on a day the app hasn't seen
  yet), as `.template` logs in blocks still free in their track. Logging
  over them replaces them. Changing, pausing or removing a template lays them out again over the blocks still to come
  only; what has happened stays. A template after an activity also follows your logging: when a time of that activity
  starts, ends somewhere else or goes, what follows it moves over the blocks still to come (the whole of a day ahead,
  none of a day that's over); after the times that stay put, it stays as you left it, cleared or not.
- **Calendar import:** events become pre‑logged blocks (rounded to 5‑min boundaries), mapped to a category (default "Meeting"; per‑calendar mapping).

### 3.5 Late‑night "horror mode"
Escalates the further past bedtime you are:
| Blocks left | Effect |
|---|---|
| wind‑down to 1 (30 min to start) | "wind‑down": warm amber background + amber counter |
| −1 to −6 (≤30 min) | counter turns red, grid desaturates, subtle vignette |
| −7 to −24 (≤2 h) | blood‑red palette, blocks "crack"/drip, flicker animation in app, glitchy font on the counter |
| −25 and beyond | full dread: dark red/black, distorted blocks, ominous copy ("You are borrowing from tomorrow."), optional notifications |
- **Wind‑down:** Settings ▸ Schedule sets how long before bedtime to get ready for sleep: 15 min to 2 h, or none (30 min
  to start). Those blocks are tinted amber on the grid and ring, empty ones faintly, unlogged ones more; logged and
  planned blocks keep their activity's color. Hovering one empty says "Wind down", and it is outlined as its own
  stretch.
- **Notifications** (Settings ▸ Notifications, both on to start): "Time to wind down" as it starts (none without a
  wind-down), "It's bedtime", then "30 minutes past bedtime" and "2 hours past bedtime … You are borrowing from
  tomorrow." as the day turns to dread and nightmare. Before bedtime (none to 2 hours, none to start) brings the
  bedtime one that far ahead instead, "Bedtime in 15 minutes"; when that's as winding down starts, winding down says
  it alone.
- Widget gets the static version (widgets can't run continuous animations); the app/menu bar gets animated effects.
- Tomorrow's grid can show the debt: "You start 30 blocks in the red."

### 3.6 Sleep‑shift plan ("adjust timezone")
Gradually move your schedule earlier (or later) instead of all at once (Settings ▸ Sleep Shift).
- Inputs: **bedtime or wake time** and the time to get it to, the **step** (10–60 min), **every N days** (default 1),
  and either the **start day** (default today) or the **day to be there by**, which starts it as many steps before as
  it takes (too soon to make at that step size says so and won't start). Switching between the two keeps the plan. The
  day goes a day at a time with ‹ ›, as the day's own date does, and no earlier than today; clicking it opens a
  calendar.
- Steps land on **nights**: a step day's bedtime moves, and wake time follows the next morning, so every night is as
  long as before and a morning that's gone never moves. Starting today moves tonight's bedtime; the shift is done the
  first day that's all on the target.
- Example: bedtime 01:00, step 30 min/day, to 23:00 → 01:00, 00:30, 00:00, 23:30, 23:00 (done in 4 days).
- The other end shifts with it (keeps sleep duration) or stays fixed (user choice).
- Starting a shift makes the target the schedule in Settings and keeps where you started; each day's schedule is
  that many steps along. Wake time and bedtime each stop at their target, and the shift ends by itself once it's
  done. Stop keeps today's times as the schedule.
- Settings ▸ Schedule always shows and edits **today's** times; Sleep Shift shows where it's heading. With a shift
  set, changing today (slept in, or before a shift that starts next month) carries the shift on from the new times:
  same target, step and pace, next step from tomorrow night, and the same finish day if that's what you set. Today's
  times reaching the target end the shift.
- Life gets in the way, so a running shift can change from tonight on: **Hold Tonight** (slept in, or not ready)
  keeps last night's bedtime and puts each step a night later; **Step Tonight** takes the next step tonight instead;
  **Edit** opens the same inputs as you set them (bedtime or wake time, start or finish day), from where the shift
  has got to. Each restarts the shift from this morning's times, so today's morning and the days before stay as
  they were.
- The grid/counter always use *today's* planned bedtime, so horror mode tracks the plan. Routine templates set at a
  clock time keep it as the day moves; those set after waking or before bed move with it.
- A day's rollover comes from the schedule of the date a moment falls on, so 05:30 is still "tonight" while that
  date's wake time is 08:30.
- Later: **jet lag**: pick a destination timezone + travel date, and the plan pre‑shifts you.

### 3.6a Views (tracks)
The same day can be looked at through different **views**. Each view is its own **track** of logs, so one block can hold
one log per track: 10:30 is *Meeting* in Activity and *Standing* in Body. Switch with the control over the stats,
View ▸ (⌘1/⌘2), or the menu bar panel; each widget picks its own view in its Edit sheet, so an Activity and a Body
widget can sit side by side.

| View | Statuses | Colors | Headline |
|---|---|---|---|
| Activity | activities in groups (§3.3) | hue per group | time per group |
| Body | Lying, Sitting, Standing, Walking, Exercising | cool → warm: the more you move, the warmer | longest unbroken sit |

- Horror mode, the counter and the bedtime line are the same in every view; only block colors and the summary change.
- Body logging sources: manual on Mac (M2); iPhone/Watch fill it automatically from Core Motion activity
  (stationary / walking / running / cycling / automotive) and HealthKit workouts and stand minutes (M8).
  Macs have no HealthKit or motion data.
- Later views to consider: Energy (1–5), Location (from §3.2a), Focus quality.

### 3.7 Stats (later)
- Blocks per category per day/week, logged %, average blocks past bedtime, streaks of on‑time sleep.

### 3.8 Calendar (direction)
Time Block grows toward a calendar of blocks: any day can already be opened and edited (§3.2). Later, to consider:
week and month views, days with logs marked in the date picker, copying a day or a stretch to other days, moving
blocks between days, searching activities and notes across days, and calendar events as pre‑logged blocks (M6).

---

## 4. Data model (TimeBlockKit)

```swift
Category      id, name, track(.activity|.body), group? (activity only; sets the color), color, symbol, keywords
              (built-ins live in code; AppSettings keeps favorites, customCategories, customGroups,
              editedCategories/editedGroups over the built-ins, removedCategories ids, templates, sleepShift, and
              notifiesWindDown, notifiesBedtime and bedtimeNoticeMinutes; a category saves its group by id)
DayLog        day ("2026-10-24", the wake date), wakeMinute, schedule (the day's own; nil in days saved before it
              was kept, which fall back to the settings), logs, isPlanned (templates laid out), sessions (timer
              stretches to the second): one JSON file per day
BlockLog      id, startIndex, length, categoryID, note, source(.manual|.template|.calendar), templateID (what
              pre-logged it)
              (indexes count from DayLog.wakeMinute and move with wake time; track comes from the category;
              logs of a track can overlap, the shortest stretch on top (see 3.2); at most one log per
              block per category; logging replaces every layer, joins runs and splits the ones it covers)
LiveTimer     id, categoryID, countdown (seconds, nil counts up), startedAt; saved as a list beside the settings
              (TimerStore)
TimerSession  categoryID, start, end (Dates); logs every block of the day it touches
Template      id, categoryID, anchor (clock | wake | bed | after), startMinute (clock), offset (minutes after
              waking, before bed or after the activity), afterCategoryID, length (blocks), weekdays (Calendar
              weekdays, 1 = Sunday), isEnabled, notifies
Schedule      wakeMinute, bedMinute, dayRolloverMinute
SleepShift    from (Schedule), startDay (the first step's night), stepMinutes, everyDays, leads (bed | wake),
              isByFinishDay (the target is AppSettings.schedule)
CalendarLink  calendarIdentifier, categoryID, isEnabled
```
Block math (pure functions, fully unit‑tested): `blockIndex(for: Date)`, `awakeBlocks(on:)`, `remaining(at:)` (can be negative), `AppSettings.schedule(on:)` (applies SleepShift), DST‑safe.

### Sync (M10)
Sync takes in Android, so it can't be CloudKit. The model above would sync badly:
- A day is one file: two devices editing it offline would each write over the other's edits.
- A `BlockLog` gets a new id whenever it's split or joined, so edits can't be matched up run by run.
- Block indexes count from wake time, so they move when it changes.
- Settings are one blob: stars, routines and groups need merging item by item.
- Running timers are kept on the device: one started on the phone doesn't show on the Mac.

Plan: a record per block, the last edit to each block winning.
- A day's logs sync as one record per block: (day, track, clock minute), holding its layers (activity, source, note,
  routine) and when and on which device it last changed. Keyed by clock minute, not index, so a new wake time
  doesn't move them. Edits to different blocks merge cleanly; of two to the same block, the later wins. Each device
  builds its `DayLog` runs from the blocks, so Swift and Kotlin only have to agree on the records, not on how edits
  work.
- The day's own schedule and `isPlanned` sync as fields of the day; timer sessions and running timers as records
  with ids, so stopping a timer anywhere stops it everywhere.
- Settings sync field by field, and their lists item by item (each routine, activity edit, group, star and removal),
  with deletions kept as tombstones.
- Undo stays on the device.
- Considered: syncing edits as operations to replay, truest to what was done, but both apps would have to replay
  them exactly alike; whole days with the last write winning, simplest, but it loses edits made offline on two
  devices the same day.

Backend, picked once the Android port is in:

| Option | For | Against |
|---|---|---|
| Firebase Firestore | Offline cache and sync built into its Apple and Android SDKs; a record per block with the last write winning is how it works already | Google account and lock‑in; check how well it supports the Mac |
| Supabase | Postgres, row‑level security, open source, can be self‑hosted | No offline sync built in: each app keeps a queue of changes to push, and pulls what changed since it last looked |
| CloudKit, with its web API from Android | Free with the Apple account | The web API is clumsy from Android, and needs an iCloud sign‑in in a web view |
| A small server of our own | Full control | The most to build and keep running |

Leaning Firestore, for the least work, since merging offline edits is what it does; Supabase if staying off Google
matters more. Either way the Watch gets its days through the iPhone.

---

## 5. Milestones

| # | Milestone | Done when | Status |
|---|---|---|---|
| M0 | **Visual prototype** | SwiftUI preview of the grid in normal + horror states; we agree on the look | ✅ done |
| M1 | **Mac app + read‑only widget** | widget shows live grid & counter, updates every 5 min; schedule set in app | ✅ done (signed with a team, §2) |
| — | **Views: Activity / Body** (§3.6a) | switch views in window, menu bar and per widget | ✅ done |
| M2 | **Logging + activities** | paint blocks in app, log from menu bar, colors in widget; logs per view | 🟡 select‑then‑pick logging from a popup, notes, activity library with search and stars, own activities, saving done; several activities a block, with Normal and Add tools; timers that log live, counting up or down, in place of menu bar "Now" logging; the unlogged nudge left |
| M3 | **Pre‑log templates** | recurring meals/coffee appear as hollow future blocks | ✅ done (Settings ▸ Routine) |
| M4 | **Horror mode** | negative counter + escalation levels in widget and app | 🟡 visuals done in M0, notifications done; "tomorrow's debt" left |
| M5 | **Sleep‑shift plan** | stepped bedtime schedule drives the grid | ✅ done (Settings ▸ Sleep Shift); jet lag later |
| M6 | **Calendar import** | events show as pre‑logged blocks | |
| M7 | **Interactive widget buttons + Mac activity hints** | 1‑tap log from the widget; grey blocks show "Away / Coding / Call" suggestions | |
| M8 | **iPhone + Apple Watch** | watch app, complications, Smart Stack, location and motion data | 🟡 the app and widget run on iPhone and iPad, tried in the iPhone simulator; the watch app and complications build, to be tried on a watch; location and motion left |
| M9 | **Android** (§2) | the Android app logs a day as the iPhone app does, with its widget and notifications; `fixtures/` pass in Swift and Kotlin | 🟡 the Kotlin core done, passing the Swift tests and both apps' fixtures; the app shows today's grid and logs ranges from a palette, saved per day; other days, settings, timers, notifications and the widget left |
| M10 | **Sync** (§4) | Mac, iPhone, iPad, Watch and Android show the same days, settings and timers; edits made offline on two devices merge block by block | |

---

## 6. Decisions
| Topic | Decision |
|---|---|
| Distribution | Personal use first, kept sandbox‑friendly so the App Store is easy later |
| Sleep shift | Wake time shifts with bedtime (sleep length stays the same) |
| Unlogged blocks | Stay grey, with location/activity‑based suggestions for one‑tap logging (§3.2a) |
| Google Calendar | Read through macOS Calendar with EventKit (add Google in System Settings → Internet Accounts) |
| Platforms | Mac first; the same app and widget targets build for iPhone and iPad, the day filling the screen; the Watch in M8, Android in M9, sync in M10 |
| Time inputs | Times and lengths alike as an hour box and a minutes box, as in the timer dialog, each typed into or opened as a list with the ⌄ inside it, like a combo box; ↑↓ step them (an hour, or 5 min). No stepper arrows, which were too small to hit. Typed minutes round to 5 min once you're done. Phones may get their own control in M8 |
| Views | Separate log tracks (Activity, Body), not filters over one track |
| Live logging | Timers fill in every block they touch as they run, stacked over what's there; exact times kept for hover |
| Several activities at once | Layers of overlapping logs, each counted in full, drawn as stacked cards; an Add tool (or ⌘) adds, shown by the pointer, and goes back to Normal after one add |
| Logging controls | Popups rather than a palette under the grid: a + (or edit symbol) beside the selection's label opens the activities, Start Timer beside what's on now starts timers; no pick‑then‑paint brush |
| Animation | The day is drawn again once a minute, and only what moves animates: the current block's pulse in Core Animation, and past bedtime each horror effect on a 15 fps clock of its own. All of it holds still while the window can't be seen or a menu is open. One 15 fps clock around the whole day kept an open window near 40% CPU |
| Storage | One JSON file per day (`DayLog`) rather than SwiftData: small, testable, readable; a file that can't be read is set aside as `<day>.<time>.unreadable` rather than written over; sync keeps a record per block beside it (§4, Sync) |
| Android | Native Kotlin and Compose; TimeBlockKit ported to Kotlin, kept the same by shared JSON fixtures, rather than run through the Swift SDK for Android |
| Sync | Across Apple devices and Android, so not CloudKit; a record per block, the last edit winning; backend picked after the Android port, leaning Firestore |
| Signing | Automatic, with a free Apple ID team; App Group `<team ID>.dev.timeblock` |
