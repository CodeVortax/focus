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

import org.json.JSONArray
import org.json.JSONObject

/**
 * The daily timetable with a checklist, as carried inside a `.foc` file (`"focus": "timetable"`).
 *
 * Nothing here touches Android: every function is a pure reader/writer of JSON, so a malformed or older file can be
 * opened and simply produce fewer rows instead of an error. A file with no timetable section is never read, so old
 * `.foc` files keep working exactly as before.
 */
enum class TimetableKind(
    val key: String,
    /** Light card fill. */
    val fill: Int,
    /** Thick strip on the right edge of the row. */
    val strip: Int,
) {
    COURSE("course", 0xFFDCE8FD.toInt(), 0xFF2F6FED.toInt()),
    STUDY("study", 0xFFD6F2E3.toInt(), 0xFF1E9E63.toInt()),
    REST("rest", 0xFFE6DDF7.toInt(), 0xFF7B5CC4.toInt()),
    TRAVEL("travel", 0xFFE5E7EB.toInt(), 0xFF6B7280.toInt()),
    PHONE_CHECK("phone_check", 0xFFFDEBC8.toInt(), 0xFFF59E0B.toInt()),
    PHONE_REWARD("phone_reward", 0xFFFFD9C2.toInt(), 0xFFE8590C.toInt()),
    FREE("free", 0xFFFFF3B0.toInt(), 0xFFC9A400.toInt()),
    MEDICATION("medication", 0xFFFBD3E2.toInt(), 0xFFD6336C.toInt()),
    SLEEP("sleep", 0xFF2B3A73.toInt(), 0xFF1B2A5C.toInt()),
    OTHER("other", 0xFFE5E7EB.toInt(), 0xFF1F2937.toInt());

    /** Text colour that stays readable on [fill]. */
    val ink: Int get() = if (this == SLEEP) 0xFFFFFFFF.toInt() else 0xFF1F2937.toInt()

    companion object {
        fun of(s: String): TimetableKind? = entries.firstOrNull { it.key.equals(s.trim(), true) || it.name.equals(s.trim(), true) }

        /** Guesses the kind from a word, so a hand-written file does not have to spell out every category. */
        fun guess(title: String, note: String = ""): TimetableKind {
            val t = (title + " " + note).lowercase()
            return when {
                listOf("sleep", "bed", "نوم").any { t.contains(it) } -> SLEEP
                listOf("medication", "medicine", "dose", "دواء").any { t.contains(it) } -> MEDICATION
                listOf("big phone", "reward", "مكافأة").any { t.contains(it) } -> PHONE_REWARD
                listOf("phone check", "phone", "messages", "هاتف", "جوال").any { t.contains(it) } -> PHONE_CHECK
                listOf("free activity", "free time", "hobby", "نشاط", "فراغ").any { t.contains(it) } -> FREE
                listOf("travel", "commute", "way to", "طريق", "مواصلات").any { t.contains(it) } -> TRAVEL
                listOf("study", "homework", "revise", "review", "مذاكرة", "دراسة").any { t.contains(it) } -> STUDY
                listOf("course", "class", "lecture", "lesson", "محاضرة", "درس").any { t.contains(it) } -> COURSE
                listOf("rest", "meal", "lunch", "dinner", "breakfast", "break", "screen-free", "استراحة", "غداء", "فطور").any { t.contains(it) } -> REST
                else -> OTHER
            }
        }
    }
}

/** A prayer-time window drawn as a thin teal strip beside the time column. */
data class PrayerWindow(
    val dayCode: String,
    val label: String,
    val fromMin: Int,
    val toMin: Int,
)

/** One checklist row. [id] is stable inside the day, so a tick survives re-imports of the same file. */
data class TimetableRow(
    val id: String,
    val fromMin: Int,
    val toMin: Int,
    val title: String,
    val note: String = "",
    val kind: TimetableKind = TimetableKind.OTHER,
    /** Study rows are shown with the 30-minute work, 10-minute break pattern. */
    val studyPattern: Boolean = false,
    /** "Dhuhr", "Jumu'ah", "Asr", "Maghrib", "Isha" — draws the teal strip over this row. */
    val prayer: String = "",
) {
    val minutes: Int
        get() = if (toMin >= fromMin) toMin - fromMin else 1440 - fromMin + toMin

    fun contains(min: Int): Boolean = if (fromMin <= toMin) min in fromMin until toMin else (min >= fromMin || min < toMin)

    val timeText: String get() = TimetableText.hm(fromMin) + " – " + TimetableText.hm(toMin % 1440)

    val durationText: String get() = TimetableText.duration(minutes)

    /** "30 on · 10 off" for a study row, wide enough to say how many cycles fit. */
    val patternText: String
        get() {
            if (!studyPattern || minutes < 30) return ""
            val cycles = minutes / 40
            val tail = minutes % 40
            return buildString {
                append(tr("30 min study · 10 min break"))
                if (cycles > 1) append(trf(" · %d rounds", cycles))
                if (tail >= 5) append(trf(" · %d min left over", tail))
            }
        }
}

