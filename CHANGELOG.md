# Secretary — version history

Historical release notes below describe each release at its time, not current limitations.

## v1.0.0 — First stable Android release

- Download a signed APK and its SHA-256 checksum from [GitHub Releases](https://github.com/waan271828/Secretary-/releases/tag/v1.0.0).
- Test alarms respect pending snoozes and missed alarms. Real alarms take priority if the system delivers both together.
- Automatic transitions now follow the phase you completed, including manually selected breaks.
- Focus shows exact time totals, highlights the selected task, formats dates in your language and filters out expired series with a past end date.
- See the [release notes](docs/releases/1.0.0.md) and [user guide](docs/guide.md) for setup and upgrade instructions.

## v0.35.0 — Color and settings

- Preview nine palettes in Appearance & language. Ocean returns alongside a brighter Aurora, Turquoise, orange Sunset, pink and gold Sunrise, reflective Silver, Forest, Lava and Star.
- Existing Lagoon selections become Turquoise. Sunset and Silver keep their saved selections. Choosing any palette switches off wallpaper colors.
- Full-screen panels extend behind the status bar with light or dark icons. Touch feedback now uses the same selected style as language and appearance.

## v0.34.0 — Focus and type

- MiSans by Xiaomi throughout the interface with native fallback for missing characters.
- A centered timer, animated line and labeled controls replace the circular dial. Select the current phase to switch between focus and breaks. Set durations under the sliders icon.
- The black full-screen clock follows system rotation, dims during a session and also supports the stopwatch. Closing the display keeps the session active.
- Bottom tabs use spring feedback and an accent indicator without the gray tap overlay.

## v0.33.1 — Floating controls

- Scroll the agenda behind the current task and bottom navigation. Keep the first and last rows fully reachable.
- Keep the AI composer and suggestions in step with the keyboard as it opens and closes.
- Find task tools, daily routines, progress and preferences in labeled groups in More.
- Round the in-app icon family and move the palette light across the whole screen. Android's reduced motion setting still applies.

## v0.33.0 — Sleep and alarms

- Record nights and naps, set a wake alarm and start the day with a check-in and plan.
- Added palette lighting, a moving composer and a slicing motion for completed tasks.

## v0.32.0 — New look and touch feedback

- A shared visual style for light, dark and system modes, all five accent palettes and Android dynamic colors. Removed the Ocean glass shortcut. Saved color choices are kept.
- Today combines daily progress, focus and rest in one card. Refined the calendar, timer, workspace, editors, widgets and AI message field.
- Choose Off, Essential or Full in Settings → Appearance & language → Touch feedback. Android controls the physical response. Timer alarms remain separate.
- Protect later edits and habit progress when undoing a completion. Validate restored timer settings, handle invalid saved cycles and avoid pausing a newly started break on a late tap.
- Use the selected palette on the first frame. Fit long timer values to narrow windows and avoid pinning tall cards on compact screens.

## v0.31.0 — Motion and touch feedback

- Buttons and chips compress on contact. Tabs glide between destinations, and the calendar and guide follow the direction of travel.
- Swipe a task right to complete or reopen it, or left for more options. The card resists near the limit and gives a tactile cue when releasing will perform the action. Drag back to cancel.
- Watch the checkmark draw, the remaining tasks settle and the daily percentage follow its ring.
- The play symbol turns into pause bars. Focus rings and the full-screen progress line move toward each second boundary. Timing, alarms and saved session data are unchanged.
- Updated the Android smoke tests for long-press actions and the focus review dialog.

## v0.30.12 — Startup guide
- A short first-launch walkthrough with skippable steps, previous/next navigation and saved completion.
- Replay the guide from Settings; keep the morning planning dialog and incoming shortcuts from interrupting it.
- Existing installations are not forced through onboarding.

## v0.30.11 — Plan confirmation and motion
- Apply a daily plan even when protected work exhausts the budget; no unnecessary task changes.
- More consistent spring transitions, button and menu press feedback, swipe movement, and animated focus controls.
- Correct estimated-task counts, stable preview item identities, and reject stale check-in snapshots.

## v0.30.10 — Morning routine and Obsidian
- Obsidian Markdown export and reviewed task import.
- Today statistics shortcut and completed-task counts by day.
- Unified morning check-in and planning with adjustable reminder hour and optional notification.

## v0.30.9 — Agenda actions

- Complete breaks from the coffee icon. Use Skip to pass a break or cancel a task occurrence without crediting completion.
- Long-press a card to open its options with haptic feedback.

## v0.30.8 — Adaptive breaks and fullscreen focus

- Bring the adaptive Break card and daily planning changes into the latest Secretary version.

## v0.30.7 — Fullscreen focus display

- Show the timer edge to edge with smoother Manrope numerals, a slim progress line and compact controls.

## v0.30.6 — Agenda and postponed tasks

- Keep one occurrence when a snoozed copy moves onto a scheduled day in its series.
- Offer to review and remove older possible duplicates from the agenda.
- List reminders alongside tasks and habits in time order.

## v0.30.5 — Focus display and task picker

- Use pure black, hide system bars, keep the running countdown awake and support manual rotation.
- Group tasks by schedule, show missed dates and keep today’s work at the top of search results.

## v0.30.4 — Recurring work and homework

- Keep a missed occurrence in Overdue until the next scheduled slot. Use the missed date for completion, skip, suggestions and AI backlog actions.
- Avoid duplicating a recurring task when postponing onto an existing occurrence.
- Schedule homework preparation before its submission deadline in the editor, AI proposals and daily and weekly planning.

## v0.30.3 — More reliable title translation

- Recognize short follow-ups such as “now” after a task translation discussion and offer the full title translation dialog.
- Combine repeated renames for one series. Keep valid title edits available for manual review when other entries are invalid or conflict.
- Save a failure message in chat when planner validation rejects a batch.

## v0.30.2 — Secretary AI controls

- Manage task schedules, habits, goals, check-ins, categories, reference lists, trash and archive through AI proposals.
- Add reviewed commands for focus, navigation, settings, sync and file pickers, plus optional full task context.
- Rename recurring tasks and reminders without changing dates, alerts, history or recurrence.
- Translate eligible titles across the planner in one operation with review and undo.

## v0.30.1 — AI conversations and approvals

- Keep requests active across tabs and save unfinished questions in encrypted conversation storage.
- Remove the 12-action cap, preselect eligible edits and add selection controls.
- Add optional automatic approval for task edits with the same validation and undo as manual changes.

## v0.30.0 — Everyday planning

- Capture tasks by typing, voice or template. Preview dates, times, duration and tags before saving.
- Plan around busy times, drag scheduled blocks, filter suggestions by time and energy, and review actual focus time.
- Add checklists, dependencies, file links and deadlines. Organize multiple tasks, edit one repeat, archive and recover deleted tasks.
- Track routines and habit quantities, set period targets and pause habits for vacation.
- Add timer controls, quiet hours, focus presets, shortcut widgets and optional device authentication.
- Migrate the planner to transactional Room snapshots and retain up to 14 local daily backups. Export selected device settings and focus history with the planner.
- Keep calendar integration optional and preserve the existing Google Sheets format. New local metadata travels in JSON backups.

## v0.29.2 — Daily reliability

- Skip a single repeat from Today or Calendar and undo it. Search descriptions, categories and scheduled dates in the task library.
- Recover undelivered task alarms up to an hour late and morning briefings within their three-hour window.
- Keep a failed save available for retry or JSON export across activity recreation while the process lives. Backup filenames now include the date.
- Keep drafts valid when Sheets only acknowledges a write. Reject AI edits to reminders and excluded tasks.
- Reduce repeated calendar work and record only changed dates plus counts in new audit entries. Task completion history stays intact.

## v0.25.1 — Daily planning and sync fixes

- Complete or reopen one-off tasks from the task library, including completed items without a date. Scroll through filters on narrow screens.
- Keep the first completed occurrence of a repeating task in its history while leaving the series open. Postponed homework retains its original list.
- Preserve pending edits and deletions when importing CSV. Repeated imports recognize tasks originally created on the phone.
- Continue background synchronization from the exact state saved to disk, including its audit history. A queue of conflicts no longer prevents later items from syncing.
- Count scheduled recovery in weekly capacity, advance Today after midnight, and offer current dates when rescheduling the backlog.
- Route focus notifications to the timer, exclude completed one-off tasks from its picker, and consume widget shortcuts once.
- Offer Today and Tomorrow when moving a task. Recognize postponed reminders as new time slots and handle alarms delivered shortly after midnight.
- Move file imports and exports off the UI thread. Pause refresh during backup confirmation and guard against stale deletes after resuming.
- Detect a task changed by sync while its editor was open. Restore the audit history belonging to the selected backup.

## v0.25.0 — Adaptive planning

Use check-ins, focus records and existing commitments to estimate remaining capacity and suggest flexible work to move. Automatic moves and proactive alerts are optional.

## v0.24.1 — Widgets, focus and AI attachments
Remember explicit account/Sheets endpoint-specific automatic memory approval, refresh on foreground entry and before first chat after account switch. Focus/rest use configured durations; minimalist transparent play control and nearby check-in. Rest supports existing short/long cycles. Restyle Today widget, add interactive Pomodoro countdown, new task and check-in shortcuts, and daily progress widget; use native RemoteViews with gradient backgrounds and actual timer/task data. Add user-selected JPEG/PNG/WebP, PDF and UTF-8 text attachments to AI requests; 4 files, 4 MB each, 8 MB total, text files up to 100 KB; attachment bytes not kept in chat archive. Model/provider compatibility and device behavior need live verification.

## v0.24.0 — Goals & projects
Compact grouped workspace, AI settings, settings hub and chat history, with overflow menus and neutral text. Refine Today control spacing and simplify timer play control. Add projects with explicit task links, milestones, target dates, notes and archive; extend time goals with optional task links while preserving legacy category-based progress. Persist in local planner backup, include selected goals in AI context and use goal/task links as planner tie-breakers. Project metadata is local; linked task rows retain existing Sheets sync. Device verification pending.

## v0.23.2 — Ocean glass design
Reference-inspired Today header, glass buttons and cards, dark Ocean theme, luminous gradient focus ring, working 10/25/50-minute presets and configured break, actual focus totals and observed streak. Open focus retains stopwatch and finish action. Existing theme choices and dynamic palettes remain; select Ocean glass in Appearance for reference colors. Native gradient layers and borders, not live blur. Device verification pending.

## v0.23.1 — Settings continuity and launcher fixes
Centralize account-scoped AI context in observable shared state and write ordinary context settings at each edit rather than on a cancellable effect. Build AI requests from the current selection and explicitly approved session-only Sheets rows; expose whether shared memory is enabled and report fetch failures. Use atomic launcher component switching on Android 13+, restore the stored selection on start, add a default reset button, and verify component state. Chat settings Back returns directly to chat. Both Today planning shortcuts respect Day focus, and turning off proactive suggestions hides legacy suggestions too. Device verification pending.

## v0.23.0 — Proactive Secretary
Unified settings hub with dedicated AI, planning, appearance, notifications and storage pages; AI settings are accessible from More and the chat shortcut. In-process shared-memory approval survives navigation, without automatic sharing or cross-account reuse. Blue ribbon on white is the default launcher/package icon; all notification channels use a monochrome ribbon plus the full-color icon. Existing optional launcher variants remain. Local deadline, workload, recovery and priority suggestions provide actionable shortcuts and per-day dismissal. Optional 06:00–12:00 daily briefing uses local tasks, no automatic AI calls, and obeys notification permissions. Device verification pending.

## v0.22.2 — Focus-aware planning shortcut
Today opens Adaptive week directly when Day focus is enabled; the daily planner stays available in standard mode and through the existing schedule overview. Back returns to the originating screen rather than opening an unrelated daily planner. Includes v0.22.1 AI fixes. Device verification pending.

## v0.22.1 — AI usability and undo fixes
Ignore sync-only row metadata and undated anchor normalization in guarded AI undo, retain current sync baseline on restored tasks, and add regression tests for synced create/update undo. Hide navigation while the AI keyboard is visible and consume Scaffold padding before IME padding. Render common Markdown formatting in current and saved chat responses. Shared Sheets memory checkbox now opens the explicit fetch/review flow, rather than remaining disabled. Device verification pending.

## v0.22.0 — Intelligent AI
Opt-in AI context now includes the next seven days and 14-day tracked work/recovery observations separately from estimates. Add weekly plan and insights quick actions, reviewed memory suggestions saved to the encrypted personal profile, and guarded undo of the last approved AI task batch during the current app session. Active focus tasks are excluded from modifications; stale undo is refused. Existing profiles and chats remain compatible. Tests cover context, memory and undo. Device and live AI verification pending.

## v0.21.3 — Clear daily planner actions
Remove duplicate Preview button. Always display Apply plan in the preview header, disabling it when no flexible task can be scheduled. Explain whether eligible tasks are absent, protected work consumes the budget, or remaining capacity is insufficient. Show a success notification after applying a plan. Device verification pending.

## v0.21.2 — Planner navigation and explanations
Daily and weekly planning now open as real activity destinations rather than dialogs. A fixed header and independently measured LazyColumn form/preview provide scrolling, including when the keyboard is visible. Preview explains protected tasks, proposed additions and deferred tasks, shows zero-change plans clearly, and distinguishes weekly priority selections from date changes. Protect active focus tasks during daily scheduling. Added regression coverage for full work budgets and active task protection. Device verification pending.

## v0.21.1 — Accessible layouts
Use a shared bounded full-screen editor with persistent header actions for Day priorities and all preference panels; daily and weekly planners now use the same bounded content container and scrollable bodies without nested Scaffold bars. Add bottom scroll clearance and a viewport cap for task editing. Redesign navigation with independent full-width labels and a spring-driven icon-only selection pill; labels no longer clip to circles. Device verification pending.

## v0.21.0 — Advanced Personal Analytics
Seven- and thirty-day reports distinguish actual timer/manual work and recovery from current task estimates. Completed Pomodoro and break phases and open-ended sessions receive separate records; existing focus totals remain intact. Manual work/recovery logs support deletion, concentration is optional in check-ins, and correlation estimates require seven paired observed days and varying values. Goal-area attribution and Day Focus comparison use current local task/settings metadata. Untracked time is unknown; no retrospective session reconstruction. Session log remains local with timer preferences; check-ins remain in planner backups. AI check-in context includes concentration only when selected; tracked session context is not yet shared. Added analytics regression tests. Device verification pending.

## v0.20.3 — Accessible planner actions
Move Preview, Apply and Adjust into the fixed top app bar in daily and weekly planners, eliminating reliance on the clipped bottom action bar. Keep adjustment and empty-plan exit actions within the preview. System Back returns to planner settings before closing. Remove duplicate bottom save action in the task editor and use a prominent header Save button. Device verification pending.

## v0.20.2 — Typography and motion
Redesigned timer settings with one navigation action, compact grouped controls and a Save button in the header. Bundled Manrope variable typography with platform glyph fallback. Shared motion curves and springs for navigation indicator, screen and panel entrances, date transitions, task completion and placement, expandable section arrows, FAB and both focus controls. System animation scale remains respected. Physical device verification pending.

## v0.20.1 — Layout and planning fixes
Fit full-screen dialogs within Android system bars and keyboard; give timer settings a prominent top Save action. Apply the inset correction to the task editor and both planners. Preserve active focus tasks during weekly planning, retain manually selected priorities on days without new assignments, warn about workload from unassigned tasks left in place, and provide clear empty-plan actions. Disable daily replanning of past dates. Added regression coverage for protected active tasks and retained workload. Device verification pending.

## v0.20.0 — Adaptive Planning 2.0
Seven-day, date-only planning with one or two priorities per day, energy and sleep-aware work capacity, recovery reserves, deadline warnings, review and stale-preview protection. Timed appointments, reminders and recurring tasks are unchanged. Day focus priorities are saved locally. Timer settings are accessible from Today and Focus, including Day Focus; changing a paused timer resets its current phase. Active timer task reassignment is blocked. Foreground sync/import changes now enter the task audit; reminders no longer count toward basic work suggestions. Added weekly planner regression tests. Device verification pending.

## v0.19.1 — AI workspace
Minimal AI chat, context settings, ten-chat/ten-day retention and a separate task audit history.

## v0.19.0 — Day focus
One or two manually chosen priorities and an open-ended stopwatch.

## v0.18.7 — Tasks and reminders
Separate reminder semantics and improved play/pause animation.

## v0.18.1 — Orbit Flow
Circular gradient timer, floating navigation, rounded tasks, five palettes and twelve selectable launcher icons. Existing dynamic colors remain available. Build verification pending.

## Original release documentation
A native Android personal planner built with Kotlin and Jetpack Compose. Android 8+.

## Features
- Offline tasks, calendar, recurring tasks, goals, check-ins and planned-time statistics.
- Safe Google Sheets CSV import and refresh with review of new and changed tasks. Local edits and deletions are protected; the source sheet is not modified.
- English (default) and Japanese UI; user-entered task text is preserved.
- Light, dark and system themes; Material You dynamic colors on Android 12+.
- Pomodoro focus timer with adjustable intervals, pause/resume, session history and optional task association. Inspired by the independently developed [Tomato](https://github.com/nsh07/Tomato) app.
- Material 3 motion: animated screen transitions, task completion feedback, strikethrough, task reordering, undo, haptics, and animated focus progress.
- JSON backup for planner data, including imported-task deletion markers.
- Full-screen Material 3 task editor with native date/time pickers, quick duration and category chips, recurrence interval and weekday controls.
- Optional authenticated Google Sheets refresh over HTTPS, on demand or on app launch; Android Keystore encrypted token.
- Ordered background persistence and lightweight rendering transitions; CI distributes a non-debuggable release APK signed with the same permanent certificate.

## Build and install
JDK 17, Android SDK 35, Gradle 8.9: `gradle :app:assembleDebug`.
Download the Secretary-release-apk artifact from GitHub Actions and extract app-release.apk.
CI builds use a persistent signing key. Export a backup and uninstall the old debug-signed version once when migrating to the permanent certificate. Subsequent updates signed with that certificate preserve app data.

## Limitations
CSV refresh is one-way; conflicting local versions are kept. Deletions recorded before v0.4 cannot be reconstructed. Google Sheets can also be refreshed directly through the optional read-only [Apps Script connector](integration/google-apps-script/README.md). Two-way synchronization and ChatGPT sign-in are not implemented.
The focus timer stores its deadline locally and reconciles on reopening; background alerts and Android Live Updates are future work. Timer preferences and history are local, separate from planner JSON backups.

## CI signing
Configure repository Actions secrets `SECRETARY_KEYSTORE_BASE64` (Base64-encoded PKCS#12 keystore, alias `secretary`) and `SECRETARY_KEYSTORE_PASSWORD` (the store and key password). Never commit either value. Keep an offline backup of the keystore and password. Run the Build Secretary APK workflow after adding the secrets. The workflow fails rather than distributing an APK with a temporary key when secrets are missing.

## Two-way sync (v0.7)
Opt-in task writes using the v2 Apps Script connector, persistent pending changes, optimistic conflict checks and soft deletes. See the [connector instructions](integration/google-apps-script/README.md). Goals, check-ins and timer history remain local. Conflicts require manual intervention; no automatic last-writer-wins.

## v0.8 — Task library and sync visibility
Search Japanese titles or English translations, browse source lists, filter active/completed/recurring tasks, and open task details from the library. Conflict review shows changed field values rather than a generic summary. The sync toolbar indicates pending changes or conflicts. Auto-sync runs while the app UI is open, including periodic refreshes and bounded retry backoff. No new Apps Script deployment is required. The library treats recurring series as active even if an individual occurrence is complete.

## v0.9 — Separate reference lists
Only the original タスク (Tasks) and 宿題 (Homework) lists, plus ordinary local tasks, appear in planning, calendar, task search, focus selection and productivity metrics. Other imported lists are accessible through the toolbar Lists icon. Browse, search within a collection, create, edit, check off and delete entries without scheduling them; source list names and IDs are preserved during sync. Existing list entries are not migrated or rewritten. Empty collections with no local entries cannot be discovered by the v2 connector after app restart; new collection creation is not supported. Existing Apps Script v2 deployment remains compatible.

## v0.10 — List management
Create empty reference collections, rename their display labels without changing source IDs, delete (hide) and restore entire collections, and manage list metadata offline. Task and homework lists remain protected. The catalog is backed up in local JSON. With the updated Apps Script, metadata syncs to a separate Secretary List Catalog sheet; original task-row list names are deliberately retained as stable source labels. Conflicts can be reviewed in Lists. Old v2 deployments still sync task entries; collection metadata remains pending locally until the script is updated. No direct Google Tasks writes.

## v0.13 — Android integration and adaptive planning
Includes manual reference-list order (local and JSON backup), a Today home-screen widget with completion of the first pending task, opt-in task notifications and focus alerts, optional exact-alarm access, and opt-in network-constrained WorkManager sync. Periodic sync is approximate (15 minutes or longer), skips an active activity and uses compare-and-save to protect local edits. Conflicts are preserved for foreground review. The local daily planner ranks flexible one-off tasks by deadline and priority, reduces the chosen work budget on low-energy days, avoids timed appointments and inserts recovery breaks. Changes require a preview and confirmation; repeating tasks and completed history are not rescheduled. No new Apps Script deployment beyond v0.10 is required. Force-stop and Android battery restrictions can delay or suppress background work and alarms.

## v0.13.1 — Device feedback fixes
The Today widget adapts its visible task rows to launcher height, displays a completion control beside each task, and follows system light/dark and Android 12+ wallpaper colors. The focus timer creates a new alarm-audio notification channel with vibration and includes a test sound and Android channel settings. Alarm volume and Android notification/DND settings still govern playback. Daily planning uses a full-screen editor and preview, correctly counts explicitly short fixed tasks, labels unknown durations as 30-minute estimates and gives a clear explanation and adjustment action when no additional tasks fit. No existing tasks are changed without confirmation.

## v0.15 — Experimental ChatGPT connection
Implements the documented local-project Sign in with ChatGPT dynamic registration flow with an ephemeral 127.0.0.1 callback, PKCE S256, state and nonce checks, verified RS256 identity signatures, separate Android Keystore-encrypted registrations, model discovery, token refresh, sign-out/revocation and a fixed test prompt via streaming Responses API. No API key is required by this flow; availability depends on OpenAI account eligibility and consent. The prototype intentionally rejects unsupported signing algorithms, never sends planner data and does not yet implement AI task writes or conversational history. Credentials are excluded from planner JSON backups. Browser callbacks must be completed while Secretary remains alive. See https://developers.openai.com/siwc/token-sharing-open-source/sign-in and https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference. No changes to the Sheets connector.

## v0.15.1 — Authentication diagnostics
The sign-in code exchange starts only after the user returns from the browser to the resumed activity. Network errors identify the request stage and official host, without including authorization codes, tokens, account identifiers, or task data. A standalone unauthenticated connectivity test checks system DNS and HTTPS for auth.openai.com and api.openai.com. HTTP 401 on the model probe is expected. No DNS overrides, custom proxy, or TLS bypass is used. Live sign-in still needs device testing.

## v0.16 — AI workspace and scrollable widget
The Today widget uses a native scrollable collection for every unfinished scheduled task today. Per-row completion, a 15-minute postponement for one-off tasks, and starting a focus session when the timer is idle are available. Toolbar shortcuts open task creation, Focus and AI or explicitly request a sync. Recurring series are never moved by the quick postponement action. Widget actions use the existing compare-and-save protection; in multi-window with Secretary active, edits may require retrying in the app. The AI workspace uses the selected account and model with streamed, non-stored Responses requests. Only explicitly selected data categories and a bounded in-session conversation are sent. No raw source rows, check-in notes or credentials are included in prompts. AI can propose up to 12 new or updated unfinished one-off tasks; the user selects changes to apply and stale updates are rejected. Goal, reference-list and recurring-series edits and destructive actions are not supported. No new connector deployment is required.

## v0.17 — Persistent AI memory and goal-aware planning
AI conversations are saved locally in an Android Keystore-encrypted archive per authenticated identity, independent of Google Sheets and task backups. Create, reopen, rename, inspect and delete saved conversations (20 chats, 40 turns each; no silent eviction). The editable personal profile covers long-term priorities, routines, constraints, planning preferences and user-entered memories. Profile and prior conversation turns are only transmitted when explicitly selected; the latter is limited to the last four turns and may include earlier shared data. No ChatGPT account history or memory is imported. Proposals remain session-only and must be explicitly approved; they are never replayed from stored chats. Local deletion does not erase data already sent to OpenAI. The offline planner offers goal-aware tie-breaking using unfinished goal-area progress, without overriding deadline or priority. AI goal planning is available via a shortcut selecting task and goal categories. No new Apps Script update required.

## v0.17.1 — Shared Sheets memory
A separate authenticated connector action reads enabled rows from Secretary Memory. Open AI and load shared memory to review the exact data before selecting it for model requests. Nothing is sent merely by loading the tab. It remains a session snapshot, so reload after spreadsheet edits. The local encrypted personal profile is independent. Update the existing Apps Script deployment; existing URL and token stay valid. No personal profile data is stored in this repository.

## v0.18 — Flow visual redesign
The Today view puts progress, work/rest remaining, the next task and the compact schedule first. Completed tasks, backlog and suggestions are expandable. Main destinations are Today, Calendar, Focus, AI and More; Goals, Statistics, reference lists, task library, device and settings screens remain accessible. The toolbar keeps sync, search and reference lists. Static color palettes (blue, violet, teal, rose and graphite) are available alongside Android dynamic colors and light/dark mode. Task density is configurable. Existing data, signing, task mutations, encrypted AI storage and Google Sheets protocol are unchanged. This release uses the existing launcher icon; alternate launcher icons are not yet implemented.
