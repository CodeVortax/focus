/*
 * Focus: focus, notes and study tools for Android
 * Copyright (C) 2026 MR.English2008
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, version 3 only.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.barq.focus.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * .foc / .fcs v2: one container, the HEADER decides what it is.
 *  - binary header: video/audio -> treat card, %PDF -> library
 *  - JSON with {"focus": "today" | "plan" | "config" | "notes" | "lang" | "timetable"} -> applied accordingly
 */
object Foc {
    enum class Kind { TODAY, PLAN, CONFIG, NOTES, LANG, TIMETABLE, MEDIA, PDF, UNKNOWN }

    private val PALETTE = listOf(0xFF00E5FF, 0xFF34A853, 0xFF4285F4, 0xFFB388FF).map { it.toInt() }

    data class ParsedHabitAnchor(
        val title: String,
        val timeHm: String,
        val daysMask: Int,
        val date: String,
        val ttsPrompt: String,
        val audioUri: String,
        val minutes: Int,
        val reward: Int,
    )

    data class ParsedTodaySubject(
        val name: String,
        val minutes: Int,
        val reward: Int,
        val colorHex: String,
        val tasks: List<String>,
        val queue: List<String>,
    )

    data class ParsedPlan(
        val replace: Boolean,
        val recurring: List<RecurringRuleEntity>,
        val scheduled: List<ScheduledTaskEntity>,
        val habitAnchors: List<ParsedHabitAnchor>,
        val freeDays: List<String>,
    )

    data class ClearSpec(
        val clearTasks: Boolean = false,
        val clearPlan: Boolean = false,
        val clearBlocks: Boolean = false,
        val clearBacklog: Boolean = false,
    ) {
        val any get() = clearTasks || clearPlan || clearBlocks || clearBacklog
    }

    data class FocMutation(
        val op: String, // "remove" | "replace" | "reschedule"
        val subject: String,
        val match: String,
        val newTask: String = "",
        val minutes: Int? = null,
        val reward: Int? = null,
        val timeHm: String? = null,
        val toDate: String? = null,
        val toDaysMask: Int? = null,
    )

    fun sniffBytes(b: ByteArray): Kind {
        fun s(off: Int, str: String) = b.size >= off + str.length && String(b, off, str.length, Charsets.ISO_8859_1) == str
        val mkv = b.size >= 4 && b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte()
        val mp3 = b.size >= 2 && b[0] == 0xFF.toByte() && (b[1].toInt() and 0xE0) == 0xE0
        return when {
            s(0, "%PDF") -> Kind.PDF
            s(4, "ftyp") || mkv || s(0, "OggS") || s(0, "fLaC") || s(0, "ID3") || s(0, "FLV") ||
                (s(0, "RIFF") && (s(8, "AVI ") || s(8, "WAVE"))) || mp3 -> Kind.MEDIA
            else -> Kind.UNKNOWN
        }
    }

    fun kindOfText(t: String): Kind {
        val s = stripCodeFence(t).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (!s.startsWith("{")) return Kind.UNKNOWN
        return try {
            val o = JSONObject(s)
            when (o.optString("focus")) {
                "today" -> Kind.TODAY
                "plan" -> Kind.PLAN
                "config" -> Kind.CONFIG
                "notes" -> Kind.NOTES
                "lang" -> Kind.LANG
                "timetable" -> Kind.TIMETABLE
                else -> if (o.optString("app") == "focus-notes") Kind.NOTES else Kind.UNKNOWN
            }
        } catch (_: Exception) { Kind.UNKNOWN }
    }

    private fun stripCodeFence(raw: String): String {
        val t = raw.trim()
        if (!t.startsWith("```")) return t
        val firstNl = t.indexOf('\n')
        val body = if (firstNl >= 0) t.substring(firstNl + 1) else t.removePrefix("```json").removePrefix("```")
        return body.removeSuffix("```").trim()
    }

    // ---------------------------------------------------------------- pure JSON helpers (JVM testable)
    fun parseDaysArray(arr: JSONArray?): Int {
        if (arr == null) return 0
        val tokens = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        return PlannerLogic.parseDaysMask(tokens)
    }

    fun parseTodaySubjects(o: JSONObject): List<ParsedTodaySubject> {
        val subs = o.optJSONArray("subjects") ?: return emptyList()
        val out = ArrayList<ParsedTodaySubject>(subs.length())
        for (i in 0 until subs.length()) {
            val s = subs.optJSONObject(i) ?: continue
            val name = s.optString("name").trim()
            if (name.isEmpty()) continue
            val tl = s.optJSONArray("tasks")
            val ql = s.optJSONArray("queue")
            val tasks = if (tl != null) (0 until tl.length()).map { tl.optString(it).trim() }.filter { it.isNotEmpty() } else emptyList()
            val queue = if (ql != null) (0 until ql.length()).map { ql.optString(it).trim() }.filter { it.isNotEmpty() } else emptyList()
            out += ParsedTodaySubject(
                name = name,
                minutes = s.optInt("minutes", 60).coerceIn(5, 600),
                reward = s.optInt("reward", 10).coerceIn(0, 600),
                colorHex = s.optString("color", ""),
                tasks = tasks,
                queue = queue,
            )
        }
        return out
    }

