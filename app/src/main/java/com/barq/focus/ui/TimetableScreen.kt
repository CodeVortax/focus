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

package com.barq.focus.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barq.focus.data.Foc
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.Store
import com.barq.focus.data.TimetableDay
import com.barq.focus.data.TimetableDoc
import com.barq.focus.data.TimetableRow
import com.barq.focus.data.TimetableText
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import com.barq.focus.ui.theme.FocusBrandFont
import java.time.LocalTime

/**
 * The daily timetable that came from a `.foc` file, with its checklist.
 *
 * One page per day, Saturday first. Every row has a tick box; ticks are kept per date, so they reset each day by
 * themselves. Opening the screen jumps to the row for the current time and marks it, because the rule is
 * "look at the clock, do that row, never catch up".
 *
 * When no `.foc` with a timetable was ever imported, this screen says so plainly and offers the import button
 * instead of showing an empty grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(store: Store, onBack: () -> Unit, onImport: () -> Unit) {
    val ctx = LocalContext.current
    var doc by remember { mutableStateOf(Foc.storedTimetable(ctx)) }
    var dayIndex by remember { mutableIntStateOf(0) }
    var weekView by remember { mutableStateOf(false) }
    val todayIso = remember { PlannerLogic.todayIso(startHour = store.dayStartHour) }
    var ticks by remember(todayIso) { mutableStateOf(store.timetableTicks(todayIso)) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); tick++ } }
    val nowMin = remember(tick) { LocalTime.now().let { it.hour * 60 + it.minute } }

    // open on the day the clock says it is
    LaunchedEffect(doc) {
        val d = doc ?: return@LaunchedEffect
        val bit = PlannerLogic.dowBit(PlannerLogic.todayIso(startHour = store.dayStartHour))
        val code = TimetableText.codeForDowBit(bit)
        val i = d.days.indexOfFirst { it.code == code }
        if (i >= 0) dayIndex = i
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val msg = Foc.applyUri(ctx, uri)
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
            doc = Foc.storedTimetable(ctx)
            ticks = store.timetableTicks(todayIso)
        }
    }

    fun toggle(id: String) {
        ticks = if (id in ticks) ticks - id else ticks + id
        store.setTimetableTicks(todayIso, ticks)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("My timetable"), fontFamily = FocusBrandFont, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) } },
                actions = {
                    if (doc != null) TextButton(onClick = { weekView = !weekView }) {
                        Text(tr(if (weekView) "Days" else "Week"))
                    }
                    IconButton(onClick = { if (doc == null) onImport() else picker.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Default.Add, tr("Import a .foc with a timetable"))
                    }
                }
            )
        }
    ) { pad ->
        val d = doc
        if (d == null) {
            Column(
                Modifier.padding(pad).fillMaxSize().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
            ) {
                Text(tr("No timetable yet"), style = MaterialTheme.typography.headlineSmall, fontFamily = FocusBrandFont, fontWeight = FontWeight.Bold)
                Text(
                    tr("A .foc file can carry a daily timetable with a checklist. Import one and it appears here, day by day. Nothing else about your Focus files changes."),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text(tr("Open a .foc file")) }
                TextButton(onClick = onImport) { Text(tr("Import / Export (.foc)")) }
            }
            return@Scaffold
        }

        Column(Modifier.padding(pad)) {
            if (!weekView) {
                DayTabs(d, dayIndex) { dayIndex = it }
                val day = d.days.getOrNull(dayIndex)
                if (day == null) {
                    Text(tr("That day has no rows."), Modifier.padding(20.dp))
                } else {
                    DayPage(
                        day = day,
                        doc = d,
                        nowMin = nowMin,
                        showsNow = d.days.getOrNull(dayIndex)?.code == TimetableText.codeForDowBit(PlannerLogic.dowBit(todayIso)),
                        ticks = ticks,
                        onToggle = { toggle(it) },
                        onDoneToday = { if (ticks.isNotEmpty()) { ticks = emptySet(); store.setTimetableTicks(todayIso, emptySet()) } },
                    )
                }
            } else {
                WeekAtAGlance(d)
            }
        }
    }
}

@Composable
private fun DayTabs(doc: TimetableDoc, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(doc.days.size) { i ->
            val d = doc.days[i]
            val on = i == selected
            Surface(
                shape = RoundedCornerShape(50),
                color = if (on) Color(0xFF1F2937) else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSelect(i) }
            ) {
                Text(
                    TimetableText.shortDay(d.code),
                    Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.sp
                )
            }
        }
    }
}

/** One day: the slate band, then the rows. Scrolls to the current row and marks it. */
@Composable
private fun DayPage(
    day: TimetableDay,
    doc: TimetableDoc,
    nowMin: Int,
    showsNow: Boolean,
    ticks: Set<String>,
    onToggle: (String) -> Unit,
    onDoneToday: () -> Unit,
) {
    val state = rememberLazyListState()
    val currentIndex = if (showsNow) day.rows.indexOfFirst { it.contains(nowMin) } else -1
    LaunchedEffect(day.code, currentIndex) {
        if (currentIndex >= 0) state.scrollToItem(currentIndex.coerceAtMost(day.rows.lastIndex))
    }
    val prayers = doc.prayersFor(day.code)

    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item {
            DayHeader(day, ticks.size, onDoneToday)
        }
        items(day.rows, key = { it.id }) { row ->
            RowCard(
                row = row,
                ticked = row.id in ticks,
                isNow = showsNow && row.contains(nowMin),
                onToggle = { onToggle(row.id) },
            )
        }
        if (prayers.isNotEmpty()) item {
            Text(
                trf("Prayer windows today: %s", prayers.joinToString(", ") { "${it.label} ${TimetableText.hm(it.fromMin)}" }),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF00796B),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        item {
            Text(
                tr("Interrupted day? Look at the clock, find that row, do only that row. Do not catch up on the ones you missed."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun DayHeader(day: TimetableDay, ticked: Int, onDoneToday: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF1F2937))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.name,
                color = Color.White,
                fontFamily = FocusBrandFont,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                modifier = Modifier.weight(1f)
            )
            if (day.load.label.isNotBlank()) Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
                Text(
                    day.load.label,
                    Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (day.classes.isNotEmpty()) {
            Text(
                trf("Today's classes: %s", day.classes.joinToString(", ")),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp
            )
        }
        Text(day.minimumLine, color = Color(0xFF8BE0B0), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        if (ticked > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                trf("%d ticked today", ticked),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDoneToday, contentPadding = PaddingValues(0.dp)) {
                Text(tr("Start fresh"), color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
            }
        }
    }
}

/** One row: light fill, thick strip on the right edge, time + duration, bold title, gray note, tick box. */
@Composable
private fun RowCard(row: TimetableRow, ticked: Boolean, isNow: Boolean, onToggle: () -> Unit) {
    val fill = Color(row.kind.fill)
    val strip = Color(row.kind.strip)
    val ink = Color(row.kind.ink)
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(14.dp))
            .then(if (isNow) Modifier.background(strip.copy(alpha = 0.22f)) else Modifier)
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (ticked) fill.copy(alpha = 0.55f) else fill)
            .clickable { onToggle() }
    ) {
        // teal prayer strip beside the time column
        if (row.prayer.isNotBlank()) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(Color(0xFF14B8A6)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.timeText,
                    color = ink.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "  ·  " + row.durationText,
                    color = ink.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
                if (isNow) {
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(50), color = strip) {
                        Text(
                            tr("now"),
                            Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                row.title,
                color = ink,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                textDecoration = if (ticked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
            )
            if (row.note.isNotBlank()) Text(row.note, color = ink.copy(alpha = 0.62f), fontSize = 12.sp, lineHeight = 16.sp)
            if (row.patternText.isNotEmpty()) Text(row.patternText, color = ink.copy(alpha = 0.7f), fontSize = 11.sp)
        }
        // tick box
        Box(
            Modifier.padding(end = 10.dp).size(26.dp).clip(CircleShape)
                .background(if (ticked) strip else Color.White.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            if (ticked) Icon(Icons.Default.Check, tr("Ticked"), tint = Color.White, modifier = Modifier.size(17.dp))
        }
        // thick strip on the right edge
        Box(Modifier.width(9.dp).fillMaxHeight().background(strip))
    }
}


/** Seven columns, Saturday to Friday, each block drawn in its own colour. */
@Composable
private fun WeekAtAGlance(doc: TimetableDoc) {
    val fromH = doc.days.flatMap { d -> d.rows.map { it.fromMin } }.minOrNull()?.div(60) ?: 7
    val toH = (doc.days.flatMap { d -> d.rows.map { it.toMin } }.maxOrNull()?.let { ((it + 59) / 60) } ?: 22).coerceIn(fromH + 1, 24)
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(tr("Week at a glance"), fontFamily = FocusBrandFont, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(
            trf("%s – %s · tap a day to open its checklist", TimetableText.hm(fromH * 60), TimetableText.hm((toH % 24) * 60)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            items(TimetableText.WEEK) { code ->
                val day = doc.day(code)
                Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(TimetableText.shortDay(code), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        day?.rows?.forEach { r ->
                            val span = ((toH - fromH) * 60f).coerceAtLeast(1f)
                            val top = ((r.fromMin.coerceAtLeast(fromH * 60) - fromH * 60) / span) * 300f
                            val h = (r.minutes / span) * 300f
                            if (top in 0f..300f && h > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .offset(y = androidx.compose.ui.unit.Dp(top))
                                        .height(androidx.compose.ui.unit.Dp(h.coerceAtLeast(4f)))
                                        .background(Color(r.kind.strip))
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                com.barq.focus.data.TimetableKind.COURSE, com.barq.focus.data.TimetableKind.STUDY,
                com.barq.focus.data.TimetableKind.REST, com.barq.focus.data.TimetableKind.SLEEP
            ).forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(k.strip)))
                    Spacer(Modifier.width(4.dp))
                    Text(k.key, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
