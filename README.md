<p align="center">
  <img src="app/src/main/res/drawable-nodpi/secretary_icon_1.png" width="112" alt="Secretary logo">
</p>
<h1 align="center">Secretary</h1>
<p align="center">A personal planner for Android — organize your day, focus, and move toward your goals.</p>
<p align="center"><a href="README.md">English</a> · <a href="README.zh-CN.md">简体中文</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a></p>

> Version 0.33.0 brings moving gradients to every palette, a new task completion animation and a wake-up routine.

## Sleep and alarms

Open the alarm icon on Today or choose **More → Sleep & alarms**. Allow notifications and exact alarms. On Android 14 and later, enable full-screen access for the lock screen. On an unlocked device, Android can show a notification instead. Check alarm volume and Do Not Disturb, then use **Test alarm in 10 seconds**. A test never counts as a wake-up.

- Tap **Add alarm**, tap the time and choose repeat days. Without repeat days the alarm rings once. Secretary manages its own alarms independently of the Clock app. Android may show the next scheduled alarm in system UI.
- Tap **Start night** at bedtime or **Start nap** for daytime sleep. A nap can have a separate 20, 30 or 60 minute alarm. Starting a session alone does not schedule an alarm.
- Snooze for five minutes or tap **I'm awake**. The latter records the wake time and opens check-in and planning after unlock. Ringing stops after ten minutes without recording a false wake-up.
- Durations estimate time in bed, grouped by wake date. Add, edit or delete records under the seven-day chart. Secretary does not infer sleep onset or sleep stages. Sleep records and alarms are local to this installation. Saving a check-in copies the reviewed duration into the planner, where existing sync and sharing choices apply.

After updating, open the app and check permissions. Force-stopping the app, revoking alarm access or turning off the phone can prevent alarms from ringing.

## Focus timer

Open **Focus → Full screen** for a black background in either app theme. Tap the rotation icon to turn the display even with phone rotation locked. The display stays awake while the countdown runs. Pause or close to restore normal screen timeout. Closing the display keeps the timer running.

**Choose task** lists today’s tasks first, followed by overdue, undated and later work. Search preserves this order. To unlink a selected task, clear the search and tap **No task**.

## Scheduling

- Missed recurring tasks stay in **Overdue** until the next scheduled occurrence. Checking one off records the missed date. Completing or skipping it clears the overdue entry. Recurring reminders and expired series stay out of Overdue.
- Postponing onto another occurrence of the same series leaves one task on that day. Existing one-time copies are preserved.
- For homework, set **Deadline** to the submission date. **Prepare the day before** schedules work one calendar day earlier. Choose a different date to override it. This option is also available for other one-time tasks with a future deadline.

## Using Secretary AI

Open **AI → Quick actions → Choose planner access** to control which records the model sees. The optional **All tasks, details, history, archive & trash** category includes descriptions, checklists, habit counts and deleted task titles. Large libraries can exceed model context limits. Enable **Goals**, **Check-ins** and **Reference lists** separately when needed. Check-in notes and attached file contents are omitted from automatic context.

| What you want | Try asking |
| --- | --- |
| Plan and reschedule | “Move just tomorrow’s Japanese lesson to Friday at 18:00.” |
| Routines | “Create a daily vocabulary habit starting today with 30 cards as the target.” |
| Progress | “Record 18 cards for today.” |
| Goals and lists | “Create a project goal for my move with three milestones.” |
| Check-ins | “Log seven hours of sleep, energy 6 and motivation 8 today.” |
| Focus | “Start the stopwatch for my essay.” |
| Settings | “Set quiet hours from 22:00 to 07:00.” |
| Navigation | “Open my deadlines.” |

Task edits can use automatic approval. Review deletions, goals, check-ins, categories, list changes and app controls before applying. Ask for one app control at a time. Calendar insertion, file selection, account access, backup replacement and Android permissions stay in the relevant confirmation screens. A chat response alone is not confirmation that a change was applied.

Choose **AI → Quick actions → Translate all task titles to English** or type “translate all my tasks to English”. Confirm the count to share only eligible titles, including those outside the current view. One rename covers a whole series. Secretary collects all results into one batch before review or automatic approval. If any title is missing, no edits are proposed. Completed one-offs, archived and excluded tasks, active focus tasks and reference lists are skipped.

In regular chat, repeated identical title edits are combined. If some titles conflict or refer to unavailable tasks, Secretary offers the remaining valid title edits for manual review, even when automatic approval is on. After a translation request, “try again” can reopen the full translation dialog.

## AI task changes

