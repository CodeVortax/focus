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

import android.content.Context
import com.barq.focus.service.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates [FocusPlannerDatabase], Midnight Rollover, One-Task Plate + sequential queue invariants,
 * Next Free Slot rescheduling, Habit Anchor TTS/audio reminders, and [Store] card synchronization.
 */
object PlannerEngine {
    private val mutex = Mutex()

    private val SUBJECT_PALETTE = listOf(0xFF00E5FF, 0xFF34A853, 0xFF4285F4, 0xFFB388FF, 0xFFFF7A1A, 0xFFEA4335).map { it.toInt() }

    /**
     * Runs smart rollover for [todayIso]:
     * 1. Moves yesterday's unfinished tasks -> BACKLOG (never piling on Today's plate).
     * 2. Instantiates today's enabled recurring rules (study / fixed / habit).
     * 3. Feeds max 1 item from Backlog Pool per subject with no active/queued items.
     * 4. Guarantees <= 1 ACTIVE study task per subject on Today's plate.
     * 5. Ensures Study cards exist in [Store] & schedules due Habit Anchor alarms.
     */
    suspend fun runRollover(ctx: Context, todayIso: String = PlannerLogic.todayIso()): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val taskDao = db.scheduledTasks()
            val ruleDao = db.recurringRules()
            val logDao = db.dailyLogs()

            // Materialize today's recurring rules first so computeRollover can keep 1 active per subject.
            val rules = ruleDao.getEnabled()
            for (rule in rules) {
                if (!PlannerLogic.matchesDay(rule.daysMask, todayIso)) continue
                if (!taskDao.hasRuleTaskOnDate(todayIso, rule.id) &&
                    !taskDao.existsBySubjectAndTask(todayIso, rule.subject, rule.task)
                ) {
                    taskDao.upsert(
                        ScheduledTaskEntity(
                            date = todayIso,
                            subject = rule.subject,
                            task = rule.task,
                            minutes = rule.minutes.coerceIn(5, 600),
                            reward = rule.reward.coerceIn(0, 600),
                            timeHm = rule.timeHm,
                            bufferMin = rule.bufferMin.coerceIn(0, 180),
                            status = TaskStatus.QUEUED,
                            isHabitAnchor = rule.kind == RuleKind.HABIT,
                            ttsPrompt = rule.ttsPrompt,
                            audioUri = rule.audioUri,
                            sourceRuleId = rule.id,
                            sortOrder = PlannerLogic.parseHmMinutes(rule.timeHm) ?: 9999,
                        )
                    )
                }
            }

            val relevant = (taskDao.getStaleUnfinished(todayIso) + taskDao.getForDate(todayIso) + taskDao.getBacklog())
                .distinctBy { it.id }
            val result = PlannerLogic.computeRollover(relevant, todayIso)
            if (result.updatedTasks.isNotEmpty()) {
                taskDao.upsertAll(result.updatedTasks)
            }

            // Update yesterday/prior DailyLogs with rolled-over count
            result.movedToBacklogDates.forEach { (d, count) ->
                val prev = logDao.getByDate(d) ?: DailyLogEntity(date = d)
                logDao.upsert(prev.copy(rolledToBacklogCount = prev.rolledToBacklogCount + count))
            }

            // Update today's planned count
            val todayList = taskDao.getForDate(todayIso)
            val curLog = logDao.getByDate(todayIso) ?: DailyLogEntity(date = todayIso)
            val openOrDoneToday = todayList.count { !it.isHabitAnchor }
            if (openOrDoneToday > curLog.plannedCount) {
                logDao.upsert(curLog.copy(plannedCount = openOrDoneToday))
            }

