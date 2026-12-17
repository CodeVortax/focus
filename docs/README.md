# Focus documentation

Start here. Every page is a plain Markdown file, so you can read it on GitHub or in any editor.

**Languages:** English (this folder) · [العربية: README.ar.md](../README.ar.md) · [سياسة الخصوصية](../PRIVACY.ar.md)

## Architecture

How the app is built and why.

| Page | What it covers |
|---|---|
| [Overview](architecture/overview.md) | Layers, processes, storage and data flow |
| [Gate and watcher](architecture/gate-and-watcher.md) | `WatchService`, the overlay, free passes, not-free blocks |
| [Shorts and Reels detection](architecture/shorts-detection.md) | Accessibility service, detector signals, swipe counting, root mode |
| [Treat bank](architecture/treat-bank.md) | How minutes are earned and spent, weekly multipliers |
| [`.foc` file format (`v2`)](architecture/foc-files.md) | Header sniffing and the v1/v2 JSON schemas (`today`, `plan`, `config`, `notes`, `lang`) |
| [Languages and RTL](architecture/i18n.md) | Built-in Arabic, Russian, German and French, language packs, translating with an AI |
| [Notes, PDF and voice](architecture/notes-and-pdf.md) | Notes model, PDF library and reader, voice notes |

## Guides

Task-oriented pages for users and contributors.

| Page | What it covers |
|---|---|
| [Setup](guides/setup.md) | First run, grants, battery settings, tuning |
| [Permissions](guides/permissions.md) | Every manifest permission and the reason for it |
| [Building](guides/building.md) | Local build, Termux, CI |
| [Look & theme](guides/themes.md) | Seven presets (including Neon OLED), live preview and JSON import/export |
| [Study launcher](guides/study-launcher.md) | Optional Home app, allowed-apps Home gate and Study lock |
| [Now screen](guides/now-screen.md) | The block you are in right now, in its own colour, with a Low-energy mode |
| [Badges and XP](guides/badges.md) | Streaks, levels, all 46 badges (including 15 Honest Moments) |
| [Projects and the piggy bank](guides/projects-and-piggy.md) | Timed project sessions, 7-day savings interest and Piggy Shields |
| [Games](guides/games.md) | The 17 break games (including Calm Breathing) |
| [Widgets](guides/widgets.md) | The four home-screen widgets and how they refresh |
| [Attachments](guides/attachments.md) | Photos, files, recordings, links, arrange mode |
| [Treat series](guides/treat-series.md) | Episode tokens and locking |
| [Music notification](guides/music-notification.md) | Lock screen, Focus Pill and status-bar capsules on Realme, Samsung, Xiaomi, Pixel |
| [First-run guide](guides/first-run.md) | The welcome tour |
| [Usage screen](guides/usage-screen.md) | Week chart, donut, hourly strip, where the numbers come from |
| [Focus Study Mate](guides/study-mate.md) | Optional separate AI companion (`com.barq.focus.ai`) |

## Ideas and direction

| Page | What it covers |
|---|---|
| [The ADHD direction](ideas/adhd-direction.md) | Why Focus is taking another turn, the design rules, and what comes next |
| [Study Mate bridge](ideas/study-mate-bridge.md) | How Focus and Study Mate talk to each other |

## Project files

- [Privacy policy](../PRIVACY.md)
- [Changelog](../CHANGELOG.md)
- [Contributing](../CONTRIBUTING.md)
- [Credits and third-party notices](../THIRD_PARTY_NOTICES.md)
- [License header used in every source file](LICENSE_HEADER.txt)
