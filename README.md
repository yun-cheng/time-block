# Time Block

A day planner you look at rather than read: your waking day as five‑minute blocks (192 of them from 07:00 to
23:00), so you can *see* time passing, log what each block went to, and get pushed to bed on time. After bedtime the
counter goes negative and the whole screen slowly turns into a horror show. It runs on the Mac (a window, the menu bar
and a desktop widget), on iPhone, iPad and Apple Watch, and on Android phones, tablets and watches, with widgets on
each. Every device keeps its own days for now: they don't sync yet.

![Afternoon: 92 of 192 blocks left, in the small, medium and large widgets and the app](docs/images/afternoon.jpg)
![Three and a half hours past bedtime: −43, stolen from tomorrow](docs/images/nightmare.jpg)
![Winding down in the Body view: sitting, standing, walking, lying](docs/images/body-view.jpg)

## What it looks like

The app is one screen, the day, from top to bottom:

- **The day and the time:** ‹ Wed, Oct 28 › with the clock beside it (18:23). The arrows go to other days and the date
  opens a calendar. In the corner are Undo, Redo and the gear for Settings.
- **The view:** Activity (what you did) or Body (lying, sitting, standing, walking, exercising), each its own log.
- **The counter:** blocks left over the day's usable blocks, `56/192`, big. Beside it, the day in numbers: usable,
  used and logged blocks (blocks over bedtime once you're past it, and your longest sit in the Body view).
- **The grid:** one row per waking hour, 12 blocks to a row, with a gap at the half hour. Logged blocks take their
  group's color (Work blue, Life orange, Health green, Transit teal, Leisure yellow, Drift purple...), what's still to
  come is pale, and the block you're in is ringed. Two things at once, like a commute with a podcast, stack as small
  cards. The last half hour before bed is tinted amber for winding down.
- **Under the grid:** what you're doing now (or Unlogged), Start Timer, the timers going with their time left, and a
  bar of the day's totals by group with the biggest named under it.
- **The mood:** the whole screen follows the clock. It's calm through the day, turns warm when winding down starts,
  and after bedtime goes dark red: the counter glitches, blocks drip, and it tells you to go to sleep.

On the Mac the window is as wide as the day, with Settings in a panel that widens it, a pin to keep a compact day
on top of other windows, and the same compact day in the menu bar. On an iPad Settings sit beside the day; on an
iPhone they're a sheet over it. The widgets come in three sizes: a ring of the day around the counter, the hours
around now, and the whole grid.

## A day on iPhone

<table>
<tr>
<td width="25%"><img src="docs/images/iphone/1-day.jpg" alt="The day, logged up to five o'clock"></td>
<td width="25%"><img src="docs/images/iphone/2-select.jpg" alt="Dragging across 17:00 to 17:45 selects it"></td>
<td width="25%"><img src="docs/images/iphone/3-activities.jpg" alt="The activities, starred ones first"></td>
<td width="25%"><img src="docs/images/iphone/4-resize.jpg" alt="Exercise, its end dragged out to 18:15"></td>
</tr>
<tr>
<td><b>1.</b> The day so far: a morning commute with a podcast stacked on it, work, lunch, a walk.</td>
<td><b>2.</b> Drag across blocks to select them. The label shows the time; tap + to log it.</td>
<td><b>3.</b> Pick an activity. Your starred ones show first; search finds any of ~170.</td>
<td><b>4.</b> Logged as Exercise. Drag either end's handle to make it longer, and Undo shows below.</td>
</tr>
<tr>
<td><img src="docs/images/iphone/5-timer.jpg" alt="The timer dialog: a 30-minute countdown for Reading"></td>
<td><img src="docs/images/iphone/6-timer-running.jpg" alt="The timer running under the grid"></td>
<td><img src="docs/images/iphone/7-settings.jpg" alt="Settings: schedule, notifications, grid"></td>
<td><img src="docs/images/iphone/8-routine.jpg" alt="Editing the Lunch routine"></td>
</tr>
<tr>
<td><b>5.</b> Start Timer: count down or up, set a length in blocks, pick what to time.</td>
<td><b>6.</b> The timer fills in the blocks it runs through, and is listed with its time left.</td>
<td><b>7.</b> Settings: wake up, bedtime, wind down, notifications and the grid's gaps.</td>
<td><b>8.</b> A routine, like Lunch every day at 12:00, is pre‑logged on the days it comes back.</td>
</tr>
</table>

## On every device

<table>
<tr>
<td width="50%"><img src="docs/images/devices/ipad.jpg" alt="An iPad on its side, an hour of exercise selected, with Settings beside the day"></td>
<td width="50%"><img src="docs/images/devices/android-tablet.jpg" alt="An Android tablet, a timer going, with Settings beside the day"></td>
</tr>
<tr>
<td><b>iPad:</b> Settings sit beside the day.</td>
<td><b>Android tablet:</b> the same, and in any window wide enough.</td>
</tr>
</table>

<table>
<tr>
<td width="25%"><img src="docs/images/devices/android-phone.jpg" alt="The day on an Android phone, with a Reading timer going"></td>
<td width="25%"><img src="docs/images/devices/android-widget.jpg" alt="The large widget on an Android home screen"></td>
<td width="25%"><img src="docs/images/devices/apple-watch.jpg" alt="The day on an Apple Watch"></td>
<td width="25%"><img src="docs/images/devices/wear-os.jpg" alt="The day on a round Wear OS watch"></td>
</tr>
<tr>
<td><b>Android phone:</b> laid out as on an iPhone.</td>
<td><b>Android widget:</b> in three sizes, light or dark.</td>
<td><b>Apple Watch:</b> tap blocks to log them; the crown moves the ends.</td>
<td><b>Wear OS:</b> the same, on a round face.</td>
</tr>
</table>

On a watch the first screen is the whole day at a glance. Tapping blocks opens them up close, where the crown sets their
start and end, and timers, totals, other days and Settings are a scroll away.

## How it works

- **1 block = 5 minutes.** Rows are clock hours of 12 blocks; only your waking hours are shown.
- **Read the time off the grid:** in Settings ▸ Grid, wider gaps split each hour row every 10, 15, 20 or 30 minutes
  (30 to start), and can split the rows too: every 3, 6 or 12 hours on the clock, or your waking day in 2 to 6 equal
  parts. Minute numbers can go above the grid as well, every 10 to 30 minutes. The widget follows the same settings.
- **Counter:** blocks left over the day's usable total (`92/192`). It goes negative after bedtime.
- **Sleep shift:** in Settings, move bedtime or wake time to a new time a step a night (bedtime 01:00 to 23:00, 30
  minutes a night). Bedtime moves first and the next morning's wake time follows, so you sleep as long. Set the day it
  starts or the day to be there by, a day at a time with ‹ › as at the top of the day (from today on), or from a
  calendar by clicking the date; each day's grid and counter use that day's times. Slept in? Change today's times
  under Schedule and the shift carries on from them, Hold Tonight puts each step a night later, and Edit changes the
  rest of the shift.
- **Wind down:** in Settings, set how long before bedtime you need to get ready for sleep, in hours and minutes like a
  timer's length (none to 2 hours, 30 minutes to start). Those last blocks are tinted amber, and when they start the
  whole day turns warm.
- **Notifications:** you're told when winding down starts, at bedtime, and again 30 minutes and 2 hours past it, as
  the day turns to dread and then nightmare; turn either off under Notifications in Settings, and set Before bedtime
  to be told that long ahead instead ("Bedtime in 15 minutes"). Routines notify one by one (see Routine), and a
  countdown at zero.
- **Colors tell the story:** log detailed activities (Breakfast, Email, Gym…); each belongs to a group (Work,
  Learn, Health, People, Life, Transit, Leisure, Drift) and takes its color. Grey is unlogged, amber is time to
  wind down, red is taken from sleep.
- **Several at once:** a block can hold more than one activity, such as *Commute* and *Podcast*. They stack as
  cards: what breaks into the rest is in front at the bottom-right (the shortest stretch, such as a trip to the
  toilet in a morning of work), the ones under it peek out at the top-left, and each counts its full time in the
  totals.
- **Views:** switch between Activity and Body (lying, sitting, standing, walking, exercising) above the stats. Each view
  is its own track of logs, so a block can be *Meeting* and *Standing* at once.

See [PLAN.md](PLAN.md) for the full design, decisions and milestones.

## Status

Built: Mac app window, as wide as the day, with settings in a side panel that widens it (the gear in the day's top
corner, or ⌘,), menu bar extra, notifications, and a WidgetKit widget in three sizes. Logs are saved one file per day.
The same day, editing, timers and settings are on each device, laid out for its size:

| Device | What there is | Where it's been tried |
|---|---|---|
| Mac | the window, menu bar and widget | in use |
| iPhone, iPad | the app and widget; settings in a sheet, or beside the day on an iPad | simulators |
| Android phone, tablet | the app and widget; settings in a sheet, or beside the day in a wide window; mouse and keyboard as on a Mac | an emulator, at phone, tablet and window sizes |
| Apple Watch | the app, which comes with the iPhone's, and complications | simulators, 40 and 46 mm; complications not on a watch face |
| Wear OS | the app, a tile and a complication | an emulator, large and round |

A watch does what the phone does, with a few things fitted to it: dates are picked from wheels, colors come from a set
rather than a color picker, and on Wear OS blocks are moved with the crown rather than dragged, and icons and colors
are picked on the phone.
Next up is a nudge for unlogged time; see the milestones in PLAN.md.

### Logging

- **Hover** a block to see its time and what it holds. A logged stretch (or an unlogged gap) is outlined as a whole,
  with a label above it that follows the pointer along: `18:20–19:25 · Social · 1h 5m`.
- **Select, then pick:** click a block to select its whole stretch, double‑click to select just that block, or
  drag to select exactly what you cover. Its label stays put, with a **+** beside it (an edit symbol once
  something in it is logged): click that, or press Return, to open the activities, then click one to log the
  selection, or Clear to empty it. The selection stays, and its activity stays lit, until you click off the
  blocks. The rest of the time the window is just your day.
- **Drag the ends:** select a run of one activity and a round handle shows at each end. Drag one to make it
  longer or shorter: the blocks it takes in are logged as it, and the ones it lets go are cleared.
- **Drag to move:** drag a selection that holds something logged to move it somewhere else, gaps and notes
  included. What it lands on is replaced, and the blocks it leaves are cleared.
- **See the result as you drag:** whether you drag an end, a selection or an activity, the blocks show what
  they'll end up as until you let go.
- **Right-click to clear:** right-click a logged block and pick Clear Blocks to empty its whole stretch, or the
  selection when the block is in it. Delete empties a selection too.
- **Pick one of a stack:** point at a block holding several activities and its cards spread apart; click one to
  select that activity's own stretch. Logging, Clear, Delete, notes, moving and the end handles then change that
  activity alone, leaving whatever else the blocks hold. Pointing at or clicking a block with one activity takes
  in its whole stretch the same way, under anything stacked on part of it. Drag or double‑click to select everything
  the blocks hold.
- **Add one more:** pick **Add** in the two tools at the top of the activities (or hold ⌘), and the pointer gets a
  green plus. Clicking an activity then adds it to what the selected blocks hold, or takes a lit one off and leaves
  the rest. Once it has added, the tool goes back to **Normal**, which replaces.
- **Undo and redo:** ⌘Z takes back the last change to your blocks, whatever made it, and ⇧⌘Z puts it back, as do the
  arrows beside Settings. After each change, Undo also shows at the bottom of the window for a few seconds (Redo after
  an undo), and stays while you point at it.
- **Find any activity:** the activities shown are your starred ones, by group. Type in the search field above them
  to find any of the ~170 built in, whatever group is shown (`meal` finds Breakfast, Lunch, Dinner…); Return picks
  the top match. Click a group in the list beside them to see all of its activities; Starred goes back. Right‑click a
  chip to star or unstar it.
- **Notes:** with logged blocks selected, type a note under the activities (`Dinner with Ana`). It shows when you
  hover them, and a noted stretch is selected and outlined on its own.
- **Any day, like a calendar:** every day is kept. At the top of the day, as in Calendar, ‹ › go back and forth a day
  (⌘[ ⌘]) and Today (⌘T) comes back; click the date between them to pick one from a calendar. Every day can be edited
  like today: fill in one you forgot to log, or pre‑log one ahead, with your routine already on it. Past days keep the
  wake and bedtime they had, and show how much of them was logged where today's counter is.
- **Timers:** log as you go. In the window, Start Timer, beside what's on now under the grid, opens a timer dialog. At
  the top, pick Count Down or Count Up. A countdown has a length, 30 minutes to start: type its hours and minutes (↑↓
  step them) or pick them from the ⌄ lists, click or drag across blocks like the day's (a row of five‑minute blocks an
  hour, up to 3 hours; More Hours makes an hour one big block, up to 24, over a row of the minutes past them), or pick a
  starred length (30 min and 1 h to start). Star keeps a length you set to pick in a click, and Set as Default makes it
  what countdowns start at; right‑click a starred one to unstar it. Counting up, there's no length to set. Under them,
  Choose Activity, beside Activity, opens the activities to pick the one to time; then Start. The menu bar panel shows
  the compact day of Keep on Top, with the same Start Timer and dialog. The timers going are listed under the grid. A
  timer's blocks fill in as it runs, every block it touches, alongside whatever they hold, so several can run at once
  (one per activity). Stop it to keep what it ran, or delete it (after you confirm) to drop it unlogged. A countdown
  notifies you at zero and keeps counting past it (`−2:13`) until you stop it. Hover the blocks a timer ran in to see
  exactly when (`⏱ 10:03–10:31`). Timers keep going when the app quits, and the widget fills in their blocks too.
