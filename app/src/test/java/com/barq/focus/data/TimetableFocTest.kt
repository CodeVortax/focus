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

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The timetable section inside .foc: reading it, writing it back, and never touching files that lack it. */
class TimetableFocTest {

    private val sample = """
    {
      "focus": "timetable",
      "v": 1,
      "days": [
        {
          "day": "SAT",
          "classes": ["Chemistry", "Biology"],
          "load": "heavy",
          "minimum": "Minimum version today: class, one study row, sleep.",
          "rows": [
            {"id": "SAT-0", "from": "07:00", "to": "08:00", "title": "Wake up", "note": "Water first", "kind": "rest"},
            {"id": "SAT-1", "from": "10:00", "to": "12:00", "title": "Chemistry", "kind": "course"},
            {"id": "SAT-2", "from": "18:30", "to": "21:00", "title": "Evening study", "kind": "study", "prayer": "Maghrib"},
            {"id": "SAT-3", "from": "22:00", "to": "07:00", "title": "Sleep", "kind": "sleep"}
          ]
        },
        { "day": "SUN", "classes": ["Math"], "load": "medium", "rows": [{"from": "08:00", "to": "09:00", "title": "Math", "kind": "course"}] }
      ],
      "prayers": [ { "day": "SAT", "label": "Asr", "from": "15:30", "to": "15:50" } ],
      "ticks": { "2026-12-22": ["SAT-0", "SAT-1"] }
    }
    """.trimIndent()

    @Test
    fun readsDaysRowsAndColours() {
        val doc = TimetableParser.parse(JSONObject(sample))
        assertEquals(2, doc.days.size)
        val sat = doc.day("SAT")!!
        assertEquals("Chemistry", sat.classes.first())
        assertEquals(DayLoad.HEAVY, sat.load)
        assertEquals(4, sat.rows.size)
        assertEquals(TimetableKind.COURSE, sat.rows[1].kind)
        assertEquals(TimetableKind.STUDY, sat.rows[2].kind)
        assertEquals(TimetableKind.SLEEP, sat.rows[3].kind)
        // the palette the design asks for
        assertEquals(0xFFDCE8FD.toInt(), TimetableKind.COURSE.fill)
        assertEquals(0xFF2F6FED.toInt(), TimetableKind.COURSE.strip)
        assertEquals(0xFF1B2A5C.toInt(), TimetableKind.SLEEP.strip)
    }

    @Test
    fun sleepRowCrossesMidnight() {
        val row = TimetableParser.parse(JSONObject(sample)).day("SAT")!!.rows.last()
        assertEquals(540, row.minutes)
        assertTrue(row.contains(2 * 60))
        assertFalse(row.contains(12 * 60))
    }

    @Test
    fun currentRowIsFoundForTheInterruptedDayRule() {
        val doc = TimetableParser.parse(JSONObject(sample))
        assertEquals("Chemistry", doc.rowAt("SAT", 11 * 60)!!.title)
        assertEquals("Evening study", doc.rowAt("SAT", 20 * 60)!!.title)
        assertNull(doc.rowAt("SAT", 12 * 60 + 30))
    }

    @Test
    fun prayerWindowsComeFromBothShapes() {
        val doc = TimetableParser.parse(JSONObject(sample))
        val labels = doc.prayersFor("SAT").map { it.label }.toSet()
        assertTrue("explicit prayers keep their window", "Asr" in labels)
        assertTrue("a row marked prayer becomes a window", "Maghrib" in labels)
    }

    @Test
    fun studyRowsCarryTheThirtyTenPattern() {
        val study = TimetableParser.parse(JSONObject(sample)).day("SAT")!!.rows[2]
        assertTrue(study.studyPattern)
        assertTrue(study.patternText.contains("30"))
        assertTrue(study.patternText.contains("10"))
    }

    @Test
    fun ticksAreReadAndKeepTheirDate() {
        val ticks = TimetableParser.parseTicks(JSONObject(sample))
        assertEquals(setOf("SAT-0", "SAT-1"), ticks["2026-12-22"])
    }

