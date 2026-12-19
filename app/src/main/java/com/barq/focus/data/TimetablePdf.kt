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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

/**
 * The printable 7-day timetable, laid out like a planner page rather than a database dump:
 *
 *   1. the guide — how to recover after an interruption, what every colour means, what to know
 *   2. the week at a glance — seven columns, 07:00–24:00, every block in its colour with its label inside
 *   3–9. one page per day — every block with its exact times, length and what to actually do in it
 *
 * A4 portrait (595 × 842 pt) because that is what a school folder and a home printer expect, and each day page
 * carries one line at the top: "low energy? do just 5 minutes of this". Nothing in it counts, scores or scolds.
 */
object TimetablePdf {
    private const val PAGE_W = 595
    private const val PAGE_H = 842

    private const val INK = 0xFF1F2937.toInt()
    private const val MUTED = 0xFF6B7280.toInt()
    private const val LINE = 0xFFE5E7EB.toInt()
    private const val NAVY = 0xFF1B2A5C.toInt()
    private const val NAVY_2 = 0xFF2B3A73.toInt()

    private val DAYS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    private val FULL_DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val LEGEND_KINDS = listOf(
        BlockKind.COURSE, BlockKind.STUDY, BlockKind.SCREEN_FREE,
        BlockKind.PHONE, BlockKind.OTHER, BlockKind.SLEEP, BlockKind.UNKNOWN
    )

    /** What each colour means, in the same voice as the printed plan the person already likes. */
    private val GUIDE = listOf(
        BlockKind.COURSE to "Your classes. Just attend; that is the whole job.",
        BlockKind.STUDY to "30 minutes on, 10 off. Use a visible timer.",
        BlockKind.SCREEN_FREE to "Meals, wake-up, breaks, wind-down. No phone.",
        BlockKind.PHONE to "Your phone time. Enjoy it fully, then stop at the end.",
        BlockKind.OTHER to "Decide in the moment: walk, draw, music, family.",
        BlockKind.SLEEP to "Same time every day, phone charging away from bed.",
        BlockKind.UNKNOWN to "Anything else. The name tells you what it is.",
    )

    /** The startup guide, printed first so the first thing on the page is "how to recover". */
    private val RECOVER = listOf(
        "Look at the clock.",
        "Find that time on today's page. The colour tells you what kind of block it is.",
        "Start THAT row. Do not try to repair or catch up on what you missed.",
        "Low energy, low motivation, low focus? Do just 5 minutes of that row, then decide again.",
    )

    private val TIPS = listOf(
        "Follow the clock, not the mood." to "Feelings of low energy are normal. The table decides what happens next, not how you feel right now.",
        "Use the 5-minute ladder." to "Open the book. Do 5 minutes. If you can continue, finish the block; if not, you still did 5 minutes.",
        "Set a visible timer." to "A kitchen timer or a phone timer for each study/break cycle. Watching time move beats guessing it.",
        "Make the phone harder to reach." to "During screen-free blocks put it in another room or a drawer. Out of sight beats willpower.",
        "One task per row." to "Write the task before the block starts, not during it.",
        "Move during breaks." to "Stand, stretch, walk, drink water. Do not scroll on breaks; it steals the next block.",
        "Prepare tomorrow at night." to "Use the last free slot to write tomorrow's top three tasks and lay out what you need.",
        "Study with someone." to "Sit with a friend or family member doing their own work. Presence beats motivation.",
        "Protect your sleep." to "Same sleep and wake time every day, including weekends.",
        "Missed a block? Skip it." to "Do not catch up. Jump to the row the clock is on. A tough hour must not ruin the whole day.",
    )