- **Routine:** in Settings, add what comes back on given days (Lunch 12:00–12:30, weekdays); its activity opens the
  activities, as a timer's Choose Activity does. It starts at a time, or a while after waking or before bed (Breakfast
  30m after waking), so it moves with the day's wake time and bedtime. Or it starts a while after an activity, each
  time that activity happens (a Shower 15m after each Exercise), whether you logged it or a routine pre‑logged it, and
  it moves when you log, move or clear that activity. Each of those days it's pre‑logged in whatever blocks are free:
  hollow until the time comes, then logged, unless you log over it. Change or pause one, and only the blocks still to
  come move. Turn on Notify, and a bell beside it says it notifies you each time it starts, where it's still
  pre‑logged.
- **Settings:** browse the whole library by group, one open at a time, to star more. Edit any activity (name,
  group, and an icon from a searchable picker: `meal` finds the fork and knife) or group (name, color), built-in
  ones too (Reset puts them back, and a name left empty goes back by itself), and add your own groups and
  activities. New ones start unstarred. Remove any activity you don't use: blocks already logged keep it, and
  Removed, at the end of the library, puts it back (still starred, if it was).
- **Times and lengths** (wake up, bedtime, wind down, a shift's target, a routine's start and length): the hours and
  the minutes are each a box, like a timer's length, that you type into or open a list from with the ⌄ at its end.
  Step one with ↑↓ (an hour on the hours, 5 minutes on the minutes). Minutes typed between blocks round to the nearest
  5 once you're done with them.