    @Test
    fun exportCanBeImportedAgain() {
        val doc = TimetableParser.parse(JSONObject(sample))
        val ticks = TimetableParser.parseTicks(JSONObject(sample))
        val written = TimetableParser.write(doc, ticks)
        val again = TimetableParser.parse(written)
        assertEquals(doc.rowCount, again.rowCount)
        assertEquals(doc.days.map { it.code }, again.days.map { it.code })
        assertEquals(doc.days[0].rows.map { it.title }, again.days[0].rows.map { it.title })
        assertEquals(doc.days[0].rows.map { it.fromMin }, again.days[0].rows.map { it.fromMin })
        assertEquals(ticks, TimetableParser.parseTicks(written))
        assertEquals("timetable", written.optString("focus"))
    }

    @Test
    fun handWrittenShapesAreAccepted() {
        // days as an object, no explicit ids or kinds, times written loosely
        val obj = JSONObject(
            """
            {"focus":"timetable","days":{"Sunday":{"classes":["Math"],"rows":[
              {"time":"8:00-9:00","title":"Math class"},
              {"from":"09:00","to":"10:20","title":"Math homework"}
            ]}}}
            """.trimIndent()
        )
        val doc = TimetableParser.parse(obj)
        val sun = doc.day("SUN")!!
        assertEquals(2, sun.rows.size)
        assertEquals(8 * 60, sun.rows[0].fromMin)
        assertEquals(TimetableKind.COURSE, sun.rows[0].kind)     // guessed from the title
        assertEquals(TimetableKind.STUDY, sun.rows[1].kind)
        assertEquals("SUN-1", sun.rows[1].id)                    // generated, stable
    }

    @Test
    fun arabicDayNamesAndLoadAreUnderstood() {
        val obj = JSONObject("""{"focus":"timetable","days":[{"day":"السبت","load":"خفيف","rows":[{"from":"07:00","to":"08:00","title":"فطور","kind":"rest"}]}]}""")
        val doc = TimetableParser.parse(obj)
        assertEquals("SAT", doc.days[0].code)
        assertEquals(DayLoad.LIGHT, doc.days[0].load)
    }

    @Test
    fun aFileWithoutATimetableSectionProducesNothing() {
        // exactly what an old .foc looks like: no "timetable" key at all
        val old = JSONObject("""{"focus":"today","v":2,"subjects":[{"name":"Physics","tasks":["p1"]}]}""")
        assertFalse(old.has("timetable"))
        assertTrue(TimetableParser.parse(old).isEmpty)
    }

    @Test
    fun aTimetableWithNoRowsIsTreatedAsEmpty() {
        assertTrue(TimetableParser.parse(JSONObject("""{"focus":"timetable","days":[]}""")).isEmpty)
        assertTrue(TimetableParser.parse(JSONObject("""{"focus":"timetable","days":[{"day":"SAT","rows":[]}]}""")).isEmpty)
    }

    @Test
    fun brokenRowsAreSkippedInsteadOfFailing() {
        val obj = JSONObject(
            """{"focus":"timetable","days":[{"day":"SAT","rows":[
                 {"from":"07:00","to":"08:00"},
                 {"to":"09:00","title":"No start"},
                 {"from":"09:00","to":"10:00","title":"Good row"}
               ]}]}"""
        )
        val doc = TimetableParser.parse(obj)
        assertEquals(1, doc.days[0].rows.size)
        assertEquals("Good row", doc.days[0].rows[0].title)
    }

    @Test
    fun timeParsingHandlesTheCommonWaysPeopleWriteIt() {
        assertEquals(7 * 60, TimetableText.parseHm("07:00"))
        assertEquals(7 * 60, TimetableText.parseHm("7:00"))
        assertEquals(7 * 60, TimetableText.parseHm("7"))
        assertEquals(15 * 60 + 30, TimetableText.parseHm("15:30"))
        assertEquals(21 * 60, TimetableText.parseHm("9:00 pm"))
        assertNull(TimetableText.parseHm("quarter past"))
    }

    @Test
    fun everyDayOfTheWeekCanHoldRows() {
        val doc = TimetableParser.parse(JSONObject(sample))
        assertNotNull(doc.day("SAT"))
        // the design is Saturday first
        assertEquals("SAT", TimetableText.WEEK.first())
        assertEquals("FRI", TimetableText.WEEK.last())
        assertEquals("SAT", TimetableText.normaliseDay("Saturday"))
        assertEquals("FRI", TimetableText.normaliseDay("الجمعة"))
    }
}
