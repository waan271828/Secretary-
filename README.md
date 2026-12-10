# Secretary
A native Android personal planner built with Kotlin and Jetpack Compose. Android 8+.

## Features
- Offline tasks, calendar, recurring tasks, goals, check-ins and planned-time statistics.
- Safe Google Sheets CSV import and refresh with review of new and changed tasks. Local edits and deletions are protected; the source sheet is not modified.
- English (default) and Japanese UI; user-entered task text is preserved.
- Light, dark and system themes; Material You dynamic colors on Android 12+.
- Pomodoro focus timer with adjustable intervals, pause/resume, session history and optional task association. Inspired by the independently developed [Tomato](https://github.com/nsh07/Tomato) app.
- Material 3 motion: animated screen transitions, task completion feedback, strikethrough, task reordering, undo, haptics, and animated focus progress.
- JSON backup for planner data, including imported-task deletion markers.

## Build and install
JDK 17, Android SDK 35, Gradle 8.9: `gradle :app:assembleDebug`.
Download the Secretary-debug-apk artifact from GitHub Actions and extract app-debug.apk.
Export a backup before upgrading: CI debug signing keys may differ between builds.

## Limitations
CSV refresh is one-way; conflicting local versions are kept. Deletions recorded before v0.4 cannot be reconstructed. Live Sheets sync and ChatGPT sign-in are not implemented.
The focus timer stores its deadline locally and reconciles on reopening; background alerts and Android Live Updates are future work. Timer preferences and history are local, separate from planner JSON backups.
