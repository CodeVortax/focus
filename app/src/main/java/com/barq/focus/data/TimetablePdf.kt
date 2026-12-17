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

/** Exports the user's 7-day block schedule as a colour-coded landscape A4 PDF matching the Now screen. */
object TimetablePdf {
    private const val PAGE_W = 842
    private const val PAGE_H = 595
    private const val NUM_PAGES = 2
    private val DAYS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    private val LEGEND_KINDS = listOf(
        BlockKind.COURSE, BlockKind.STUDY, BlockKind.SCREEN_FREE,
        BlockKind.PHONE, BlockKind.OTHER, BlockKind.SLEEP
    )

    /** The same words the therapist asked for: what each colour means and how to use the table on a bad day. */
    val ADVICE = listOf(
        "Course" to "Fixed time. You only have to be there, books open.",
        "Study" to "Start with 2 minutes. If the 2 minutes go badly, stop and tick the plan anyway.",
        "Screen-free" to "Phone face-down in another room. Not a test: a rest for the noise.",
        "Phone / free time" to "Yours. Guilt-free. Nothing is owed when this colour shows.",
        "Other activity" to "The thing you decided to try (walk, draw, music). Pick one and write it on the print.",
        "Sleep" to "Lights low, phone charging away from the bed. Same time every day, weekends too.",
    )
    val STEPS = listOf(
        "Print this. Tape it where you can see it from the desk or the bed.",
        "Lost? Find the colour of the clock, not the day: the table always tells you where you are.",
        "An event came up? Jump straight into whatever colour the clock is on. You do not have to catch up.",
        "Low energy, low focus, low motivation: do the first 2 minutes of that colour only, then decide again.",
        "Missed a block? Nothing is lost. The next colour is already the plan.",
        "Every colour is a different thing, so switching costs less: same place, same 2-minute start.",
    )

    private fun fmt(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

    fun write(blocks: List<Block>, out: OutputStream) {
        val doc = PdfDocument()
        for (i in 1..NUM_PAGES) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, i).create())
            if (i == 1) draw(page.canvas, blocks) else drawAdvice(page.canvas)
            doc.finishPage(page)
        }
        doc.writeTo(out)
        doc.close()
    }

    private fun drawAdvice(c: Canvas) {
        c.drawColor(Color.WHITE)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C1E"); textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5C6470"); textSize = 10f }
        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C1E"); textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B2F33"); textSize = 10.5f }
        val swatch = Paint(Paint.ANTI_ALIAS_FLAG)

        c.drawText("Focus — how to use this timetable", 24f, 34f, titlePaint)
        c.drawText("One colour per kind of time. Colour first, clock second. No streak, no catch-up, no shame.", 24f, 50f, subPaint)

        c.drawText("What each colour means", 24f, 78f, headPaint)
        var y = 96f
        ADVICE.forEach { (label, text) ->
            val kind = LEGEND_KINDS.firstOrNull { NowLogic.kindLabel(it).equals(label.substringBefore(" /"), ignoreCase = true) }
                ?: LEGEND_KINDS.firstOrNull { label.startsWith(NowLogic.kindLabel(it)) }
            if (kind != null) {
                swatch.color = NowLogic.colorInt(kind)
                c.drawRoundRect(RectF(24f, y - 8f, 40f, y + 2f), 3f, 3f, swatch)
            }
            c.drawText(label, 48f, y, headPaint)
            c.drawText(text, 160f, y, bodyPaint)
            y += 20f
        }

        c.drawText("If it all falls apart", 24f, y + 16f, headPaint)
        y += 34f
        STEPS.forEachIndexed { i, s ->
            c.drawText("${i + 1}.", 24f, y, bodyPaint)
            c.drawText(s, 40f, y, bodyPaint)
            y += 18f
        }

        c.drawText("Copy of the plan stays in Focus: the Now screen always shows the colour you are in.", 24f, PAGE_H - 22f, subPaint)
    }

    private fun draw(c: Canvas, blocks: List<Block>) {
        c.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C1E")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5C6470")
            textSize = 10f
        }
        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C1E")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        val gridPaint = Paint().apply {
            color = Color.parseColor("#E5E7EB")
            strokeWidth = 0.8f
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cardTimePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 255, 255)
            textSize = 7.5f
        }

        // Header & legend
        c.drawText("Focus — 7-Day Timetable", 24f, 30f, titlePaint)
        c.drawText("Colour first · Open to the current time · Start with 2 minutes · No shame", 24f, 45f, subPaint)

        var lx = 420f
        LEGEND_KINDS.forEach { kind ->
            cardPaint.color = NowLogic.colorInt(kind)
            c.drawRoundRect(RectF(lx, 21f, lx + 10f, 31f), 3f, 3f, cardPaint)
            c.drawText(NowLogic.kindLabel(kind), lx + 14f, 30f, subPaint)
            lx += 68f
        }

        val left = 54f
        val top = 76f
        val right = PAGE_W - 20f
        val bottom = PAGE_H - 22f
        val gridW = right - left
        val gridH = bottom - top
        val colW = gridW / 7f

        // Day headers
        DAYS.forEachIndexed { i, day ->
            val cx = left + i * colW + colW / 2f
            c.drawText(day, cx, top - 8f, dayPaint)
            if (i > 0) c.drawLine(left + i * colW, top, left + i * colW, bottom, gridPaint)
        }
        c.drawRect(left, top, right, bottom, gridPaint.apply { style = Paint.Style.STROKE })
        gridPaint.style = Paint.Style.FILL

        // Hourly horizontal lines (00:00 .. 24:00)
        for (h in 0..24 step 2) {
            val y = top + (h / 24f) * gridH
            c.drawLine(left, y, right, y, gridPaint)
            c.drawText("%02d:00".format(h % 24), left - 6f, y + 3f, hourPaint)
        }

        // Blocks per day column
        val recurring = blocks.filter { it.date.isBlank() }
        for (dayIdx in 0 until 7) {
            val colLeft = left + dayIdx * colW + 2.5f
            val colRight = left + (dayIdx + 1) * colW - 2.5f
            val dayBlocks = recurring.filter { it.daysMask == 0 || (it.daysMask and (1 shl dayIdx)) != 0 }

            dayBlocks.forEach { b ->
                val color = NowLogic.colorInt(NowLogic.kindOf(b))
                val segments = if (b.startMin <= b.endMin) {
                    listOf(b.startMin to b.endMin)
                } else {
                    listOf(b.startMin to 1440, 0 to b.endMin)
                }
                segments.forEach { (sMin, eMin) ->
                    if (eMin <= sMin) return@forEach
                    val y1 = top + (sMin / 1440f) * gridH
                    val y2 = top + (eMin / 1440f) * gridH
                    val rect = RectF(colLeft, y1 + 1f, colRight, (y2 - 1f).coerceAtLeast(y1 + 10f))
                    cardPaint.color = color
                    c.drawRoundRect(rect, 4f, 4f, cardPaint)

                    val h = rect.height()
                    if (h >= 12f) {
                        val maxChars = ((colW - 10f) / 4.8f).toInt().coerceAtLeast(4)
                        val label = if (b.name.length > maxChars) b.name.take(maxChars - 1) + "…" else b.name
                        c.drawText(label, rect.left + 4f, rect.top + 10f, cardTextPaint)
                    }
                    if (h >= 22f) {
                        c.drawText("${fmt(sMin)}–${fmt(eMin)}", rect.left + 4f, rect.top + 20f, cardTimePaint)
                    }
                }
            }
        }
    }
}
