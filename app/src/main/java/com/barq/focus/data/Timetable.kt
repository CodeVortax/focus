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

/** What a timetable snapshot says you should be doing. Only this, never shame. */
enum class GatePhase { FREE, UPCOMING, NOW }

/**
 * The gate: one answer to "what time is it for?".
 *
 * Every day has one colour-coded timetable. At any minute the gate points at the block you should be in, how long is
 * left, and what the next thing is. When nothing is scheduled it says free time, on purpose, so free time is never
 * something you have to feel guilty about. It is a pure function of the blocks and the clock, so it is unit-tested,
 * and it never counts a streak or fails you.
 */
object TimetableBrain {
    /** How long before a block starts the gate starts pointing at it ("in 5 min: Study"). */
    const val UPCOMING_MIN = 15

    val DAY_LABELS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    private fun fmt(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

    fun clock(m: Int): String = fmt(m)

    fun durationText(min: Int): String = when {
        min <= 0 -> tr("now")
        min < 60 -> trf("%d min", min)
        min % 60 == 0 -> trf("%d h", min / 60)
        else -> trf("%d h %d min", min / 60, min % 60)
    }

    /**
     * The block that started most recently and is still running. Used when two blocks overlap: the last one you
     * walked into is the one the gate talks about.
     */
    fun currentOf(list: List<Block>, nowMin: Int, todayIso: String, dowBit: Int): Block? =
        list.filter { it.activeOn(todayIso, dowBit) && it.contains(nowMin) }.maxByOrNull { it.startMin }

    /** The next block that begins after now, wrapping to tomorrow when today has none left. */
    fun nextOf(list: List<Block>, nowMin: Int, todayIso: String, dowBit: Int): Pair<Block, Int>? {
        val today = list.filter { it.activeOn(todayIso, dowBit) && it.startMin > nowMin }
        today.minByOrNull { it.startMin }?.let { return it to (it.startMin - nowMin) }
        for (d in 1..7) {
            val iso = PlannerLogic.addDays(todayIso, d)
            val bit = (dowBit + d) % 7
            val later = list.filter { it.activeOn(iso, bit) }
            later.minByOrNull { it.startMin }?.let { return it to (1440 - nowMin + it.startMin) }
        }
        return null
    }

    /** Everything still to come today, in order (for the "later" strip). */
    fun restOfDay(list: List<Block>, nowMin: Int, todayIso: String, dowBit: Int): List<Block> =
        list.filter { it.activeOn(todayIso, dowBit) && it.startMin > nowMin }.sortedBy { it.startMin }

    /** The whole day from midnight to midnight, for the timeline strip. Blocks that wrap show as two pieces. */
    fun dayBlocks(list: List<Block>, todayIso: String, dowBit: Int): List<Block> =
        list.filter { it.activeOn(todayIso, dowBit) }.sortedBy { it.startMin }

    /** One calm line for the gate. Colour follows the block kind; the words never scold. */
    fun lineFor(phase: GatePhase, block: Block?, minsLeft: Int, next: Block?, nextIn: Int, lowEnergy: Boolean): String {
        if (phase == GatePhase.NOW && block != null) {
            val kind = NowLogic.kindOf(block)
            val head = when (kind) {
                BlockKind.SLEEP -> trf("Sleep time · %s left. Lights low.", durationText(minsLeft))
                BlockKind.SCREEN_FREE -> trf("Screen-free until %s.", clock(block.endMin))
                BlockKind.COURSE -> trf("Class time · %s left.", durationText(minsLeft))
                BlockKind.STUDY -> trf("Study time · %s left.", durationText(minsLeft))
                BlockKind.PHONE -> trf("Phone time · %s left. Enjoy it guilt-free.", durationText(minsLeft))
                BlockKind.OTHER -> trf("Your activity until %s.", clock(block.endMin))
                BlockKind.UNKNOWN -> trf("Now: %s · %s left.", block.name, durationText(minsLeft))
            }
            return if (lowEnergy) "$head\n" + NowLogic.microStep(kind) else head
        }
        if (phase == GatePhase.UPCOMING && block != null) {
            return trf("%s in %s. You can start with 2 minutes.", block.name, durationText(minsLeft))
        }
        return if (next != null) {
            trf("Free time. Next: %s at %s (%s).", next.name, clock(next.startMin), durationText(nextIn))
        } else {
            tr("Free time. Nothing else planned.")
        }
    }

    /**
     * A gentle reminder that the upcoming block is close. Used by the launcher and the Now screen; never repeated
     * in the same minute by the caller.
     */
    fun nudgeFor(next: Block?, nextIn: Int): String? = when {
        next == null -> null
        nextIn == 0 -> trf("%s starts now. Just open it.", next.name)
        nextIn <= 5 -> trf("%s starts in %d min. Water, then start.", next.name, nextIn)
        nextIn <= UPCOMING_MIN -> trf("%s at %s. Finish what you are doing.", next.name, clock(next.startMin))
        else -> null
    }
}

/** One block, split over midnight into drawable pieces (a 23:00-07:00 sleep becomes two). */
data class BlockSegment(val startMin: Int, val endMin: Int)

/** The segments a block covers today, for the timeline drawing. */
fun Block.segments(): List<BlockSegment> =
    if (startMin <= endMin) listOf(BlockSegment(startMin, endMin))
    else listOf(BlockSegment(startMin, 1440), BlockSegment(0, endMin))

/** A six-block starter week, one of each colour the therapist asked for. Nothing is locked. */
fun weekTemplate(): List<Block> {
    val now = System.currentTimeMillis()
    return listOf(
        Block(now + 1, "Sleep", 23 * 60, 7 * 60, kind = BlockKind.SLEEP.name),
        Block(now + 2, "Course", 9 * 60, 11 * 60, kind = BlockKind.COURSE.name),
        Block(now + 3, "Study", 11 * 60 + 15, 12 * 60 + 15, kind = BlockKind.STUDY.name),
        Block(now + 4, "Screen-free lunch", 12 * 60 + 15, 13 * 60, kind = BlockKind.SCREEN_FREE.name),
        Block(now + 5, "Phone free time", 17 * 60, 18 * 60, kind = BlockKind.PHONE.name),
        Block(now + 6, "Other activity", 18 * 60, 19 * 60, kind = BlockKind.OTHER.name),
    )
}
