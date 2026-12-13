<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_1.png" width="112" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">A personal planner for Android — organize your day, focus, and move toward your goals.</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

> Version 0.29.2 adds single-occurrence skipping, broader task search and recovery for delayed reminders.

## Daily shortcuts

- On **Today**, tap **+** to capture a task, the circle beside it to complete it, or the title to edit it. Use **Undo** to reverse a completion. Tap the progress ring to open **Statistics**.
- Start a session with the play button or choose **Start focus** from a task menu. Pause or resume on Today and open **Focus** for the full timer.
- Turn on **Day focus** to work on one or two priorities without a countdown.
- In a repeating task’s menu, choose **Skip this occurrence** to leave the rest of the series in place. Use **Undo** if you change your mind. A skipped day does not count toward a daily habit streak.
- Use the search icon to open the **Task library**. Combine words from the title, description, category and scheduled date (YYYY-MM-DD). Choose **View in calendar** from a task menu, then use Back to return to the same search.
- On **Calendar**, select a date before tapping **+**. Tap **Today** in the month header to jump back to the current date.

## What it does

| Feature | Description |
| --- | --- |
| Tasks & calendar | Schedule, repeat, search, edit and complete tasks offline. |
| Focus | Configurable Pomodoro sessions, task association, session history and alerts. |
| Adaptive planning | Daily timed planning or seven-day date-only priority planning, with energy-aware capacity, recovery reserves, goal-aware ranking and review before applying. |
| Goals & insights | Compare tracked work and recovery with task estimates, review sessions, log untracked activity, analyze wellbeing and goal-area time over 7 or 30 days. |
| AI workspace | Optional experimental ChatGPT sign-in, conversations, personal profile and reviewable task proposals. |
| Google Sheets | Optional authenticated two-way synchronization, conflict review and CSV import. |
| Widgets | Scrollable Today widget with shortcuts, completion and focus actions. |
| Appearance | Five color palettes, light/dark/system modes, Android 12+ Material You dynamic colors and 12 selectable launcher icons in v0.18.1. |

## Design

The interface uses bundled [Manrope](https://github.com/googlefonts/manrope) typography (SIL Open Font License 1.1; Android fallback for unsupported characters) and shared spring-based motion. The Orbit Flow interface combines a circular gradient timer, rounded task cards and floating navigation. Users can choose the visual style independently of their launcher icon.

<!-- SCREENSHOTS: add verified, privacy-safe device captures here. -->

## Download

1. Open [GitHub Actions](https://github.com/waan271828/Secretary-/actions).
2. Choose a successful **Build Secretary APK** run and download the `Secretary-release-apk` artifact.
3. Extract and install `app-release.apk`. Android 8.0+ is required.

GitHub may require repository access to download artifacts. Signed builds use the same persistent certificate for in-place updates. Back up your data before changing signing certificates or uninstalling.

## Build from source

Requirements: JDK 17, Android SDK 35, Gradle 8.9.

```bash
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

For CI signing and historical changes, see [CHANGELOG.md](CHANGELOG.md). For Sheets setup, see the [Apps Script guide](integration/google-apps-script/README.md).

## Privacy and limitations

- Core planner data is local; JSON backup is available. Timer preferences/history and encrypted AI conversations are separate from planner backups.
- Online connections are optional. AI only receives selected data categories; review proposed task edits before applying them. ChatGPT sign-in is experimental and depends on eligibility and connectivity.
- Google Sheets synchronization is opt-in; conflicting edits require review. Background alarms and sync depend on Android permissions, power settings and connectivity.
- UI currently supports English and Japanese. Chinese and Russian are available as documentation translations, not app UI translations.

## Contributing

Use [Issues](https://github.com/waan271828/Secretary-/issues) to report bugs or request features. Include the app version, Android version, reproduction steps and a screenshot if relevant. Remove personal data before sharing.

[Version history](CHANGELOG.md) · [Source code](app/src/main/java/com/secretary/planner)
