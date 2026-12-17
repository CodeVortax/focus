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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One gentle reminder, as plain data. The UI turns it into words and the pet answers it with a gesture. */
enum class GentleReminder { WATER, STRETCH, EYES_REST, TIMETABLE }

/**
 * Decides when to mention water, a stretch, or the next block. Pure and boring on purpose: no chains, no breaks, no
 * "you failed". [pick] takes the clock, what you are doing and when each reminder last fired, and returns at most one
 * thing to say. The companion (and the launcher pill) read that.
 */
object ReminderBrain {
    /** The next reminder, or null. [waterMin]/[stretchMin]/[eyesMin] are 0 when that reminder is off. */
    fun pick(
        nowMs: Long,
        lastWaterMs: Long,
        lastStretchMs: Long,
        lastEyesMs: Long,
        waterMin: Int,
        stretchMin: Int,
        eyesMin: Int,
        workingSinceMs: Long,
        nowMinOfDay: Int,
    ): GentleReminder? {
        val h = nowMinOfDay / 60
        // Sleep hours are quiet: nothing wakes you up to drink water at 3 a.m.
        if (h >= 23 || h < 7) return null
        val workingMinutes = if (workingSinceMs > 0 && nowMs > workingSinceMs) (nowMs - workingSinceMs) / 60_000L else 0L
        fun due(last: Long, every: Int): Boolean = every > 0 && nowMs - last >= every * 60_000L

        if (due(lastWaterMs, waterMin)) return GentleReminder.WATER
        if (due(lastEyesMs, eyesMin)) return GentleReminder.EYES_REST
        if (stretchMin > 0 && workingMinutes >= stretchMin && nowMs - lastStretchMs >= stretchMin * 60_000L) return GentleReminder.STRETCH
        return null
    }

    fun text(r: GentleReminder): String = when (r) {
        GentleReminder.WATER -> tr("Sip of water? Your pet is holding the glass for you.")
        GentleReminder.STRETCH -> tr("Shoulders down, big stretch. Nothing else is needed.")
        GentleReminder.EYES_REST -> tr("Look far away for 20 seconds. Eyes off the screen.")
        GentleReminder.TIMETABLE -> tr("The colour changed. Open the timetable if you lost your place.")
    }
}

/** Small bridge so the overlay/launcher and the Now screen can show the same pending reminder once. */
object ReminderState {
    var pending by mutableStateOf<GentleReminder?>(null)
    var tick by mutableIntStateOf(0)
    var lastWaterMs = 0L
    var lastStretchMs = 0L
    var lastEyesMs = 0L
    var workingSinceMs = 0L
}