    fun parseHabitAnchors(arr: JSONArray?): List<ParsedHabitAnchor> {
        if (arr == null) return emptyList()
        val out = ArrayList<ParsedHabitAnchor>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", o.optString("task")).trim()
            val time = o.optString("time", o.optString("at")).trim()
            if (title.isEmpty()) continue
            out += ParsedHabitAnchor(
                title = title,
                timeHm = if (PlannerLogic.parseHmMinutes(time) != null) time else "",
                daysMask = parseDaysArray(o.optJSONArray("days")),
                date = o.optString("date").trim().takeIf { PlannerLogic.parseDate(it) != null } ?: "",
                ttsPrompt = o.optString("tts").trim(),
                audioUri = o.optString("audioUri", o.optString("audio")).trim(),
                minutes = o.optInt("minutes", 15).coerceIn(5, 240),
                reward = o.optInt("reward", 5).coerceIn(0, 120),
            )
        }
        return out
    }

    fun parsePlanJson(o: JSONObject): ParsedPlan {
        val recurring = ArrayList<RecurringRuleEntity>()
        val recArr = o.optJSONArray("recurring")
        if (recArr != null) {
            for (i in 0 until recArr.length()) {
                val r = recArr.optJSONObject(i) ?: continue
                val subject = r.optString("subject").trim()
                val task = r.optString("task").trim()
                if (subject.isEmpty() || task.isEmpty()) continue
                val mask = parseDaysArray(r.optJSONArray("days"))
                val rawKind = r.optString("kind", RuleKind.STUDY).uppercase(java.util.Locale.US)
                val kind = when (rawKind) {
                    RuleKind.FIXED -> RuleKind.FIXED
                    RuleKind.HABIT -> RuleKind.HABIT
                    else -> RuleKind.STUDY
                }
                val hm = r.optString("time").trim().takeIf { PlannerLogic.parseHmMinutes(it) != null } ?: ""
                recurring += RecurringRuleEntity(
                    subject = subject,
                    daysCsv = PlannerLogic.maskToCsv(mask),
                    daysMask = mask,
                    task = task,
                    minutes = r.optInt("minutes", 60).coerceIn(5, 600),
                    reward = r.optInt("reward", 10).coerceIn(0, 600),
                    timeHm = hm,
                    bufferMin = r.optInt("buffer", 0).coerceIn(0, 180),
                    kind = kind,
                    ttsPrompt = r.optString("tts").trim(),
                    audioUri = r.optString("audioUri", r.optString("audio")).trim(),
                    enabled = r.optBoolean("enabled", true),
                )
            }
        }

        val scheduled = ArrayList<ScheduledTaskEntity>()
        val schArr = o.optJSONArray("scheduled")
        if (schArr != null) {
            for (i in 0 until schArr.length()) {
                val t = schArr.optJSONObject(i) ?: continue
                val date = t.optString("date").trim()
                val subject = t.optString("subject").trim()
                val task = t.optString("task").trim()
                if (PlannerLogic.parseDate(date) == null || subject.isEmpty() || task.isEmpty()) continue
                val hm = t.optString("time").trim().takeIf { PlannerLogic.parseHmMinutes(it) != null } ?: ""
                scheduled += ScheduledTaskEntity(
                    date = date,
                    subject = subject,
                    task = task,
                    minutes = t.optInt("minutes", 60).coerceIn(5, 600),
                    reward = t.optInt("reward", 10).coerceIn(0, 600),
                    timeHm = hm,
                    bufferMin = t.optInt("buffer", 0).coerceIn(0, 180),
                    status = TaskStatus.QUEUED,
                    isHabitAnchor = t.optBoolean("habit", false),
                    ttsPrompt = t.optString("tts").trim(),
                    audioUri = t.optString("audioUri", t.optString("audio")).trim(),
                    sortOrder = i,
                )
            }
        }

        val anchors = parseHabitAnchors(o.optJSONArray("habit_anchors"))
        val freeDays = o.optJSONArray("free_days")?.let { a ->
            (0 until a.length()).map { a.optString(it).trim() }.filter { PlannerLogic.parseDate(it) != null }
        } ?: emptyList()

        return ParsedPlan(
            replace = o.optBoolean("replace", false),
            recurring = recurring,
            scheduled = scheduled,
            habitAnchors = anchors,
            freeDays = freeDays,
        )
    }

    fun dedupeUpsertBlocks(existing: List<Block>, incoming: List<Block>, replace: Boolean = false): List<Block> {
        fun key(b: Block) = "${b.name.trim().lowercase()}|${b.startMin}|${b.endMin}"
        val out = ArrayList<Block>()
        val seen = HashSet<String>()
        if (!replace) {
            for (b in existing) {
                val k = key(b)
                if (seen.add(k)) out += b
            }
        }
        for (b in incoming) {
            val k = key(b)
            val idx = out.indexOfFirst { key(it) == k }
            if (idx >= 0) {
                out[idx] = b.copy(id = out[idx].id)
            } else if (seen.add(k)) {
                out += b
            }
        }
        return out
    }

    fun parseClearSpec(o: JSONObject): ClearSpec {
        if (o.optBoolean("clear_all", false)) {
            return ClearSpec(clearTasks = true, clearPlan = true, clearBlocks = true, clearBacklog = true)
        }
        val arr = o.optJSONArray("clear") ?: return ClearSpec()
        var tasks = false; var plan = false; var blocks = false; var backlog = false
        for (i in 0 until arr.length()) {
            when (arr.optString(i).trim().lowercase()) {
                "all" -> { tasks = true; plan = true; blocks = true; backlog = true }
                "tasks", "today" -> tasks = true
                "plan", "recurring", "scheduled" -> plan = true
                "blocks" -> blocks = true
                "backlog" -> backlog = true
            }
        }
        return ClearSpec(tasks, plan, blocks, backlog)
    }

    fun parseMutations(arr: JSONArray?): List<FocMutation> {
        if (arr == null) return emptyList()
        val out = ArrayList<FocMutation>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val op = m.optString("op").trim().lowercase()
            if (op !in setOf("remove", "replace", "reschedule")) continue
            val subject = m.optString("subject").trim()
            val match = m.optString("match").trim()
            if (subject.isEmpty() && match.isEmpty()) continue
            val validTime = if (m.has("time")) {
                m.optString("time").trim().let { if (it.isEmpty() || PlannerLogic.parseHmMinutes(it) != null) it else null }
            } else null
            val validDate = if (m.has("to_date")) {
                m.optString("to_date").trim().takeIf { PlannerLogic.parseDate(it) != null }
            } else null
            val toDays = m.optJSONArray("to_days")?.let { parseDaysArray(it) }
            out += FocMutation(
                op = op,
                subject = subject,
                match = match,
                newTask = m.optString("new_task").trim(),
                minutes = if (m.has("minutes")) m.optInt("minutes").coerceIn(5, 600) else null,
                reward = if (m.has("reward")) m.optInt("reward").coerceIn(0, 600) else null,
                timeHm = validTime,
                toDate = validDate,
                toDaysMask = toDays,
            )
        }
        return out
    }

    // ---------------------------------------------------------------- import
    fun applyText(ctx: Context, raw: String): String {
        val text = stripCodeFence(raw).trimStart('\uFEFF')
        return try {
            when (kindOfText(text)) {
                Kind.TODAY -> applyToday(ctx, JSONObject(text), "today")
                Kind.PLAN -> applyPlan(ctx, JSONObject(text))
                Kind.CONFIG -> applyConfig(ctx, JSONObject(text))
                Kind.NOTES -> trf("Imported %d notes", NotesDb.get(ctx).importJson(text))
                Kind.LANG -> applyLang(ctx, JSONObject(text))
                Kind.TIMETABLE -> applyTimetable(ctx, JSONObject(text))
                else -> tr("Not a Focus file. It must be JSON with a \"focus\" header (today, plan, config, notes, lang or timetable).")
            }
        } catch (e: Exception) {
            trf("Could not read it: %s", e.message ?: "?")
        }
    }

    fun applyUri(ctx: Context, uri: Uri): String {
        val cr = ctx.contentResolver
        val head = ByteArray(16)
        val n = try { cr.openInputStream(uri)?.use { it.read(head) } ?: -1 } catch (_: Exception) { -1 }
        if (n <= 0) return tr("Could not read that file.")
        val name = displayName(ctx, uri)
        return when (sniffBytes(head.copyOf(n))) {
            Kind.PDF -> {
                keep(ctx, uri)
                Store(ctx).upsertPdf(PdfEntry(uri.toString(), name.removeSuffix(".pdf"), 0, 0))
                trf("Added PDF to your library: %s", name)
            }
            Kind.MEDIA -> {
                keep(ctx, uri)
                val store = Store(ctx)
                val cards = store.cards()
                store.saveCards(
                    cards + FocusCard(
                        System.currentTimeMillis(), name.substringBeforeLast('.'), CardType.TREAT,
                        PALETTE[cards.size % 4], 40, media = uri.toString()
                    )
                )
                trf("Added a treat card: %s", name)
            }
            else -> {
                val bytes = try { cr.openInputStream(uri)?.use { it.readBytes() } } catch (_: Exception) { null }
                if (bytes == null || bytes.size > 2_000_000) tr("Could not read that file.")
                else applyText(ctx, String(bytes, Charsets.UTF_8))
            }
        }
    }

    private fun keep(ctx: Context, uri: Uri) {
        try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
    }

    fun displayName(ctx: Context, uri: Uri): String {
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: "file"
            }
        } catch (_: Exception) {}
        return uri.lastPathSegment ?: "file"
    }

    private fun parseColor(s: String, def: Int): Int =
        try { android.graphics.Color.parseColor(s) } catch (_: Exception) { def }

    private fun parseHm(s: String): Int? = PlannerLogic.parseHmMinutes(s)

    private fun applyBlocks(ctx: Context, arr: JSONArray?, replace: Boolean = false): Int {
        if (arr == null) return 0
        val store = Store(ctx)
        val out = ArrayList<Block>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val s = parseHm(o.optString("from")) ?: continue
            val e = parseHm(o.optString("to")) ?: continue
            val allow = HashSet<String>()
            o.optJSONArray("allow")?.let { a -> for (k in 0 until a.length()) allow.addAll(Apps.resolve(ctx, a.optString(k))) }
            val lock = o.optBoolean("lock", false)
            val daysMask = parseDaysArray(o.optJSONArray("days"))
            val date = o.optString("date").trim().takeIf { PlannerLogic.parseDate(it) != null } ?: ""
            out.add(
                Block(
                    id = System.currentTimeMillis() + i,
                    name = o.optString("name", "Block"),
                    startMin = s,
                    endMin = e,
                    lock = lock,
                    strict = o.optBoolean("strict", false),
                    allowed = if (lock && allow.isEmpty()) Apps.defaultAllowed(ctx) else allow,
                    daysMask = daysMask,
                    date = date,
                )
            )
        }
        store.saveBlocks(dedupeUpsertBlocks(store.blocks(), out, replace))
        com.barq.focus.service.PreEventNudger.rescheduleAsync(ctx)
        return out.size
    }

    private fun executeClearSpec(ctx: Context, spec: ClearSpec, todayIso: String) {
        if (!spec.any) return
        val store = Store(ctx)
        if (spec.clearBlocks) {
            store.saveBlocks(emptyList())
        }
        if (spec.clearTasks) {
            val updated = store.cards().map { c ->
                if (c.type == CardType.STUDY) c.copy(items = emptyList()) else c
            }
            store.saveCards(updated)
        }
        runBlocking(Dispatchers.IO) {
            val db = FocusPlannerDatabase.get(ctx)
            val taskDao = db.scheduledTasks()
            val ruleDao = db.recurringRules()
            if (spec.clearTasks && spec.clearPlan && spec.clearBacklog) {
                ruleDao.deleteAll()
                taskDao.deleteAll()
            } else {
                if (spec.clearTasks) {
                    taskDao.deleteStudyForDate(todayIso)
                    taskDao.deleteHabitsForDate(todayIso)
                }
                if (spec.clearPlan) {
                    ruleDao.deleteAll()
                    taskDao.deleteStudyFromDate(todayIso)
                }
                if (spec.clearBacklog) {
                    taskDao.deleteBacklog()
                }
            }
        }
    }

    private fun executeMutations(ctx: Context, mutations: List<FocMutation>, todayIso: String): Int {
        if (mutations.isEmpty()) return 0
        var applied = 0
        val store = Store(ctx)
        val cards = store.cards().toMutableList()
        var cardsDirty = false

        fun matches(subj: String, taskText: String, m: FocMutation): Boolean {
            val sOk = m.subject.isEmpty() || subj.equals(m.subject, ignoreCase = true)
            val tOk = m.match.isEmpty() || taskText.contains(m.match, ignoreCase = true)
            return sOk && tOk
        }

        runBlocking(Dispatchers.IO) {
            val db = FocusPlannerDatabase.get(ctx)
            val taskDao = db.scheduledTasks()
            val ruleDao = db.recurringRules()

            for (m in mutations) {
                var hit = false
                val openTasks = taskDao.getAllOpen()
                for (t in openTasks) {
                    if (!matches(t.subject, t.task, m)) continue
                    when (m.op) {
                        "remove" -> {
                            taskDao.deleteById(t.id)
                            hit = true
                        }
                        "replace" -> {
                            taskDao.update(
                                t.copy(
                                    task = m.newTask.ifEmpty { t.task },
                                    minutes = m.minutes ?: t.minutes,
                                    reward = m.reward ?: t.reward,
                                    timeHm = m.timeHm ?: t.timeHm,
                                )
                            )
                            hit = true
                        }
                        "reschedule" -> {
                            val newDate = m.toDate ?: PlannerLogic.addDays(maxOf(t.date, todayIso), 1)
                            val openOnTarget = taskDao.getOpenForSubject(newDate, t.subject).filter { !it.isHabitAnchor && it.id != t.id }
                            val newStatus = if (!t.isHabitAnchor && openOnTarget.none { it.status == TaskStatus.ACTIVE }) {
                                TaskStatus.ACTIVE
                            } else {
                                TaskStatus.QUEUED
                            }
                            taskDao.update(
                                t.copy(
                                    date = newDate,
                                    status = newStatus,
                                    timeHm = m.timeHm ?: t.timeHm,
                                    minutes = m.minutes ?: t.minutes,
                                    reward = m.reward ?: t.reward,
                                )
                            )
                            if (t.status == TaskStatus.ACTIVE && t.date != newDate) {
                                val left = taskDao.getOpenForSubject(t.date, t.subject).filter { !it.isHabitAnchor }
                                if (left.none { it.status == TaskStatus.ACTIVE }) {
                                    left.firstOrNull { it.status == TaskStatus.QUEUED }?.let { taskDao.update(it.copy(status = TaskStatus.ACTIVE)) }
                                }
                            }
                            hit = true
                        }
                    }
                }

                val rules = ruleDao.getAll()
                for (r in rules) {
                    if (!matches(r.subject, r.task, m)) continue
                    when (m.op) {
                        "remove" -> {
                            ruleDao.deleteById(r.id)
                            hit = true
                        }
                        "replace" -> {
                            val nextMask = m.toDaysMask ?: r.daysMask
                            ruleDao.update(
                                r.copy(
                                    task = m.newTask.ifEmpty { r.task },
                                    minutes = m.minutes ?: r.minutes,
                                    reward = m.reward ?: r.reward,
                                    timeHm = m.timeHm ?: r.timeHm,
                                    daysMask = nextMask,
                                    daysCsv = PlannerLogic.maskToCsv(nextMask),
                                )
                            )
                            hit = true
                        }
                        "reschedule" -> {
                            if (m.toDaysMask != null || m.timeHm != null || m.minutes != null || m.reward != null) {
                                val nextMask = m.toDaysMask ?: r.daysMask
                                ruleDao.update(
                                    r.copy(
                                        daysMask = nextMask,
                                        daysCsv = PlannerLogic.maskToCsv(nextMask),
                                        timeHm = m.timeHm ?: r.timeHm,
                                        minutes = m.minutes ?: r.minutes,
                                        reward = m.reward ?: r.reward,
                                    )
                                )
                                hit = true
                            }
                            if (m.toDate != null) {
                                val open = taskDao.getOpenForSubject(m.toDate, r.subject).filter { !it.isHabitAnchor }
                                if (!taskDao.existsBySubjectAndTask(m.toDate, r.subject, r.task)) {
                                    taskDao.upsert(
                                        ScheduledTaskEntity(
                                            date = m.toDate,
                                            subject = r.subject,
                                            task = m.newTask.ifEmpty { r.task },
                                            minutes = m.minutes ?: r.minutes,
                                            reward = m.reward ?: r.reward,
                                            timeHm = m.timeHm ?: r.timeHm,
                                            bufferMin = r.bufferMin,
                                            status = if (open.none { it.status == TaskStatus.ACTIVE }) TaskStatus.ACTIVE else TaskStatus.QUEUED,
                                            isHabitAnchor = r.kind == RuleKind.HABIT,
                                            ttsPrompt = r.ttsPrompt,
                                            audioUri = r.audioUri,
                                            sourceRuleId = r.id,
                                        )
                                    )
                                }
                                hit = true
                            }
                        }
                    }
                }

                // Also update matching legacy FocusCard items
                for (ci in cards.indices) {
                    val c = cards[ci]
                    if (c.type != CardType.STUDY) continue
                    if (m.subject.isNotEmpty() && !c.title.equals(m.subject, ignoreCase = true)) continue
                    val nextItems = ArrayList<Item>(c.items.size)
                    var cardChanged = false
                    for (item in c.items) {
                        if (!matches(c.title, item.text, m)) {
                            nextItems += item
                            continue
                        }
                        when (m.op) {
                            "remove" -> { cardChanged = true; hit = true }
                            "replace" -> {
                                nextItems += item.copy(text = m.newTask.ifEmpty { item.text })
                                cardChanged = true; hit = true
                            }
                            "reschedule" -> {
                                val moveAway = m.toDate == null || m.toDate != todayIso
                                if (!moveAway) nextItems += item else { cardChanged = true; hit = true }
                            }
                        }
                    }
                    if (cardChanged) {
                        cards[ci] = c.copy(items = nextItems)
                        cardsDirty = true
                    }
                }
                if (hit) applied++
            }
        }

        if (cardsDirty) store.saveCards(cards)
        return applied
    }

    private fun applyToday(ctx: Context, o: JSONObject, what: String): String {
        val store = Store(ctx)
        val todayIso = PlannerLogic.todayIso(startHour = store.dayStartHour)
        val clearSpec = parseClearSpec(o)
        executeClearSpec(ctx, clearSpec, todayIso)
        val mutationsApplied = executeMutations(ctx, parseMutations(o.optJSONArray("mutations")), todayIso)

        val cards = store.cards().toMutableList()
        var newCards = 0
        var tasks = 0
        var queuedTotal = 0
        val parsedSubjects = parseTodaySubjects(o)

        for ((i, sub) in parsedSubjects.withIndex()) {
            val allSubjTasks = sub.tasks.ifEmpty { sub.queue.take(1) }
            val idx = cards.indexOfFirst { it.type == CardType.STUDY && it.title.equals(sub.name, true) }
            if (idx >= 0) {
                val c = cards[idx]
                val base = if (o.optBoolean("replace", false)) emptyList() else c.items
                val have = base.map { it.text.lowercase() }.toSet()
                val add = allSubjTasks.filter { it.lowercase() !in have }.map { Item(it, false, paid = true) }
                cards[idx] = c.copy(items = base + add, minutes = sub.minutes, reward = sub.reward)
                tasks += add.size
            } else {
                cards.add(
                    FocusCard(
                        System.currentTimeMillis() + i, sub.name, CardType.STUDY,
                        parseColor(sub.colorHex, PALETTE[cards.size % 4]), sub.minutes,
                        allSubjTasks.map { Item(it, false, paid = true) }, reward = sub.reward
                    )
                )
                newCards++; tasks += allSubjTasks.size
            }
        }
        store.saveCards(cards)

        // Stage primary + background queue items + habit anchors into Room so One-Task Plate tracks them seamlessly.
        val anchors = parseHabitAnchors(o.optJSONArray("habit_anchors"))
        runBlocking(Dispatchers.IO) {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            for (sub in parsedSubjects) {
                val combined = (sub.tasks + sub.queue).distinctBy { it.lowercase() }
                if (combined.isEmpty()) continue
                val existingOpen = dao.getOpenForSubject(todayIso, sub.name).filter { !it.isHabitAnchor }
                var hasActive = existingOpen.any { it.status == TaskStatus.ACTIVE }
                for ((idxOrder, label) in combined.withIndex()) {
                    if (dao.existsBySubjectAndTask(todayIso, sub.name, label)) continue
                    val status = if (!hasActive) {
                        hasActive = true
                        TaskStatus.ACTIVE
                    } else {
                        queuedTotal++
                        TaskStatus.QUEUED
                    }
                    dao.upsert(
                        ScheduledTaskEntity(
                            date = todayIso,
                            subject = sub.name,
                            task = label,
                            minutes = sub.minutes,
                            reward = sub.reward,
                            status = status,
                            sortOrder = existingOpen.size + idxOrder,
                        )
                    )
                }
            }
            for (h in anchors) {
                val useDate = h.date.ifBlank { todayIso }
                if (!dao.existsBySubjectAndTask(useDate, "Habit", h.title)) {
                    dao.upsert(
                        ScheduledTaskEntity(
                            date = useDate,
                            subject = "Habit",
                            task = h.title,
                            minutes = h.minutes,
                            reward = h.reward,
                            timeHm = h.timeHm,
                            status = TaskStatus.QUEUED,
                            isHabitAnchor = true,
                            ttsPrompt = h.ttsPrompt,
                            audioUri = h.audioUri,
                            sortOrder = PlannerLogic.parseHmMinutes(h.timeHm) ?: 0,
                        )
                    )
                }
            }
            PlannerEngine.scheduleHabitAnchorsForToday(ctx, todayIso, dao.getForDate(todayIso))
        }

        val blocks = applyBlocks(ctx, o.optJSONArray("blocks"), o.optBoolean("replace", false))
        var notes = 0
        val na = o.optJSONArray("notes")
        if (na != null) {
            val db = NotesDb.get(ctx)
            for (i in 0 until na.length()) {
                val n = na.optJSONObject(i) ?: continue
                db.save(NotesParser.noteFromJson(n))
                notes++
            }
        }
        // optional timetable section: absent in every older file, so nothing changes for them
        o.optJSONObject("timetable")?.let { t ->
            val doc = TimetableParser.parse(t)
            if (!doc.isEmpty) {
                Store(ctx).timetableJson = TimetableParser.write(doc, TimetableParser.parseTicks(t)).toString()
                Store(ctx).mergeTimetableTicks(TimetableParser.parseTicks(t))
            }
        }

        return when {
            mutationsApplied > 0 && parsedSubjects.isEmpty() ->
                trf("Applied %d schedule updates and %d blocks", mutationsApplied, blocks)
            queuedTotal > 0 || anchors.isNotEmpty() ->
                trf("Imported for %s: %d subjects, %d queued, %d blocks, %d anchors", tr(what), newCards, tasks + queuedTotal, blocks, anchors.size)
            else ->
                trf("Imported for %s: %d new subjects, %d tasks, %d blocks, %d notes", tr(what), newCards, tasks, blocks, notes)
        }
    }

    private fun applyPlan(ctx: Context, o: JSONObject): String {
        val store = Store(ctx)
        val todayIso = PlannerLogic.todayIso(startHour = store.dayStartHour)
        val clearSpec = parseClearSpec(o)
        executeClearSpec(ctx, clearSpec, todayIso)
        val mutationsApplied = executeMutations(ctx, parseMutations(o.optJSONArray("mutations")), todayIso)

        val parsed = parsePlanJson(o)
        var insertedRules = 0
        var insertedScheduled = 0

        runBlocking(Dispatchers.IO) {
            val db = FocusPlannerDatabase.get(ctx)
            val ruleDao = db.recurringRules()
            val taskDao = db.scheduledTasks()
            val logDao = db.dailyLogs()

            for (r in parsed.recurring) {
                if (ruleDao.findDuplicate(r.subject, r.task, r.daysMask) == null) {
                    ruleDao.upsert(r)
                    insertedRules++
                }
            }

            for (h in parsed.habitAnchors) {
                if (h.daysMask != 0) {
                    if (ruleDao.findDuplicate("Habit", h.title, h.daysMask) == null) {
                        ruleDao.upsert(
                            RecurringRuleEntity(
                                subject = "Habit",
                                daysCsv = PlannerLogic.maskToCsv(h.daysMask),
                                daysMask = h.daysMask,
                                task = h.title,
                                minutes = h.minutes,
                                reward = h.reward,
                                timeHm = h.timeHm,
                                kind = RuleKind.HABIT,
                                ttsPrompt = h.ttsPrompt,
                                audioUri = h.audioUri,
                                enabled = true,
                            )
                        )
                        insertedRules++
                    }
                } else {
                    val useDate = h.date.ifBlank { todayIso }
                    if (!taskDao.existsBySubjectAndTask(useDate, "Habit", h.title)) {
                        taskDao.upsert(
                            ScheduledTaskEntity(
                                date = useDate,
                                subject = "Habit",
                                task = h.title,
                                minutes = h.minutes,
                                reward = h.reward,
                                timeHm = h.timeHm,
                                status = TaskStatus.QUEUED,
                                isHabitAnchor = true,
                                ttsPrompt = h.ttsPrompt,
                                audioUri = h.audioUri,
                                sortOrder = PlannerLogic.parseHmMinutes(h.timeHm) ?: 0,
                            )
                        )
                        insertedScheduled++
                    }
                }
            }

            for (t in parsed.scheduled) {
                if (!taskDao.existsBySubjectAndTask(t.date, t.subject, t.task)) {
                    taskDao.upsert(t)
                    insertedScheduled++
                }
            }

            for (freeIso in parsed.freeDays) {
                val cur = logDao.getByDate(freeIso) ?: DailyLogEntity(date = freeIso)
                logDao.upsert(cur.copy(isFreeDay = true))
            }
        }

        val blocks = applyBlocks(ctx, o.optJSONArray("blocks"), parsed.replace)

        // Materialize today's rules + enforce One-Task Plate immediately so the user sees today's items right away.
        runBlocking(Dispatchers.IO) {
            PlannerEngine.runRollover(ctx, todayIso)
        }
        val allSubjects = (parsed.recurring.map { it.subject } + parsed.scheduled.map { it.subject }).distinct()
        PlannerEngine.ensureCardsForSubjects(ctx, allSubjects)

        // optional: the same file may also carry a timetable section (older files simply do not have one)
        var timetable = ""
        o.optJSONObject("timetable")?.let { t ->
            val doc = TimetableParser.parse(t)
            if (!doc.isEmpty) {
                Store(ctx).timetableJson = TimetableParser.write(doc, TimetableParser.parseTicks(t)).toString()
                Store(ctx).mergeTimetableTicks(TimetableParser.parseTicks(t))
                timetable = " " + trf("Timetable: %d days.", doc.days.size)
            }
        }

        return if (mutationsApplied > 0 && insertedRules == 0 && insertedScheduled == 0) {
            trf("Applied %d schedule updates and %d blocks", mutationsApplied, blocks) + timetable
        } else {
            trf(
                "Imported plan: %d recurring rules, %d scheduled tasks, %d blocks",
                insertedRules, insertedScheduled, blocks
            ) + timetable
        }
    }

    private fun applyConfig(ctx: Context, o: JSONObject): String {
        val store = Store(ctx)
        val s = o.optJSONObject("settings")
        var changed = 0
        if (s != null) {
            if (s.has("ringSec")) { store.ringSec = s.getInt("ringSec"); changed++ }
            if (s.has("nagMin")) { store.nagMin = s.getInt("nagMin"); changed++ }
            if (s.has("nagRingSec")) { store.nagRingSec = s.getInt("nagRingSec"); changed++ }
            if (s.has("speak")) { store.speak = s.getBoolean("speak"); changed++ }
            if (s.has("notesAutoSort")) { store.notesAutoSort = s.getBoolean("notesAutoSort"); changed++ }
        }
        o.optJSONArray("gated")?.let { a ->
            val set = HashSet<String>()
            for (k in 0 until a.length()) set.addAll(Apps.resolve(ctx, a.getString(k)))
            store.setGated(set); changed++
        }
        val blocks = applyBlocks(ctx, o.optJSONArray("blocks"))
        if (o.has("lang")) { I18n.apply(ctx, o.getString("lang")); changed++ }
        return trf("Config applied: %d settings, %d blocks", changed, blocks)
    }

    private fun applyLang(ctx: Context, o: JSONObject): String {
        val code = o.optString("code").trim().lowercase()
        if (code.isEmpty() || o.optJSONObject("strings") == null) return tr("Language pack needs a \"code\" and \"strings\".")
        Store(ctx).saveLangPack(code, o.toString())
        I18n.apply(ctx, code)
        return trf("Language added and selected: %s", o.optString("name", code))
    }

    /**
     * The timetable section. It is only read when it is actually there, so a .foc file without one changes nothing.
     * The document is stored as the exact JSON that was read (so it can be exported again unchanged), and any ticks
     * the file carries are merged into today's checklist instead of replacing it.
     */
    fun applyTimetable(ctx: Context, o: JSONObject): String {
        val doc = TimetableParser.parse(o)
        if (doc.isEmpty) return tr("That timetable has no rows to show, so nothing was changed.")
        val store = Store(ctx)
        store.timetableJson = TimetableParser.write(doc, TimetableParser.parseTicks(o)).toString()
        store.mergeTimetableTicks(TimetableParser.parseTicks(o))
        val days = doc.days.size
        return trf("Timetable saved: %d days, %d rows.", days, doc.rowCount)
    }

    /** Reads the stored timetable, or null when no timetable was ever imported. */
    fun storedTimetable(ctx: Context): TimetableDoc? {
        val json = Store(ctx).timetableJson
        if (json.isBlank()) return null
        return try { TimetableParser.parse(JSONObject(json)).takeUnless { it.isEmpty } } catch (_: Exception) { null }
    }

    /**
     * The timetable as a `.foc` file. A `"focus": "today"` or `"focus": "plan"` file may also carry a `"timetable"`
     * key, so the same section can travel inside the kinds that already existed.
     */
    fun exportTimetable(ctx: Context): String {
        val doc = storedTimetable(ctx) ?: return TimetableParser.write(TimetableDoc(), emptyMap()).toString(2)
        return TimetableParser.write(doc, Store(ctx).allTimetableTicks()).toString(2)
    }

    // ---------------------------------------------------------------- export
    fun exportToday(ctx: Context): String {
        val store = Store(ctx)
        val todayIso = PlannerLogic.todayIso()
        val roomTasks = runBlocking(Dispatchers.IO) {
            FocusPlannerDatabase.get(ctx).scheduledTasks().getForDate(todayIso)
        }
        val subs = JSONArray()
        store.cards().filter { it.type == CardType.STUDY }.forEach { c ->
            val openLegacy = c.items.filter { !it.done }.map { it.text }
            val subjRoom = roomTasks.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE && it.subject.equals(c.title, true) }
            val activeList = subjRoom.filter { it.status == TaskStatus.ACTIVE }.map { it.task }
                .ifEmpty { openLegacy.take(1) }
            val queueList = (subjRoom.filter { it.status == TaskStatus.QUEUED }.map { it.task } + openLegacy.drop(1))
                .distinctBy { it.lowercase() }
            val obj = JSONObject()
                .put("name", c.title)
                .put("minutes", c.minutes)
                .put("reward", c.reward)
                .put("color", String.format("#%06X", 0xFFFFFF and c.color))
                .put("tasks", JSONArray(activeList))
            if (queueList.isNotEmpty()) obj.put("queue", JSONArray(queueList))
            subs.put(obj)
        }
        val anchors = JSONArray()
        roomTasks.filter { it.isHabitAnchor && it.status != TaskStatus.DONE }.forEach { h ->
            val ho = JSONObject().put("title", h.task).put("time", h.timeHm)
            if (h.ttsPrompt.isNotBlank()) ho.put("tts", h.ttsPrompt)
            if (h.audioUri.isNotBlank()) ho.put("audioUri", h.audioUri)
            anchors.put(ho)
        }
        val root = JSONObject()
            .put("focus", "today")
            .put("v", 2)
            .put("replace", true)
            .put("subjects", subs)
            .put("blocks", blocksJson(store))
        if (anchors.length() > 0) root.put("habit_anchors", anchors)
        // carried along only when a timetable was imported; old files never had this key
        storedTimetable(ctx)?.let { root.put("timetable", TimetableParser.write(it, store.allTimetableTicks())) }
        return root.toString(2)
    }

    fun exportPlan(ctx: Context): String {
        val store = Store(ctx)
        val todayIso = PlannerLogic.todayIso()
        val recArr = JSONArray()
        val schArr = JSONArray()
        val freeArr = JSONArray()

        runBlocking(Dispatchers.IO) {
            val db = FocusPlannerDatabase.get(ctx)
            db.recurringRules().getAll().forEach { r ->
                val obj = JSONObject()
                    .put("subject", r.subject)
                    .put("days", JSONArray(PlannerLogic.maskToDaysList(r.daysMask)))
                    .put("task", r.task)
                    .put("minutes", r.minutes)
                    .put("reward", r.reward)
                    .put("kind", r.kind)
                if (r.timeHm.isNotBlank()) obj.put("time", r.timeHm)
                if (r.bufferMin > 0) obj.put("buffer", r.bufferMin)
                if (r.ttsPrompt.isNotBlank()) obj.put("tts", r.ttsPrompt)
                recArr.put(obj)
            }
            db.scheduledTasks().getOpenFrom(todayIso).filter { !it.isHabitAnchor }.forEach { t ->
                val obj = JSONObject()
                    .put("date", t.date)
                    .put("subject", t.subject)
                    .put("task", t.task)
                    .put("minutes", t.minutes)
                    .put("reward", t.reward)
                if (t.timeHm.isNotBlank()) obj.put("time", t.timeHm)
                if (t.bufferMin > 0) obj.put("buffer", t.bufferMin)
                schArr.put(obj)
            }
            db.dailyLogs().getFreeDaysAfter(todayIso).forEach { freeArr.put(it.date) }
        }

        val root = JSONObject()
            .put("focus", "plan")
            .put("v", 2)
            .put("recurring", recArr)
            .put("scheduled", schArr)
            .put("blocks", blocksJson(store))
        if (freeArr.length() > 0) root.put("free_days", freeArr)
        // carried along only when a timetable was imported
        storedTimetable(ctx)?.let { root.put("timetable", TimetableParser.write(it, store.allTimetableTicks())) }
        return root.toString(2)
    }

    fun exportConfig(ctx: Context): String {
        val store = Store(ctx)
        val g = JSONArray(); store.gated().forEach { g.put(it) }
        return JSONObject().put("focus", "config").put("v", 2)
            .put(
                "settings", JSONObject().put("ringSec", store.ringSec).put("nagMin", store.nagMin)
                    .put("nagRingSec", store.nagRingSec).put("speak", store.speak).put("notesAutoSort", store.notesAutoSort)
            )
            .put("gated", g).put("lang", store.lang).put("blocks", blocksJson(store)).toString(2)
    }

    private fun blocksJson(store: Store): JSONArray {
        val a = JSONArray()
        store.blocks().forEach { b ->
            val al = JSONArray(); b.allowed.forEach { al.put(it) }
            val o = JSONObject().put("name", b.name).put("from", "%02d:%02d".format(b.startMin / 60, b.startMin % 60))
                .put("to", "%02d:%02d".format(b.endMin / 60, b.endMin % 60)).put("lock", b.lock).put("strict", b.strict).put("allow", al)
            if (b.daysMask != 0) o.put("days", JSONArray(PlannerLogic.maskToDaysList(b.daysMask)))
            if (b.date.isNotBlank()) o.put("date", b.date)
            a.put(o)
        }
        return a
    }

    /** Every UI string with its current translation: hand this to any AI to translate, import the result. */
    fun langTemplate(): String {
        val s = JSONObject()
        ALL_KEYS.forEach { s.put(it, AR.takeIf { _ -> I18n.code == "ar" }?.get(it) ?: it) }
        return JSONObject().put("focus", "lang").put("v", 1).put("code", "xx").put("name", "Language name").put("rtl", false)
            .put("strings", s).toString(2)
    }

    fun aiPrompt(ctx: Context): String {
        val names = Store(ctx).cards().filter { it.type == CardType.STUDY }.joinToString(", ") { it.title }
        return """You are helping me plan my Focus study schedule (.foc v2, ADHD-friendly One-Task Plate). Reply with ONLY one JSON object (no markdown, no explanation).
Choose "today", "plan", or use "mutations" / "clear" for targeted edits:

Option A — Today (.foc v2):
{"focus":"today","v":2,"replace":false,
 "subjects":[{"name":"Math","minutes":60,"reward":10,"color":"#00E5FF","tasks":["Solve equations 1-5"],"queue":["Review mistakes","Practice sheet B"]}],
 "habit_anchors":[{"title":"Medication & Water","time":"08:30","tts":"Time for your morning water and focus check."}],
 "blocks":[{"name":"Deep Focus","from":"16:00","to":"18:00","days":["SUN","MON","TUE","WED","THU"],"lock":true,"strict":false,"allow":["camera","phone","clock"]}]}

Option B — Multi-day / Weekly Plan (.foc v2):
{"focus":"plan","v":2,
 "recurring":[{"subject":"Math","days":["SUN","MON","TUE","WED","THU"],"task":"Daily homework","minutes":60,"reward":10,"time":"16:00","buffer":10}],
 "scheduled":[{"date":"2026-12-07","subject":"Physics","task":"Ch.2 Lecture 1","minutes":90,"reward":15,"time":"18:00"}],
 "habit_anchors":[{"title":"Stretch & hydrate","time":"14:00","days":["MON","WED","FRI"],"tts":"Stand up and grab water."}],
 "blocks":[{"name":"Night Lock","from":"22:30","to":"23:59","days":["SUN","MON","TUE","WED","THU"],"lock":true,"strict":false,"allow":["phone","clock"]}],
 "free_days":["2026-12-11"]}

Option C — Reset or Partial Mutations (can be included in "today" or "plan"):
- Selective reset: "clear_all": true OR "clear": ["tasks","plan","blocks","backlog"]
- Targeted edits: "mutations": [
    {"op":"remove","subject":"Math","match":"Ch.1"},
    {"op":"replace","subject":"Math","match":"Homework","new_task":"Homework Set B","minutes":45,"reward":10},
    {"op":"reschedule","subject":"Physics","match":"Lecture","to_date":"2026-12-09","time":"17:00"}
  ]

Rules:
- Put only ONE main item in "tasks" (to prevent overwhelm) and stage secondary steps in "queue".
- days uses 3-letter uppercase codes: MON, TUE, WED, THU, FRI, SAT, SUN. Omit days for every day.
- scheduled uses YYYY-MM-DD dates; reward = treat minutes earned.
- blocks with "lock": false are rendered as calm Scheduled Events on the Daily Path.
- Reuse my existing subject names when they match: ${names.ifEmpty { "(none yet)" }}
What I want to plan: <write it here>"""
    }

    fun saveToDownloads(ctx: Context, name: String, text: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            true
        } catch (_: Exception) { false }
    }
}