- You can switch to Today, Calendar or another screen while Secretary is thinking. Return to AI for the reply. Secretary saves the question in encrypted chat storage before sending. After an interrupted session, check the restored text and reattach files before resending.
- **Review proposed changes** starts with all eligible edits selected. Use **Clear all** or **Select all** for larger batches. The 12-edit limit is gone. Shared context, eligible tasks and the model's response size still determine which tasks can be changed.
- To skip review, open **AI → Settings → Task approvals → Apply AI task changes automatically**. This is off by default and applies to future requests for that account on this device. Changes can sync to Sheets. Memory suggestions still require approval.
- **Undo last AI changes** reverses the latest supported planner batch during the current session if the affected tasks are unchanged and outside active focus.

## First week with Secretary

1. On **Today**, tap **Quick add** and try `Read tomorrow 14:00 25m #study`. Check the preview before saving. Turn off date recognition to keep the exact words. Use **Inbox** for ideas without a time or recurrence.
2. Swipe the shortcut row to reach **Week**, **Review** and **Minimal**. Open **Week** to check gaps and overlaps. Hold and drag a scheduled block to adjust its time. Calendar permission is optional. Secretary uses busy intervals from visible device calendars. Adding an event opens the Android calendar editor for review.
3. Open **Habits** to record quantities and run a routine. Use the task editor for checklists, tags, deadlines, dependencies and files. A linked file must remain available on the device.
4. Use the time and energy filters to pick something that fits. Set a focus preset or use the stopwatch. Automatic transitions require notification permission and stop after a long break.
5. Open **Review** at the end of the day to compare estimated and recorded time, then prepare tomorrow. Use **Organize** for bulk changes, archived tasks and trash.

### Upgrading and recovery

Export a JSON backup before upgrading and store it privately outside the app. Install an update signed with the same key as your installed copy. Uninstalling removes app data, including internal backups. After migration, the legacy JSON file remains unchanged and new edits go to Room. Older builds cannot read those edits.

Secretary keeps up to 14 verified daily snapshots on this device. The first read or save of a nonempty planner each day creates a snapshot. Restoring replaces the current planner. Backups containing device preferences also replace supported preferences, day priorities and focus history. Finish the active timer before restoring. Use JSON to transfer local-only details such as checklists and habit quantities between devices.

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
| AI workspace | Optional experimental ChatGPT sign-in, conversations, personal profile and reviewable planner and device actions. |
| Google Sheets | Optional authenticated two-way synchronization, conflict review and CSV import. |
| Widgets | Scrollable Today widget with shortcuts, completion and focus actions. |
| Appearance | Five color palettes, light/dark/system modes, Android 12+ Material You dynamic colors and 12 selectable launcher icons in v0.18.1. |

## Design

Secretary uses MiSans by Xiaomi for the app interface and falls back to Android for missing glyphs. The build retrieves the original variable font at a pinned revision and verifies its SHA-256 digest. The installed application works offline. See the [MiSans license](https://hyperos.mi.com/font/en/download/).

Focus uses a wide, animated progress line. Tap the expand icon for a black full-screen view of the countdown or a selected stopwatch task. Android controls rotation. The controls dim while running, and a tap on the background restores their brightness. Choose the sliders icon to adjust durations and focus options.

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

- JSON backups are unencrypted. They exclude sign-in credentials, AI chat history, app lock settings, running timers and file contents. The optional app lock uses device credentials or strong biometrics on Android 11 and newer.
- Online connections are optional. AI receives selected data categories. Task edits require review unless you enable automatic approval. ChatGPT sign-in is experimental and depends on eligibility and connectivity.
- Google Sheets synchronization is opt-in; conflicting edits require review. Background alarms and sync depend on Android permissions, power settings and connectivity.
- Some new controls are available only in English. Quick add recognizes common English, Japanese and Russian date expressions.

## Contributing

Use [Issues](https://github.com/waan271828/Secretary-/issues) to report bugs or request features. Include the app version, Android version, reproduction steps and a screenshot if relevant. Remove personal data before sharing.

[Version history](CHANGELOG.md) · [Source code](app/src/main/java/com/secretary/planner)

### Obsidian and morning routine (0.30.10)

Open **Today → Obsidian** or **Settings → Obsidian** to export the current agenda and tracked statistics to a Markdown file in an Android-accessible vault. Select a Markdown note to preview unchecked checklist items and import selected items into the Secretary inbox. No automatic vault sync, account access, or existing-note modification is performed. Re-exporting creates a new document via Android's file picker. Check-in notes remain private by default.

The Today screen includes focus time, recorded rest and completed task counts. Tap the card to see 7-day or 30-day history. Counts reflect task occurrence dates in the current history, not the actual time a checkbox was tapped.

The Daily routine opens on the first safe foreground visit after the configured morning hour (default 08:00). It combines check-in with the existing planner and feeds saved capacity into workload estimation. Keep the schedule or preview and apply changes. Configure the automatic prompt and hour in Settings → Planning & focus; Android notification permission is needed for background reminders.
