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

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barq.companion.core.CompanionBrain
import com.barq.companion.core.CompanionLines
import com.barq.companion.core.Event as CompanionEvent
import com.barq.focus.data.BlockKind
import com.barq.focus.data.Note
import com.barq.focus.data.NotesDb
import com.barq.focus.data.NowLogic
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.Store
import com.barq.focus.data.TimetableText
import com.barq.focus.data.TimetableBrain
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import kotlinx.coroutines.delay
import java.time.LocalTime

private fun nowClock(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

private val BASIC_NEEDS = listOf(
    "water" to "Water",
    "protein" to "Protein",
    "move" to "Move",
    "sun" to "Sun",
    "sleep" to "Sleep"
)

/**
 * One calm screen: the block you are in right now, in its own colour, how long is left, and what comes next.
 * Nothing to choose, nothing to earn. Made for the days when energy, motivation and focus are all low.
 *
 * The pet is small (48 dp by default) and sits in the corner of the header, so the timetable text is never pushed
 * off the screen; it works at a laptop during study blocks and holds a glass of water when the drink reminder fires.
 */
@Composable
fun NowScreen(
    store: Store,
    onBack: () -> Unit,
    onOpenBlocks: () -> Unit,
    onOpenTimetable: () -> Unit = onOpenBlocks,
) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); tick++ } }
    var lowEnergy by rememberSaveable { mutableStateOf(store.lowEnergyDefault) }
    var showPark by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    val companionOn = store.companionPetOn
    val petDp = store.companionSizeDp
    val minimal = store.nowMinimal
    val brain = remember { CompanionBrain() }
    var companionState by remember {
        mutableStateOf(
            brain.start(System.currentTimeMillis(), store.companionAnimal(), store.companionMode())
                .let { if (lowEnergy) brain.reduce(it, CompanionEvent.LowEnergyOn, System.currentTimeMillis()) else it }
        )
    }
    LaunchedEffect(companionOn) {
        if (!companionOn) return@LaunchedEffect
        while (true) {
            delay(1_000)
            companionState = brain.reduce(companionState, CompanionEvent.Tick, System.currentTimeMillis())
        }
    }

    val blocks = remember(tick) { store.blocks() }
    val nowMin = remember(tick) { LocalTime.now().let { it.hour * 60 + it.minute } }
    val todayIso = remember(tick) { PlannerLogic.todayIso(startHour = store.dayStartHour) }
    val dow = remember(todayIso) { PlannerLogic.dowBit(todayIso) }
    val current = TimetableBrain.currentOf(blocks, nowMin, todayIso, dow)
    val nextPair = TimetableBrain.nextOf(blocks, nowMin, todayIso, dow)
    val next = nextPair?.first
    val nextIn = nextPair?.second ?: 0
    val currentKind = current?.let { NowLogic.kindOf(it) } ?: BlockKind.UNKNOWN
    val bg = Color(NowLogic.colorInt(currentKind))
    val ink = Color.White
    var needsDone by remember(todayIso) { mutableStateOf(store.basicNeedsDone(todayIso)) }

    // The pet is typing at its laptop whenever you are in a block and it could help; water when you just drank.
    val prop = when {
        companionState.mood == com.barq.companion.core.Mood.RESTING -> com.barq.companion.core.Prop.WATER
        currentKind == BlockKind.STUDY && store.companionLaptop -> com.barq.companion.core.Prop.LAPTOP
        currentKind == BlockKind.COURSE && store.companionLaptop -> com.barq.companion.core.Prop.LAPTOP
        else -> com.barq.companion.core.Prop.NONE
    }

    fun answered(r: com.barq.companion.core.Reminder) {
        companionState = brain.reduce(companionState, CompanionEvent.ReminderDone(r), System.currentTimeMillis())
        store.lastRemindAt = System.currentTimeMillis()
        Toast.makeText(ctx, tr("Nice. Back when you're ready."), Toast.LENGTH_SHORT).show()
    }

    // Gentle nudges: at most one every couple of minutes, never during sleep, never repeated after you answer.
    var pendingReminder by remember { mutableStateOf<com.barq.focus.data.GentleReminder?>(null) }
    val workingSince = remember { if (current != null) System.currentTimeMillis() else 0L }

    // The colour just changed while you were here: say it once, softly, and tell the pet it is work time.
    var lastGateId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(current?.id) {
        val id = current?.id
        val previous = lastGateId
        lastGateId = id
        if (previous != null && previous != id) {
            companionState = brain.reduce(
                companionState,
                if (id != null) CompanionEvent.WorkStarted else CompanionEvent.WorkStopped,
                System.currentTimeMillis(),
            )
            if (current != null) Toast.makeText(ctx, trf("Now: %s", current.name), Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(companionOn, tick) {
        if (!companionOn) return@LaunchedEffect
        val nowMs = System.currentTimeMillis()
        val r = com.barq.focus.data.ReminderBrain.pick(
            nowMs = nowMs,
            lastWaterMs = com.barq.focus.data.ReminderState.lastWaterMs,
            lastStretchMs = com.barq.focus.data.ReminderState.lastStretchMs,
            lastEyesMs = com.barq.focus.data.ReminderState.lastEyesMs,
            waterMin = store.remindWaterMin,
            stretchMin = store.remindStretchMin,
            eyesMin = 0,
            workingSinceMs = workingSince,
            nowMinOfDay = nowMin,
        )
        if (r != null) {
            pendingReminder = r
            companionState = brain.reduce(
                companionState,
                CompanionEvent.Reminded(
                    when (r) {
                        com.barq.focus.data.GentleReminder.WATER -> com.barq.companion.core.Reminder.WATER
                        com.barq.focus.data.GentleReminder.STRETCH -> com.barq.companion.core.Reminder.STRETCH
                        com.barq.focus.data.GentleReminder.EYES_REST -> com.barq.companion.core.Reminder.EYES_REST
                        com.barq.focus.data.GentleReminder.TIMETABLE -> com.barq.companion.core.Reminder.TIMETABLE
                    }
                ),
                nowMs,
            )
        }
    }

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = ink) }
            Spacer(Modifier.weight(1f))
            if (companionOn) {
                FocusPet(
                    state = companionState,
                    sizeDp = petDp,
                    prop = prop,
                    onTap = { companionState = brain.reduce(companionState, CompanionEvent.Tap, System.currentTimeMillis()) },
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = { showMore = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.MoreVert, tr("More"), tint = ink)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("Right now"), color = ink.copy(alpha = 0.78f), fontSize = 13.sp)
        Spacer(Modifier.height(2.dp))
        when {
            current != null -> {
                Text(current.name, color = ink, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
                Text(
                    trf("%s to %s  ·  %d min left", nowClock(current.startMin), nowClock(current.endMin), NowLogic.minutesLeft(current, nowMin)),
                    color = ink, fontSize = 16.sp
                )
                if (lowEnergy) {
                    Spacer(Modifier.height(10.dp))
                    Text(tr(NowLogic.microStep(currentKind)), color = ink, fontSize = 18.sp, lineHeight = 24.sp)
                }
            }
            blocks.isEmpty() -> {
                Text(tr("No blocks yet"), color = ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Button(onClick = onOpenBlocks) { Text(tr("Add my blocks")) }
            }
            else -> {
                Text(tr("Free time"), color = ink, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(tr("Nothing is scheduled right now. Rest, or pick one small thing."), color = ink, fontSize = 16.sp, lineHeight = 22.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        next?.let {
            Text(trf("Next: %s at %s", it.name, nowClock(it.startMin)), color = ink.copy(alpha = 0.92f), fontSize = 15.sp)
        }
        Spacer(Modifier.weight(1f))

        // a live nudge from the pet, dismissible, never modal
        pendingReminder?.let { r ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    com.barq.focus.data.ReminderBrain.text(r),
                    color = ink,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.weight(1f),
                )
                SoftPill(tr("Done"), ink, ink.copy(alpha = 0.22f), {
                    when (r) {
                        com.barq.focus.data.GentleReminder.WATER -> {
                            com.barq.focus.data.ReminderState.lastWaterMs = System.currentTimeMillis()
                            answered(com.barq.companion.core.Reminder.WATER)
                        }
                        com.barq.focus.data.GentleReminder.STRETCH -> {
                            com.barq.focus.data.ReminderState.lastStretchMs = System.currentTimeMillis()
                            answered(com.barq.companion.core.Reminder.STRETCH)
                        }
                        com.barq.focus.data.GentleReminder.EYES_REST -> {
                            com.barq.focus.data.ReminderState.lastEyesMs = System.currentTimeMillis()
                            answered(com.barq.companion.core.Reminder.EYES_REST)
                        }
                        com.barq.focus.data.GentleReminder.TIMETABLE -> Unit
                    }
                    pendingReminder = null
                })
            }
        }

        // Today's row from the imported .foc timetable: the one the clock is on, with its tick box.
        val timetable = remember(todayIso) { com.barq.focus.data.Foc.storedTimetable(ctx) }
        if (timetable != null) {
            var ticks by remember(todayIso) { mutableStateOf(store.timetableTicks(todayIso)) }
            val todayRow = timetable.rowAt(TimetableText.codeForDowBit(dow), nowMin)
            val day = timetable.dayForDowBit(dow)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ink.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(8.dp).clip(CircleShape)
                            .background(todayRow?.let { Color(it.kind.strip) } ?: ink.copy(alpha = 0.5f))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        todayRow?.let { it.kind.key.replace('_', ' ') } ?: tr("Free"),
                        color = ink.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        todayRow?.timeText ?: (day?.rows?.firstOrNull()?.timeText ?: ""),
                        color = ink.copy(alpha = 0.7f), fontSize = 11.sp
                    )
                }
                Text(
                    todayRow?.title ?: day?.minimumLine ?: tr("Nothing planned right now"),
                    color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp
                )
                if (todayRow != null) {
                    val ticked = todayRow.id in ticks
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            todayRow.durationText + (if (ticked) "  ·  " + tr("done") else ""),
                            color = ink.copy(alpha = 0.75f), fontSize = 12.sp, modifier = Modifier.weight(1f)
                        )
                        SoftPill(
                            if (ticked) tr("Ticked") else tr("Tick"),
                            ink,
                            ink.copy(alpha = if (ticked) 0.34f else 0.20f),
                            {
                                val id = todayRow.id
                                ticks = if (id in ticks) ticks - id else ticks + id
                                store.setTimetableTicks(todayIso, ticks)
                            },
                        )
                        Spacer(Modifier.width(6.dp))
                        SoftPill(tr("Open"), ink, ink.copy(alpha = 0.20f), onOpenTimetable)
                    }
                } else {
                    SoftPill(tr("Open timetable"), ink, ink.copy(alpha = 0.20f), onOpenTimetable)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (store.gateOn) {
            GateCard(
                blocks = blocks,
                nowMin = nowMin,
                todayIso = todayIso,
                dowBit = dow,
                lowEnergy = lowEnergy,
                onClick = onOpenBlocks,
                ink = ink,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (!minimal) {
            Text(
                text = CompanionLines.lineFor(companionState),
                color = ink.copy(alpha = 0.9f),
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(8.dp))
            ReminderRow(
                ink = ink,
                onWater = { answered(com.barq.companion.core.Reminder.WATER) },
                onStretch = { answered(com.barq.companion.core.Reminder.STRETCH) },
                onEyes = { answered(com.barq.companion.core.Reminder.EYES_REST) },
            )
            Spacer(Modifier.height(10.dp))
            NowLabel(tr("Basic needs"), ink)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BASIC_NEEDS.forEach { (key, label) ->
                    val checked = key in needsDone
                    FilterChip(
                        selected = checked,
                        onClick = {
                            val wasChecked = key in needsDone
                            needsDone = store.toggleBasicNeed(todayIso, key)
                            if (!wasChecked) {
                                companionState = brain.reduce(companionState, CompanionEvent.NeedChecked, System.currentTimeMillis())
                            }
                        },
                        label = { Text(tr(label)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ink.copy(alpha = 0.14f),
                            labelColor = ink,
                            selectedContainerColor = ink,
                            selectedLabelColor = bg
                        ),
                        border = null
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Low-energy mode"), color = ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Switch(checked = lowEnergy, onCheckedChange = {
                    lowEnergy = it
                    store.lowEnergyDefault = it
                    val ev = if (it) CompanionEvent.LowEnergyOn else CompanionEvent.LowEnergyOff
                    companionState = brain.reduce(companionState, ev, System.currentTimeMillis())
                })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPill(tr("Park thought"), ink, ink.copy(alpha = 0.14f), { showPark = true })
                SoftPill(tr("Timetable"), ink, ink.copy(alpha = 0.14f), onOpenTimetable)
                // one tap from "this is the colour" to a running timer on the matching subject
                val match = remember(current?.name, blocks.size) {
                    val wanted = current?.name?.trim()?.lowercase() ?: return@remember null
                    store.cards().firstOrNull {
                        it.type == com.barq.focus.data.CardType.STUDY &&
                            (it.title.trim().lowercase() == wanted || wanted.contains(it.title.trim().lowercase()))
                    }
                }
                if (match != null && store.activeCardId == -1L) {
                    SoftPill(trf("Start %s", match.title), ink, ink.copy(alpha = 0.22f), {
                        store.startActive(match.id, System.currentTimeMillis() + match.minutes * 60_000L)
                        com.barq.focus.service.TimerAlarm.reschedule(ctx, store)
                        com.barq.focus.service.Notifier.syncTimer(ctx, store)
                        com.barq.focus.service.FocusWidgets.refresh(ctx, true)
                        Toast.makeText(ctx, trf("Timer running: %s", match.title), Toast.LENGTH_SHORT).show()
                    })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showMore) {
        AlertDialog(
            onDismissRequest = { showMore = false },
            title = { Text(tr("Quick settings")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Quiet Now screen (less to see)"), Modifier.weight(1f))
                        Switch(checked = minimal, onCheckedChange = { store.nowMinimal = it; showMore = false })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Timetable card"), Modifier.weight(1f))
                        Switch(checked = store.gateOn, onCheckedChange = { store.gateOn = it; showMore = false })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Pet works at a laptop"), Modifier.weight(1f))
                        Switch(checked = store.companionLaptop, onCheckedChange = { store.companionLaptop = it; showMore = false })
                    }
                    Text(tr("Pet size"), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(40, 48, 64, 80).forEach { s ->
                            FilterChip(selected = petDp == s, onClick = { store.companionSizeDp = s; showMore = false }, label = { Text("$s") })
                        }
                    }
                    Text(tr("Everything else lives in Settings → Companion and Settings → Timetable."), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showMore = false }) { Text(tr("Done")) } }
        )
    }

    if (showPark) {
        var thought by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPark = false },
            title = { Text(tr("Park a thought")) },
            text = {
                OutlinedTextField(
                    value = thought,
                    onValueChange = { thought = it },
                    label = { Text(tr("Get it out of your head and into Notes")) },
                    minLines = 2
                )
            },
            confirmButton = {
                TextButton(enabled = thought.isNotBlank(), onClick = {
                    val label = current?.name ?: tr("Now")
                    NotesDb.get(ctx).save(Note(title = "Parked · $label", body = thought.trim(), labels = listOf("Parked")))
                    companionState = brain.reduce(companionState, CompanionEvent.ThoughtParked, System.currentTimeMillis())
                    Toast.makeText(ctx, tr("Parked. Back to it."), Toast.LENGTH_SHORT).show()
                    showPark = false
                }) { Text(tr("Park it")) }
            },
            dismissButton = { TextButton(onClick = { showPark = false }) { Text(tr("Cancel")) } }
        )
    }
}
