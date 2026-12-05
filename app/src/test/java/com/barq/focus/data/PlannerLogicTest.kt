/*
 * Focus: focus, notes and study tools for Android
 * Copyright (C) 2026 MR.English2008
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.barq.focus.data

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerLogicTest {
    @Test
    fun rolloverMovesStaleTasksToBacklogAndFeedsOnlyOnePerSubject() {
        val yesterday = "2026-12-02"
        val today = "2026-12-03"
        val input = listOf(
            ScheduledTaskEntity(id = 1, date = yesterday, subject = "Math", task = "Unfinished 1", status = TaskStatus.ACTIVE, sortOrder = 0),
            ScheduledTaskEntity(id = 2, date = yesterday, subject = "Math", task = "Unfinished 2", status = TaskStatus.QUEUED, sortOrder = 1),
            ScheduledTaskEntity(id = 3, date = yesterday, subject = "Physics", task = "Old lab", status = TaskStatus.QUEUED, sortOrder = 0),
            ScheduledTaskEntity(id = 4, date = today, subject = "Physics", task = "Today lecture", status = TaskStatus.QUEUED, sortOrder = 0),
        )

        val res = PlannerLogic.computeRollover(input, today)
        val byId = res.updatedTasks.associateBy { it.id }

        // Math had nothing scheduled for today -> yesterday's #1 feeds ONLY 1 item onto Today as ACTIVE; #2 stays in BACKLOG
        assertEquals(today, byId.getValue(1L).date)
        assertEquals(TaskStatus.ACTIVE, byId.getValue(1L).status)
        assertEquals(1, byId.getValue(1L).rolloverCount)

        assertEquals(TaskStatus.BACKLOG, byId.getValue(2L).status)
        assertEquals(1, byId.getValue(2L).rolloverCount)

        // Physics already had "Today lecture" queued -> it becomes ACTIVE and yesterday's #3 stays in BACKLOG
        assertEquals(TaskStatus.BACKLOG, byId.getValue(3L).status)
        assertEquals(TaskStatus.ACTIVE, byId.getValue(4L).status)

        assertEquals(3, res.movedToBacklogDates[yesterday])
        assertEquals(1, res.fedFromBacklogCount)
    }

    @Test
    fun rolloverNeverAllowsMoreThanOneActiveTaskPerSubject() {
        val today = "2026-12-03"
        val input = listOf(
            ScheduledTaskEntity(id = 10, date = today, subject = "Biology", task = "Task A", status = TaskStatus.ACTIVE, sortOrder = 0),
            ScheduledTaskEntity(id = 11, date = today, subject = "Biology", task = "Task B", status = TaskStatus.ACTIVE, sortOrder = 1),
            ScheduledTaskEntity(id = 12, date = today, subject = "Biology", task = "Task C", status = TaskStatus.ACTIVE, sortOrder = 2),
        )

        val res = PlannerLogic.computeRollover(input, today)
        assertEquals(1, res.updatedTasks.count { it.status == TaskStatus.ACTIVE })
        assertEquals(2, res.updatedTasks.count { it.status == TaskStatus.QUEUED })
        assertEquals(TaskStatus.ACTIVE, res.updatedTasks.first { it.id == 10L }.status)
    }

    @Test
    fun nextFreeSlotPrefersExplicitFreeDayAndFallsBackToLightestDay() {
        val today = "2026-12-03"
        val day1 = "2026-12-04"
        val day2 = "2026-12-05"
        val day3 = "2026-12-06"

        val busyTasks = listOf(
            ScheduledTaskEntity(id = 1, date = day1, subject = "Math", task = "Heavy", minutes = 180, status = TaskStatus.ACTIVE),
            ScheduledTaskEntity(id = 2, date = day2, subject = "Math", task = "Heavy", minutes = 180, status = TaskStatus.ACTIVE),
        )
        val pickedLight = PlannerLogic.nextFreeSlotDate(today, emptyList(), busyTasks, emptyList())
        assertEquals(day3, pickedLight)

        val markedFree = listOf(DailyLogEntity(date = day2, isFreeDay = true))
        val pickedExplicit = PlannerLogic.nextFreeSlotDate(today, markedFree, busyTasks, emptyList())
        assertEquals(day2, pickedExplicit)
    }

    @Test
    fun buildDailyPathIncludesBuffersCommitmentsHabitsBlocksAndOpenWindows() {
        val thursday = "2026-12-03" // 2026-12-03 is Thursday
        val thursdayMask = PlannerLogic.parseDaysMask(listOf("THU"))
        val mondayMask = PlannerLogic.parseDaysMask(listOf("MON"))

        val tasks = listOf(
            ScheduledTaskEntity(
                id = 1, date = thursday, subject = "Habit", task = "Morning meds",
                minutes = 10, reward = 5, timeHm = "08:00", isHabitAnchor = true,
                ttsPrompt = "Take meds with water"
            ),
            ScheduledTaskEntity(
                id = 2, date = thursday, subject = "Physics", task = "Lecture 2",
                minutes = 90, reward = 15, timeHm = "10:00", bufferMin = 15, status = TaskStatus.ACTIVE
            ),
        )
        val rules = listOf(
            RecurringRuleEntity(
                id = 1, subject = "Gym", daysCsv = "THU", daysMask = thursdayMask,
                task = "Workout", minutes = 60, timeHm = "17:00", kind = RuleKind.FIXED
            ),
            RecurringRuleEntity(
                id = 2, subject = "Skip", daysCsv = "MON", daysMask = mondayMask,
                task = "Monday only", minutes = 60, timeHm = "14:00", kind = RuleKind.FIXED
            ),
        )
        val blocks = listOf(
            Block(id = 1, name = "Deep Focus", startMin = 9 * 60, endMin = 12 * 60, lock = true, strict = false, allowed = emptySet(), daysMask = thursdayMask),
            Block(id = 2, name = "Mon Block", startMin = 9 * 60, endMin = 12 * 60, lock = true, strict = false, allowed = emptySet(), daysMask = mondayMask),
        )

        val timeline = PlannerLogic.buildDailyPath(thursday, tasks, rules, blocks)
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.HABIT_ANCHOR && it.subtitle == "Take meds with water" })
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.BUFFER && it.startMin == 9 * 60 + 45 })
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.STUDY_TASK && it.isActive })
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.FIXED_COMMITMENT && it.title.contains("Gym") })
        assertFalse(timeline.any { it.title.contains("Monday") })
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.BLOCK_WINDOW && it.title == "Deep Focus" })
        assertFalse(timeline.any { it.title == "Mon Block" })
        assertTrue(timeline.any { it.kind == PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW && (it.endMin - it.startMin) >= 25 })
    }

    @Test
    fun todayIsoRespectsDayStartHour() {
        val lateNight = ZonedDateTime.of(2026, 12, 3, 2, 30, 0, 0, ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals("2026-12-02", PlannerLogic.todayIso(nowMs = lateNight, startHour = 4))
        assertEquals("2026-12-03", PlannerLogic.todayIso(nowMs = lateNight, startHour = 0))
    }

    @Test
    fun blockActiveOnFiltersByDateAndDayMask() {
        val thu = "2026-12-03"
        val thuBit = PlannerLogic.dowBit(thu)
        val fri = "2026-12-04"
        val friBit = PlannerLogic.dowBit(fri)

        val thuBlock = Block(1, "Thu Only", 540, 600, true, false, emptySet(), daysMask = 1 shl thuBit)
        assertTrue(thuBlock.activeOn(thu, thuBit))
        assertFalse(thuBlock.activeOn(fri, friBit))

        val dateBlock = Block(2, "Exam Block", 540, 600, true, false, emptySet(), date = fri)
        assertFalse(dateBlock.activeOn(thu, thuBit))
        assertTrue(dateBlock.activeOn(fri, friBit))

        val globalBlock = Block(3, "Every Day", 540, 600, true, false, emptySet())
        assertTrue(globalBlock.activeOn(thu, thuBit))
        assertTrue(globalBlock.activeOn(fri, friBit))
    }

    @Test
    fun projectTasksForDateProjectsStudyRulesOntoFutureDateWithOneTaskPlate() {
        val futureMon = "2026-12-07" // Monday
        val monMask = PlannerLogic.parseDaysMask(listOf("MON", "WED"))
        val tueMask = PlannerLogic.parseDaysMask(listOf("TUE"))
        val rules = listOf(
            RecurringRuleEntity(id = 1L, subject = "Math", daysCsv = "MON,WED", daysMask = monMask, task = "Algebra drills", minutes = 45, reward = 10, kind = RuleKind.STUDY),
            RecurringRuleEntity(id = 2L, subject = "Math", daysCsv = "MON,WED", daysMask = monMask, task = "Geometry proof", minutes = 30, reward = 5, kind = RuleKind.STUDY),
            RecurringRuleEntity(id = 3L, subject = "Physics", daysCsv = "TUE", daysMask = tueMask, task = "Tuesday only", minutes = 40, reward = 10, kind = RuleKind.STUDY),
            RecurringRuleEntity(id = 4L, subject = "Gym", daysCsv = "MON,WED", daysMask = monMask, task = "Workout", minutes = 60, reward = 0, kind = RuleKind.FIXED),
        )
        val materialized = listOf(
            ScheduledTaskEntity(id = 50L, date = futureMon, subject = "Physics", task = "Special lab", status = TaskStatus.QUEUED)
        )

        val projected = PlannerLogic.projectTasksForDate(futureMon, materialized, rules)
        val mathTasks = projected.filter { it.subject == "Math" }
        assertEquals(2, mathTasks.size)
        assertEquals(1, mathTasks.count { it.status == TaskStatus.ACTIVE })
        assertEquals(1, mathTasks.count { it.status == TaskStatus.QUEUED })
        assertTrue(mathTasks.all { it.id <= -100_000L })

        // Tuesday rule & FIXED rule should not project as study tasks
        assertFalse(projected.any { it.task == "Tuesday only" })
        assertFalse(projected.any { it.subject == "Gym" })

        // Materialized Physics QUEUED task promotes to ACTIVE
        val phys = projected.first { it.id == 50L }
        assertEquals(TaskStatus.ACTIVE, phys.status)
    }

    @Test
    fun unifiedProgressAndSubjectStatsDoNotDoubleCountSyncedTasks() {
        val cards = listOf(
            FocusCard(
                id = 1L, title = "Math", type = CardType.STUDY, color = 0xFF4285F4.toInt(), minutes = 45,
                items = listOf(Item("Daily homework", done = true))
            ),
            FocusCard(
                id = 2L, title = "Biology", type = CardType.STUDY, color = 0xFF34A853.toInt(), minutes = 30,
                items = listOf(Item("Read chapter", done = false))
            ),
        )
        val todayPlanned = listOf(
            ScheduledTaskEntity(id = 10L, date = "2026-12-03", subject = "Math", task = "Daily homework", status = TaskStatus.DONE),
            ScheduledTaskEntity(id = 11L, date = "2026-12-03", subject = "Math", task = "Bonus worksheet", status = TaskStatus.ACTIVE),
            ScheduledTaskEntity(id = 12L, date = "2026-12-03", subject = "Habit", task = "Water", status = TaskStatus.QUEUED, isHabitAnchor = true),
        )

        val (done, total) = PlannerLogic.unifiedProgress(cards, todayPlanned)
        assertEquals(1, done)
        assertEquals(3, total) // Daily homework (done once) + Bonus worksheet + Read chapter; habit excluded

        val mathStats = PlannerLogic.unifiedSubjectStats(cards[0], todayPlanned)
        assertEquals(2, mathStats.total)
        assertEquals(1, mathStats.done)
        assertEquals(1, mathStats.left)
        assertEquals("Bonus worksheet", mathStats.activeTask)
    }

    @Test
    fun buildDailyPathRespectsNowMinAndDifferentiatesScheduledEventsFromLocks() {
        val thu = "2026-12-03"
        val blocks = listOf(
            Block(id = 1L, name = "Chemistry Lecture", startMin = 15 * 60, endMin = 16 * 60, lock = false, strict = false),
            Block(id = 2L, name = "Deep Study Lock", startMin = 17 * 60, endMin = 19 * 60, lock = true, strict = false),
        )

        val timeline = PlannerLogic.buildDailyPath(
            dateIso = thu,
            tasksForDate = emptyList(),
            rules = emptyList(),
            blocks = blocks,
            dayStartHour = 7,
            dayEndHour = 22,
            nowMin = 14 * 60,
        )

        val openWindows = timeline.filter { it.kind == PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW }
        assertTrue(openWindows.all { it.startMin >= 14 * 60 })
        assertTrue(openWindows.any { it.startMin == 14 * 60 && it.endMin == 15 * 60 })
        assertTrue(openWindows.any { it.startMin == 16 * 60 && it.endMin == 17 * 60 })
        assertTrue(openWindows.any { it.startMin == 19 * 60 && it.endMin == 22 * 60 })

        val eventSlot = timeline.first { it.title == "Chemistry Lecture" }
        assertFalse(eventSlot.locked)
        assertEquals("Scheduled event", eventSlot.subtitle)

        val lockSlot = timeline.first { it.title == "Deep Study Lock" }
        assertTrue(lockSlot.locked)
        assertEquals("Locked focus window", lockSlot.subtitle)
    }

    @Test
    fun buildDailyPathHidesEarlyMorningBeforeEightAndMicroGapsAndSplitsAssignedSlots() {
        val thu = "2026-12-03"
        // Assigned 60m task at 14:00 inside a 14:00..16:30 open span, plus 20m micro-gap after 16:30..16:50 before 16:50..18:00 block.
        val tasks = listOf(
            ScheduledTaskEntity(id = 1L, date = thu, subject = "Math", task = "Calculus", minutes = 60, timeHm = "14:00", status = TaskStatus.ACTIVE)
        )
        val blocks = listOf(
            Block(id = 10L, name = "Dinner", startMin = 17 * 60 + 10, endMin = 18 * 60, lock = false, strict = false),
            Block(id = 11L, name = "Study Block", startMin = 16 * 60 + 30, endMin = 16 * 60 + 50, lock = true, strict = false),
        )

        val timeline = PlannerLogic.buildDailyPath(
            dateIso = thu,
            tasksForDate = tasks,
            rules = emptyList(),
            blocks = blocks,
            dayStartHour = 6,
            dayEndHour = 22,
            nowMin = null,
        )

        val openWindows = timeline.filter { it.kind == PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW }
        // No task before 08:00 -> open window starts at 08:00, not 06:00
        assertEquals(8 * 60, openWindows.first().startMin)
        assertEquals(14 * 60, openWindows.first().endMin)
        // Remaining free time after 14:00..15:00 task is automatically split into 15:00..16:30
        assertTrue(openWindows.any { it.startMin == 15 * 60 && it.endMin == 16 * 60 + 30 })
        // Micro-gap 16:50..17:10 is only 20 min (< 25 min), so it must be collapsed
        assertFalse(openWindows.any { (it.endMin - it.startMin) < 25 })

        // When an early task exists at 06:30, early morning is shown
        val earlyTimeline = PlannerLogic.buildDailyPath(
            dateIso = thu,
            tasksForDate = listOf(ScheduledTaskEntity(id = 2L, date = thu, subject = "Habit", task = "Fajr Walk", minutes = 20, timeHm = "06:30", isHabitAnchor = true)),
            rules = emptyList(),
            blocks = emptyList(),
            dayStartHour = 6,
            dayEndHour = 22,
            nowMin = null,
        )
        assertTrue(earlyTimeline.any { it.startMin == 6 * 60 + 30 })
    }

    @Test
    fun computePreEventNudgesCalculatesTenMinuteLeadAcrossBlocksTasksAndRules() {
        val thu = "2026-12-03"
        val thuMask = PlannerLogic.parseDaysMask(listOf("THU"))
        val monMask = PlannerLogic.parseDaysMask(listOf("MON"))

        val tasks = listOf(
            ScheduledTaskEntity(id = 1L, date = thu, subject = "Habit", task = "Atomoxe", timeHm = "09:00", isHabitAnchor = true, status = TaskStatus.QUEUED),
            ScheduledTaskEntity(id = 2L, date = thu, subject = "Math", task = "Done task", timeHm = "11:00", status = TaskStatus.DONE),
        )
        val rules = listOf(
            RecurringRuleEntity(id = 3L, subject = "Physics", daysCsv = "THU", daysMask = thuMask, task = "Evening study", timeHm = "18:30", kind = RuleKind.FIXED),
            RecurringRuleEntity(id = 4L, subject = "Bio", daysCsv = "MON", daysMask = monMask, task = "Mon only", timeHm = "13:00", kind = RuleKind.FIXED),
        )
        val blocks = listOf(
            Block(id = 5L, name = "Focus Block", startMin = 15 * 60, endMin = 16 * 60, lock = true, strict = false, allowed = emptySet(), daysMask = thuMask)
        )

        val nudges = PlannerLogic.computePreEventNudges(thu, tasks, rules, blocks, leadMinutes = 10)
        assertEquals(3, nudges.size)
        nudges.forEach { assertEquals(10 * 60_000L, it.eventStartMs - it.nudgeAtMs) }
        assertTrue(nudges.any { it.kind == "habit" && it.title == "Atomoxe" })
        assertTrue(nudges.any { it.kind == "focus" && it.title == "Focus Block" })
        assertTrue(nudges.any { it.kind == "class" && it.title == "Evening study" })
        assertFalse(nudges.any { it.title == "Done task" || it.title == "Mon only" })
    }
}