    private fun fmt(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

    private fun dur(min: Int): String = when {
        min <= 0 -> "0 min"
        min < 60 -> "$min min"
        min % 60 == 0 -> "${min / 60}h"
        else -> "${min / 60}h ${min % 60}m"
    }

    private fun paint(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
        typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun Canvas.fillRound(color: Int, l: Float, t: Float, r: Float, b: Float, radius: Float = 6f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        drawRoundRect(RectF(l, t, r, b), radius, radius, p)
    }

    /** Wraps [text] into lines that fit [maxWidth] in [p]. */
    private fun wrap(text: String, p: Paint, maxWidth: Float): List<String> {
        val words = text.split(' ')
        val lines = ArrayList<String>()
        var cur = StringBuilder()
        for (w in words) {
            val next = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(next) <= maxWidth) cur = StringBuilder(next) else { if (cur.isNotEmpty()) lines += cur.toString(); cur = StringBuilder(w) }
        }
        if (cur.isNotEmpty()) lines += cur.toString()
        return lines
    }

    private fun Canvas.header(title: String, subtitle: String, page: Int, pages: Int) {
        drawColor(Color.WHITE)
        fillRound(NAVY, 0f, 0f, PAGE_W.toFloat(), 70f, 0f)
        drawText(title, 30f, 40f, paint(21f, Color.WHITE, bold = true))
        drawText(subtitle, 30f, 58f, paint(9.5f, 0xFFE5E7EB.toInt()))
        val foot = paint(8f, MUTED)
        foot.textAlign = Paint.Align.RIGHT
        drawText("Page $page of $pages", PAGE_W - 30f, PAGE_H - 22f, foot)
        val left = paint(8f, MUTED)
        drawText("Focus · structure tool, not medical advice", 30f, PAGE_H - 22f, left)
    }

    /** The 7 days that actually have blocks, each with its blocks, or null when there is nothing to print. */
    private class Day(val idx: Int, val blocks: List<Block>)

    private fun daysWithBlocks(blocks: List<Block>): List<Day> =
        (0..6).map { d -> Day(d, blocks.filter { it.daysMask == 0 || (it.daysMask and (1 shl d)) != 0 }.sortedBy { it.startMin }) }
            .filter { it.blocks.isNotEmpty() }

    fun pageCount(blocks: List<Block>): Int = 2 + daysWithBlocks(blocks).size

    fun write(blocks: List<Block>, out: OutputStream) {
        val doc = PdfDocument()
        val total = pageCount(blocks)
        var n = 1
        fun page(draw: Canvas.() -> Unit) {
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create()
            val p = doc.startPage(info)
            p.canvas.draw()
            doc.finishPage(p)
            n++
        }
        page { guide(total) }
        page { week(blocks, total) }
        daysWithBlocks(blocks).forEach { d -> page { day(d, total) } }
        doc.writeTo(out)
        doc.close()
    }

    // ---- 1. the guide ---------------------------------------------------------------------------------------

    private fun Canvas.guide(total: Int) {
        header("My Daily Structure Timetable", "7 days · one colour per kind of time · start with 2 minutes", 1, total)

        var y = 100f
        drawText("If something interrupts you, do this (every time)", 30f, y, paint(13f, INK, bold = true))
        y += 24f
        RECOVER.forEachIndexed { i, step ->
            val c = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E9E63.toInt() }
            drawCircle(40f, y - 4f, 9f, c)
            val n = paint(9.5f, Color.WHITE, bold = true)
            n.textAlign = Paint.Align.CENTER
            drawText("${i + 1}", 40f, y, n)
            drawText(step, 58f, y, paint(10f, INK))
            y += 20f
        }

        y += 14f
        drawText("Colour guide", 30f, y, paint(13f, INK, bold = true))
        y += 14f
        GUIDE.forEach { (kind, text) ->
            fillRound(NowLogic.colorInt(kind), 30f, y, 50f, y + 12f, 3f)
            drawText(NowLogic.kindLabel(kind), 58f, y + 10f, paint(10f, INK, bold = true))
            drawText(text, 170f, y + 10f, paint(9.5f, INK))
            y += 20f
        }

        y += 12f
        drawText("Good to know", 30f, y, paint(13f, INK, bold = true))
        y += 16f
        listOf(
            "Rest rows count as wins. Doing a rest row on time is just as good as doing a study row.",
            "Online lectures need a screen. Use only the lecture; close everything else first.",
            "Keep this page with you. Pin the week page on your wall or photograph it for your phone.",
        ).forEach {
            wrap(it, paint(9.5f, MUTED), PAGE_W - 60f).forEach { line ->
                drawText("•", 30f, y, paint(9.5f, MUTED))
                drawText(line, 42f, y, paint(9.5f, MUTED))
                y += 14f
            }
            y += 2f
        }

        y = PAGE_H - 120f
        fillRound(0xFFD6F2E3.toInt(), 30f, y, PAGE_W - 30f, y + 70f, 8f)
        drawText("You are doing something good for yourself.", 44f, y + 26f, paint(12f, INK, bold = true))
        drawText("Small steps count. Missing a block is information, not failure.", 44f, y + 46f, paint(9.5f, INK))
    }

