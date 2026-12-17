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
import org.junit.Assert.assertNull
import org.junit.Test

class NowLogicTest {
    private val sleep = Block(1, "Sleep", 23 * 60, 7 * 60)
    private val course = Block(2, "Course", 9 * 60, 11 * 60, daysMask = 1)        // Mondays only
    private val study = Block(3, "Study", 13 * 60, 15 * 60)

    @Test fun kindFollowsTheName() {
        assertEquals(BlockKind.SLEEP, NowLogic.kindOf("Sleep"))
        assertEquals(BlockKind.SCREEN_FREE, NowLogic.kindOf("Screen-free time"))
        assertEquals(BlockKind.COURSE, NowLogic.kindOf("Courses"))
        assertEquals(BlockKind.STUDY, NowLogic.kindOf("Study"))
        assertEquals(BlockKind.OTHER, NowLogic.kindOf("Free time: other activity"))
        assertEquals(BlockKind.PHONE, NowLogic.kindOf("Free time (phone)"))
        assertEquals(BlockKind.UNKNOWN, NowLogic.kindOf("Dentist"))
    }

    @Test fun minutesLeftCountsAcrossMidnight() {
        assertEquals(120, NowLogic.minutesLeft(study, 13 * 60))
        assertEquals(8 * 60, NowLogic.minutesLeft(sleep, 23 * 60))
        assertEquals(30, NowLogic.minutesLeft(sleep, 6 * 60 + 30))
    }

    @Test fun currentRespectsDaysAndMidnight() {
        val all = listOf(sleep, course, study)
        assertEquals(course, NowLogic.current(all, 10 * 60, "2026-12-14", 0))        // Monday
        assertNull(NowLogic.current(all, 10 * 60, "2026-12-15", 1))                  // Tuesday: no course
        assertEquals(sleep, NowLogic.current(all, 2 * 60, "2026-12-15", 1))
    }

    @Test fun nextIsTheEarliestLaterBlockToday() {
        val all = listOf(sleep, course, study)
        assertEquals(course, NowLogic.next(all, 8 * 60, "2026-12-14", 0))
        assertEquals(study, NowLogic.next(all, 12 * 60, "2026-12-14", 0))
        assertEquals(study, NowLogic.next(all, 8 * 60, "2026-12-15", 1))
    }
}
