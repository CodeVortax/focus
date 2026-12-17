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

package com.barq.focus.ui

import com.barq.companion.core.CompanionBrain
import com.barq.companion.core.CompanionLines
import com.barq.companion.core.Event
import com.barq.companion.core.Mood
import com.barq.companion.core.Poses
import com.barq.companion.core.Prop
import com.barq.companion.core.Reminder
import com.barq.companion.core.reminderProp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionReminderTest {
    private val brain = CompanionBrain()

    @Test
    fun answeringAReminderGivesAShortRestingMoodThenSettles() {
        var s = brain.start(0)
        s = brain.reduce(s, Event.ReminderDone(Reminder.WATER), 1_000)
        assertEquals(Mood.RESTING, s.mood)
        assertEquals(1, s.rests)
        s = brain.reduce(s, Event.Tick, 4_500)
        assertEquals(Mood.RESTING, s.mood)          // inside restingMs, still resting
        s = brain.reduce(s, Event.Tick, 5_100)      // past restingMs
        assertEquals(Mood.IDLE, s.mood)
    }

    @Test
    fun aReminderNeverWakesItMidWorkAndKeepsItWorking() {
        var s = brain.reduce(brain.start(0), Event.WorkStarted, 10)
        s = brain.reduce(s, Event.Reminded(Reminder.WATER), 20)
        assertEquals(Mood.WORKING, s.mood)
    }

    @Test
    fun waterAndTimetableBringProps() {
        assertEquals(Prop.WATER, reminderProp(Reminder.WATER))
        assertEquals(Prop.PHONE_REMINDER, reminderProp(Reminder.TIMETABLE))
        assertEquals(Prop.NONE, reminderProp(Reminder.STRETCH))
    }

    @Test
    fun everyMoodAndModeStillHasAPoseAndALine() {
        for (animal in com.barq.companion.core.Animal.values()) {
            for (mode in com.barq.companion.core.CompanionMode.values()) {
                for (m in Mood.values()) {
                    val pose = Poses.of(m, mode)
                    assertNotNull(pose)
                    val line = CompanionLines.lineFor(com.barq.companion.core.CompanionState(mood = m, animal = animal, mode = mode))
                    assertTrue(line.isNotBlank())
                }
            }
        }
    }

    @Test
    fun lowStimStillRemovesEverythingLoud() {
        for (m in Mood.values()) {
            val pose = Poses.of(m, com.barq.companion.core.CompanionMode.LOW_STIM)
            assertFalse(pose.bounce)
            assertTrue(pose.breathPeriodMs >= 6_500)
        }
    }
}