    // ---- 2. the week at a glance -----------------------------------------------------------------------------

    private fun Canvas.week(blocks: List<Block>, total: Int) {
        // which hours the week actually uses, so a plan that starts at 07:00 is not a thin band at the bottom
        val used = blocks.filter { it.daysMask != 0 || it.date.isBlank() }
        val fromH = (used.minOfOrNull { it.startMin }?.div(60) ?: 7).coerceIn(0, 22)
        val toH = (used.maxOfOrNull { if (it.endMin == 0) 24 else ((it.endMin + 59) / 60) } ?: 23).coerceIn(fromH + 1, 24)
        header("Week at a glance", "24 hours on the left, seven days across · ${fmt(fromH * 60)} – ${fmt(toH * 60 % 1440)}", 2, total)

        val left = 52f
        val top = 96f
        val right = PAGE_W - 24f
        val bottom = PAGE_H - 56f
        val colW = (right - left) / 7f

        val axis = paint(7.5f, MUTED)
        axis.textAlign = Paint.Align.RIGHT
        for (h in fromH..toH) {
            val y = top + (h - fromH) / (toH - fromH).toFloat() * (bottom - top)
            drawText("%02d:00".format(h % 24), left - 6f, y + 2.5f, axis)
            val g = Paint().apply { color = LINE; strokeWidth = 0.6f }
            drawLine(left, y, right, y, g)
        }

        val dayPaint = paint(8f, INK, bold = true)
        dayPaint.textAlign = Paint.Align.CENTER
        DAYS.forEachIndexed { i, d ->
            drawText(d, left + i * colW + colW / 2f, top - 8f, dayPaint)
        }

        for (i in 0..6) {
            val dayBlocks = blocks.filter { (it.daysMask == 0 || (it.daysMask and (1 shl i)) != 0) && it.date.isBlank() }
            val x1 = left + i * colW + 1.5f
            val x2 = left + (i + 1) * colW - 1.5f
            dayBlocks.forEach { b ->
                val kind = NowLogic.kindOf(b)
                val segs = b.segments()
                segs.forEach { seg ->
                    val sMin = seg.startMin.coerceAtLeast(fromH * 60)
                    val eMin = seg.endMin.coerceAtMost(toH * 60)
                    if (eMin <= sMin) return@forEach
                    val y1 = top + (sMin - fromH * 60) / ((toH - fromH) * 60f) * (bottom - top)
                    val y2 = top + (eMin - fromH * 60) / ((toH - fromH) * 60f) * (bottom - top)
                    fillRound(NowLogic.colorInt(kind), x1, y1 + 0.7f, x2, (y2 - 0.7f).coerceAtLeast(y1 + 7f), 3f)
                    val cardText = paint(7f, Color.WHITE, bold = true)
                    val room = (y2 - y1)
                    if (room >= 13f) {
                        val maxW = colW - 8f
                        var label = b.name
                        while (cardText.measureText(label) > maxW && label.length > 3) label = label.dropLast(2)
                        if (label != b.name) label = label.trimEnd() + "…"
                        drawText(label, x1 + 3f, y1 + 8.5f, cardText)
                    }
                    if (room >= 24f) {
                        drawText("${fmt(seg.startMin)}–${fmt(seg.endMin)}", x1 + 3f, y1 + 17f, paint(6f, 0xFFF3F4F6.toInt()))
                    }
                }
            }
        }
        // hour grid on top, so long blocks do not hide the lines
        val g = Paint().apply { color = 0x33FFFFFF; strokeWidth = 0.5f }
        for (h in fromH..toH) {
            val y = top + (h - fromH) / (toH - fromH).toFloat() * (bottom - top)
            drawLine(left, y, right, y, g)
        }

        val key = paint(7.5f, MUTED)
        var kx = left
        LEGEND_KINDS.forEach { k ->
            fillRound(NowLogic.colorInt(k), kx, PAGE_H - 42f, kx + 9f, PAGE_H - 33f, 2f)
            drawText(NowLogic.kindLabel(k), kx + 13f, PAGE_H - 34f, key)
            kx += 13f + key.measureText(NowLogic.kindLabel(k)) + 14f
        }
    }

