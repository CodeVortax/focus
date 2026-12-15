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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barq.focus.data.BlockKind
import com.barq.focus.data.NowLogic
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.Store
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import kotlinx.coroutines.delay
import java.time.LocalTime

private fun nowClock(m: Int) = "%02d:%02d".format((m / 60) % 24, m % 60)

private fun kindColor(k: BlockKind): Color = when (k) {
    BlockKind.SLEEP -> Color(0xFF3949AB)
    BlockKind.SCREEN_FREE -> Color(0xFF00796B)
    BlockKind.COURSE -> Color(0xFF1565C0)
    BlockKind.STUDY -> Color(0xFF2E7D32)
    BlockKind.OTHER -> Color(0xFF7B1FA2)
    BlockKind.PHONE -> Color(0xFFE65100)
    BlockKind.UNKNOWN -> Color(0xFF455A64)
}

/**
 * One calm screen: the block you are in right now, in its own colour, how long is left, and what comes next.
 * Nothing to choose, nothing to earn. Made for the days when energy, motivation and focus are all low.
 */
@Composable
fun NowScreen(store: Store, onBack: () -> Unit, onOpenBlocks: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); tick++ } }
    var lowEnergy by rememberSaveable { mutableStateOf(false) }

    val blocks = remember(tick) { store.blocks() }
    val nowMin = remember(tick) { LocalTime.now().let { it.hour * 60 + it.minute } }
    val todayIso = remember(tick) { PlannerLogic.todayIso(startHour = store.dayStartHour) }
    val dow = remember(todayIso) { PlannerLogic.dowBit(todayIso) }
    val current = NowLogic.current(blocks, nowMin, todayIso, dow)
    val next = NowLogic.next(blocks, nowMin, todayIso, dow)
    val bg = current?.let { kindColor(NowLogic.kindOf(it.name)) } ?: kindColor(BlockKind.UNKNOWN)
    val ink = Color.White

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = ink) }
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
                    Text(tr("Just start. Two minutes is enough. You are allowed to stop after that."), color = ink, fontSize = 20.sp, lineHeight = 28.sp)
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Low-energy mode"), color = ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(checked = lowEnergy, onCheckedChange = { lowEnergy = it })
        }
    }
}
