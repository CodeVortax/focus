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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableBrainTest {
    private val today = "2026-01-05"          // a Monday
    private val study = Block(1, "Study", 16 * 60, 17 * 60, kind = BlockKind.STUDY.name)
    private val phone = Block(2, "Phone free time", 17 * 60, 18 * 60, kind = BlockKind.PHONE.name)
    private val sleep = Block(3, "Sleep", 23 * 60, 7 * 60, kind = BlockKind.SLEEP.name)
    private val mondayOnly = Block(4, "Course", 9 * 60, 10 * 60, daysMask = 1, kind = BlockKind.COURSE.name)
    private val blocks = listOf(study, phone, sleep, mondayOnly)

    @Test
    fun findsTheBlockYouAreIn() {
        val cur = TimetableBrain.currentOf(blocks, 16 * 60 + 30, today, 0)
        assertEquals("Study", cur?.name)
    }

    @Test
    fun sleepCrossesMidnight() {
        assertEquals("Sleep", TimetableBrain.currentOf(blocks, 2 * 60, today, 0)?.name)
        assertEquals("Sleep", TimetableBrain.currentOf(listOf(sleep), 23 * 60 + 30, today, 0)?.name)
    }

    @Test
    fun dayMaskKeepsMondayCourseOffOtherDays() {
        assertNotNull(TimetableBrain.currentOf(blocks, 9 * 60 + 30, today, 0))
        assertNull(TimetableBrain.currentOf(blocks, 9 * 60 + 30, "2026-01-06", 1))
    }

    @Test
    fun nextBlockWrapsToTomorrow() {
        val next = TimetableBrain.nextOf(listOf(mondayOnly), 20 * 60, today, 0)
        assertEquals("Course", next?.first?.name)
        assertTrue("next day counts from now", (next?.second ?: 0) > 60)
    }

    @Test
    fun freeTimeSaysFreeTime() {
        val line = TimetableBrain.lineFor(GatePhase.FREE, null, 0, phone, 30, lowEnergy = false)
        assertTrue(line.contains("Free time"))
        assertTrue(line.contains("Phone free time"))
    }

    @Test
    fun lowEnergyAddsTheTwoMinuteStep() {
        val line = TimetableBrain.lineFor(GatePhase.NOW, study, 20, phone, 20, lowEnergy = true)
        assertTrue(line.contains(NowLogic.microStep(BlockKind.STUDY)))
    }

    @Test
    fun nudgeOnlyNearTheNextBlock() {
        assertNull(TimetableBrain.nudgeFor(study, 60))
        assertNotNull(TimetableBrain.nudgeFor(study, 10))
        assertNotNull(TimetableBrain.nudgeFor(study, 0))
    }

    @Test
    fun overlappingBlocksPickTheOneYouWalkedInto() {
        val a = Block(10, "Open study", 15 * 60, 17 * 60, kind = BlockKind.STUDY.name)
        val b = Block(11, "Class", 16 * 60, 16 * 60 + 30, kind = BlockKind.COURSE.name)
        assertEquals("Class", TimetableBrain.currentOf(listOf(a, b), 16 * 60 + 10, today, 0)?.name)
    }

    @Test
    fun everyKindHasAColourAndALabel() {
        BlockKind.entries.forEach {
            assertTrue(NowLogic.kindLabel(it).isNotBlank())
            assertTrue(NowLogic.colorInt(it) != 0)
            assertTrue(NowLogic.microStep(it).isNotBlank())
        }
    }

    @Test
    fun weekTemplateCoversEveryColour() {
        val kinds = weekTemplate().map { NowLogic.kindOf(it) }.toSet()
        listOf(BlockKind.SLEEP, BlockKind.COURSE, BlockKind.STUDY, BlockKind.SCREEN_FREE, BlockKind.PHONE, BlockKind.OTHER)
            .forEach { assertTrue("missing $it", it in kinds) }
    }
}

class ReminderBrainTest {
    @Test
    fun quietAtNight() {
        assertNull(
            ReminderBrain.pick(
                nowMs = 10_000_000, lastWaterMs = 0, lastStretchMs = 0, lastEyesMs = 0,
                waterMin = 30, stretchMin = 45, eyesMin = 0, workingSinceMs = 0, nowMinOfDay = 3 * 60,
            )
        )
    }

    @Test
    fun waterComesWhenDue() {
        val now = 10_000_000L
        val r = ReminderBrain.pick(
            nowMs = now, lastWaterMs = now - 51 * 60_000L, lastStretchMs = now, lastEyesMs = now,
            waterMin = 50, stretchMin = 45, eyesMin = 0, workingSinceMs = now - 60 * 60_000L, nowMinOfDay = 14 * 60,
        )
        assertEquals(GentleReminder.WATER, r)
    }

    @Test
    fun stretchOnlyAfterWorkingLongEnough() {
        val now = 10_000_000L
        val early = ReminderBrain.pick(
            nowMs = now, lastWaterMs = now, lastStretchMs = 0, lastEyesMs = now,
            waterMin = 0, stretchMin = 45, eyesMin = 0, workingSinceMs = now - 10 * 60_000L, nowMinOfDay = 14 * 60,
        )
        assertNull(early)
        val later = ReminderBrain.pick(
            nowMs = now, lastWaterMs = now, lastStretchMs = 0, lastEyesMs = now,
            waterMin = 0, stretchMin = 45, eyesMin = 0, workingSinceMs = now - 50 * 60_000L, nowMinOfDay = 14 * 60,
        )
        assertEquals(GentleReminder.STRETCH, later)
    }

    @Test
    fun everythingOffMeansSilence() {
        assertNull(
            ReminderBrain.pick(
                nowMs = 10_000_000, lastWaterMs = 0, lastStretchMs = 0, lastEyesMs = 0,
                waterMin = 0, stretchMin = 0, eyesMin = 0, workingSinceMs = 0, nowMinOfDay = 14 * 60,
            )
        )
    }
}
