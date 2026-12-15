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

/** What a not-free block is for. It only decides the colour on the Now screen. */
enum class BlockKind { SLEEP, SCREEN_FREE, COURSE, STUDY, OTHER, PHONE, UNKNOWN }

/** The pure part of the Now screen: which block you are in, how long is left, what comes next. */
object NowLogic {
    private fun has(n: String, vararg k: String) = k.any { n.contains(it) }

    /** A block's kind, guessed from the words in its name (English or Arabic). Order matters: "screen-free" before "free". */
    fun kindOf(name: String): BlockKind {
        val n = name.lowercase()
        return when {
            has(n, "sleep", "bed", "نوم") -> BlockKind.SLEEP
            has(n, "screen", "شاشة") -> BlockKind.SCREEN_FREE
            has(n, "course", "class", "lecture", "lesson", "كورس", "محاضرة") -> BlockKind.COURSE
            has(n, "study", "homework", "revise", "مذاكرة", "دراسة") -> BlockKind.STUDY
            has(n, "activity", "other", "hobby", "نشاط") -> BlockKind.OTHER
            has(n, "phone", "free", "break", "موبايل", "فراغ", "استراحة") -> BlockKind.PHONE
            else -> BlockKind.UNKNOWN
        }
    }

    /** Minutes until [b] ends, counting across midnight for a block like 23:00 to 07:00. */
    fun minutesLeft(b: Block, nowMin: Int): Int = when {
        b.startMin <= b.endMin -> b.endMin - nowMin
        nowMin >= b.startMin -> 1440 - nowMin + b.endMin
        else -> b.endMin - nowMin
    }

    /** The block you are in right now, or null. */
    fun current(blocks: List<Block>, nowMin: Int, todayIso: String, dowBit: Int): Block? =
        blocks.firstOrNull { it.activeOn(todayIso, dowBit) && it.contains(nowMin) }

    /** The next block that starts later today, or null. */
    fun next(blocks: List<Block>, nowMin: Int, todayIso: String, dowBit: Int): Block? =
        blocks.filter { it.activeOn(todayIso, dowBit) && it.startMin > nowMin }.minByOrNull { it.startMin }
}
