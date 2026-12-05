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
import com.barq.focus.service.PreEventNudger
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

            val todayList = taskDao.getForDate(todayIso)
            val backlogList = taskDao.getBacklog()
            val curLog = logDao.getByDate(todayIso) ?: DailyLogEntity(date = todayIso)
            val openOrDoneToday = todayList.count { !it.isHabitAnchor }
            if (openOrDoneToday > curLog.plannedCount) {
                logDao.upsert(curLog.copy(plannedCount = openOrDoneToday))
            }

            // Strip planner-managed open items from legacy cards if they were rolled to backlog and aren't open today.
            val backlogKeys = backlogList.map { "${it.subject.trim().lowercase()}|${it.task.trim().lowercase()}" }.toSet()
            val todayOpenKeys = todayList.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE }
                .map { "${it.subject.trim().lowercase()}|${it.task.trim().lowercase()}" }.toSet()
            if (backlogKeys.isNotEmpty()) {
                val store = Store(ctx)
                val updatedCards = store.cards().map { c ->
                    if (c.type != CardType.STUDY) c else c.copy(
                        items = c.items.filterNot { it.paid && !it.done && !it.weekly &&
                            "${c.title.trim().lowercase()}|${it.text.trim().lowercase()}" in backlogKeys &&
                            "${c.title.trim().lowercase()}|${it.text.trim().lowercase()}" !in todayOpenKeys
                        }
                    )
                }
                store.saveCards(updatedCards)
            }

            ensureCardsForSubjects(ctx, todayList.map { it.subject }.distinct())
            scheduleHabitAnchorsForToday(ctx, todayIso, todayList)
            PreEventNudger.rescheduleAsync(ctx)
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

    /** Finds or creates a Study [FocusCard] for [subject] so a timer can launch immediately. */
    fun ensureCardForSubject(ctx: Context, subject: String, preferredMinutes: Int = 60, preferredReward: Int = 10): FocusCard? {
        val clean = subject.trim()
        if (clean.isEmpty()) return null
        ensureCardsForSubjects(
            ctx,
            listOf(clean),
            mapOf(clean.lowercase() to preferredMinutes.coerceIn(5, 600)),
            mapOf(clean.lowercase() to preferredReward.coerceIn(0, 600))
        )
        return Store(ctx).cards().firstOrNull { it.type == CardType.STUDY && it.title.equals(clean, ignoreCase = true) }
    }

    /** Assigns an existing (today, future, backlog, or virtual recurring) task to [dateIso] at [timeHm]. */
    suspend fun assignTaskToWindow(
        ctx: Context,
        dateIso: String,
        task: ScheduledTaskEntity,
        timeHm: String,
    ): ScheduledTaskEntity? = withContext(Dispatchers.IO) {
        val real = if (task.id <= 0L) materializeTaskIfProjected(ctx, task.copy(date = dateIso, timeHm = timeHm)) else task
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val cur = dao.getById(real.id) ?: real
            val fromDate = cur.date
            val openOnTarget = dao.getOpenForSubject(dateIso, cur.subject).filter { !it.isHabitAnchor && it.id != cur.id }
            val nextStatus = when {
                cur.isHabitAnchor -> cur.status
                cur.status == TaskStatus.ACTIVE && fromDate == dateIso -> TaskStatus.ACTIVE
                openOnTarget.none { it.status == TaskStatus.ACTIVE } -> TaskStatus.ACTIVE
                else -> TaskStatus.QUEUED
            }
            val updated = cur.copy(
                date = dateIso,
                timeHm = timeHm.trim(),
                status = nextStatus,
                sortOrder = PlannerLogic.parseHmMinutes(timeHm) ?: cur.sortOrder,
            )
            dao.update(updated)
            if (cur.status == TaskStatus.ACTIVE && fromDate != dateIso) {
                val left = dao.getOpenForSubject(fromDate, cur.subject).filter { !it.isHabitAnchor }
                if (left.none { it.status == TaskStatus.ACTIVE }) {
                    left.firstOrNull { it.status == TaskStatus.QUEUED }?.let { dao.update(it.copy(status = TaskStatus.ACTIVE)) }
                }
            }
            ensureCardsForSubjects(
                ctx,
                listOf(updated.subject),
                mapOf(updated.subject.lowercase() to updated.minutes),
                mapOf(updated.subject.lowercase() to updated.reward)
            )
            PreEventNudger.rescheduleAsync(ctx)
            updated
        }
    }

    /** Materializes a virtual projected recurring task (negative id) into Room so edits/completions persist. */
    suspend fun materializeTaskIfProjected(ctx: Context, task: ScheduledTaskEntity): ScheduledTaskEntity = withContext(Dispatchers.IO) {
        if (task.id > 0L) return@withContext task
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            val existing = dao.getForDate(task.date).firstOrNull {
                (task.sourceRuleId > 0L && it.sourceRuleId == task.sourceRuleId) ||
                    (it.subject.equals(task.subject, true) && it.task.equals(task.task, true))
            }
            if (existing != null) return@withContext existing

            val open = dao.getOpenForSubject(task.date, task.subject).filter { !it.isHabitAnchor }
            val status = if (!task.isHabitAnchor && open.none { it.status == TaskStatus.ACTIVE }) {
                TaskStatus.ACTIVE
            } else {
                TaskStatus.QUEUED
            }
            val newId = dao.upsert(task.copy(id = 0L, status = status))
            ensureCardsForSubjects(
                ctx,
                listOf(task.subject),
                mapOf(task.subject.lowercase() to task.minutes),
                mapOf(task.subject.lowercase() to task.reward)
            )
            dao.getById(newId) ?: task.copy(id = newId, status = status)
        }
    }

    /** Marks [taskId] done, pays treat reward if uncredited, updates DailyLog & Store card mirror, and promotes 1 next task. */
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
            val todayIso = PlannerLogic.todayIso(startHour = store.dayStartHour)
            val isManualMirror = t.sourceRuleId == -1L
            if (!isManualMirror && t.reward > 0) {
                store.earn(t.reward)
                store.touchDay()
            }

            if (t.date == todayIso && !t.isHabitAnchor) {
                val cards = store.cards().toMutableList()
                val ci = cards.indexOfFirst { it.type == CardType.STUDY && it.title.equals(t.subject, true) }
                if (ci >= 0) {
                    val c = cards[ci]
                    val idx = c.items.indexOfFirst { !it.weekly && it.text.trim().equals(t.task.trim(), true) }
                    if (idx >= 0) {
                        val updatedItems = c.items.toMutableList()
                        updatedItems[idx] = updatedItems[idx].copy(done = true, paid = if (isManualMirror) updatedItems[idx].paid else true)
                        cards[ci] = c.copy(items = updatedItems)
                        store.saveCards(cards)
                    }
                }
                store.settle(store.cards())
            }

            val logDao = db.dailyLogs()
            val log = logDao.getByDate(todayIso) ?: DailyLogEntity(date = todayIso)
            logDao.upsert(
                log.copy(
                    completedCount = log.completedCount + 1,
                    treatEarnedMin = log.treatEarnedMin + (if (isManualMirror) 0 else t.reward),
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
            PreEventNudger.rescheduleAsync(ctx)
            doneTask
        }
    }

    /** Promotes a specific queued or backlog task to become the sole ACTIVE task for its subject today. */
    suspend fun makeActiveOnPlate(ctx: Context, taskId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val target = dao.getById(taskId) ?: return@withContext
            val today = PlannerLogic.todayIso(startHour = Store(ctx).dayStartHour)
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
            val todayIso = PlannerLogic.todayIso(startHour = Store(ctx).dayStartHour)
            if (date == todayIso && isHabitAnchor && timeHm.isNotBlank()) {
                scheduleHabitAnchorEvent(ctx, cleanTask, date, timeHm, ttsPrompt, audioUri, id)
            }
            PreEventNudger.rescheduleAsync(ctx)
            id
        }
    }

    /** Mirrors a task added manually inside SubjectScreen onto Today's Room plate/queue. */
    suspend fun syncManualAddedToToday(ctx: Context, todayIso: String, subject: String, taskText: String, minutes: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val cleanSubj = subject.trim()
            val cleanTask = taskText.trim()
            if (cleanSubj.isEmpty() || cleanTask.isEmpty()) return@withContext
            if (dao.existsBySubjectAndTask(todayIso, cleanSubj, cleanTask)) return@withContext
            val open = dao.getOpenForSubject(todayIso, cleanSubj).filter { !it.isHabitAnchor }
            val status = if (open.none { it.status == TaskStatus.ACTIVE }) TaskStatus.ACTIVE else TaskStatus.QUEUED
            dao.upsert(
                ScheduledTaskEntity(
                    date = todayIso,
                    subject = cleanSubj,
                    task = cleanTask,
                    minutes = minutes.coerceIn(5, 600),
                    reward = 0,
                    status = status,
                    sourceRuleId = -1L,
                    sortOrder = open.size,
                )
            )
        }
    }

    /** Mirrors a manual TaskRow toggle inside SubjectScreen back to Today's Room task. */
    suspend fun syncManualToggledOnToday(ctx: Context, todayIso: String, subject: String, taskText: String, done: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val match = dao.getForDate(todayIso).firstOrNull {
                !it.isHabitAnchor && it.subject.equals(subject, true) && it.task.trim().equals(taskText.trim(), true)
            } ?: return@withContext
            if (done && match.status != TaskStatus.DONE) {
                dao.update(match.copy(status = TaskStatus.DONE, completedAt = System.currentTimeMillis()))
                val remaining = dao.getOpenForSubject(todayIso, match.subject).filter { !it.isHabitAnchor && it.id != match.id }
                if (remaining.none { it.status == TaskStatus.ACTIVE }) {
                    remaining.firstOrNull { it.status == TaskStatus.QUEUED }?.let { dao.update(it.copy(status = TaskStatus.ACTIVE)) }
                }
            } else if (!done && match.status == TaskStatus.DONE) {
                val open = dao.getOpenForSubject(todayIso, match.subject).filter { !it.isHabitAnchor }
                val newStatus = if (open.none { it.status == TaskStatus.ACTIVE }) TaskStatus.ACTIVE else TaskStatus.QUEUED
                dao.update(match.copy(status = newStatus, completedAt = 0L))
            }
        }
    }

    /** Mirrors a manual TaskRow deletion inside SubjectScreen to Today's Room task. */
    suspend fun syncManualDeletedOnToday(ctx: Context, todayIso: String, subject: String, taskText: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            val match = dao.getForDate(todayIso).firstOrNull {
                !it.isHabitAnchor && it.subject.equals(subject, true) && it.task.trim().equals(taskText.trim(), true)
            } ?: return@withContext
            dao.deleteById(match.id)
            if (match.status == TaskStatus.ACTIVE) {
                val remaining = dao.getOpenForSubject(todayIso, match.subject).filter { !it.isHabitAnchor }
                if (remaining.none { it.status == TaskStatus.ACTIVE }) {
                    remaining.firstOrNull { it.status == TaskStatus.QUEUED }?.let { dao.update(it.copy(status = TaskStatus.ACTIVE)) }
                }
            }
        }
    }

    /** Deletes a concrete Room task and keeps Store's today card mirror + Next Active task in sync. */
    suspend fun deleteTask(ctx: Context, task: ScheduledTaskEntity) = withContext(Dispatchers.IO) {
        if (task.id <= 0L) return@withContext
        mutex.withLock {
            val dao = FocusPlannerDatabase.get(ctx).scheduledTasks()
            dao.deleteById(task.id)
            val store = Store(ctx)
            val todayIso = PlannerLogic.todayIso(startHour = store.dayStartHour)
            if (task.date == todayIso && !task.isHabitAnchor) {
                val cards = store.cards().toMutableList()
                val ci = cards.indexOfFirst { it.type == CardType.STUDY && it.title.equals(task.subject, true) }
                if (ci >= 0) {
                    val filtered = cards[ci].items.filterNot { !it.weekly && it.text.trim().equals(task.task.trim(), true) }
                    if (filtered.size != cards[ci].items.size) {
                        cards[ci] = cards[ci].copy(items = filtered)
                        store.saveCards(cards)
                        store.settle(store.cards())
                    }
                }
            }
            if (task.status == TaskStatus.ACTIVE) {
                val remaining = dao.getOpenForSubject(task.date, task.subject).filter { !it.isHabitAnchor }
                if (remaining.none { it.status == TaskStatus.ACTIVE }) {
                    remaining.firstOrNull { it.status == TaskStatus.QUEUED }?.let { dao.update(it.copy(status = TaskStatus.ACTIVE)) }
                }
            }
            PreEventNudger.rescheduleAsync(ctx)
        }
    }

    /** One-Tap Reschedule -> Tomorrow (or Next Free Slot), preserving One-Task Plate on the source & target day. */
    suspend fun rescheduleTask(ctx: Context, taskId: Long, toNextFreeSlot: Boolean): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = FocusPlannerDatabase.get(ctx)
            val dao = db.scheduledTasks()
            val t = dao.getById(taskId) ?: return@withContext ""
            val store = Store(ctx)
            val today = PlannerLogic.todayIso(startHour = store.dayStartHour)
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

            // Remove matching open item from today's FocusCard mirror if it moved off Today
            if (t.date == today && targetDate != today && !t.isHabitAnchor) {
                val cards = store.cards().toMutableList()
                val ci = cards.indexOfFirst { it.type == CardType.STUDY && it.title.equals(t.subject, true) }
                if (ci >= 0) {
                    val filtered = cards[ci].items.filterNot { !it.done && !it.weekly && it.text.trim().equals(t.task.trim(), true) }
                    if (filtered.size != cards[ci].items.size) {
                        cards[ci] = cards[ci].copy(items = filtered)
                        store.saveCards(cards)
                    }
                }
            }

            // If we moved the active task off today/source date, promote the next queued item!
            if (t.status == TaskStatus.ACTIVE) {
                val leftOnSource = dao.getOpenForSubject(t.date, t.subject).filter { !it.isHabitAnchor }
                if (leftOnSource.none { it.status == TaskStatus.ACTIVE }) {
                    leftOnSource.firstOrNull { it.status == TaskStatus.QUEUED }?.let { dao.update(it.copy(status = TaskStatus.ACTIVE)) }
                }
            }
            PreEventNudger.rescheduleAsync(ctx)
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
