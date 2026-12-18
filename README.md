<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_1.png" width="88" alt="Secretary app icon">
</p>
<h1 align="center">Secretary</h1>
<p align="center">Plan your day, focus on one task and review your week. Works offline on Android 8.0+.</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

<p align="center">
  <strong><a href="https://github.com/waan271828/Secretary-/releases/latest">Download the Android APK</a></strong> ·
  <a href="docs/guide.md">User guide</a> ·
  <a href="CHANGELOG.md">What’s new</a>
</p>

<p align="center">
  <img src="docs/screens/today.png" width="23%" alt="Today in dark mode with a suggested task">
  <img src="docs/screens/calendar.png" width="23%" alt="Monthly calendar and daily schedule">
  <img src="docs/screens/ambient.png" width="23%" alt="Full-screen five-minute break">
  <img src="docs/screens/appearance-sunrise.png" width="23%" alt="Sunrise and the nine color palettes">
</p>

## Your first day

1. In **Today → Quick add**, type `Read tomorrow 14:00 25m #study`. Check the date and duration before saving.
2. Open **Calendar** to see where the task fits. Use the weekly view to move it around other commitments.
3. Press **Start focus** on the task. Choose a countdown or use the stopwatch to track how long it takes.
4. In **Review**, compare the estimate with the time you recorded and plan tomorrow.

| For | Try |
| --- | --- |
| A crowded schedule | [Daily and weekly planning](docs/guide.md#getting-started) with capacity estimates, breaks and conflict review |
| Recurring work | [Schedules](docs/guide.md#scheduling), habit targets, checklists, deadlines and home screen widgets |
| Uninterrupted sessions | [Focus](docs/guide.md#focus-timer) with task presets, a full-screen clock and seven-day totals |
| A morning routine | [Sleep and alarms](docs/guide.md#sleep-and-alarms), check-ins and a suggested plan |
| Other tools | [Markdown exchange with Obsidian](docs/guide.md#obsidian-and-the-morning-routine), [Google Sheets sync](integration/google-apps-script/README.md) and [optional AI](docs/guide.md#using-secretary-ai) |

Choose from nine palettes and twelve launcher icons under **Settings → Appearance & language**. On Android 12 and later you can also use wallpaper colors.

## Install or update

Open the [latest release](https://github.com/waan271828/Secretary-/releases/latest) and download the **.apk** under **Assets**. Open it on your device to install. The accompanying `SHA256SUMS` file lets you check the download.

**Already using Secretary?** Export a JSON backup to a private location before updating. Install over your existing copy. If Android reports a signature mismatch, keep the old app installed until you have checked your backup. Uninstalling removes local data, including internal snapshots. See [upgrading and recovery](docs/guide.md#upgrading-and-recovery).

## Data and permissions

The planner works without an account. JSON exports are unencrypted and exclude sign-in credentials, chat history, running timers and attached file contents. App lock requires Android 11 or later.

- **Calendar** access lets planning take busy times into account.
- **Alarms** depend on notification and exact alarm access. Test an alarm after setup.
- **AI** sends selected context to the provider. Review is the default for task changes. ChatGPT sign-in is experimental.
- **Sheets** sync is optional. Conflicts require review.

## Build and test

Use JDK 17, Android SDK 35 and Gradle 8.9. The build downloads [MiSans](https://hyperos.mi.com/font/en/download/) at a pinned revision and verifies its SHA-256 digest.

```sh
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

For the [device checks](.github/workflows/review.yml), build `:app:assembleDebugAndroidTest` and run `bash .github/scripts/check-device.sh` on a disposable Android 35 emulator. See [release signing](CHANGELOG.md#ci-signing) for the separate signed build.

[Report a bug](https://github.com/waan271828/Secretary-/issues/new) with your app and Android versions, steps to reproduce and what happened. Remove personal information from screenshots and logs.