- **Keep on top:** click the pin in the window's title bar (or Window ▸ Keep on Top, ⌥⌘P) to float a compact day over
  your other windows, on every Space: the counter, the blocks at a smaller size and the timers, and you can still log
  in it and start a timer (the stopwatch at the end of the counter's line), its dialog drawn smaller to fit. Click the
  pin again to bring the whole day back.
- **Done typing:** click anywhere outside a field (a time, a search, a note) to finish typing in it.

## Layout

```
TimeBlockPackage/          Swift package, shared by everything
  TimeBlockKit/            model and block math (pure Foundation, unit-tested)
  TimeBlockUI/             SwiftUI views: grid, ring, counter, mood themes, widget content
  TimeBlockPrototype/      design playground with a time slider; also renders PNGs
TimeBlock.xcodeproj        app + widget extension for Mac, iPhone and iPad, depends on the package
TimeBlockApp/              app target sources
TimeBlockShared/           the model behind the app and the watch app: days, edits, undo, timers, alarms
TimeBlockWidget/           widget extension sources
TimeBlockWatch/            watch app sources, built with the TimeBlockWatch scheme
TimeBlockWatchWidget/      its complications
TimeBlockWidgetShared/     the timeline behind the widget and the complications
Config/                    entitlements, widget Info.plist
android/                   Gradle project for the Android apps
  core/                    TimeBlockKit in Kotlin, with the same tests
  shared/                  the model, what's saved, alarms, colors and grid layout, for all of them
  app/                     phone and tablet app in Compose, and the widget
  wear/                    Wear OS app, its tile and complication
fixtures/                  the JSON both cores read: swift/ as the Apple apps write it, kotlin/ as Android does
```

## Build and run

Requires Xcode 26 and macOS 14 or later. For iPhone and iPad, iOS 17 or later, with the iOS platform installed in
Xcode ▸ Settings ▸ Components; pick an iPhone or iPad as the run destination in Xcode.

Run the tests:

```bash
swift test --package-path TimeBlockPackage
```

Build and launch the Mac app (or open `TimeBlock.xcodeproj` and press Run):

```bash
xcodebuild -project TimeBlock.xcodeproj -scheme TimeBlock -derivedDataPath .build/xcode -allowProvisioningUpdates build && open .build/xcode/Build/Products/Debug/TimeBlock.app
```

Then add the widget: right‑click the desktop ▸ Edit Widgets ▸ search "Time Block". Edit a placed widget to
choose its view.

Open the design playground, or render every scenario to `renders/`:

```bash
swift run --package-path TimeBlockPackage TimeBlockPrototype
```

```bash
swift run --package-path TimeBlockPackage TimeBlockPrototype --render renders
```

### iPhone and iPad

Install the iOS simulator runtime once (about 8.5 GB), then boot an iPhone, build for it, install and launch:

```bash
xcodebuild -downloadPlatform iOS
```

```bash
xcrun simctl boot "iPhone 17 Pro"; open -a Simulator
```

```bash
xcodebuild -project TimeBlock.xcodeproj -scheme TimeBlock -derivedDataPath .build/xcode -destination 'platform=iOS Simulator,name=iPhone 17 Pro' build && xcrun simctl install booted .build/xcode/Build/Products/Debug-iphonesimulator/TimeBlock.app && xcrun simctl launch booted dev.timeblock.TimeBlock
```

In the simulator, iOS 26's switches can miss a quick click and feel slow to flip; hold the click a moment. They're
fine on a device.

In the settings, a row can hold more than one control, as an editor does. An iOS form gives a row's taps to its
buttons and pickers whatever was tapped, so the form makes its buttons borderless, which take only their own taps, and
a picker sharing a row is a `RowPicker`, a menu on iOS. Keep to both when adding to a row.

### Apple Watch

The watch app comes with the iPhone's, and installs on its paired watch. To run it by itself, pick the `TimeBlockWatch`
scheme and a watch in Xcode; a simulated one needs watchOS from Xcode ▸ Settings ▸ Components. Building needs neither:

```bash
xcodebuild -project TimeBlock.xcodeproj -scheme TimeBlockWatch -derivedDataPath .build/xcode -destination 'generic/platform=watchOS Simulator' build
```

### Android

Needs a JDK 17 or later; Android Studio's own will do. Run the Kotlin core's tests:

```bash
cd android && JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :core:test
```

Build the app and run it on an emulator or a phone with USB debugging on. Write the SDK's place in
`android/local.properties` first (`sdk.dir=/Users/<you>/Library/Android/sdk`), unless `ANDROID_HOME` is set:

```bash
cd android && JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:installDebug
```

Or open `android/` in Android Studio and run `app`, or `wear` on a watch or a Wear OS emulator. Days, settings and timers are saved in the
app's own storage, under `files/TimeBlock`, as the JSON the Apple apps write.

Both cores' tests read `fixtures/`. After changing what's saved, write each core's fixtures again and check the other
still reads them: `WRITE_FIXTURES=1 swift test --package-path TimeBlockPackage`, and `./gradlew :core:test
-PwriteFixtures` in `android/`.

## Signing

The app and its widget share settings and logs through the App Group `<team ID>.dev.timeblock`, which needs an Apple
Developer team; a free Apple ID works. Both targets sign automatically with team `PS6X9X4H2H`: to build with yours,
add your Apple ID in Xcode ▸ Settings ▸ Accounts and pick its team for both targets under Signing & Capabilities. The
group's name follows the team, so nothing else changes. A build with no team still runs, but its widget shows the
default 07:00–23:00 schedule and no logs. On iPhone and iPad the group is `group.dev.timeblock`, the way iOS names
groups.

macOS runs the widget from one copy of the app, not always the newest: if it shows stale data, delete old builds
(such as Xcode's DerivedData) and reopen the app. It also keeps the widget running after a rebuild, so a new setting
the widget should follow can be missing from it: stop the old one, and macOS starts the new build's in its place.

```bash
pkill -f TimeBlockWidgetExtension
```
