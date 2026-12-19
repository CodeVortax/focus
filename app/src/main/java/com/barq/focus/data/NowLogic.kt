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

    /** Explicit kind if saved on [b], otherwise inferred from its name. */
    fun kindOf(b: Block): BlockKind =
        BlockKind.entries.firstOrNull { it.name == b.kind } ?: kindOf(b.name)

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

    /** Shared ARGB colour per kind so Now screen, block list, and exported PDF match. */
    fun colorInt(k: BlockKind): Int = when (k) {
        BlockKind.SLEEP -> 0xFF1B2A5C.toInt()        // deep navy, like the printed table
        BlockKind.SCREEN_FREE -> 0xFF1E9E63.toInt()  // green: rest, meals, routine
        BlockKind.COURSE -> 0xFF2F6FED.toInt()       // blue: classes
        BlockKind.STUDY -> 0xFF7B5CC4.toInt()        // purple: study blocks
        BlockKind.OTHER -> 0xFFF59E0B.toInt()        // amber: free activity, decide later
        BlockKind.PHONE -> 0xFFD6336C.toInt()        // pink: phone time, a reward
        BlockKind.UNKNOWN -> 0xFF6B7280.toInt()      // grey
    }

    /** Softer version of a kind's colour, for cards that carry dark text. */
    fun colorSoft(k: BlockKind): Int = when (k) {
        BlockKind.SLEEP -> 0xFFDCE8FD.toInt()
        BlockKind.SCREEN_FREE -> 0xFFD6F2E3.toInt()
        BlockKind.COURSE -> 0xFFDCE8FD.toInt()
        BlockKind.STUDY -> 0xFFE6DDF7.toInt()
        BlockKind.OTHER -> 0xFFFDEBC8.toInt()
        BlockKind.PHONE -> 0xFFFBD3E2.toInt()
        BlockKind.UNKNOWN -> 0xFFE5E7EB.toInt()
    }

    fun kindLabel(k: BlockKind): String = when (k) {
        BlockKind.COURSE -> "Course"
        BlockKind.STUDY -> "Study"
        BlockKind.SCREEN_FREE -> "Screen-free"
        BlockKind.PHONE -> "Phone"
        BlockKind.OTHER -> "Other"
        BlockKind.SLEEP -> "Sleep"
        BlockKind.UNKNOWN -> "General"
    }

    /** Smallest 2-minute entry step for Low-energy mode. */
    fun microStep(k: BlockKind): String = when (k) {
        BlockKind.SLEEP -> "Dim the screen, lie down, and close your eyes."
        BlockKind.SCREEN_FREE -> "Put the phone face-down in another room for 2 minutes."
        BlockKind.COURSE -> "Just open the class or notes. Two minutes is enough."
        BlockKind.STUDY -> "Open the book and read one line. You can stop after 2 minutes."
        BlockKind.OTHER -> "Take one tiny step toward your activity. Stopping after 2 minutes is okay."
        BlockKind.PHONE -> "Enjoy your phone guilt-free until the next block."
        BlockKind.UNKNOWN -> "Just start. Two minutes is enough. You are allowed to stop after that."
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
