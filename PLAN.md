# Windows Phone style launcher for Android: implementation plan

Status: phase 1 done, plus most of phases 2, 3 and 5 and part of 6, all tested on the Android 16 emulator only. Not yet tried on a real phone. Researched 23 December 2026.

**Decisions made by you:** test phone runs **Android 16**; release goes to the **Play Store**; quality bar is **production grade** for v1.

What that changes:

- **Look (changed 23 December):** our own. Black background, every block one flat dark colour, two-tone icons drawn for this app, one accent. Switches bring back filled or square blocks. This replaces the Fluent icons and the boxed letters in section 4.
- **App list:** letters run down the right side. Sliding along them swells the letters, brings that letter's apps to the finger and fades the rest.
- **Tally:** the stats app, with a full-width preview of the day on Start.
- **Battery rules for the UI:** nothing may move on Start unless it was touched in the last 40 seconds; live tiles turn every 7 to 13 seconds until then, and not at all in battery saver; no endless animations; animations ask for 60 frames a second, not 120. Measured on the emulator, resting Start: 932 frames a minute before, 0 after. Light given off by the screen image: 17.4% before, 2.6% after. Real battery use still has to be measured on a phone.
- **OG navigation bar:** optional Back, Start and Search bar that slides up from below on Start and the app list. It cannot replace Android's bar inside other apps: that needs an accessibility service, which section 6 rules out for the Play build.
- Play release work is part of v1 (new phase 10b), not a later option.
- Lock mode stays "launcher plus monitor". Accessibility and device owner are out of the Play build.
- Android 16 (API 36) is the main test target, so the newer `UsageEventsQuery` path is the primary one. Older versions are still tested on emulators.
- Crash and freeze reports come from Play Console's Android vitals, so the app still needs no `INTERNET` permission [check].
- From phase 1, every change must pass automated tests and lint before it is merged. Release builds use R8 shrinking.

How claims are marked:

- **[MS]** read directly from the source of Microsoft's archived Windows Phone Toolkit
- **[docs]** read in official Android or Microsoft documentation while writing this plan
- **[2nd]** from press, a vendor help page or a third-party site, not an official source
- **[derived]** calculated from a sourced number
- **[est]** my estimate, to be tuned against video of a real phone
- **[check]** believed true but not verified; test it before relying on it

---

## 1. Summary

We are building an Android home screen app (a "launcher") that looks, moves and behaves like Windows Phone 8.1 / Windows 10 Mobile. It also records phone usage in its own on-device database, warns about overuse, offers a timed lock mode with only a few apps, and makes shareable stats cards.

Three things to know up front:

1. **Most of the Windows Phone experience can be recreated.** The parts that cannot are outside a launcher's reach: the system lock screen, the notification shade, the recents screen and the system's own app-switch animations (section 5).
2. **No normal Android app can make an unbreakable lock.** Lock mode v1 will be a strong nudge that you can defeat on purpose. A much stricter "device owner" mode is possible later on a phone you control (section 6).
3. **Usage history starts when we start recording.** Android keeps detailed events for only "a few days" [docs], so the recorder is built early, before the charts.

### v1 and later

| v1 (phases 0 to 10) | Later (phase 11) |
|---|---|
| Start screen: small, medium and wide tiles, edit mode, folders | Strict lock mode using device owner |
| App list with letter jump list and search | Android widgets inside tiles |
| Tilt, turnstile, flip, peek and cycle animations | Own action center page |
| Accent colours, dark/light, picture through tiles | People, weather and calendar tiles |
| Live tiles from notifications, clock, photos, usage | Work profile and private space |
| Usage database, dashboard and history | Per-app data usage |
| Limits, 80% and 100% alerts, snooze, schedules | Tablet and foldable layouts |
| Timed lock mode with allowed apps and emergency exit | |
| Play Store release | |
| Share cards, backup and export | Cloud sync (only if you ever want it) |

The first version worth using daily arrives at the end of **phase 2**.

### Similar projects exist

