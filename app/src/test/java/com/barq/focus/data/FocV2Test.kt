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

    @Test
    fun notesParserAcceptsBothNativeAndAiChecklistSchemas() {
        val aiChecklist = JSONObject(
            """
            {
              "title": "Exam Prep",
              "text": "Chapter 4 summary",
              "color": "#4285F4",
              "checklist": [
                "Read section 4.1",
                {"text": "Solve quiz", "done": true}
              ],
              "labels": ["Physics", "Urgent"]
            }
            """.trimIndent()
        )
        val n1 = NotesParser.noteFromJson(aiChecklist, nowMs = 1234L)
        assertEquals(1, n1.type)
        assertEquals("Exam Prep", n1.title)
        assertEquals("Chapter 4 summary", n1.body)
        assertEquals(0xFF4285F4.toInt(), n1.color)
        assertEquals(2, n1.items.size)
        assertEquals("Read section 4.1", n1.items[0].text)
        assertEquals(false, n1.items[0].done)
        assertEquals("Solve quiz", n1.items[1].text)
        assertEquals(true, n1.items[1].done)
        assertEquals(listOf("Physics", "Urgent"), n1.labels)

        val nativeText = JSONObject(
            """
            {
              "type": 0,
              "title": "Idea",
              "body": "Native body",
              "items": [{"t": "Legacy", "d": false}],
              "color": -16776961
            }
            """.trimIndent()
        )
        val n2 = NotesParser.noteFromJson(nativeText, nowMs = 5678L)
        assertEquals(0, n2.type)
        assertEquals("Native body", n2.body)
        assertEquals(-16776961, n2.color)
        assertEquals(1, n2.items.size)
    }

    @Test
    fun dedupeUpsertBlocksPreventsDuplicatesAndUpdatesBySignature() {
        val existing = listOf(
            Block(id = 10L, name = "Deep Focus", startMin = 540, endMin = 660, lock = false),
            Block(id = 20L, name = "Class", startMin = 700, endMin = 760, lock = false),
        )
        val incoming = listOf(
            Block(id = 999L, name = "deep focus ", startMin = 540, endMin = 660, lock = true),
            Block(id = 1000L, name = "Night Lock", startMin = 1320, endMin = 1439, lock = true),
        )
        val merged = Foc.dedupeUpsertBlocks(existing, incoming, replace = false)
        assertEquals(3, merged.size)
        val updated = merged.first { it.startMin == 540 }
        assertEquals(10L, updated.id)
        assertTrue(updated.lock)
    }

    @Test
    fun parseClearSpecAndMutationsValidateFields() {
        val clearAll = Foc.parseClearSpec(JSONObject("""{"clear_all": true}"""))
        assertTrue(clearAll.clearTasks && clearAll.clearPlan && clearAll.clearBlocks && clearAll.clearBacklog)

        val clearPartial = Foc.parseClearSpec(JSONObject("""{"clear": ["tasks", "blocks"]}"""))
        assertTrue(clearPartial.clearTasks)
        assertTrue(clearPartial.clearBlocks)
        assertTrue(!clearPartial.clearPlan)
        assertTrue(!clearPartial.clearBacklog)

        val mutJson = JSONObject(
            """
            {
              "mutations": [
                {"op": "remove", "subject": "Math", "match": "Ch.1"},
                {"op": "replace", "subject": "Math", "match": "HW", "new_task": "HW Set B", "minutes": 999, "reward": -5},
                {"op": "reschedule", "subject": "Physics", "match": "Lab", "to_date": "2026-12-10", "time": "17:30", "to_days": ["MON", "WED"]},
                {"op": "reschedule", "subject": "Bio", "match": "Quiz", "to_date": "invalid-date", "time": "99:99"}
              ]
            }
            """.trimIndent()
        )
        val muts = Foc.parseMutations(mutJson.getJSONArray("mutations"))
        assertEquals(4, muts.size)
        assertEquals("remove", muts[0].op)
        assertEquals("HW Set B", muts[1].newTask)
        assertEquals(600, muts[1].minutes)
        assertEquals(0, muts[1].reward)
        assertEquals("2026-12-10", muts[2].toDate)
        assertEquals("17:30", muts[2].timeHm)
        assertEquals(PlannerLogic.parseDaysMask(listOf("MON", "WED")), muts[2].toDaysMask)
        assertEquals(null, muts[3].toDate)
        assertEquals(null, muts[3].timeHm)
    }
}
