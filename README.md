<div align="center">

# Focus Study Gate

**Study on purpose. Use your phone on purpose.**

A private, open-source Android app that turns your study plan into a reward system and puts a soft gate in front of the apps that eat your time.

[![Version](https://img.shields.io/badge/version-0.33.0--beta-4285F4?style=flat-square)](#install)
[![License: AGPL-3.0-only](https://img.shields.io/badge/license-AGPL--3.0--only-34A853?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](#install)
[![Internet](https://img.shields.io/badge/internet%20permission-none-2e8b57?style=flat-square)](PRIVACY.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](#tech-stack)

**English** · [العربية](README.ar.md)

[Features](#features) · [How it works](#how-it-works) · [Install](#install) · [Permissions](#permissions) · [Documentation](#documentation) · [Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md)

</div>

---

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="150" alt="Home with subjects and the treat bank">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="150" alt="The gate: What for?">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="150" alt="Strict Shorts mode">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="150" alt="A subject with its timer">
</p>
<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="150" alt="Tasks of a subject">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="150" alt="Usage screen">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="150" alt="Badges">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="150" alt="Games for short breaks">
</p>

## What is Focus?

Focus Study Gate (package `com.barq.focus`, called just "Focus" inside the app) is built on one idea: **finish your work first, then spend what you earned.**

You split your day into subjects with a **One-Task Plate**, background task queues, and generous timers. Each subject carries a reward, and finishing tasks fills a daily **treat bank** of minutes. You spend those minutes at the **gate** in front of distracting apps, on Shorts/Reels, or on the built-in player. When the bank is empty, the gate offers short free passes behind a countdown, or lets you leave.

Everything runs on your phone. There is no account, no server, and the manifest declares no internet permission.

## A new direction: Focus for ADHD

Focus was first built as a reward system: finish your work, then spend what you earned. It was designed from the outside, around what people say helps with studying and phone habits.

The author has since been told, by a therapist, that they have an ADHD pattern, and that explains why the app did not help as much as it should have. Rewards, streaks and strict gates assume motivation that is simply not there on a low-energy day, and they can add shame when a day goes wrong. So Focus is taking another turn: **from "earn it" to "just show me what to do now".**

The first step is the **Now** screen: one calm, full-colour screen with the block you are in, the time left and what comes next, plus a **Low-energy mode** that shrinks the task to "two minutes is enough". More steps are planned (a gentler first run, softer defaults, a colour-coded 7-day timetable you can export). See [Now screen](docs/guides/now-screen.md) and [the ADHD direction](docs/ideas/adhd-direction.md).

## Features

### Study, planning and rewards

| | |
|---|---|
| **One-Task Plate & Queue** | Each subject card shows only **one active primary task** on the dashboard to prevent cognitive overload; remaining tasks wait in a sequential queue and auto-advance as you finish. Long-press a card to edit, delete or change its media. |
| **Calendar & Daily Path** | Define weekly recurring templates (`MON`–`SUN`), schedule future date-bound tasks with custom rewards, inspect a glanceable Daily Path timeline (fixed commitments, commute/prep buffers, Habit Anchors, and open focus windows), and reschedule in one tap to **Tomorrow** or **Next free** day. |
| **Smart Midnight Rollover & Backlog** | WorkManager syncs recurring templates at midnight and moves stale unfinished tasks into a **Backlog Pool**, feeding only one item at a time back into the subject queue. |
| **Habit Anchors** | Exact-time daily or weekly reminders with custom spoken TTS prompts or personal audio clips. |
| **Treat bank & Piggy bank** | Each subject's reward is paid out as tasks are finished. Unspent treat time sweeps into a 7-day Piggy bank with level-based compound interest and Piggy Shields. See [Treat bank](docs/architecture/treat-bank.md) and [Projects and the piggy bank](docs/guides/projects-and-piggy.md). |
| **Weekly tasks & Spaced review** | Do weekly tasks any day (with early-finish multipliers from ×2 down to ×0.5 late), or schedule finished items back for 1/3/7-day spaced review. |
| **Parked thoughts & Events** | Capture a distracting idea straight into Notes without leaving the subject, and manage events/meetings with three urgency levels. |

### Phone control

| | |
|---|---|
| **Soft gate** | Choose which tracked apps (YouTube, Chrome, YouTube Music, VLC, Telegram, etc.) get the gate. Opening one shows a "what for?" overlay with a countdown, passes, and optional kind lines from **Study companion**. See [Gate and watcher](docs/architecture/gate-and-watcher.md). |
| **Not-free blocks** | Recurring or date-specific time windows (`days` filter supported) where only an allow-list of apps works. Optional strict mode removes the emergency override. |
| **Study launcher** | Optional Home replacement showing time, active timer, remaining plate, and only allowed apps — with **Allowed apps only under Home launcher** gating and strict Study lock mode. See [Study launcher](docs/guides/study-launcher.md). |
| **Multi-shape Focus Pill** | Top status-bar overlay pill for the running Focus timer, Focus music, and voice notes with cutout shapes (**Pill**, **Waterdrop**, **Center**, **V shape**), vertical offset tuning, and mini timer/music badges. |
| **Shorts / Reels counting** | Detects YouTube Shorts, Instagram Reels and TikTok, counts swipes, and lets you leave. See [Shorts detection](docs/architecture/shorts-detection.md). |
| **Safe leave** | **Leave** presses Back to exit most apps, but sends browsers Home so your tabs and history are kept. |
| **Strict Shorts mode** | Optional. The gate opens at once, with no "finish this one", and the only way on is a sentence you type by hand (paste is blocked). Can gray the screen while a feed is open. |
| **Usage screen** | Digital Wellbeing-style screen time for every app: week chart, donut, per-app list, hourly strip and day-by-day history. See [Usage screen](docs/guides/usage-screen.md). |

### Notes, reading, themes and media

- **Look & theme**: Seven built-in presets — including **Neon OLED** (pitch-black OLED with glowing neon frames), **Calm Sage**, **Midnight**, **Warm Paper**, **Ocean**, **Lavender**, and **Minimal Monochrome** — plus live preview and WCAG-checked JSON theme import/export. See [Look & theme](docs/guides/themes.md).
- **Notes** with text, checklists, rich formatting (H1-H3, bold, italic, underline, strikethrough, colours), labels, pin, archive, trash, search, backup, voice notes, and attachments (photos, videos, any file, links, linked notes) that you can drag to rearrange. See [Notes and PDF](docs/architecture/notes-and-pdf.md) and [Attachments](docs/guides/attachments.md).
- **PDF library and reader**, built in, or hand-off to Episteme Reader if you have it installed.
- **Embedded player** for treat videos, **treat series** with one token per episode and optional file locking ([Treat series](docs/guides/treat-series.md)), a **first-run guide**, and a **music player** with folders, artists, playlists, favourites, queue, A-B repeat, speed/pitch, sleep timer and equalizer. Playing audio shows a media notification picked up by phone-maker capsules (Realme Mini Capsule, Samsung Now Bar, Xiaomi Dynamic Island, Pixel) without stopping external players like YouTube Music or Spotify: see [Music notification](docs/guides/music-notification.md).

### Motivation

- Streaks, XP and levels.
- 46 badges, including 15 hidden "Honest Moments" ones (plain facts about a rough patch, never a judgment). See [Badges and XP](docs/guides/badges.md).
- 17 short games (including **Calm Breathing**) for breaks. See [Games](docs/guides/games.md).
- Four home-screen widgets: **Treat bank**, **Streak**, **Shorts**, and **Today** with a block per subject, plus a Quick Settings **Focus timer** tile. See [Widgets](docs/guides/widgets.md).

### Files and languages

- **`.foc` / `.fcs` files (`v2`)**: one container, and the file header decides what it is (video/audio, PDF, or JSON for `today`, weekly/date `plan`, `config`, `notes` or a language pack). See [.foc file format](docs/architecture/foc-files.md).
- **Plan with any AI**: copy the built-in v2 prompt template and share an AI's JSON reply straight into Focus, or connect with optional **Focus Study Mate** (`com.barq.focus.ai`). See [Study Mate](docs/guides/study-mate.md).
- **English, Arabic** (full right-to-left), **Russian, German and French** completely built in, plus importable language packs. See [Languages](docs/architecture/i18n.md).

## How it works

```
WatchService (foreground, polls UsageStats every second)
  -> learns the foreground app & updates Focus Pill / Widgets
  -> logs time per tracked app and background music
  -> app is gated?   -> Overlay: "what for?" + free pass / spend treat / leave
  -> inside a block or Study launcher lock? -> only allow-listed apps pass
MidnightRolloverWorker (WorkManager daily job)
  -> syncs weekly recurring templates & scheduled tasks -> rolls stale items to Backlog Pool
FocusAccessibility (YouTube, Instagram, TikTok + launcher lock)
  -> ShortsDetector decides "is this a short-form feed?"
  -> swipe counted (the page settles, then the video must really have changed)
Usage screen -> SysUsage (system usage events) when allowed, else Db
Store (preferences) + Db (usage log) + NotesDb + FocusPlannerDatabase (Room)
  -> everything local, nothing leaves the device
```

The full picture is in [Architecture overview](docs/architecture/overview.md).

## Install

> Focus is currently a **beta** (`0.33.0-beta`, version code 52). Requires **Android 8.0 (API 26)** or newer.

### Build from source

```bash
git clone <your-repository-url> focus
cd focus
# Android SDK required; local.properties must contain sdk.dir
gradle :app:assembleDebug :ai:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requirements: JDK 17, Android SDK platform 34, Gradle 8.7–9.3 (KSP). Termux and CI notes are in the [Building guide](docs/guides/building.md).

### First run

Focus guides you through grants on the home screen ("Setup needed"): **Usage access**, **Display over other apps**, and, for Shorts counting, the **Accessibility service**. Then set **Battery > Unrestricted** so your ROM does not kill the watcher. Details in [Setup guide](docs/guides/setup.md).

## Permissions

| Permission | Why Focus needs it |
|---|---|
| Usage access (`PACKAGE_USAGE_STATS`) | Learn which app is in the foreground, log time per app, and draw the Usage screen. |
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | Draw the gate overlay and Focus top pill on top of gated apps. |
| Accessibility service | Only for YouTube, Instagram, TikTok, and Study launcher lock enforcement: detect Shorts/Reels, count swipes, close apps when leaving. |
| Notification listener | Only to read active media sessions, so background music can be logged and displayed cleanly. |
| Notifications, foreground service, boot, wake lock | Run the watcher, timers, Habit Anchors and reminders reliably. |
| Microphone (`RECORD_AUDIO`) | Voice notes, only when you press record. |
| Audio / storage read | The music player and media imports. |
| Kill background processes | Close leftovers when you choose Leave. |

**There is no internet permission.** Every permission is explained in [Permissions](docs/guides/permissions.md) and the [privacy policy](PRIVACY.md).

## Tech stack

- Kotlin 1.9.24 (KSP `1.9.24-1.0.20`), Jetpack Compose (BOM 2024.06.00), Material 3
- Room `2.6.1` (`focus_planner.db`) & WorkManager `2.9.1` (midnight template sync & rollover)
- AndroidX Media3 1.3.1 (ExoPlayer, UI, MediaSession)
- Android `PdfRenderer` for the built-in PDF reader
- Local storage only: preferences, Room/SQLite, private files
- Android Gradle Plugin 8.5.2, JDK 17, min SDK 26, target SDK 34
- Split GitHub Actions workflows for debug builds, signed release builds, and automatic release tagging

## Project layout

```
app/src/main/java/com/barq/focus/
  data/      Store, Db, NotesDb, PlannerDb (Room), PlannerLogic, PlannerEngine,
             Usage, Foc (v2), I18n, Strings*, Game, Events, Music, Apps, Support
  service/   WatchService, MidnightRolloverWorker, Overlay, Pill, FocusAccessibility,
             ShortsDetector, Reminders, Alerts, Notifier, Music, Widgets, BootReceiver
  ui/        Compose screens: Home, HomeLayouts, CalendarScreen, Subject, Timer, Notes,
             Pdf, Music, Games, Trophies, Log (Usage), ThemeScreen, LauncherActivity,
             Setup, Import
  ui/theme/  Colour, type, ThemeConfig (JSON presets + Neon OLED), Neon (glow modifiers)
ai/          Focus Study Mate: a separate, optional app (com.barq.focus.ai) that is the only part with internet access
docs/        Architecture and guides (start at docs/README.md)
```

## Documentation

| Topic | Page |
|---|---|
| Index of all docs | [docs/README.md](docs/README.md) |
| Architecture overview | [docs/architecture/overview.md](docs/architecture/overview.md) |
| Gate and watcher | [docs/architecture/gate-and-watcher.md](docs/architecture/gate-and-watcher.md) |
| Shorts/Reels detection | [docs/architecture/shorts-detection.md](docs/architecture/shorts-detection.md) |
| Treat bank | [docs/architecture/treat-bank.md](docs/architecture/treat-bank.md) |
| `.foc` file format (`v2`) | [docs/architecture/foc-files.md](docs/architecture/foc-files.md) |
| Languages and RTL | [docs/architecture/i18n.md](docs/architecture/i18n.md) |
| Notes, PDF, voice | [docs/architecture/notes-and-pdf.md](docs/architecture/notes-and-pdf.md) |
| Setup guide | [docs/guides/setup.md](docs/guides/setup.md) |
| Permissions | [docs/guides/permissions.md](docs/guides/permissions.md) |
| Building | [docs/guides/building.md](docs/guides/building.md) |
| Look & theme (Neon OLED + JSON) | [docs/guides/themes.md](docs/guides/themes.md) |
| Study launcher | [docs/guides/study-launcher.md](docs/guides/study-launcher.md) |
| Now screen (low-energy timetable) | [docs/guides/now-screen.md](docs/guides/now-screen.md) |
| The ADHD direction | [docs/ideas/adhd-direction.md](docs/ideas/adhd-direction.md) |
| Badges and XP | [docs/guides/badges.md](docs/guides/badges.md) |
| Projects and the piggy bank | [docs/guides/projects-and-piggy.md](docs/guides/projects-and-piggy.md) |
| Widgets | [docs/guides/widgets.md](docs/guides/widgets.md) |
| Usage screen | [docs/guides/usage-screen.md](docs/guides/usage-screen.md) |
| Games | [docs/guides/games.md](docs/guides/games.md) |
| Focus Study Mate (optional AI app) | [docs/guides/study-mate.md](docs/guides/study-mate.md) |
| Privacy policy | [PRIVACY.md](PRIVACY.md) |
| Credits and third-party notices | [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) |

## Contributing

Issues and pull requests are welcome. Short-form detection depends on YouTube, Instagram and TikTok screen IDs that change without notice, so reports with captured IDs are especially useful. See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Focus is free software under the **GNU Affero General Public License v3.0 only** (`AGPL-3.0-only`). See [LICENSE](LICENSE). Every source file carries the header in [docs/LICENSE_HEADER.txt](docs/LICENSE_HEADER.txt).

## Credits

The notes module follows the feature set of [NotallyX](https://github.com/Crustack/NotallyX) (forked from [Notally](https://github.com/OmGodse/Notally)); PDFs can be opened in [Episteme Reader](https://github.com/Aryan-Raj3112/episteme), a separate app that is not bundled; the Shorts detector and gate screen follow [Nudge](https://github.com/astraedus/nudge); game ideas come from [formulas-games](https://github.com/GuillaumeFalourd/formulas-games). The code in this repository is an independent implementation. Full details: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