/** How heavy the day is. Purely descriptive: nothing is scored. */
enum class DayLoad(val key: String) {
    HEAVY("heavy"), MEDIUM("medium"), LIGHT("light"), UNKNOWN("");

    val label: String
        get() = when (this) {
            HEAVY -> tr("Heavy")
            MEDIUM -> tr("Medium")
            LIGHT -> tr("Light")
            UNKNOWN -> ""
        }

    companion object {
        fun of(s: String): DayLoad = when (s.trim().lowercase()) {
            "heavy", "high", "ثقيل", "كثيف" -> HEAVY
            "medium", "normal", "متوسط" -> MEDIUM
            "light", "easy", "خفيف" -> LIGHT
            else -> UNKNOWN
        }
    }
}

/** One day page. */
data class TimetableDay(
    val code: String,
    val classes: List<String> = emptyList(),
    val load: DayLoad = DayLoad.UNKNOWN,
    /** The green "minimum version today" line. Falls back to a default when the file has none. */
    val minimum: String = "",
    val rows: List<TimetableRow> = emptyList(),
) {
    val name: String get() = TimetableText.dayName(code)

    val minimumLine: String
        get() = minimum.ifBlank {
            if (rows.isEmpty()) tr("Minimum version today: one row, the one the clock is on.")
            else trf("Minimum version today: %s — the row the clock is on, then you are done.", rows.first().title)
        }
}

/** The whole timetable document. */
data class TimetableDoc(
    val days: List<TimetableDay> = emptyList(),
    val prayers: List<PrayerWindow> = emptyList(),
) {
    val rowCount: Int get() = days.sumOf { it.rows.size }
    val isEmpty: Boolean get() = days.isEmpty() || rowCount == 0

    fun day(code: String): TimetableDay? = days.firstOrNull { it.code.equals(code, true) }

    /** The day code for a Monday-first bit index (0 = MON … 6 = SUN), because the plan is Saturday-first. */
    fun dayForDowBit(bit: Int): TimetableDay? = day(TimetableText.codeForDowBit(bit))

    fun prayersFor(code: String): List<PrayerWindow> = prayers.filter { it.dayCode.isBlank() || it.dayCode.equals(code, true) }

    /** The row the clock is on now, for the "do only this row" rule. */
    fun rowAt(code: String, nowMin: Int): TimetableRow? = day(code)?.rows?.firstOrNull { it.contains(nowMin) }

    val totalMinutes: Int get() = days.sumOf { d -> d.rows.sumOf { it.minutes } }
}

/** Small text helpers shared by the parser, the screen and the export. */
object TimetableText {
    /** Saturday first, exactly like the printed plan. */
    val WEEK = listOf("SAT", "SUN", "MON", "TUE", "WED", "THU", "FRI")

    fun codeForDowBit(bit: Int): String = when (bit) {
        0 -> "MON"; 1 -> "TUE"; 2 -> "WED"; 3 -> "THU"; 4 -> "FRI"; 5 -> "SAT"; else -> "SUN"
    }

    fun indexOf(code: String): Int = WEEK.indexOf(code.uppercase()).let { if (it < 0) 0 else it }

    fun dayName(code: String): String = when (code.uppercase()) {
        "SAT" -> tr("Saturday")
        "SUN" -> tr("Sunday")
        "MON" -> tr("Monday")
        "TUE" -> tr("Tuesday")
        "WED" -> tr("Wednesday")
        "THU" -> tr("Thursday")
        "FRI" -> tr("Friday")
        else -> code
    }

    fun shortDay(code: String): String = when (code.uppercase()) {
        "SAT" -> tr("Sat"); "SUN" -> tr("Sun"); "MON" -> tr("Mon"); "TUE" -> tr("Tue")
        "WED" -> tr("Wed"); "THU" -> tr("Thu"); "FRI" -> tr("Fri"); else -> code
    }

