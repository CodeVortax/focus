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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.barq.companion.compose.CompanionPet
import com.barq.companion.core.CompanionBrain
import com.barq.companion.core.CompanionLines
import com.barq.companion.core.Event as CompanionEvent
import com.barq.focus.data.BlockKind
import com.barq.focus.data.Note
import com.barq.focus.data.NotesDb
import com.barq.focus.data.NowLogic
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.Store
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
 */
@Composable
fun NowScreen(store: Store, onBack: () -> Unit, onOpenBlocks: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); tick++ } }
    var lowEnergy by rememberSaveable { mutableStateOf(store.lowEnergyDefault) }
    var showPark by remember { mutableStateOf(false) }
    val companionOn = store.companionPetOn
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
    val current = NowLogic.current(blocks, nowMin, todayIso, dow)
    val next = NowLogic.next(blocks, nowMin, todayIso, dow)
    val currentKind = current?.let { NowLogic.kindOf(it) } ?: BlockKind.UNKNOWN
    val bg = Color(NowLogic.colorInt(currentKind))
    val ink = Color.White
    var needsDone by remember(todayIso) { mutableStateOf(store.basicNeedsDone(todayIso)) }

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = ink) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showPark = true }) { Text(tr("Park thought"), color = ink) }
        }
        Spacer(Modifier.weight(1f))
        Text(tr("Right now"), color = ink.copy(alpha = 0.8f), fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        when {
            current != null -> {
                Text(current.name, color = ink, fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 46.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    trf("%s to %s  ·  %d min left", nowClock(current.startMin), nowClock(current.endMin), NowLogic.minutesLeft(current, nowMin)),
                    color = ink, fontSize = 18.sp
                )
                if (lowEnergy) {
                    Spacer(Modifier.height(18.dp))
                    Text(tr(NowLogic.microStep(currentKind)), color = ink, fontSize = 20.sp, lineHeight = 28.sp)
                }
            }
            blocks.isEmpty() -> {
                Text(tr("No blocks yet"), color = ink, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Button(onClick = onOpenBlocks) { Text(tr("Add my blocks")) }
            }
            else -> {
                Text(tr("Nothing is scheduled right now. Rest, or pick one small thing."), color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        next?.let {
            Text(trf("Next: %s at %s", it.name, nowClock(it.startMin)), color = ink, fontSize = 18.sp)
            Spacer(Modifier.height(16.dp))
        }
        if (companionOn) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CompanionPet(
                    state = companionState,
                    size = 64.dp,
                    onTap = {
                        companionState = brain.reduce(companionState, CompanionEvent.Tap, System.currentTimeMillis())
                    },
                )
                Text(
                    text = CompanionLines.lineFor(companionState),
                    color = ink.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Text(tr("Basic needs"), color = ink.copy(alpha = 0.8f), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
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
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Low-energy mode"), color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(checked = lowEnergy, onCheckedChange = {
                lowEnergy = it
                store.lowEnergyDefault = it
                val ev = if (it) CompanionEvent.LowEnergyOn else CompanionEvent.LowEnergyOff
                companionState = brain.reduce(companionState, ev, System.currentTimeMillis())
            })
        }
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