    // ---- 3..9. one calm page per day -----------------------------------------------------------------------

    private fun Canvas.day(d: Day, total: Int) {
        val name = FULL_DAYS[d.idx]
        val classes = d.blocks.filter { NowLogic.kindOf(it) == BlockKind.COURSE }.map { it.name }.distinct()
        val sub = buildString {
            append(if (classes.isEmpty()) "No classes today" else "Today's classes: " + classes.joinToString(", "))
            append("  |  in a block? open it and start with 2 minutes")
        }
        header(name, sub, 3 + d.idx, total)

        var y = 92f
        d.blocks.forEach { b ->
            val kind = NowLogic.kindOf(b)
            val segs = b.segments()
            val totalMin = segs.sumOf { it.endMin - it.startMin }
            val where = if (b.date.isNotBlank()) b.date else PlannerLogic.maskToDaysList(b.daysMask).joinToString(", ").ifEmpty { "every day" }
            val hint = NowLogic.microStep(kind)
            val hintLines = wrap(hint, paint(8.5f, MUTED), PAGE_W - 190f)

            val h = 26f + hintLines.size * 11f + 6f
            // colour rail, soft card, exact times
            fillRound(NowLogic.colorSoft(kind), 30f, y, PAGE_W - 30f, y + h, 5f)
            fillRound(NowLogic.colorInt(kind), 30f, y, 34f, y + h, 2f)

            drawText(if (b.startMin <= b.endMin) "${fmt(b.startMin)} – ${fmt(b.endMin)}" else "${fmt(b.startMin)} – ${fmt(b.endMin)} (+1)", 42f, y + 14f, paint(9f, INK, bold = true))
            drawText(dur(totalMin), 42f, y + 24f, paint(7.5f, MUTED))

            drawText(b.name, 132f, y + 14f, paint(10.5f, INK, bold = true))
            drawText(NowLogic.kindLabel(kind) + "  ·  " + where, 132f, y + 24f, paint(7.5f, MUTED))
            hintLines.forEachIndexed { i, line ->
                drawText(line, 132f, y + 36f + i * 11f, paint(8.5f, MUTED))
            }
            y += h + 6f
            if (y > PAGE_H - 90f) return
        }

        // tips, only if the day page has room
        val remaining = PAGE_H - 70f - y
        if (remaining > 150f) {
            y += 10f
            drawText("Tips that make this work", 30f, y, paint(12f, INK, bold = true))
            y += 18f
            TIPS.take(if (remaining > 330f) TIPS.size else 5).forEachIndexed { i, (title, body) ->
                drawText("${i + 1}.", 30f, y, paint(8.5f, MUTED))
                drawText(title, 44f, y, paint(8.5f, INK, bold = true))
                val lines = wrap(body, paint(8f, MUTED), PAGE_W - 76f)
                drawText(lines.first(), 44f, y + 10f, paint(8f, MUTED))
                lines.drop(1).forEachIndexed { j, l -> drawText(l, 44f, y + 19f + j * 9f, paint(8f, MUTED)) }
                y += 12f + lines.size * 9f + 5f
            }
        }
    }
}
