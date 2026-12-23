# OG Launcher

A home screen for Android with live tiles, inspired by Windows Phone, and built-in tools to help you use your phone less.

> **Early test version.** It has been tested on emulators running Android 10, 16 and 17, not yet on real phones. App limits have not been tested from start to finish. Keep your current launcher installed.

<p>
  <img src="docs/hub.png" width="200" alt="Start with coloured tiles, and the hub opened from below">
  <img src="docs/locked.png" width="200" alt="Lock mode: time left and allowed apps on black">
  <img src="docs/week.png" width="200" alt="Tally, week page">
  <img src="docs/tally.png" width="200" alt="Tally, lock page">
</p>

## What it does

- **Start:** live tiles you can move and resize, in solid colours, all dark, or one colour.
- **All apps:** letters down the side to jump to an app, and search.
- **Tally:** screen time, unlocks and time per app for today and the week, with weekly alerts and a Monday review.
- **Lock mode:** for 5 minutes to 4 hours, only calls and the apps you choose. The screen turns to plain text on black. Phone, clock and Settings always work, and you can end a lock early.
- **App limits:** a warning when you get close, and an optional block for the day.
- **Hub (optional):** a panel from below with the time, battery, switches and notifications.

## Privacy

OG Launcher has no internet permission, so it cannot send your data anywhere. Usage history is stored only on your phone. Notification access is optional, and notification text is not saved in the database.

| Access | Why | Needed? |
|---|---|---|
| Usage access | screen time, limits and lock mode | for those features |
| Notifications | warnings and the weekly review | optional |
| Notification access | live tiles and the hub | optional |
| Show over other apps | time left around the camera | optional |

## Build and install

You need JDK 17 and the Android SDK. The phone needs Android 10 or newer, with USB debugging on.

```sh
git clone https://github.com/Sreevedvp/OG-LAUNCHER.git
cd OG-LAUNCHER
./gradlew :app:assembleDebug
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
```

Then press Home and choose OG Launcher. To switch back, open Settings → Apps → Default apps → Home app.

Uninstalling deletes your history and layout. There is no backup yet.

## Code

Kotlin, Jetpack Compose, Room, DataStore, Hilt and WorkManager.

| Module | Holds |
|---|---|
| `app` | screens, live tiles, lock mode service |
| `core/domain` | the rules, in plain Kotlin with no Android |
| `core/data` | database, settings, usage history |
| `core/design` | theme, motion, icons, font |

Run the rule tests with `./gradlew :core:domain:test`. Their cases are plain text files in [`core/domain/src/test/resources/cases`](core/domain/src/test/resources/cases/README.md); add a line to add a case.

## Next

Music player mode for the lock, folders, share cards and backup. The full plan is in [PLAN.md](PLAN.md).

## Credits

- Some icons are from [Fluent UI System Icons](https://github.com/microsoft/fluentui-system-icons) (MIT).
- The font is [Selawik](https://github.com/microsoft/Selawik) (SIL Open Font License).

Their licence texts are in [`app/src/main/assets/licenses`](app/src/main/assets/licenses). OG Launcher is not affiliated with or endorsed by Microsoft.