    /** Normalises the many ways a day can be written in a file ("Saturday", "السبت", "sat"). */
    fun normaliseDay(s: String): String {
        val t = s.trim().lowercase()
        return when {
            t.startsWith("sat") || t.contains("سبت") && !t.contains("ثلاث") -> "SAT"
            t.startsWith("sun") || t.contains("أحد") || t.contains("احد") -> "SUN"
            t.startsWith("mon") || t.contains("ثنين") || t.contains("اثنين") -> "MON"
            t.startsWith("tue") || t.contains("ثلاث") -> "TUE"
            t.startsWith("wed") || t.contains("أربع") || t.contains("اربع") -> "WED"
            t.startsWith("thu") || t.contains("خميس") -> "THU"
            t.startsWith("fri") || t.contains("جمعة") || t.contains("جمعه") -> "FRI"
            else -> ""
        }
    }

    fun hm(min: Int): String {
        val m = ((min % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun duration(min: Int): String = when {
        min <= 0 -> "0"
        min < 60 -> trf("%d min", min)
        min % 60 == 0 -> trf("%d h", min / 60)
        else -> trf("%d h %d min", min / 60, min % 60)
    }

    /** "07:00", "7:00", "7", "7:00 ص" -> minutes after midnight, or null. */
    fun parseHm(raw: String): Int? {
        val s = raw.trim().lowercase().replace("٫", ":")
        val pm = s.contains("pm") || s.contains("م") && !s.contains("am")
        val cleaned = s.replace(Regex("[^0-9:]"), "")
        val parts = cleaned.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        if (m !in 0..59) return null
        var hour = h
        if (pm && hour in 1..11) hour += 12
        if (!pm && hour == 12 && s.contains("am")) hour = 0
        return ((hour % 24) * 60 + m).coerceIn(0, 1439)
    }
}

/**
 * Reads and writes the `"focus": "timetable"` section. Every field is optional and every shape is accepted:
 * `"rows"` on a day, `"days"` as an object keyed by day, or a flat `"rows"` array with a `"day"` on each row.
 */
object TimetableParser {

    /** Ticks kept per date: `{"2026-12-22": ["SAT-0", "SAT-1"]}`. */
    private const val TICKS = "ticks"

    fun parse(o: JSONObject): TimetableDoc {
        val prayers = parsePrayers(o.optJSONArray("prayers"))
        val rowsByDay = LinkedHashMap<String, MutableList<TimetableRow>>()
        val classes = HashMap<String, List<String>>()
        val loads = HashMap<String, DayLoad>()
        val minimums = HashMap<String, String>()

        fun dayRows(code: String): MutableList<TimetableRow> = rowsByDay.getOrPut(code) { ArrayList() }

        fun readDay(d: JSONObject, code: String) {
            classes[code] = stringList(d.optJSONArray("classes") ?: d.optJSONArray("lessons"))
            loads[code] = DayLoad.of(d.optString("load"))
            val min = d.optString("minimum", d.optString("minimum_version"))
            if (min.isNotBlank()) minimums[code] = min
            readRows(d.optJSONArray("rows")) { r, idx -> dayRows(code) += parseRow(r, code, idx) ?: return@readRows }
        }

        // shape 1: "days": [ { "day": "SAT", "classes": [...], "rows": [...] } ]
        o.optJSONArray("days")?.let { arr ->
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                val code = TimetableText.normaliseDay(d.optString("day", d.optString("name")))
                    .ifBlank { TimetableText.WEEK[i % 7] }
                readDay(d, code)
            }
        }

        // shape 2: "days": { "SAT": { "rows": [...] }, ... } — what a hand-written file usually looks like
        o.optJSONObject("days")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val d = obj.optJSONObject(key) ?: continue
                val code = TimetableText.normaliseDay(key).ifBlank { TimetableText.WEEK[0] }
                readDay(d, code)
            }
        }

        // shape 3: one flat "rows" array, each row carrying its own "day"
        readRows(o.optJSONArray("rows")) { r, idx ->
            val code = TimetableText.normaliseDay(r.optString("day"))
            if (code.isNotBlank()) parseRow(r, code, idx)?.let { dayRows(code) += it }
        }

        val days = TimetableText.WEEK.map { code ->
            TimetableDay(
                code = code,
                classes = classes[code] ?: emptyList(),
                load = loads[code] ?: DayLoad.UNKNOWN,
                minimum = minimums[code] ?: "",
                rows = (rowsByDay[code] ?: emptyList()).sortedBy { it.fromMin },
            )
        }
        val anyRows = days.any { it.rows.isNotEmpty() }
        if (!anyRows) return TimetableDoc(days = emptyList(), prayers = prayers)
        // a day that only names its classes (no rows) is still a real day page
        val named = days.filter { it.rows.isNotEmpty() || it.classes.isNotEmpty() || it.load != DayLoad.UNKNOWN }
        return TimetableDoc(days = named, prayers = (prayers + prayersFromRows(named)).distinct())
    }