            ensureCardsForSubjects(ctx, todayList.map { it.subject }.distinct())
            scheduleHabitAnchorsForToday(ctx, todayIso, todayList)
            result.fedFromBacklogCount
        }
    }

    /** Ensures every scheduled subject has a Study card in [Store] so timers & Home cards stay synced. */
    fun ensureCardsForSubjects(ctx: Context, subjects: List<String>, preferredMinutes: Map<String, Int> = emptyMap(), preferredReward: Map<String, Int> = emptyMap()) {
        if (subjects.isEmpty()) return
        val store = Store(ctx)
        val cards = store.cards().toMutableList()
        var changed = false
        for (raw in subjects) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            if (cards.none { it.type == CardType.STUDY && it.title.equals(s, ignoreCase = true) }) {
                cards.add(
                    FocusCard(
                        id = System.currentTimeMillis() + cards.size,
                        title = s,
                        type = CardType.STUDY,
                        color = SUBJECT_PALETTE[cards.size % SUBJECT_PALETTE.size],
                        minutes = preferredMinutes[s.lowercase()] ?: 60,
                        reward = preferredReward[s.lowercase()] ?: 10
                    )
                )
                changed = true
            }
        }
        if (changed) store.saveCards(cards)
    }

    /** Marks [taskId] done, pays treat reward if uncredited, updates DailyLog, and promotes 1 next task from queue/backlog. */
    suspend fun completeTask(ctx: Context, taskId: Long): ScheduledTaskEntity? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            val t = dao.getById(taskId) ?: return@withContext null
            if (t.status == TaskStatus.DONE) return@withContext t

            val now = System.currentTimeMillis()
            val doneTask = t.copy(status = TaskStatus.DONE, completedAt = now)
            dao.update(doneTask)

            val store = Store(ctx)
            if (t.reward > 0) {
                store.earn(t.reward)
                store.touchDay()
            }

            val todayIso = PlannerLogic.todayIso()
            val logDao = db.dailyLogs()
            val log = logDao.getByDate(todayIso) ?: DailyLogEntity(date = todayIso)
            logDao.upsert(
                log.copy(
                    completedCount = log.completedCount + 1,
                    treatEarnedMin = log.treatEarnedMin + t.reward,
                )
            )

            // Promote ONLY 1 next task from QUEUED, or feed 1 from BACKLOG into ACTIVE.
            val remaining = dao.getOpenForSubject(t.date, t.subject).filter { !it.isHabitAnchor && it.id != t.id }
            val hasActive = remaining.any { it.status == TaskStatus.ACTIVE }
            if (!hasActive) {
                val nextQueued = remaining.firstOrNull { it.status == TaskStatus.QUEUED }
                if (nextQueued != null) {
                    dao.update(nextQueued.copy(status = TaskStatus.ACTIVE))
                } else {
                    val backlogOne = dao.getBacklog().firstOrNull { !it.isHabitAnchor && it.subject.equals(t.subject, ignoreCase = true) }
                    if (backlogOne != null) {
                        dao.update(backlogOne.copy(date = t.date, status = TaskStatus.ACTIVE))
                    }
                }
            }
            doneTask
        }
    }

    /** Promotes a specific queued or backlog task to become the sole ACTIVE task for its subject today. */
    suspend fun makeActiveOnPlate(ctx: Context, taskId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val target = dao.getById(taskId) ?: return@withContext
            val today = PlannerLogic.todayIso()
            val useDate = if (target.status == TaskStatus.BACKLOG) today else target.date
            val siblings = dao.getOpenForSubject(useDate, target.subject).filter { !it.isHabitAnchor && it.id != target.id }
            siblings.filter { it.status == TaskStatus.ACTIVE }.forEach {
                dao.update(it.copy(status = TaskStatus.QUEUED))
            }
            dao.update(target.copy(date = useDate, status = TaskStatus.ACTIVE))
            ensureCardsForSubjects(ctx, listOf(target.subject))
        }
    }

    /** Adds a new task cleanly: sets it ACTIVE only if the subject has no active task for [date], else QUEUED. */
    suspend fun addScheduledTask(
        ctx: Context,
        date: String,
        subject: String,
        task: String,
        minutes: Int = 60,
        reward: Int = 10,
        timeHm: String = "",
        bufferMin: Int = 0,
        isHabitAnchor: Boolean = false,
        ttsPrompt: String = "",
        audioUri: String = "",
        preferredOrder: Int = 0,
    ): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            val cleanSubj = subject.trim()
            val cleanTask = task.trim()
            if (cleanSubj.isEmpty() || cleanTask.isEmpty()) return@withContext -1L

            val open = dao.getOpenForSubject(date, cleanSubj).filter { !it.isHabitAnchor }
            val status = if (!isHabitAnchor && open.none { it.status == TaskStatus.ACTIVE }) {
                TaskStatus.ACTIVE
            } else {
                TaskStatus.QUEUED
            }
            val id = dao.upsert(
                ScheduledTaskEntity(
                    date = date,
                    subject = cleanSubj,
                    task = cleanTask,
                    minutes = minutes.coerceIn(5, 600),
                    reward = reward.coerceIn(0, 600),
                    timeHm = timeHm.trim(),
                    bufferMin = bufferMin.coerceIn(0, 180),
                    status = status,
                    isHabitAnchor = isHabitAnchor,
                    ttsPrompt = ttsPrompt.trim(),
                    audioUri = audioUri.trim(),
                    sortOrder = if (preferredOrder > 0) preferredOrder else open.size,
                )
            )
            ensureCardsForSubjects(ctx, listOf(cleanSubj), mapOf(cleanSubj.lowercase() to minutes), mapOf(cleanSubj.lowercase() to reward))
            if (date == PlannerLogic.todayIso() && isHabitAnchor && timeHm.isNotBlank()) {
                scheduleHabitAnchorEvent(ctx, cleanTask, date, timeHm, ttsPrompt, audioUri, id)
            }
            id
        }
    }

    /** One-Tap Reschedule -> Tomorrow (or Next Free Slot), preserving One-Task Plate on the source & target day. */
    suspend fun rescheduleTask(ctx: Context, taskId: Long, toNextFreeSlot: Boolean): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            val t = dao.getById(taskId) ?: return@withContext ""
            val today = PlannerLogic.todayIso()
            val baseDate = if (t.date >= today) t.date else today
            val targetDate = if (toNextFreeSlot) {
                PlannerLogic.nextFreeSlotDate(
                    fromDateIso = today,
                    logs = db.dailyLogs().getFrom(today),
                    openTasks = dao.getOpenFrom(today),
                    rules = db.recurringRules().getEnabled()
                )
            } else {
                PlannerLogic.addDays(baseDate, 1)
            }

            val openOnTarget = dao.getOpenForSubject(targetDate, t.subject).filter { !it.isHabitAnchor }
            val targetStatus = if (!t.isHabitAnchor && openOnTarget.none { it.status == TaskStatus.ACTIVE }) {
                TaskStatus.ACTIVE
            } else {
                TaskStatus.QUEUED
            }
            dao.update(t.copy(date = targetDate, status = targetStatus))

            // If we moved the active task off today, promote the next queued item (or 1 backlog item) on the source date!
            if (t.status == TaskStatus.ACTIVE && t.date == today) {
                val leftToday = dao.getOpenForSubject(today, t.subject).filter { !it.isHabitAnchor }
                if (leftToday.none { it.status == TaskStatus.ACTIVE }) {
                    val q = leftToday.firstOrNull { it.status == TaskStatus.QUEUED }
                    if (q != null) dao.update(q.copy(status = TaskStatus.ACTIVE))
                }
            }
            targetDate
        }
    }

    suspend fun toggleFreeDay(ctx: Context, dateIso: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).dailyLogs()
            val cur = dao.getByDate(dateIso) ?: DailyLogEntity(date = dateIso)
            val next = !cur.isFreeDay
            dao.upsert(cur.copy(isFreeDay = next))
            next
        }
    }

    suspend fun updateTaskReward(ctx: Context, taskId: Long, newReward: Int) = withContext(Dispatchers.IO) {
        FocusPlannerDatabase.get(ctx).scheduledTasks().updateReward(taskId, newReward.coerceIn(0, 600))
    }

    /** Schedules today's habit anchors through Focus's existing EventStore + Reminder alarm engine (TTS + human audio). */
    fun scheduleHabitAnchorsForToday(ctx: Context, todayIso: String, tasks: List<ScheduledTaskEntity>) {
        val now = System.currentTimeMillis()
        tasks.filter { it.isHabitAnchor && it.status != TaskStatus.DONE && it.timeHm.isNotBlank() }.forEach { h ->
            scheduleHabitAnchorEvent(ctx, h.task, todayIso, h.timeHm, h.ttsPrompt, h.audioUri, h.id, now)
        }
    }

    private fun scheduleHabitAnchorEvent(
        ctx: Context,
        title: String,
        dateIso: String,
        timeHm: String,
        ttsPrompt: String,
        audioUri: String,
        seedId: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val at = PlannerLogic.dateTimeMillis(dateIso, timeHm) ?: return
        if (at <= now - 5 * 60_000L) return
        val eventId = 800_000_000L + (seedId and 0xFFFFFFL)
        val es = EventStore.get(ctx)
        val existing = es.get(eventId)
        if (existing != null && existing.state == EV_DONE) return
        es.upsert(
            FocusEvent(
                id = eventId,
                title = title,
                at = at,
                level = 0,
                windowH = 1,
                created = existing?.created ?: now,
                state = existing?.state ?: EV_PENDING,
                lastRemind = existing?.lastRemind ?: 0L,
                lastRing = existing?.lastRing ?: 0L,
                snoozeUntil = existing?.snoozeUntil ?: 0L,
                noteId = 0L,
                ttsPrompt = ttsPrompt,
                audioUri = audioUri,
            )
        )
        Reminders.rescheduleEvents(ctx)
    }
}
