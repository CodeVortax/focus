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

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * Pure-Kotlin date, rollover, One-Task Plate + sequential queue, Next Free Slot, and Daily Path timeline logic.
 * Kept Android-free so every invariant can be unit-tested on the JVM.
 */
object PlannerLogic {
    private val DAY_CODES = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    /** Current Focus date in YYYY-MM-DD respecting [DayClock.startHour]. */
    fun todayIso(nowMs: Long = System.currentTimeMillis(), startHour: Int = DayClock.startHour): String {
        val shiftedMs = nowMs - startHour.coerceIn(0, 12) * 3_600_000L
        val cal = Calendar.getInstance().apply { timeInMillis = shiftedMs }
        return String.format(
            java.util.Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun parseDate(iso: String): LocalDate? = try {
        LocalDate.parse(iso.trim())
    } catch (_: Exception) {
        null
    }

    fun addDays(iso: String, days: Int): String =
        (parseDate(iso) ?: LocalDate.now()).plusDays(days.toLong()).toString()

    /** Bit index 0 = MON .. 6 = SUN for [dateIso]. */
    fun dowBit(dateIso: String): Int {
        val d = parseDate(dateIso) ?: return 0
        return when (d.dayOfWeek) {
            DayOfWeek.MONDAY -> 0
            DayOfWeek.TUESDAY -> 1
            DayOfWeek.WEDNESDAY -> 2
            DayOfWeek.THURSDAY -> 3
            DayOfWeek.FRIDAY -> 4
            DayOfWeek.SATURDAY -> 5
            DayOfWeek.SUNDAY -> 6
            else -> 0
        }
    }

    /** Parses day tokens like ["SUN","MON","Tue","Friday"] -> bitmask (0 = unset / every day). */
    fun parseDaysMask(tokens: Collection<String>): Int {
        var mask = 0
        for (raw in tokens) {
            val s = raw.trim().uppercase(java.util.Locale.US)
            val idx = when {
                s.startsWith("MON") -> 0
                s.startsWith("TUE") -> 1
                s.startsWith("WED") -> 2
                s.startsWith("THU") -> 3
                s.startsWith("FRI") -> 4
                s.startsWith("SAT") -> 5
                s.startsWith("SUN") -> 6
                else -> -1
            }
            if (idx >= 0) mask = mask or (1 shl idx)
        }
        return mask
    }

    fun parseDaysCsv(csv: String): Int =
        if (csv.isBlank()) 0 else parseDaysMask(csv.split(',', ';', ' '))

    fun maskToDaysList(mask: Int): List<String> =
        (0..6).filter { mask and (1 shl it) != 0 }.map { DAY_CODES[it] }

    fun maskToCsv(mask: Int): String = maskToDaysList(mask).joinToString(",")

    fun matchesDay(mask: Int, dateIso: String): Boolean =
        mask == 0 || (mask and (1 shl dowBit(dateIso))) != 0

    fun parseHmMinutes(hm: String): Int? {
        val p = hm.trim().split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    fun formatHm(minOfDay: Int): String {
        val m = ((minOfDay % 1440) + 1440) % 1440
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60)
    }

    /** Epoch millis on [dateIso] at [hm] ("HH:mm") in the device timezone. Returns null if malformed. */
    fun dateTimeMillis(dateIso: String, hm: String): Long? {
        val d = parseDate(dateIso) ?: return null
        val mins = parseHmMinutes(hm) ?: return null
        return d.atTime(mins / 60, mins % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    /**
     * Pure rollover + One-Task Plate state transition:
     * 1. Moves any unfinished (`ACTIVE` / `QUEUED`) task with `date < todayIso` into `BACKLOG` (increasing rolloverCount).
     * 2. Keeps fixed commitments / habit anchors ready for [todayIso].
     * 3. Feeds **at most 1 item per subject** from `BACKLOG` into today's queue if that subject currently has
     *    no `ACTIVE` or `QUEUED` task for [todayIso].
     * 4. Guarantees at most 1 `ACTIVE` study task per subject on [todayIso] (extra `ACTIVE` tasks are demoted to `QUEUED`,
     *    and if a subject has 0 `ACTIVE` tasks and >= 1 `QUEUED` task, promotes only the first `QUEUED` task to `ACTIVE`).
     */
    data class RolloverResult(
        val updatedTasks: List<ScheduledTaskEntity>,
        val movedToBacklogDates: Map<String, Int>,
        val fedFromBacklogCount: Int,
    )

    fun computeRollover(
        allRelevantTasks: List<ScheduledTaskEntity>,
        todayIso: String,
    ): RolloverResult {
        val out = allRelevantTasks.map { it.copy() }.toMutableList()
        val movedCounts = LinkedHashMap<String, Int>()
        var fedCount = 0

        // Step 1: Move yesterday's (and earlier) unfinished study/regular tasks into BACKLOG so they don't pile on Today.
        for (i in out.indices) {
            val t = out[i]
            if (t.date < todayIso && (t.status == TaskStatus.ACTIVE || t.status == TaskStatus.QUEUED)) {
                val prevDate = t.date
                out[i] = t.copy(
                    status = TaskStatus.BACKLOG,
                    rolloverCount = t.rolloverCount + 1
                )
                if (prevDate.isNotBlank()) {
                    movedCounts[prevDate] = (movedCounts[prevDate] ?: 0) + 1
                }
            }
        }

        // Step 2: Enforce One-Task Plate per subject for todayIso (excluding habit anchors, which appear on the timeline by time).
        val todayStudySubjects = out
            .filter { it.date == todayIso && !it.isHabitAnchor && it.status != TaskStatus.DONE }
            .map { it.subject }
            .distinctBy { it.lowercase() }

        val backlogSubjects = out
            .filter { it.status == TaskStatus.BACKLOG && !it.isHabitAnchor }
            .map { it.subject }
            .distinctBy { it.lowercase() }

        val allSubjects = (todayStudySubjects + backlogSubjects).distinctBy { it.lowercase() }

        for (subj in allSubjects) {
            val todayIdx = out.indices.filter {
                val t = out[it]
                t.date == todayIso && !t.isHabitAnchor && t.status != TaskStatus.DONE && t.subject.equals(subj, ignoreCase = true)
            }.sortedWith(compareBy<Int> { out[it].sortOrder }.thenBy { out[it].id })

            if (todayIdx.isEmpty()) {
                // No active or queued item today for this subject -> feed ONLY 1 item from Backlog Pool.
                val backlogIdx = out.indices
                    .filter {
                        val t = out[it]
                        t.status == TaskStatus.BACKLOG && !t.isHabitAnchor && t.subject.equals(subj, ignoreCase = true)
                    }
                    .minWithOrNull(compareBy<Int> { out[it].sortOrder }.thenBy { out[it].id })
                if (backlogIdx != null) {
                    out[backlogIdx] = out[backlogIdx].copy(
                        date = todayIso,
                        status = TaskStatus.ACTIVE
                    )
                    fedCount++
                }
            } else {
                val activeIndices = todayIdx.filter { out[it].status == TaskStatus.ACTIVE }
                if (activeIndices.isEmpty()) {
                    val first = todayIdx.first()
                    out[first] = out[first].copy(status = TaskStatus.ACTIVE)
                } else if (activeIndices.size > 1) {
                    // Demote extras beyond the single active plate task back to QUEUED.
                    activeIndices.drop(1).forEach { extra ->
                        out[extra] = out[extra].copy(status = TaskStatus.QUEUED)
                    }
                }
            }
        }

        return RolloverResult(out, movedCounts, fedCount)
    }

    /**
     * Picks the best "Next Free Slot" date starting after [fromDateIso] (over the next 30 days):
     * 1. First future day explicitly flagged `isFreeDay = true` in [logs].
     * 2. Otherwise the earliest future day whose total scheduled + recurring commitment minutes are light (< 120 min),
     *    falling back to tomorrow if none qualify.
     */
    fun nextFreeSlotDate(
        fromDateIso: String,
        logs: List<DailyLogEntity>,
        openTasks: List<ScheduledTaskEntity>,
        rules: List<RecurringRuleEntity>,
        horizonDays: Int = 30
    ): String {
        val logMap = logs.associateBy { it.date }
        val candidates = (1..horizonDays).map { addDays(fromDateIso, it) }

        val explicitFree = candidates.firstOrNull { d -> logMap[d]?.isFreeDay == true }
        if (explicitFree != null) return explicitFree

        var bestDate = candidates.first()
        var bestLoad = Int.MAX_VALUE
        for (d in candidates) {
            val taskMin = openTasks.filter { it.date == d && it.status != TaskStatus.DONE }.sumOf { it.minutes }
            val ruleMin = rules.filter { it.enabled && matchesDay(it.daysMask, d) }.sumOf { it.minutes }
            val totalMin = taskMin + ruleMin
            if (totalMin < 120) return d
            if (totalMin < bestLoad) {
                bestLoad = totalMin
                bestDate = d
            }
        }
        return bestDate
    }

    // ---- Daily Path Visual Timeline Builder ----
    enum class TimelineSlotKind { BUFFER, FIXED_COMMITMENT, BLOCK_WINDOW, HABIT_ANCHOR, OPEN_FOCUS_WINDOW, STUDY_TASK }

    data class TimelineSlot(
        val startMin: Int,
        val endMin: Int,
        val kind: TimelineSlotKind,
        val title: String,
        val subtitle: String = "",
        val taskId: Long = 0L,
        val reward: Int = 0,
        val isActive: Boolean = false,
        val status: String = "",
        val locked: Boolean = false,
    )

    /**
     * Projects active [RecurringRuleEntity] study items onto [dateIso] alongside materialized [tasksForDate],
     * avoiding duplicates by sourceRuleId or (subject, task), and maintaining the One-Task Plate invariant
     * (at most 1 ACTIVE study task per subject; extras are QUEUED).
     * Virtual projected tasks receive negative IDs (`-100_000L - rule.id`).
     */
    fun projectTasksForDate(
        dateIso: String,
        tasksForDate: List<ScheduledTaskEntity>,
        rules: List<RecurringRuleEntity>,
    ): List<ScheduledTaskEntity> {
        val out = tasksForDate.toMutableList()
        val seenRuleIds = tasksForDate.mapNotNull { it.sourceRuleId.takeIf { id -> id > 0L } }.toHashSet()
        val seenSubjectTask = tasksForDate.map { "${it.subject.trim().lowercase()}|${it.task.trim().lowercase()}" }.toHashSet()

        for (r in rules) {
            if (!r.enabled || r.kind != RuleKind.STUDY) continue
            if (!matchesDay(r.daysMask, dateIso)) continue
            if (r.id in seenRuleIds) continue
            val key = "${r.subject.trim().lowercase()}|${r.task.trim().lowercase()}"
            if (key in seenSubjectTask) continue
            seenRuleIds += r.id
            seenSubjectTask += key
            out += ScheduledTaskEntity(
                id = -100_000L - r.id,
                date = dateIso,
                subject = r.subject,
                task = r.task,
                minutes = r.minutes.coerceIn(5, 600),
                reward = r.reward.coerceIn(0, 600),
                timeHm = r.timeHm,
                bufferMin = r.bufferMin.coerceIn(0, 180),
                status = TaskStatus.QUEUED,
                isHabitAnchor = false,
                ttsPrompt = r.ttsPrompt,
                audioUri = r.audioUri,
                sourceRuleId = r.id,
                sortOrder = parseHmMinutes(r.timeHm) ?: (10_000 + out.size),
            )
        }

        // Ensure One-Task Plate invariant: at most 1 ACTIVE open study task per subject
        val studyIndicesBySubj = LinkedHashMap<String, MutableList<Int>>()
        out.forEachIndexed { idx, t ->
            if (!t.isHabitAnchor && t.status != TaskStatus.DONE && t.status != TaskStatus.BACKLOG) {
                studyIndicesBySubj.getOrPut(t.subject.trim().lowercase()) { ArrayList() }.add(idx)
            }
        }
        studyIndicesBySubj.values.forEach { indices ->
            val activeIndices = indices.filter { out[it].status == TaskStatus.ACTIVE }
            if (activeIndices.isEmpty()) {
                val first = indices.first()
                out[first] = out[first].copy(status = TaskStatus.ACTIVE)
            } else if (activeIndices.size > 1) {
                activeIndices.drop(1).forEach { extra ->
                    out[extra] = out[extra].copy(status = TaskStatus.QUEUED)
                }
            }
        }
        return out
    }

    /**
     * Unified Today progress across legacy card checklists and Room [ScheduledTaskEntity] rows without double counting.
     */
    fun unifiedProgress(cards: List<FocusCard>, todayPlanned: List<ScheduledTaskEntity>): Pair<Int, Int> {
        val studyCards = cards.filter { it.type == CardType.STUDY }
        val plannedStudy = todayPlanned.filter { !it.isHabitAnchor && it.status != TaskStatus.BACKLOG }
        var doneCount = 0
        var totalCount = 0

        val matchedPlanIds = HashSet<Long>()
        for (c in studyCards) {
            val cardPlan = plannedStudy.filter { it.subject.equals(c.title, ignoreCase = true) }
            val dayList = c.dayItems
            val planByLower = cardPlan.associateBy { it.task.trim().lowercase() }
            for (item in dayList) {
                val matched = planByLower[item.text.trim().lowercase()]
                if (matched != null) {
                    matchedPlanIds += matched.id
                    totalCount++
                    if (item.done || matched.status == TaskStatus.DONE) doneCount++
                } else {
                    totalCount++
                    if (item.done) doneCount++
                }
            }
            for (p in cardPlan) {
                if (p.id in matchedPlanIds) continue
                matchedPlanIds += p.id
                totalCount++
                if (p.status == TaskStatus.DONE) doneCount++
            }
        }
        for (p in plannedStudy) {
            if (p.id in matchedPlanIds) continue
            totalCount++
            if (p.status == TaskStatus.DONE) doneCount++
        }
        return doneCount to totalCount
    }

    data class SubjectStats(val total: Int, val done: Int, val left: Int, val activeTask: String?)

    fun unifiedSubjectStats(card: FocusCard, plannedToday: List<ScheduledTaskEntity>): SubjectStats {
        if (card.type != CardType.STUDY) return SubjectStats(0, 0, 0, null)
        val dayList = card.dayItems
        val cardPlan = plannedToday.filter { !it.isHabitAnchor && it.status != TaskStatus.BACKLOG && it.subject.equals(card.title, ignoreCase = true) }
        val planByLower = cardPlan.associateBy { it.task.trim().lowercase() }
        val matchedPlanIds = HashSet<Long>()
        var totalCount = 0
        var doneCount = 0
        val openTitles = ArrayList<String>()

        for (p in cardPlan) if (p.status == TaskStatus.ACTIVE) openTitles.add(p.task)
        for (p in cardPlan) if (p.status == TaskStatus.QUEUED) openTitles.add(p.task)

        for (item in dayList) {
            val matched = planByLower[item.text.trim().lowercase()]
            totalCount++
            if (matched != null) {
                matchedPlanIds += matched.id
                if (item.done || matched.status == TaskStatus.DONE) doneCount++
            } else {
                if (item.done) doneCount++ else openTitles.add(item.text)
            }
        }
        for (p in cardPlan) {
            if (p.id in matchedPlanIds) continue
            totalCount++
            if (p.status == TaskStatus.DONE) doneCount++
        }
        return SubjectStats(
            total = totalCount,
            done = doneCount,
            left = (totalCount - doneCount).coerceAtLeast(0),
            activeTask = openTitles.firstOrNull(),
        )
    }

    /**
     * Builds a glanceable time-ordered Daily Path timeline for [dateIso] (07:00..22:00 default window),
     * combining fixed commitments/commute buffers, active blocks/scheduled events, habit anchors,
     * timed study tasks, and calculated non-overlapping open focus windows >= 25 minutes.
     * When [nowMin] is provided (for Today), open focus windows start from max(dayStartHour * 60, nowMin).
     */
    fun buildDailyPath(
        dateIso: String,
        tasksForDate: List<ScheduledTaskEntity>,
        rules: List<RecurringRuleEntity>,
        blocks: List<Block>,
        dayStartHour: Int = 7,
        dayEndHour: Int = 22,
        nowMin: Int? = null,
    ): List<TimelineSlot> {
        val busy = ArrayList<TimelineSlot>()
        val seenKeys = HashSet<String>()

        // 1. Timed tasks already materialized for dateIso
        for (t in tasksForDate) {
            val start = parseHmMinutes(t.timeHm) ?: continue
            val end = (start + t.minutes.coerceAtLeast(5)).coerceAtMost(24 * 60)
            if (t.bufferMin > 0) {
                val bStart = (start - t.bufferMin).coerceAtLeast(0)
                busy += TimelineSlot(
                    startMin = bStart,
                    endMin = start,
                    kind = TimelineSlotKind.BUFFER,
                    title = "Commute / prep buffer",
                    subtitle = t.subject,
                )
            }
            val kind = if (t.isHabitAnchor) TimelineSlotKind.HABIT_ANCHOR else TimelineSlotKind.STUDY_TASK
            busy += TimelineSlot(
                startMin = start,
                endMin = end,
                kind = kind,
                title = "${t.subject}: ${t.task}",
                subtitle = if (t.isHabitAnchor && t.ttsPrompt.isNotBlank()) t.ttsPrompt else "${t.minutes}m · +${t.reward}m",
                taskId = t.id,
                reward = t.reward,
                isActive = t.status == TaskStatus.ACTIVE,
                status = t.status,
            )
            seenKeys += "${t.subject.lowercase()}|${t.timeHm}"
        }

        // 2. Recurring fixed commitments / habits matching this day that aren't already in tasksForDate
        for (r in rules) {
            if (!r.enabled || !matchesDay(r.daysMask, dateIso)) continue
            val start = parseHmMinutes(r.timeHm) ?: continue
            if ("${r.subject.lowercase()}|${r.timeHm}" in seenKeys) continue
            val end = (start + r.minutes.coerceAtLeast(5)).coerceAtMost(24 * 60)
            if (r.bufferMin > 0) {
                busy += TimelineSlot(
                    startMin = (start - r.bufferMin).coerceAtLeast(0),
                    endMin = start,
                    kind = TimelineSlotKind.BUFFER,
                    title = "Commute / prep buffer",
                    subtitle = r.subject,
                )
            }
            val kind = when (r.kind) {
                RuleKind.FIXED -> TimelineSlotKind.FIXED_COMMITMENT
                RuleKind.HABIT -> TimelineSlotKind.HABIT_ANCHOR
                else -> TimelineSlotKind.STUDY_TASK
            }
            busy += TimelineSlot(
                startMin = start,
                endMin = end,
                kind = kind,
                title = if (r.task.isNotBlank()) "${r.subject}: ${r.task}" else r.subject,
                subtitle = if (r.kind == RuleKind.HABIT && r.ttsPrompt.isNotBlank()) r.ttsPrompt else "${r.minutes}m",
                reward = r.reward,
            )
        }

        // 3. Matching Not-Free Blocks / Scheduled Events for this day
        val dowBit = dowBit(dateIso)
        for (b in blocks) {
            if (!b.activeOn(dateIso, dowBit)) continue
            val end = if (b.endMin > b.startMin) b.endMin else 24 * 60
            busy += TimelineSlot(
                startMin = b.startMin,
                endMin = end,
                kind = TimelineSlotKind.BLOCK_WINDOW,
                title = b.name,
                subtitle = if (b.lock) (if (b.strict) "Strict lock" else "Locked focus window") else "Scheduled event",
                locked = b.lock,
            )
        }

        val sorted = busy.sortedWith(compareBy<TimelineSlot> { it.startMin }.thenBy { it.endMin })
        val timeline = ArrayList<TimelineSlot>()
        val limit = dayEndHour * 60
        // Hide early-morning open windows before 08:00 if nothing is scheduled before then.
        val hasEarlyItems = sorted.any { it.startMin < 8 * 60 }
        val effectiveStartMin = if (dayStartHour < 8 && !hasEarlyItems) 8 * 60 else dayStartHour * 60
        var cursor = maxOf(effectiveStartMin, nowMin ?: 0).coerceAtMost(limit)

        for (slot in sorted) {
            if (slot.startMin > cursor && slot.startMin - cursor >= 25) {
                timeline += TimelineSlot(
                    startMin = cursor,
                    endMin = slot.startMin,
                    kind = TimelineSlotKind.OPEN_FOCUS_WINDOW,
                    title = "Open focus window",
                    subtitle = "${slot.startMin - cursor}m available",
                )
            }
            timeline += slot
            if (slot.endMin > cursor) {
                cursor = slot.endMin
            }
        }
        if (limit - cursor >= 25) {
            timeline += TimelineSlot(
                startMin = cursor,
                endMin = limit,
                kind = TimelineSlotKind.OPEN_FOCUS_WINDOW,
                title = "Open focus window",
                subtitle = "${limit - cursor}m available",
            )
        }
        return timeline.sortedWith(compareBy<TimelineSlot> { it.startMin }.thenBy { it.kind.ordinal })
    }

    data class PreEventNudgeCandidate(
        val key: String,
        val kind: String, // "class", "habit", "focus"
        val title: String,
        val subject: String,
        val eventStartMs: Long,
        val nudgeAtMs: Long,
        val ttsPrompt: String = "",
        val audioUri: String = "",
    )

    /**
     * Computes 10-minute pre-event nudges for [dateIso] across active [blocks], timed open [tasksForDate],
     * and non-materialized matching [rules].
     */
    fun computePreEventNudges(
        dateIso: String,
        tasksForDate: List<ScheduledTaskEntity>,
        rules: List<RecurringRuleEntity>,
        blocks: List<Block>,
        leadMinutes: Int = 10,
    ): List<PreEventNudgeCandidate> {
        val out = ArrayList<PreEventNudgeCandidate>()
        val seenKeys = HashSet<String>()
        val dowBit = dowBit(dateIso)
        val leadMs = leadMinutes.coerceAtLeast(1) * 60_000L

        // 1. Scheduled blocks (class / focus)
        for (b in blocks) {
            if (!b.activeOn(dateIso, dowBit)) continue
            val hm = formatHm(b.startMin)
            val startMs = dateTimeMillis(dateIso, hm) ?: continue
            val kind = if (b.lock) "focus" else "class"
            val key = "blk:${b.name.trim().lowercase()}:$hm"
            if (seenKeys.add(key)) {
                out += PreEventNudgeCandidate(
                    key = key,
                    kind = kind,
                    title = b.name,
                    subject = b.name,
                    eventStartMs = startMs,
                    nudgeAtMs = startMs - leadMs,
                )
            }
        }

        // 2. Timed open tasks / habit anchors for today
        val materializedKeys = HashSet<String>()
        for (t in tasksForDate) {
            materializedKeys += "${t.subject.trim().lowercase()}|${t.timeHm.trim()}"
            if (t.status == TaskStatus.DONE || t.timeHm.isBlank()) continue
            val startMs = dateTimeMillis(dateIso, t.timeHm) ?: continue
            val kind = if (t.isHabitAnchor) "habit" else "focus"
            val key = "tsk:${t.id}:${t.timeHm}"
            if (seenKeys.add(key)) {
                out += PreEventNudgeCandidate(
                    key = key,
                    kind = kind,
                    title = t.task,
                    subject = t.subject,
                    eventStartMs = startMs,
                    nudgeAtMs = startMs - leadMs,
                    ttsPrompt = t.ttsPrompt,
                    audioUri = t.audioUri,
                )
            }
        }

        // 3. Enabled recurring rules not yet materialized for today
        for (r in rules) {
            if (!r.enabled || r.timeHm.isBlank() || !matchesDay(r.daysMask, dateIso)) continue
            if ("${r.subject.trim().lowercase()}|${r.timeHm.trim()}" in materializedKeys) continue
            val startMs = dateTimeMillis(dateIso, r.timeHm) ?: continue
            val kind = when (r.kind) {
                RuleKind.FIXED -> "class"
                RuleKind.HABIT -> "habit"
                else -> "focus"
            }
            val key = "rule:${r.id}:${r.timeHm}"
            if (seenKeys.add(key)) {
                out += PreEventNudgeCandidate(
                    key = key,
                    kind = kind,
                    title = r.task.ifBlank { r.subject },
                    subject = r.subject,
                    eventStartMs = startMs,
                    nudgeAtMs = startMs - leadMs,
                    ttsPrompt = r.ttsPrompt,
                    audioUri = r.audioUri,
                )
            }
        }

        return out.sortedBy { it.nudgeAtMs }
    }
}