    private fun stringList(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }

    private inline fun readRows(arr: JSONArray?, action: (JSONObject, Int) -> Unit) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            action(r, i)
        }
    }

    private fun parseRow(r: JSONObject, code: String, index: Int): TimetableRow? {
        // accept 07:00-08:00, 07:00–08:00 and 07:00 — 08:00 in one field
        val range = r.optString("time", r.optString("range")).replace('–', '-').replace('—', '-')
        val from = TimetableText.parseHm(r.optString("from", r.optString("start", range.substringBefore('-')))) ?: return null
        val to = TimetableText.parseHm(r.optString("to", r.optString("end", range.substringAfter('-', "")))) ?: (from + 30)
        val title = r.optString("title", r.optString("name", r.optString("task"))).trim()
        if (title.isEmpty()) return null
        val note = r.optString("note", r.optString("hint", r.optString("detail")))
        val declared = TimetableKind.of(r.optString("kind", r.optString("type", r.optString("category"))))
        val kind = declared ?: TimetableKind.guess(title, note)
        val study = r.optBoolean("study_pattern", false) || kind == TimetableKind.STUDY
        return TimetableRow(
            id = r.optString("id").ifBlank { "$code-$index" },
            fromMin = from,
            toMin = to,
            title = title,
            note = note,
            kind = kind,
            studyPattern = study,
            prayer = r.optString("prayer"),
        )
    }

    private fun parsePrayers(arr: JSONArray?): List<PrayerWindow> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val label = p.optString("label", p.optString("name")).trim()
            val from = TimetableText.parseHm(p.optString("from", p.optString("at"))) ?: return@mapNotNull null
            val to = TimetableText.parseHm(p.optString("to")) ?: (from + 20)
            if (label.isEmpty()) return@mapNotNull null
            PrayerWindow(TimetableText.normaliseDay(p.optString("day")), label, from, to)
        }
    }

    /** Rows that carry a `"prayer"` name become teal strips too, so a file only needs to mark the row. */
    fun prayersFromRows(days: List<TimetableDay>): List<PrayerWindow> =
        days.flatMap { d -> d.rows.filter { it.prayer.isNotBlank() }.map { PrayerWindow(d.code, it.prayer, it.fromMin, it.toMin) } }

    /** The inverse: the exact shape [parse] reads, so an export can be imported again without loss. */
    fun write(doc: TimetableDoc, ticks: Map<String, Collection<String>>): JSONObject {
        val days = JSONArray()
        doc.days.forEach { d ->
            val rows = JSONArray()
            d.rows.forEach { r ->
                val o = JSONObject()
                    .put("id", r.id)
                    .put("from", TimetableText.hm(r.fromMin))
                    .put("to", TimetableText.hm(r.toMin))
                    .put("title", r.title)
                    .put("kind", r.kind.key)
                if (r.note.isNotBlank()) o.put("note", r.note)
                if (r.studyPattern) o.put("study_pattern", true)
                if (r.prayer.isNotBlank()) o.put("prayer", r.prayer)
                rows.put(o)
            }
            val day = JSONObject().put("day", d.code).put("rows", rows)
            if (d.classes.isNotEmpty()) day.put("classes", JSONArray(d.classes))
            if (d.load != DayLoad.UNKNOWN) day.put("load", d.load.key)
            if (d.minimum.isNotBlank()) day.put("minimum", d.minimum)
            days.put(day)
        }
        val prayers = JSONArray()
        doc.prayers.forEach { p ->
            prayers.put(
                JSONObject().put("day", p.dayCode).put("label", p.label)
                    .put("from", TimetableText.hm(p.fromMin)).put("to", TimetableText.hm(p.toMin))
            )
        }
        val tickObj = JSONObject()
        ticks.forEach { (date, ids) -> if (ids.isNotEmpty()) tickObj.put(date, JSONArray(ids.toList())) }
        return JSONObject()
            .put("focus", "timetable")
            .put("v", 1)
            .put("days", days)
            .apply { if (prayers.length() > 0) put("prayers", prayers) }
            .apply { if (tickObj.length() > 0) put(TICKS, tickObj) }
    }

    /** Ticks that came with the file, keyed by date. Empty when it has none. */
    fun parseTicks(o: JSONObject): Map<String, Set<String>> {
        val t = o.optJSONObject(TICKS) ?: return emptyMap()
        val out = HashMap<String, Set<String>>()
        val keys = t.keys()
        while (keys.hasNext()) {
            val date = keys.next()
            val arr = t.optJSONArray(date) ?: continue
            out[date] = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
        }
        return out
    }
}
