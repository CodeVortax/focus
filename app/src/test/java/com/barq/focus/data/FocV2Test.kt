/*
 * Focus: focus, notes and study tools for Android
 * Copyright (C) 2026 MR.English2008
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.barq.focus.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocV2Test {
    @Test
    fun legacyFormatsAndMarkdownFencesStillClassifyCleanly() {
        assertEquals(Foc.Kind.TODAY, Foc.kindOfText("""{"focus":"today","subjects":[]}"""))
        assertEquals(Foc.Kind.TODAY, Foc.kindOfText("```json\n{\"focus\":\"today\",\"subjects\":[]}\n```"))
        assertEquals(Foc.Kind.CONFIG, Foc.kindOfText("""{"focus":"config","lang":"ar"}"""))
        assertEquals(Foc.Kind.NOTES, Foc.kindOfText("""{"focus":"notes","notes":[]}"""))
        assertEquals(Foc.Kind.NOTES, Foc.kindOfText("""{"app":"focus-notes","notes":[]}"""))
        assertEquals(Foc.Kind.LANG, Foc.kindOfText("""{"focus":"lang","code":"fr","strings":{}}"""))
        assertEquals(Foc.Kind.PDF, Foc.sniffBytes("%PDF-1.7\n".toByteArray()))
        assertEquals(Foc.Kind.MEDIA, Foc.sniffBytes(byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())))
        assertEquals(Foc.Kind.UNKNOWN, Foc.kindOfText("not json"))
    }

    @Test
    fun planKindParsesRecurringScheduledHabitAnchorsAndFreeDays() {
        val raw = """
            {
              "focus": "plan",
              "v": 2,
              "replace": true,
              "recurring": [
                {
                  "subject": "Math",
                  "days": ["SUN", "MON", "TUE", "WED", "THU"],
                  "task": "Daily homework",
                  "minutes": 60,
                  "reward": 10,
                  "time": "16:00",
                  "buffer": 15,
                  "kind": "STUDY"
                },
                {
                  "subject": "University",
                  "days": ["MON", "WED"],
                  "task": "Linear Algebra class",
                  "minutes": 90,
                  "reward": 0,
                  "time": "09:00",
                  "buffer": 20,
                  "kind": "FIXED"
                }
              ],
              "scheduled": [
                {
                  "date": "2026-12-07",
                  "subject": "Physics",
                  "task": "Ch.2 Lecture 1",
                  "minutes": 90,
                  "reward": 15,
                  "time": "18:30"
                }
              ],
              "habit_anchors": [
                {
                  "title": "Morning Meds",
                  "time": "08:00",
                  "days": ["MON", "TUE", "WED"],
                  "tts": "Time for your morning dose and water"
                }
              ],
              "free_days": ["2026-12-11", "bad-date"]
            }
        """.trimIndent()

        assertEquals(Foc.Kind.PLAN, Foc.kindOfText(raw))
        val parsed = Foc.parsePlanJson(JSONObject(raw))
        assertTrue(parsed.replace)
        assertEquals(2, parsed.recurring.size)
        assertEquals("Math", parsed.recurring[0].subject)
        assertEquals("16:00", parsed.recurring[0].timeHm)
        assertEquals(15, parsed.recurring[0].bufferMin)
        assertEquals(RuleKind.STUDY, parsed.recurring[0].kind)
        assertEquals(RuleKind.FIXED, parsed.recurring[1].kind)

        assertEquals(1, parsed.scheduled.size)
        assertEquals("2026-12-07", parsed.scheduled[0].date)
        assertEquals(15, parsed.scheduled[0].reward)

        assertEquals(1, parsed.habitAnchors.size)
        assertEquals("08:00", parsed.habitAnchors[0].timeHm)
        assertEquals("Time for your morning dose and water", parsed.habitAnchors[0].ttsPrompt)

        assertEquals(listOf("2026-12-11"), parsed.freeDays)
    }

    @Test
    fun todayV2ParsesPerSubjectQueueAndHabitAnchors() {
        val raw = """
            {
              "focus": "today",
              "v": 2,
              "subjects": [
                {
                  "name": "Chemistry",
                  "minutes": 45,
                  "reward": 12,
                  "color": "#00E5FF",
                  "tasks": ["Read section 3.1"],
                  "queue": ["Solve problems 1-6", "Flashcards"]
                }
              ],
              "habit_anchors": [
                {
                  "title": "Water break",
                  "time": "15:00",
                  "tts": "Drink a glass of water"
                }
              ]
            }
        """.trimIndent()

        val root = JSONObject(raw)
        val subs = Foc.parseTodaySubjects(root)
        assertEquals(1, subs.size)
        assertEquals("Chemistry", subs[0].name)
        assertEquals(listOf("Read section 3.1"), subs[0].tasks)
        assertEquals(listOf("Solve problems 1-6", "Flashcards"), subs[0].queue)

        val anchors = Foc.parseHabitAnchors(root.optJSONArray("habit_anchors"))
        assertEquals(1, anchors.size)
        assertEquals("Water break", anchors[0].title)
        assertEquals("15:00", anchors[0].timeHm)
    }
}
