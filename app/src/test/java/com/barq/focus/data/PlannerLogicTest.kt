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
}