Open-source launchers in this style include [MetroWinLauncher](https://github.com/developerkenshi-coder/MetroWinLauncher) (GPL-3.0), [danielphingston/metro-launcher](https://github.com/danielphingston/metro-launcher) (MIT, Kotlin and Compose), [Vanta](https://github.com/ftwsourav/vanta-launcher) and [qinleilxl/metro-launcher](https://github.com/qinleilxl/metro-launcher). I read only the start of their READMEs, not their code. Install one or two to see what is achievable. Do not copy GPL code unless this project will also be GPL. The combination planned here, deep usage history plus lock mode plus share cards, is what would make yours different.

---

## 2. Tech stack

| Area | Choice | Version seen | Why |
|---|---|---|---|
| Language | Kotlin | 2.4.21 (Hilt 2.61 cannot read 2.5 yet) | The standard language for Android |
| UI | Jetpack Compose, **foundation only** | BOM 2026.12.00 | Custom drawing and motion are easy. Skip Material components, since their look fights Metro |
| Navigation | Pager for Start and app list, Navigation 3 for settings and stats | 1.2.2 | Start and app list are one swipeable surface, not separate pages |
| Database | **Room 3** with the bundled SQLite driver | 3.0.3 | Stable, Kotlin and coroutine based. Better than starting on Room 2 and migrating |
| Settings | DataStore (Preferences) | 1.3.0 | Small key-value settings such as accent and theme |
| Dependency injection | Hilt | Dagger 2.61, androidx.hilt 1.4.0 | Connects services, workers and screens without hand wiring |
| Background jobs | WorkManager | 2.12.0 | Periodic import and nightly rollups. Its 15-minute minimum is too slow for blocking |
| Live monitoring | Foreground service, type `specialUse` | platform | The only sensible way to watch the current app every second |
| Async | Coroutines and Flow | 1.11.0 | Database changes flow to the screen automatically |
| Serialisation | kotlinx.serialization | 1.13.0 | Backup files |
| Code generation | KSP | 2.3.16 | Needed by Room 3 and Hilt |
| Charts | Compose Canvas, drawn by us | none | Flat bars suit the style. No chart library needed |
| Unit tests | JUnit, Turbine, Robolectric | Turbine 1.2.1, Robolectric 4.18.1 | Logic, Flows and Android classes without a phone |
| Speed tests | Macrobenchmark, Baseline Profiles | 1.5.0 | Measures dropped frames and start time |
| Build | Android Gradle Plugin, Gradle, JDK 17 | AGP 9.5.3, Gradle 9.6.0+ | AGP 9.5 needs JDK 17 and supports up to API 37 [docs] |
| IDE | Android Studio | Rabbit 3, 2026.2.3 Patch 1 | Includes the emulator, profiler and layout tools |

Versions come from the Android docs, Maven Central and GitHub. **This set now builds, passes its tests and runs on Android 16.** Kotlin 2.5.0 failed because Hilt 2.61 cannot read its metadata, so we use 2.4.21 until Hilt catches up.

**Changes from the usual defaults:** Room 3 instead of Room 2, no Material components, and a foreground service in addition to WorkManager. Hilt is optional on a project this size, but keeping it avoids a messy change once services and workers arrive. Most online tutorials still show Room 2 (`androidx.room`); ours uses `androidx.room3`.

**Android versions**

- `minSdk 29` (Android 10). The activity, startup and shutdown usage events we need were added in API 29 [docs].
- `compileSdk 37.1` (needed by Compose 1.13.1), `targetSdk 36`. Google Play has required 36 for new apps since 31 August 2026 [docs]. Move to 37 after v1.

**No `INTERNET` permission.** The app then cannot open its own network connections, which is a simple privacy guarantee. Stats leave the phone only when you share or export.

---

## 3. Architecture

### Modules

Start with four modules. More would slow a beginner down.

```
:app            Activities, services, receivers, Hilt setup, screens
  ui/start      tile grid, edit mode, folders
  ui/applist    list, jump list, search
  ui/stats      dashboard, app detail, share cards
  ui/limits     budgets, schedules
  ui/lock       lock setup, lock screen, block screen
  ui/settings   theme, permissions, backup
:core:design    colours, type, motion values, tilt, turnstile, tile visuals
:core:data      Room, DataStore, repositories, usage reader, notification listener
:core:domain    plain Kotlin rules with no Android code
:benchmark      speed tests (added in phase 4)
```

`:core:domain` holds everything that is easy to get wrong: tile placement, turning events into sessions, limit decisions and lock timer maths. Being plain Kotlin, it can be tested in seconds without a phone.

### Data flow

```
Android usage events --> UsageReader --> usage_event --> SessionBuilder
                                                              |
                                                       usage_session
                                                              |
                                                   hourly and daily rollups
                                                              |
Screens <-- ViewModel <-- Flow <-- Repository <---------------+

Current app  --> MonitorService --> LimitEngine / LockEngine --> alert or block screen
Notifications --> ListenerService --> in-memory tile content + stored counts
```

Rules:

- Screens never call Android system services directly. They read from repositories.
- `UsageReader` is an interface. Google has deprecated the older `queryEvents(begin, end)` call and warns that future versions may drop it. The newer `queryEvents(UsageEventsQuery)` exists from API 35 [docs]. Use the new one on 35+ and the old one below, both behind the interface.
- Android 17's minor release 37.2 adds `queryAppUsageDuration`, but its permission is granted only to certain roles [docs]. Do not plan on it.

### Room schema

Times are UTC milliseconds. Rows shown per day also store `localDate` and `zoneId`, so travel does not scramble history.

**Launcher**

| Table | Key columns | Kept |
|---|---|---|
| `app` | `appId` PK, `packageName`, `activityName`, `userSerial`, `label`, `sortLetter`, `categoryId`, `isHidden`, `installedAt`, `removedAt` | Forever; uninstalled apps are marked, not deleted |
| `category` | `categoryId` PK, `name`, `isUserDefined` | Forever |
| `tile` | `tileId` PK, `type` (app, folder, clock, photo, usage), `appId?`, `folderId?`, `size`, `col`, `row`, `accentOverride?`, `liveEnabled` | Until unpinned |
| `tile_folder` | `folderId` PK, `name` | Until removed |

**Usage**

| Table | Key columns | Kept |
|---|---|---|
| `usage_event` | `eventId` PK, `timestamp`, `type`, `packageName`, `className`; unique on the last four | 30 days |
| `usage_session` | `sessionId` PK, `packageName`, `startAt`, `endAt`, `durationMs`, `localDate`, `endReason` | 13 months |
| `device_session` | `sessionId` PK, `screenOnAt`, `screenOffAt`, `unlockedAt?`, `localDate` | 13 months |
| `usage_hourly` | PK (`localDate`, `hour`, `packageName`), `foregroundMs`, `launches` | 13 months |
| `usage_daily` | PK (`localDate`, `packageName`), `foregroundMs`, `launches`, `longestSessionMs`, `notifications`, `firstUseAt`, `lastUseAt` | Forever |
| `device_daily` | PK `localDate`, `appTimeMs`, `screenOnMs`, `unlocks`, `screenWakes`, `longestSessionMs`, `coverage` (full, partial, none) | Forever |
| `notification_hourly` | PK (`localDate`, `hour`, `packageName`), `count` | 13 months |
| `ingest_state` | `source` PK, `lastEventAt`, `lastRunAt`, `lastError?` | One row per source |

**Limits and lock**

| Table | Key columns | Kept |
|---|---|---|
| `limit_rule` | `ruleId` PK, `scope` (app, category, total), `targetId?`, `minutes`, `daysMask`, `startMinute?`, `endMinute?`, `warnPercent`, `action` (notify, block), `enabled` | Until deleted |
| `limit_event` | `eventId` PK, `ruleId`, `localDate`, `kind` (warned, reached, snoozed, blocked), `at`, `extraMinutes?` | Forever |
| `lock_profile` | `profileId` PK, `name`, `defaultMinutes`, `exitPolicy` | Until deleted |
| `lock_profile_app` | PK (`profileId`, `packageName`) | With profile |
| `lock_session` | `sessionId` PK, `profileId`, `startedAtWall`, `startedElapsed`, `bootCount`, `durationMs`, `checkpointRemainingMs`, `checkpointWall`, `endedAt?`, `result` (completed, exited, emergency) | Forever |
| `lock_event` | `eventId` PK, `sessionId`, `kind` (blocked, exitRequested, monitoringGap), `packageName?`, `at` | Forever |

Notification text and photos are **never** written to the database. Only counts are stored.

### Recording rules

1. Import new events when the launcher opens, on a 15-minute WorkManager job, before showing stats and after boot. The live monitor also saves what it sees.
2. Each import overlaps the previous one by a few minutes. The unique index drops duplicates, so running it twice is harmless.
3. An app session starts on `ACTIVITY_RESUMED`. It ends when the app has no resumed activity, the screen turns off or the phone shuts down. Moving between two screens of one app does not count as a new launch. Treat gaps under one second as continuous [est].
4. After a crash or reboot, discard sessions with no known end. Android's docs give this same rule for the period between `DEVICE_SHUTDOWN` and `DEVICE_STARTUP`.
5. Sessions crossing an hour or midnight are split for rollups.
6. Rollups are recalculated from sessions, never added to, so they can always be rebuilt.
7. If permission was off or data is missing, mark the day `partial`. Never show missing data as zero use.

"App time" means time in apps other than this launcher. "Screen-on time" is everything. Label them separately. Neither will exactly match Google's Digital Wellbeing, which uses its own rules.

---

## 4. Windows Phone fidelity spec

### 4.1 Units

Windows Phone 8 laid out screens on a canvas 480 units wide. Use one helper everywhere:

`wp(x) = x × screenWidthDp / 480`

On a 411 dp wide phone, 1 unit is about 0.86 dp.

### 4.2 Tile grid

Microsoft's WXGA tile images were 159×159 (small), 336×336 (medium) and 691×336 (wide) pixels [docs]. WXGA is 768 pixels wide, so dividing by 1.6 gives a set of numbers that fits 480 exactly:

| Item | Units [derived] | Share of width |
|---|---|---|
| Side margin | 24 | 5% |
| Gap | 12 | 2.5% |
| Small | 99 × 99 | 20.6% |
| Medium | 210 × 210 | 43.75% |
| Wide | 432 × 210 | 90% |

- Check: 24 + 210 + 12 + 210 + 24 = 480.
- Default layout is 4 small columns. Medium covers 2×2 and wide covers 4×2.
- "Show more tiles" uses 6 small columns: margin 13, gap 12, small 65.7. Measured from a real 768 x 1280 screenshot of Windows Phone 8.1, and the default in our app.
- Corners are square. No shadows, no outlines.

**Placement rules** (pure Kotlin, fully tested):

1. Each tile has a column, row and size.
2. Dropping or enlarging a tile pushes overlapping tiles down.
3. Completely empty rows close up. Partial gaps may stay.
4. Tiles never overlap or leave the grid.
5. Changing column count produces a new valid layout in the same reading order.

### 4.3 Tile contents

| Size | Contents |
|---|---|
| Small | Centred icon, optional count, no name |
| Medium | Centred icon, name bottom left, count to the right; can flip or peek |
| Wide | Same, plus room for up to three lines of notification text |

Icons: use the app's own **monochrome icon layer** when it has one (Android 13+), drawn white on the accent colour. Otherwise show its normal icon on the tile. Let the user pick per tile.

### 4.4 Motion values

Microsoft's toolkit gives real numbers. It was made for apps, not taken from the phone's own shell, so treat these as an excellent starting point and still compare with video.

Its main curve is exponential with exponent 6:

- ease in: `f(t) = (e^(6t) − 1) / (e^6 − 1)`
- ease out: `g(t) = 1 − f(1 − t)`

| Motion | Values | Source |
|---|---|---|
| Turnstile, new page in | rotate Y −80° to 0°, 350 ms, ease out | [MS] |
| Turnstile, old page out | 0° to 50°, 250 ms, ease in, hidden at the end | [MS] |
| Turnstile, back to previous page | 50° to 0°, 350 ms, ease out | [MS] |
| Turnstile, leaving by back | 0° to −80°, 250 ms, ease in | [MS] |
| Feathered turnstile (items one after another) | same angles; stagger 40 ms for −80° moves, 50 ms for 50° moves; hinge slightly left of the page (−0.2 of its width) | [MS] |
| Swivel (dialogs) | in: rotate X −45° to 0°, 350 ms; out: 0° to 90°, 250 ms, exponent 15 | [MS] |
| Slide up and fade | 200 units, in 350 ms, out 250 ms | [MS] |
| Press tilt | up to 0.3 rad (about 17°) towards the finger, sinks up to 25 units | [MS] |
| Tilt release | wait 200 ms, return over 100 ms | [MS] |
| Live tile flip | rotate X 180°, 850 ms, cubic ease out, faces swap at 185 ms | [MS] |
| Live tile peek | slide vertically 850 ms, cubic ease out; can pause at about 46% | [MS] |
| Live tile timing | one tile at a time, next after a random 0.1 to 3 s; a tile that just moved rests for a few turns | [MS] |
| Cycle tile (photos) | up to 9 images [docs]; slow pan, change about every 6 s | [est] |
| Swipe Start to app list | follows the finger 1:1, settles in about 300 ms, ease out 6 | [est] |
| Long press for edit mode | 500 ms; other tiles shrink to 0.92 and dim to 60% | [est] |
| Tiles moving aside | 250 ms, ease out 6 | [est] |
| Folder open and close | 300 ms, tiles below slide down | [est] |
| Jump list open and close | 250 ms, letters turn over with a slight stagger | [est] |
| Overscroll | content squashes to about 0.96 and springs back over 300 ms | [est] |

Implementation notes:

- Use `graphicsLayer` for rotation, scale and movement so Compose does not re-layout every frame.
- Set `cameraDistance` explicitly. Default perspective looks wrong on large turns.
- For feathering, all tiles share one hinge near the left screen edge, not their own centres.
- Cap total stagger with many tiles so opening an app never feels slow. Start with a 250 ms cap [est].
- Do not tilt while the list is moving.
- Follow Android's "remove animations" setting: replace turns with a short fade.
- Keep every number in one `MotionSpec` file, with a debug slider screen for tuning.

The toolkit is under the Microsoft Public License. Write our own code using these timings. If any of its code is copied, include its licence.

### 4.5 Screens and behaviour

**Start:** scrolls vertically, arrow at the bottom leads to the app list. Pressing Home returns to Start and scrolls to the top. Back does nothing on Start and returns from the app list.

**Edit mode:** long-press a tile. The selected tile shows unpin (top right) and resize (bottom right). Resize cycles small, medium, wide. Drag to move, hold near an edge to scroll. Tap empty space, Back or Home to finish.

**Folders:** drop one tile on another to make a folder. It shows mini tiles, opens in place under its row and pushes lower tiles down. A folder with one tile left becomes a normal tile.

**App list** (measured from a Lumia on 8.1, in units: icon 52, gap 12, icon left 86, name 32, search button 42): alphabetical, small accent squares with icons, light large text, letter headers in accent outline. Tapping a header opens the full-screen letter grid; letters with no apps are dimmed. `#` holds digits, and other scripts get their own group. Long-press gives pin, uninstall, app info, set limit. New apps are marked "new". A search box sits at the top.

**Background picture:** one image seen *through* transparent tiles, with solid black or white between them. All tiles draw slices of the same shared bitmap, moving slightly slower than the tiles for depth. Provide a tile opacity slider and check that text remains readable.

**Themes:** dark is a black background with white text, light is the reverse. Accents:

| | | | |
|---|---|---|---|
| Lime `#A4C400` | Green `#60A917` | Emerald `#008A00` | Teal `#00ABA9` |
| Cyan `#1BA1E2` | Cobalt `#0050EF` | Indigo `#6A00FF` | Violet `#AA00FF` |
| Pink `#F472D0` | Magenta `#D80073` | Crimson `#A20025` | Red `#E51400` |
| Orange `#FA6800` | Amber `#F0A30A` | Yellow `#E3C800` | Brown `#825A2C` |
| Olive `#6D8764` | Steel `#647687` | Mauve `#76608A` | Taupe `#87794E` |

These hex values are from a third-party list [2nd]; Microsoft's page shows them only as an image.

**Type:** sizes in units from Microsoft's theme resources [docs]: small 18.7, normal 20, medium 22.7, medium-large 25.3, large 32, extra large 42.7, page title 72, huge 186.7. Use light and semilight weights and lowercase page titles. Text must still respect Android's font size setting.

**Lock screen:** Android does not let an app replace it. v1 can offer to set the lock wallpaper. A look-alike "glance" page inside the launcher can come later. It must never pretend to be security.

**Action center:** the real notification shade stays. Later, swiping down on Start could open our own page of notifications with shortcuts to settings.

### 4.6 Assets

| Do not ship | Use instead |
|---|---|
| Segoe WP / Segoe UI fonts | **Selawik**, Microsoft's open font under the SIL Open Font License, described as metrically compatible with Segoe UI. Noto Sans for scripts it lacks |
| Segoe MDL2 icons, Windows icons | Our own simple glyphs, or Fluent UI System Icons / Material Symbols [check licences when adding] |
| Windows logo, Microsoft wallpapers and sounds | Our own mark, and the user's photos |
| "Windows" or "Microsoft" in the app name | An original name. "Metro" may also carry trademark risk, so treat it as a working title |

---

## 5. Platform limits and our approach

| Topic | What Android allows | Our approach |
|---|---|---|
| Becoming the home app | User must choose it, through `RoleManager.ROLE_HOME` | Ask after showing a preview, and explain how to switch back |
| Usage access | `PACKAGE_USAGE_STATS` is granted only in Settings [docs] | Explanation page, open Settings, check again on return. The launcher works without it |
| Locked phone after reboot | Usage queries return null until the first unlock [docs] | Wait and retry after unlock |
| Notification access | Granted in Settings. Android hides some sensitive content, such as one-time codes, from most listeners [docs]. The default launcher may be exempt [2nd] | Optional. Handle hidden text gracefully. Never store text |
| Seeing installed apps | `LauncherApps` is made for launchers. `<queries>` covers launchable apps. `QUERY_ALL_PACKAGES` is restricted on Play | Use `LauncherApps` plus `<queries>` for the launcher category. Do not request `QUERY_ALL_PACKAGES` |
| Drawing over apps | `SYSTEM_ALERT_WINDOW`, granted in Settings [docs]. Protected screens can hide such overlays [2nd] | Request only when blocking is turned on. If the overlay fails, go to Home |
| Opening screens from the background | Blocked since Android 10. The overlay permission is a listed exception [docs] | Use that for the block screen, with a notification as backup |
| Exact alarms | `SCHEDULE_EXACT_ALARM` is off by default. `USE_EXACT_ALARM` is limited on Play to alarm, timer and calendar apps [docs] | The running service handles timing. An inexact alarm is a backup. Do not request exact alarms in v1 |
| Foreground service | Needs a type and a visible notification. `specialUse` is reviewed on Play, and is not on the list of types blocked at boot [docs] | One `specialUse` service, running only if limits or lock mode are on |
| Battery killers | Xiaomi, OnePlus, Samsung and others may stop services [2nd] | Battery exemption prompt, brand-specific help, gap detection with an honest "monitoring was interrupted" note |
| Sideloaded APKs | Android 15 can block usage access, overlay and notification access for sideloaded apps until "Allow restricted settings" is turned on [2nd] | Install through Android Studio. Test this in phase 0 and document it |
| System lock screen | Cannot be replaced | Wallpaper only |
| Recents and gesture animations | Controlled by the phone's built-in launcher. Third-party launchers can see glitches, varying by brand [2nd] | Animate only our own screens. Test gesture and 3-button navigation |
| Opening-app animation | We can animate our tiles away, but not the other app's window | Tiles turnstile out, then launch. Offer a "fast launch" setting |
| Android 17 memory limits | Apps can be stopped for using too much memory [docs] | Decode one background image at screen size and cap the icon cache |

### Installing your own app

Android is introducing developer verification. It applies to participating stores in four countries since 30 September 2026 and expands globally in 2027. Installing over USB with adb, which Android Studio does, stays free of verification. A free limited account allows sharing with up to 50 devices without ID [docs]. For personal use, nothing needs doing now.

### Where the Play Store changes a decision

- Accessibility-based blocking: allowed only with clear disclosure and review.
- Foreground service type: needs a written justification.
- Usage data: needs a privacy policy and data safety answers.
- Strict lock mode: must be a separate non-Play build.
- I found no Play policy text that addresses third-party app blockers directly, so approval is not guaranteed.

---

## 6. Lock mode

### 6.1 Options

| Method | Strength | Ways around it | Setup | Play Store |
|---|---|---|---|---|
| **A. Launcher only:** hide other apps | Weak | Recents, notifications, links, share menus | None | Fine |
| **B. Monitor and cover:** check the current app about once a second and show a block screen | Medium | Turn off a permission, force stop, uninstall, switch launcher, brief glimpse before the cover | Usage access, overlay, battery exemption | Possible, reviewed |
| **C. Accessibility service:** told immediately when a window changes | Medium to strong | Turn the service off, uninstall | One serious permission with a scary warning | Risky. Launchers do not count as accessibility tools. The API may not be used to stop users disabling or uninstalling apps [docs]. Android 17's Advanced Protection also blocks such apps [2nd] |
| **D. Device owner:** the system itself suspends apps | Strong | Factory reset, or the exit we build | Computer command, normally on a phone with no accounts added [check] | Not realistic for a consumer app |

Device owner mode offers two tools. *Lock task mode* is kiosk style: it hides notifications and Home by default. *Suspending packages* fits better: suspended apps cannot open, their notifications are hidden and they leave recents. Android refuses to suspend the default dialer and active launcher [docs].

### 6.2 Recommendation: A + B for v1

The launcher shows only allowed apps, and the monitor covers anything else that opens. It uses permissions we mostly need already, works on a normal phone, avoids the accessibility risks and can be removed easily if there is a bug. Offer **D** later as "strict mode" for a phone you fully control. Do not build C.

State this in the app: *"Lock mode helps you stick to your decision. It can be bypassed from Settings."*

### 6.3 Always available

These are never blocked, whatever the user selects:

- Phone app, incoming and ongoing calls, emergency calling
- The system lock screen, system UI, keyboard, permission dialogs
- Clock and alarms
- Settings. Blocking it could trap someone or stop them fixing a problem
- This launcher

Find the phone app with `TelecomManager`, not a fixed name. While a call is ringing or active, blocking pauses entirely, which also protects internet calls. If the phone app cannot be identified, refuse to start the lock and say why.

### 6.4 Flow

1. **Choose:** a profile such as Study or Sleep, allowed apps, and a duration from 5 minutes to 4 hours. The 4-hour cap in v1 limits damage from any bug.
2. **Check:** permissions, service health, phone app found. Fix problems before starting.
3. **Confirm:** show end time, allowed apps and how to exit.
4. **Locked Start:** large countdown, allowed tiles only, an always visible **Emergency call** button, and "end early".
5. **Blocked app opens:** full-screen page with app name, time left and "go back". Log it.
6. **End:** normal Start returns, with a summary such as "45 minutes done, 3 attempts blocked".

**Ending early:** hold for 10 seconds, wait 60 seconds, confirm. This slows impulse without trapping anyone. The session is saved as "exited" and does not count for a streak. **Emergency call skips all of this** and opens the dialer immediately.

### 6.5 Monitoring

- While locked and the screen is on, check every 1 second [est]. Stop checking when the screen is off.
- Track *all* resumed apps, not just the latest, because split screen, picture-in-picture and bubbles show several at once.
- Show the overlay, then check that it is really visible and go to Home if not. Adding the overlay succeeds even when Android hides it. Pause briefly after covering to avoid a loop.
- Measure how quickly events arrive on the real phone. If delays regularly exceed 2 seconds, record that as a known limit.

### 6.6 Timer rules

Never store only an end time, because changing the clock would defeat it.

| Situation | Rule |
|---|---|
| Normal running | Use `elapsedRealtime`, which ignores clock changes |
| User changes clock or time zone | No effect in the same boot |
| App killed | Restore from the database when the service or launcher restarts |
| Reboot | Detect by boot count. New remaining = last saved remaining minus time passed on the clock since the save, never below 0 or above the saved value |
| Clock moved back during reboot | Time passed counts as 0, so the lock can never grow |
| Clock moved forward during reboot | May end early. Accept in v1 and log it |
| Force stop | Monitoring stops. As the home app we usually return on the next Home press, then resume and record a gap |
| Database unreadable | **Fail open:** unlock and tell the user |

Save a checkpoint every 30 seconds and on every state change.

---

## 7. Limits, warnings and alerts

**Types:** one app, a category, or the whole phone. Each has its own days, optional hours and minutes per day. Example: social apps, weekdays, 45 minutes. Schedules can also block a time window, such as no video after 23:00.

**Default behaviour**

| Moment | What happens |
|---|---|
| 80% used | Notification: "Instagram: 36 of 45 min used" |
| 5 minutes left | Optional second notification |
| 100% used | Depending on the rule: strong notification, or the block page |
| Snooze | 5, 10 or 15 more minutes, at most 2 per day [est] |
| After the limit | Reminder every 15 minutes if the rule is notify only |

**Rules**

- Each warning is sent once per rule per day. The `limit_event` table stops repeats after restarts.
- With several limits, the strictest wins. Lock mode beats every limit.
- The day resets at midnight by default, with an option such as 04:00.
- Raising a limit already reached applies from tomorrow. Snooze is the way to get more time today.
- Calls and always-available apps never count towards a block.
- If the system was not monitoring for a while, catch up from events and send only the most important alert.

**Precision and battery:** with limits on, check about every 5 seconds while the screen is on, and more often near a threshold [est]. Alerts could be a few seconds late, which is fine. If notifications are disabled, show warnings on Start and in the usage tile.

---

## 8. Stats and share cards

### 8.1 What we can measure

| Metric | Available? | How |
|---|---|---|
| Time per app, category and total | Yes | Activity events |
| App opens | Yes, by our own definition | App comes to front from another app or a screen-off |
| Unlocks | Yes, approximate | `KEYGUARD_HIDDEN` events. Less reliable with no screen lock set |
| Screen wakes | Yes | `SCREEN_INTERACTIVE` events |
| Notifications per app | Only from when notification access is granted | Our listener |
| Longest session, first and last use | Yes | Sessions |
| Hourly, daily, weekly, monthly | Yes | Rollups |
| Comparisons and averages | Yes | Daily history |
| Streaks | Yes | Days within limit, completed locks |
| Limits hit, snoozes, blocked attempts | Yes | Our logs |
| Data use per app | Probably, later | `NetworkStatsManager` [check] |
| Past days before install | Partly | A few days of events; older totals are coarse |
| What you did inside an app (videos seen, chats) | **No** | Not provided by Android |
| Battery use per app | **No** | Not available to normal apps [check] |

Days with partial data are marked and left out of streaks and records.

### 8.2 Dashboard

- Today: total, comparison with your usual day, unlocks, notifications, hourly bars
- Week and month: daily bars, average, best and worst day
- App page: history, opens, longest session, its limit
- Categories, focus history and streaks
- A live usage tile on Start

### 8.3 Share cards

- **Sizes:** 1080×1920 for stories and 1080×1080 for posts.
- **Designs:** today, week, top apps, focus streak, "I beat my limit". All look like a Start screen of tiles.
- **Making the image:** draw a Compose card at fixed size, capture it with a graphics layer, save a PNG in the cache folder.
- **Sharing:** `FileProvider` and the Android share sheet. Set the read permission flag explicitly, because Android 18 will stop granting it automatically [docs].
- **Privacy:** app names are **hidden by default** ("Social app 1", or category only). A preview always appears first. Never include notification text, exact timestamps or locations. Delete cached images after a day.
- **Honesty:** show the date range, and "partial data" where relevant.

---

## 9. Build checklist

Work top to bottom. Every phase ends with something running on your phone. Do not start a phase until the previous acceptance checks pass.

### Phase 0: Setup and proof

What was on your Mac before phase 0 started:

| Item | State |
|---|---|
| Mac | Apple M4, 16 GB memory, about 90 GB free. Good enough |
| Android Studio | **Missing.** Homebrew has a record of 2024.3.2 and old settings folders remain, but the app is not in Applications |
| Android SDK | **Missing.** `ANDROID_HOME` points to `~/Library/Android/sdk`, which does not exist |
| JDK | 17.0.16 and 11.0.27 from Homebrew. `JAVA_HOME` ends up as 17, but the `java` command runs 11 |
| adb | Installed from Homebrew, version 36.0.0 |
| Gradle, Kotlin commands | Missing, and not needed. Projects bring their own |
| scrcpy (mirrors phone to Mac) | Missing, optional |
| ffmpeg | Installed. Useful for frame-by-frame video comparison |

- [ ] Confirm the phone model and navigation style, gestures or buttons (Android 16 confirmed)
- [x] Install Android Studio (Rabbit 3 Patch 1, 2026.2.3.7, reinstalled with Homebrew)
- [x] Install SDK Platforms 37.0 and 37.1, Build Tools 36.0.0, Platform Tools and an Android 16 ARM emulator (`OG_Android16`)
- [x] Tidy `~/.zshrc`: `java` and `JAVA_HOME` both use 17 (old copy: `~/.zshrc.bak-metro-launcher`)
- [ ] Turn on Developer options and USB debugging, then confirm `adb devices` lists the phone
- [x] App name OG Launcher, package name `app.oglauncher.home`
- [x] Create the project with the four modules and a version catalog
- [x] Prove the versions work together: one Compose screen, one Room 3 table, one Hilt injection
- [x] Set up Git and a first commit, with signing keys and `local.properties` ignored
- [ ] Collect reference video of real Windows Phones: Start scroll, app launch, return, flip, edit mode, jump list
- [ ] Throwaway test: usage event delay. Emulator done; repeat on your phone
- [ ] Throwaway test: overlay from a `specialUse` service. Emulator done; repeat on your phone

**Acceptance**
- [ ] The app installs and opens on the real phone from Android Studio
- [x] The Room and Hilt test passes (Android 16 emulator)
- [ ] Event delay and overlay results are written down, including any "restricted settings" prompt


**Phase 0 results on the Android 16 emulator**

| Test | Result |
|---|---|
| Usage event delay, checking every 250 ms | 1 to 256 ms, which is mostly our own checking interval |
| Cover Chrome with an overlay | Visible 10 of 10, 40 to 251 ms after it opened |
| Cover Settings with an overlay | **Hidden by Android 10 of 10**, although our code reported success |
| Release build | 6.3 MB, unsigned, asks for no internet or special permissions |

What we learned: the block screen must confirm it is visible, and fall back to Home. Settings is on the never-blocked list anyway. The emulator says nothing about battery limits or phone brands. The test code is in `app/src/debug` and never ships.

### Phase 1: A basic launcher you can use

- [x] Declare the home activity and request the home role
- [x] Load apps with `LauncherApps`, and react to install, update and removal
- [x] Store apps in Room and cache icons in memory with a size cap
- [x] Alphabetical app list with letter headers
- [x] Tap to open; long-press for app info and uninstall
- [x] Search
- [x] Simple Start with small, medium and wide tiles, and a swipe between Start and the list
- [x] Correct Home and Back behaviour
- [x] Dark and light themes, Selawik font, all 20 accents
- [x] "Change default launcher" button in settings
- [x] Tests: sorting, letter grouping, app removed while pinned

**Acceptance**
- [ ] It works as the default launcher for a full day without a crash
- [x] Rebooting returns to it (emulator, release build)
- [x] A new app appears, and a removed one disappears, without a restart
- [ ] You can switch back to the old launcher

### Phase 2: Real tile grid

- [x] Placement rules in `:core:domain`, tests first
- [x] Custom Compose layout for small, medium and wide
- [x] Save order and sizes in Room
- [x] Pin and unpin from the app list
- [x] Edit mode: select, resize, unpin, drag, edge scrolling
- [x] Folders: create, rename, remove (they open as a sheet from below)
- [x] 4 and 6 column options
- [x] Accent picker, light and dark themes
- [ ] Accessibility labels, plus move and resize actions for TalkBack
- [ ] Tests: random drags never cause overlap; layout survives restart

**Acceptance**
- [ ] 40 or more tiles can be arranged, and stay the same after reboot
- [x] No overlaps in 10,000 random placement tests
- [ ] **Checkpoint: you prefer using this over a plain launcher**

### Phase 3: Start recording usage

Done now so history builds while the visuals improve.

- [x] Usage access explanation and Settings link
- [x] `UsageReader` with the new API on 35+ and the old one below
- [x] Usage tables and repeatable import (visits and unlocks; an open visit is re-read next time instead of overlapping)
- [x] Session builder with recorded event samples as tests
- [ ] Rollups and cleanup of old rows (totals are added up from visits for now)
- [x] WorkManager import every 3 hours, and whenever Start opens
- [ ] Coverage flag for partial days
- [ ] Plain debug page showing today's totals
- [x] Simple database export to a file you choose
- [ ] Tests: midnight, time zone change, reboot, split screen, missing end event, duplicate import

**Acceptance**
- [ ] Three stopwatch-timed app sessions are each within 2 seconds
- [ ] The daily total is close to Digital Wellbeing, and any difference is explained
- [x] Importing twice changes nothing
- [ ] Turning usage access off does not break the launcher

### Phase 4: Windows Phone motion

- [ ] `MotionSpec` with the table from 4.4, and the exponential curves
- [x] Press tilt on tiles and list rows
- [x] Feathered turnstile when opening an app and returning
- [ ] Page turnstile for settings and stats
- [x] Jump list letter grid
- [ ] Swipe settle, parallax and overscroll squash
- [ ] Edit mode and folder animations
- [ ] Background picture through tiles
- [ ] Reduced motion support
- [ ] Debug tuning screen
- [ ] Benchmark module: scrolling, swiping, app start; add a Baseline Profile

**Acceptance**
- [ ] Side-by-side video with a real device looks right at normal speed; differences are listed
- [ ] In a release build, at least 99% of frames meet the display's deadline while scrolling 40 tiles [target]
- [ ] Interrupting any animation never leaves tiles stuck

### Phase 5: Live tiles

- [x] Notification listener, permission page, reconnect handling
- [x] Counts on tiles, clearing when notifications are dismissed
- [ ] Peek (flip and photo cycle are done)
- [x] Scheduler: one tile at a time, only when Start is visible
- [x] Clock and next alarm, date, battery, photo, music and screen time tiles (music not tested with a real player yet)
- [ ] Per-tile live switch and a global "hide message text" option
- [ ] Store notification counts only
- [ ] Tests: ongoing and grouped notifications not double-counted, hidden content, rapid updates

**Acceptance**
- [ ] A new message appears on its tile within 2 seconds
- [ ] Animations stop when Start is hidden or the screen is off
- [ ] No notification text is found in the exported database

### Phase 6: Stats dashboard

- [x] Lock page in Tally: focus time by day, streak, past locks, tries stopped
- [x] Weekly alerts in Tally, and a Monday review notification (rules tested; the notification still has to be seen on a phone with 3 or more recorded days)
- [x] Month page
- [x] A page for every app, and time per kind of app
- [x] Kinds of apps, from Android's own app category (changing a category yourself is not possible yet)
- [ ] Unlocks, wakes, longest session, notifications, comparisons
- [ ] Partial and missing data shown clearly
- [ ] TalkBack descriptions for charts
- [ ] Tests: chart totals equal database totals

**Acceptance**
- [ ] Every displayed total can be traced to the tables
- [ ] A year of generated data opens in under 1 second
- [ ] Empty, partial and full days all look correct

### Phase 7: Limits and alerts

- [x] Limit engine in `:core:domain`, tests first
- [x] Create and edit app and total limits, with days (no limits per category or hour yet)
- [x] Monitor service with a clear notification and a screen-off pause
- [x] 80% and 100% alerts
- [x] Snooze with a daily cap
- [x] Block page for rules set to block
- [ ] Battery exemption prompt and brand-specific help
- [x] Detect and show monitoring gaps
- [ ] Tests: several limits at once, midnight, restart, snooze, permission removed mid-use

**Acceptance**
- [x] A 1-minute test limit warned at 48 seconds and acted at 60 (`tools/check-limits.sh`, emulator)
- [ ] Each alert appears once, even after killing the app
- [ ] A full day of battery use is recorded with monitoring on and off
- [ ] Phone calls are unaffected

### Phase 8: Lock mode

Test with **2-minute sessions** first, and keep adb connected so the app can be removed if something goes wrong.

- [x] Timer logic in `:core:domain`, covering every row in 6.6
- [x] Always-allowed list and phone app detection
- [x] App picker (no profiles yet)
- [x] Checks before starting
- [x] Locked Start with countdown
- [x] Block page and return to Home
- [x] Emergency call button and call detection
- [x] End early flow
- [x] Save, restore and resume after reboot
- [x] End summary and logs
- [x] Fail-open behaviour and the 4-hour cap
- [x] MP3 mode: the locked phone is a music player with song, artist, progress, play, skip and volume. Tested with a stand-in player, not yet with a real music app
- [ ] Try to bypass it through recents, notifications, links, share menu, split screen, picture-in-picture, bubbles and assistant. Record results

**Acceptance**
- [ ] Emergency dialer opens in one tap at every stage. **Do not place a real emergency call**
- [ ] An incoming normal call and an internet call can be answered while locked
- [ ] An alarm rings and can be dismissed
- [x] Reboot, app kill and clock changes follow the table in 6.6
- [ ] A blocked app is covered within 2 seconds in 20 out of 20 tries on your phone
- [ ] The lock always ends on time, and early exit always works

### Phase 9: Share cards

- [x] Card designs in both sizes
- [x] Names hidden by default; choose day, week, month or focus, and the colour
- [x] Preview, then share or save
- [x] `FileProvider`, explicit read permission, cache cleanup
- [ ] Image comparison tests for each design

**Acceptance**
- [ ] Cards share correctly to three apps you use
- [x] App names are hidden unless switched on
- [ ] Text is not cut off with long names or large numbers

### Phase 10: Backup, polish and release candidate

- [x] Full backup: consistent database copy, settings and tile layout in one file with a version number
- [x] Restore checks the whole file first and changes everything or nothing (no automatic safety copy yet)
- [x] CSV export for spreadsheets
- [x] "Delete all usage data" button
- [x] Android's automatic cloud backup is off for everything
- [x] Database migration tests for every version
- [ ] First-run guide that asks for each permission only when needed
- [ ] TalkBack, large font, contrast and reduced motion review
- [ ] Test on Android 10, 14, 16 and 17 emulators and at least one other phone brand
- [ ] Memory, startup and one-week battery review
- [ ] Signed release build. Keep the key backed up outside the project
- [ ] Privacy note and open-source licences page

**Acceptance**
- [ ] Uninstall, reinstall and restore brings back all history and tiles
- [ ] One week of daily use with no crash or lost data
- [ ] An upgrade from the previous build keeps everything

### Phase 10b: Play Store release

- [ ] Play Console account and identity check (you must do this yourself)
- [ ] Play App Signing, with the upload key backed up
- [ ] Release bundle with R8, tested on the phone, not only the debug build
- [ ] Automated build, test and lint checks on every change
- [ ] Public privacy policy page and data safety form
- [ ] Foreground service declaration with justification and demo video
- [ ] In-app explanation before every sensitive permission
- [ ] Store listing with original artwork and no Microsoft names, logos or fonts
- [ ] Closed test. Personal accounts created after 13 November 2023 need at least [12 testers opted in for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465) before asking for production access [docs]
- [ ] Fix problems found in Android vitals and tester feedback
- [ ] Staged rollout

**Acceptance**
- [ ] Play's pre-launch report has no crashes or policy errors
- [ ] Production access is approved
- [ ] The Play-installed build passes the phase 7 and 8 checks

**Start early:** submit a small build to the internal and closed tracks soon after phase 7. That reveals whether reviewers accept the monitoring service before all of v1 depends on it.

### Phase 11: Later options

Pick by interest. Each is separate.

- [ ] Strict lock mode as a separate build. Use a spare phone, and prove the removal path first
- [ ] Widgets in tiles
- [ ] Own action center page and glance page
- [ ] Calendar, weather and people tiles (weather needs internet access, so discuss first)
- [ ] Work profile and private space
- [ ] Tablets and foldables

### Testing summary

| Type | Covers | When |
|---|---|---|
| Unit tests | Tile placement, sessions, limits, lock timer | Every change |
| Database tests | Import, rollups, migrations, restore | Every schema change |
| UI tests | Edit mode, jump list, permission states, lock flow | End of each phase |
| Speed tests | Scroll, swipe, startup | From phase 4, on a release build and real phone |
| Real phone tests | Calls, reboot, battery, gestures, service survival | End of each phase |

An emulator is fine for layouts and different Android versions. It cannot prove battery behaviour, real calls or brand-specific restrictions.

---

## 10. Risks

| Risk | Effect | Response |
|---|---|---|
| Phone brand kills the monitor | Late alerts, weak lock | Phase 0 test, battery exemption, visible gap reports |
| User gets trapped by a lock bug | Serious | Always-allowed list, fail open, 4-hour cap, short tests, adb ready |
| Android restricts usage APIs further | Stats could break | `UsageReader` interface, own history, check each Android release |
| Animations stutter | Loses the Windows Phone feel | Graphics layers, one live tile at a time, benchmarks from phase 4 |
| Gesture glitches with third-party launchers | Feels unpolished | Test early on your phone; suggest 3-button navigation if needed |
| Totals differ from Digital Wellbeing | Lower trust | Publish our definitions and mark partial data |
| New tool versions conflict | Lost effort at the start | Phase 0 proof, pinned versions, upgrade only between phases |
| Usage data leaks | Privacy harm | No internet permission, no message text, names hidden on cards |
| Trademark or asset complaint | Matters if published | Open fonts, original icons and name |
| Too much scope | Project stalls | Phases end in usable builds. Stop at any checkpoint |

---

## 11. Questions for you

| # | Question | My default |
|---|---|---|
| 1 | **Android 16 (answered).** Which phone brand and model? | Design for 6 to 6.7 inch phones, Android 10+ |
| 2 | How strict should lock mode be? | Bypassable but firm in v1, strict mode later |
| 3 | Which look: 8.1 or Windows 10 Mobile? | 8.1 for looks and motion, plus search from 10 |
| 4 | Personal use or Play Store? | **Play Store (answered)** |
| 5 | Build from scratch or start from the MIT-licensed project? | From scratch, so you learn it and control the motion |
| 6 | Should a limit block or only warn? | Warn by default, block if chosen per rule |
| 7 | Should lock mode allow messages? | Phone always; messages is your choice per profile |
| 8 | What is the app called? | **OG Launcher (answered).** Suggested package name, to confirm before creating the project: `app.oglauncher.home`. "O Launcher" and "Olauncher" already exist, so check for confusion before publishing |
| 9 | Do you have a Windows Phone for reference? | If not, use 60 fps videos |

Questions 1, 2 and 4 affect the most work. The rest can wait.

---

## 12. What could not be verified

- Library versions: resolved in phase 0, see section 2.
- Real Windows Phone shell timings. Toolkit values are close relatives, not the shell itself.
- 6-column spacing: resolved, measured from a real screenshot.
- Whether the default launcher really gets sensitive notification text.
- Exact "restricted settings" behaviour on your phone, especially for adb installs.
- Device owner setup steps and removal.
- How Google Play reviewers treat launchers that block apps.
- Whether Advanced Protection's accessibility restriction is on every stable Android 17 phone.
- Usage event delay, service survival and battery cost on your phone.

## 13. Main sources

**Android**
- [AndroidX versions](https://developer.android.com/jetpack/androidx/versions), [Compose BOM](https://developer.android.com/develop/ui/compose/bom), [Android Gradle Plugin](https://developer.android.com/build/releases/gradle-plugin), [Room 3](https://developer.android.com/jetpack/androidx/releases/room3)
- [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager), [usage event types](https://developer.android.com/reference/android/app/usage/UsageEvents.Event), [permissions](https://developer.android.com/reference/android/Manifest.permission)
- [LauncherApps](https://developer.android.com/reference/android/content/pm/LauncherApps), [RoleManager](https://developer.android.com/reference/android/app/role/RoleManager)
- [Background activity starts](https://developer.android.com/guide/components/activities/background-starts), [foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), [alarms](https://developer.android.com/develop/background-work/services/alarms)
- [Lock task mode](https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode), [DevicePolicyManager](https://developer.android.com/reference/android/app/admin/DevicePolicyManager)
- [Android 15 changes](https://developer.android.com/about/versions/15/behavior-changes-15), [Android 17 changes](https://developer.android.com/about/versions/17/behavior-changes-all), [developer verification](https://developer.android.com/developer-verification/guides)

**Google Play**
- [Target API level](https://developer.android.com/google/play/requirements/target-sdk), [accessibility policy](https://support.google.com/googleplay/android-developer/answer/10964491), [sensitive permissions policy](https://support.google.com/googleplay/android-developer/answer/16558241), [QUERY_ALL_PACKAGES](https://support.google.com/googleplay/android-developer/answer/10158779)

**Windows Phone**
- [Windows Phone Toolkit source](https://github.com/microsoftarchive/WindowsPhoneToolkit), [tile sizes](https://learn.microsoft.com/en-us/previous-versions/windows/apps/hh202948(v=vs.105)), [theme resources](https://learn.microsoft.com/en-us/previous-versions/windows/apps/ff769552(v=vs.105)), [Selawik](https://learn.microsoft.com/en-us/typography/font-list/selawik)
- [Accent colour list (third party)](https://kodyaz.com/windows-phone-8/accent-color-list-used-in-windows-phone-8.aspx)

**Secondary reporting**
- [Advanced Protection and accessibility](https://thehackernews.com/2026/10/android-17-advanced-protection-locks.html), [Android 15 restricted settings](https://androidauthority.com/android-15-restricted-settings-sideloading-3481098), [launcher gesture issues](https://docs.lawnchair.app/troubleshooting/gesture-navigation-issues), [background limits by brand](https://dontkillmyapp.com/oneplus)
