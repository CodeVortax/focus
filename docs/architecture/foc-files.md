# .foc file format (`v2`)

`.foc` and `.fcs` are the same container. Focus never trusts the extension: the **first bytes decide what the file is**.

## Sniffing

| Header | Kind | What Focus does |
|---|---|---|
| `%PDF` | PDF | Keeps a read grant and adds it to the PDF library |
| `ftyp` at byte 4, Matroska, Ogg, FLAC, ID3, FLV, RIFF AVI/WAVE, MP3 frame | Media | Keeps a read grant and adds a **Treat** card that plays it |
| Text starting with `{` and a `"focus"` key | JSON | Applied according to the key (below) |
| Anything else | Unknown | Rejected with a message |

JSON files over 2 MB are rejected. A reply wrapped in a Markdown code fence is accepted: the fence is stripped first.

## JSON kinds

The `"focus"` key picks the kind:

| `"focus"` | Applies |
|---|---|
| `"today"` | Subjects (`tasks` + background `queue`), `habit_anchors`, and day/time `blocks` |
| `"plan"` | Weekly `recurring` templates, future `scheduled` tasks, `habit_anchors`, day-filtered `blocks`, and `free_days` |
| `"config"` | Settings: gated apps, `blocks`, language |
| `"notes"` | Notes (a file with `"app": "focus-notes"` is accepted too) |
| `"lang"` | A [language pack](i18n.md#language-packs) |

All `v1` payloads remain 100% compatible with `v2`.

### Today (`v2`)

```json
{
  "focus": "today",
  "v": 2,
  "replace": false,
  "subjects": [
    {
      "name": "Physics",
      "color": "#4285F4",
      "minutes": 90,
      "reward": 15,
      "tasks": ["Chapter 4 problems"],
      "queue": ["Past paper 2019", "Review formulas"]
    }
  ],
  "habit_anchors": [
    {
      "title": "Medication & water",
      "time": "08:30",
      "tts": "Morning check-in. Take a sip of water and begin one small step.",
      "audioUri": ""
    }
  ],
  "blocks": [
    {
      "name": "Deep work",
      "from": "09:00",
      "to": "12:00",
      "days": ["SUN", "MON", "TUE", "WED", "THU"],
      "lock": true,
      "strict": false,
      "allow": ["calculator", "pdf"]
    }
  ]
}
```

- **One-Task Plate**: Focus displays only the single `ACTIVE` primary task per subject on the Home/Subject plate; items in `"queue"` (and additional entries beyond the first) are staged sequentially in the background queue (`QUEUED`) to avoid cognitive overload.
- A subject matching an existing card merges tasks cleanly unless `"replace": true` is specified.
- `"habit_anchors"` schedule exact-time reminders using Focus's TTS or custom human voice recording (`"audioUri"`).
- `blocks` support optional `"days"` (`["MON".."SUN"]`) and/or a specific `"date"` (`YYYY-MM-DD`).

### Plan (`v2`)

```json
{
  "focus": "plan",
  "v": 2,
  "replace": false,
  "recurring": [
    {
      "subject": "Math",
      "days": ["SUN", "MON", "TUE", "WED", "THU"],
      "task": "Daily homework",
      "minutes": 60,
      "reward": 10,
      "time": "16:00",
      "buffer": 10,
      "kind": "STUDY"
    }
  ],
  "scheduled": [
    {
      "date": "2026-12-07",
      "subject": "Physics",
      "task": "Ch.2 Lecture 1",
      "minutes": 90,
      "reward": 15,
      "time": "18:00"
    }
  ],
  "habit_anchors": [
    {
      "title": "Evening wind-down",
      "time": "21:30",
      "days": ["SUN", "MON", "TUE", "WED", "THU"],
      "tts": "Wrap up today's work and get ready to rest."
    }
  ],
  "blocks": [
    {
      "name": "Sleep lock",
      "from": "23:00",
      "to": "23:59",
      "days": ["SUN", "MON", "TUE", "WED", "THU"],
      "lock": true,
      "strict": true,
      "allow": ["phone", "clock"]
    }
  ],
  "free_days": ["2026-12-11"]
}
```

- `recurring[].days` accepts 3-letter day codes (`MON`..`SUN`). Recurring rules auto-populate Today at midnight via WorkManager (respecting `DayClock.startHour`).
- `recurring[].kind` can be `"STUDY"` (default), `"FIXED"` (classes/commute commitments shown on the Daily Path), or `"HABIT"`.
- `scheduled` binds tasks and custom treat rewards (`reward` minutes) to future `YYYY-MM-DD` dates.
- Unfinished tasks from previous days are rolled into a **Backlog Pool** instead of piling onto Today's plate, feeding at most 1 item back at a time.
- `free_days` flags low-commitment days used by **Next Free Slot** one-tap rescheduling.
- `blocks` are upserted by `(name, from, to)` so repeated imports update rather than duplicate windows; `"lock": false` renders as a calm scheduled event rather than a red app lock.

### Resetting & Partial Mutations (`v2`)

Both `"today"` and `"plan"` accept optional reset and partial edit fields before new entries are applied:

```json
{
  "focus": "plan",
  "v": 2,
  "clear_all": false,
  "clear": ["tasks", "plan", "blocks", "backlog"],
  "mutations": [
    { "op": "remove", "subject": "Math", "match": "Ch.1" },
    { "op": "replace", "subject": "Math", "match": "Homework", "new_task": "Homework Set B", "minutes": 45, "reward": 10 },
    { "op": "reschedule", "subject": "Physics", "match": "Lecture", "to_date": "2026-12-09", "time": "17:00" }
  ]
}
```

- `"clear_all": true` clears tasks, recurring rules, scheduled tasks, blocks, and backlog before importing.
- `"clear"` selectively resets `"tasks"`, `"plan"`, `"blocks"`, `"backlog"`, or `"all"`.
- `"mutations"` applies `"remove"`, `"replace"`, or `"reschedule"` (`to_date` or `to_days`) matched by `"subject"` and `"match"` keyword without wiping unrelated data.

### Config

```json
{ "focus": "config", "gated": ["youtube", "chrome"], "blocks": [], "lang": "ar" }
```

### Notes

```json
{ "focus": "notes",
  "notes": [ { "title": "Ideas", "text": "...", "labels": ["school"] },
             { "title": "To buy", "checklist": ["milk", "bread"] } ] }
```

Both native Focus backup fields (`"body"`, `"items": [{"t", "d"}]`, `"type"`) and simplified AI fields (`"text"`, `"checklist": [...]`, hex `"color"`, `"labels"`) are accepted. A note with `"checklist"` becomes a checklist note.

## Asking an AI to plan your day or week

Open **Import / Export (.foc)** and press **Copy AI prompt** — the built-in `v2` template teaches any external AI to output either `"today"` (with `tasks` + `queue` + `habit_anchors`) or `"plan"` (with `recurring` + `scheduled` + `blocks` + `free_days`) plus optional `"clear"` / `"mutations"`. Paste the reply under **Paste (from any AI)** and press **Import pasted**, or share the file straight into Focus.

## Exporting

Under **Export**: **Today .foc**, **Plan .foc**, **Config .foc**, **Notes .foc** and **Language template**.

## Source

- `data/Foc.kt`: `sniffBytes`, `kindOfText`, `parsePlanJson`, `parseTodaySubjects`, `parseHabitAnchors`, `dedupeUpsertBlocks`, `parseClearSpec`, `parseMutations`, `applyText`, `applyUri`, `exportToday`, `exportPlan`, `aiPrompt`.
- `data/NotesDb.kt`: `NotesParser.noteFromJson` dual-schema note JSON parser.
- `data/PlannerDb.kt`, `data/PlannerLogic.kt`, `data/PlannerEngine.kt`: Room storage, Daily Path timeline, Backlog smart rollover, and One-Task Plate coordination.
