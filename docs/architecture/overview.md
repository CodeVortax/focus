# Architecture overview

Focus is a local-first Android app (`:app`, package `com.barq.focus`) written in Kotlin with Jetpack Compose. It has no backend and no network permission in `:app`. An optional separate sibling module (`:ai`, package `com.barq.focus.ai`) hosts Focus Study Mate for users who bring their own AI API key.

## Layers

```
ui/        Compose screens + ui/theme (ThemeConfig presets, Neon glow modifiers).
           Read and write through Store / Db / NotesDb / PlannerEngine.
service/   Long-lived pieces: WatchService, MidnightRolloverWorker (WorkManager),
           Overlay, Pill, FocusAccessibility, Reminders, Alerts, Widgets, MusicService.
data/      Persistence, rules and formats: Store, Db, NotesDb, PlannerDb (Room),
           PlannerLogic, PlannerEngine, Usage, Foc (v2), I18n, Game, Events, Music, Apps.
```

`ui/` never talks to Android system services for monitoring; `service/` does. They meet in `data/`.

## Runtime components

| Component | Type | Role |
|---|---|---|
| `MainActivity` | Activity (`singleTask`) | Hosts `FocusApp`; receives `.foc`/`.fcs` files and shared text |
| `LauncherActivity` | Activity (optional `HOME`) | Hosts the minimalist Study launcher and allowed-apps Home experience |
| `WatchService` | Foreground service (`specialUse`) | Polls foreground app every second, logs usage, shows gate, block and Pill overlays |
| `MidnightRolloverWorker` | `WorkManager` periodic job | Auto-populates Today from recurring rules and moves stale unfinished tasks to Backlog |
| `FocusAccessibility` | Accessibility service | Scans YouTube, Instagram and TikTok for short-form feeds and enforces launcher lock |
| `MediaListener` | Notification listener | Exists only so Android lets Focus read active media sessions |
| `MusicService` | Media session service | Background playback for the built-in music player |
| `TimerReceiver`, `ReminderReceiver` | Broadcast receivers | Timer alarms, Habit Anchor TTS/audio alerts, event and nudge reminders |
| `TreatWidget`, `StreakWidget`, `ShortsWidget`, `TodayWidget`, `TimerWidget`, `PiggyWidget` | App widgets | Home-screen counters, running countdown and today's subjects. See [Widgets](../guides/widgets.md) |
| `BootReceiver` | Broadcast receiver | Restarts the watcher and schedules WorkManager rollover after reboot |

## Navigation

`FocusApp` is a state machine with a back stack over `screen`: `home`, `subject`, `timer`, `calendar`, `notes`, `note`, `player`, `pdfs`, `pdf`, `import`, `music`, `games`, `trophies`, `log` (the Usage screen), `schedule`, `events`, `projects`, `piggy`, `theme`, `setup`, and `about`. Back returns to the previous screen in the stack. The active timer survives process death: `FocusApp` reopens the card whose id is stored as `activeCardId`.

## Storage

| What | Where |
|---|---|
| Settings, cards, tasks, blocks, gated apps, treat bank, daily counters, theme JSON, language packs | `Store` (SharedPreferences) |
| Hybrid calendar templates, future `scheduled_tasks`, backlog items, and `daily_logs` | `FocusPlannerDatabase` (Room SQLite file `focus_planner.db`) |
| Usage log (`app`, `music`, `shorts` rows with start, end, reason, swipe count) | `Db`, SQLite file `focus.db`, table `usage` |
| Whole-phone screen time for the Usage screen | Not stored: rebuilt on demand from system usage events (`SysUsage`) |
| Notes | `NotesDb`, SQLite file `notes.db` |
| Events and meetings | SharedPreferences file `focus_events` |
| Voice notes | Private `voice/` folder, AAC `.m4a` |
| Imported PDFs and treat media | Referenced by URI with a persisted read grant; the files are not copied |

Nothing is uploaded anywhere. See the [privacy policy](../../PRIVACY.md).

## Data flow for one gated visit

1. `WatchService.step()` reads new `UsageEvents` and updates the foreground package.
2. If the app is tracked, a row is opened in `usage`. Returning within 90 s merges into the same row.
3. If the app is in the gated set and no pass is active, `Overlay` is shown with the available choices.
4. A choice calls `grant(pkg, reason, minutes)`, which records the reason on the row and starts a pass. Treat choices also call `store.spend(...)`.
5. When the pass expires the next tick shows the gate again with the title "Time's up".

Details: [Gate and watcher](gate-and-watcher.md).

## Design rules

- **Fail open.** The detector and the watcher swallow exceptions; a failed scan means "not Shorts", never a crash.
- **Cheap first.** The Shorts detector tries direct id lookups before any tree walk, and the walk has a node budget.
- **Local only.** No dependency pulls in networking.
- **One header, one licence.** Every source file carries the AGPL-3.0-only header in [`LICENSE_HEADER.txt`](../LICENSE_HEADER.txt).
