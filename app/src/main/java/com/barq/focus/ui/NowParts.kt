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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barq.companion.compose.CompanionPet
import com.barq.companion.core.CompanionState
import com.barq.companion.core.Prop
import com.barq.focus.data.Block
import com.barq.focus.data.BlockKind
import com.barq.focus.data.GatePhase
import com.barq.focus.data.NowLogic
import com.barq.focus.data.TimetableBrain
import com.barq.focus.data.tr
import com.barq.focus.data.trf

/** The pet at the size the person chose, with what it is holding. Used on Now, the launcher and the timer. */
@Composable
fun FocusPet(
    state: CompanionState,
    sizeDp: Int,
    prop: Prop,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
) {
    CompanionPet(state = state, size = sizeDp.dp, prop = prop, modifier = modifier, onTap = onTap)
}

/**
 * "What time is it for?" One coloured card: the block you are in (or the free time you are in), how long is left,
 * the next thing, and the rest of the day as thin colour ticks. Tapping the card opens the timetable.
 */
@Composable
fun GateCard(
    blocks: List<Block>,
    nowMin: Int,
    todayIso: String,
    dowBit: Int,
    lowEnergy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ink: Color = Color.White,
) {
    val current = TimetableBrain.currentOf(blocks, nowMin, todayIso, dowBit)
    val upcoming = TimetableBrain.nextOf(blocks, nowMin, todayIso, dowBit)
    val phase = when {
        current != null -> GatePhase.NOW
        upcoming != null && upcoming.second <= TimetableBrain.UPCOMING_MIN -> GatePhase.UPCOMING
        else -> GatePhase.FREE
    }
    val shown = if (phase == GatePhase.UPCOMING) upcoming?.first else current
    val mins = if (phase == GatePhase.UPCOMING) upcoming?.second ?: 0
    else shown?.let { NowLogic.minutesLeft(it, nowMin) } ?: 0
    val kind = shown?.let { NowLogic.kindOf(it) }
    val accent = kind?.let { Color(NowLogic.colorInt(it)) } ?: ink.copy(alpha = 0.55f)
    val rest = TimetableBrain.restOfDay(blocks, nowMin, todayIso, dowBit)

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(accent.copy(alpha = if (phase == GatePhase.NOW) 0.92f else 0.22f))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (phase == GatePhase.NOW) ink else accent))
            Spacer(Modifier.width(8.dp))
            Text(
                tr(
                    when (phase) {
                        GatePhase.NOW -> "Now"
                        GatePhase.UPCOMING -> "Coming up"
                        GatePhase.FREE -> "Free time"
                    }
                ),
                color = ink.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            if (shown != null) {
                Text(
                    if (phase == GatePhase.UPCOMING) TimetableBrain.durationText(mins) + " →" else trf("%d min left", mins.coerceAtLeast(0)),
                    color = ink.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                )
            }
        }
        Text(
            shown?.name ?: tr("Nothing planned"),
            color = ink,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 26.sp,
        )
        if (shown != null) {
            Text(
                trf("%s – %s  ·  %s", TimetableBrain.clock(shown.startMin), TimetableBrain.clock(shown.endMin), tr(NowLogic.kindLabel(NowLogic.kindOf(shown)))),
                color = ink.copy(alpha = 0.78f),
                fontSize = 13.sp,
            )
        }
        val line = TimetableBrain.lineFor(phase, shown, mins, upcoming?.first, upcoming?.second ?: 0, lowEnergy)
        Text(
            line,
            color = ink.copy(alpha = 0.92f),
            fontSize = 14.sp,
            lineHeight = 19.sp,
        )
        if (rest.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                rest.take(8).forEach { b ->
                    Box(
                        Modifier
                            .height(4.dp)
                            .weight(1f)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(NowLogic.colorInt(NowLogic.kindOf(b))).copy(alpha = if (phase == GatePhase.NOW) 0.85f else 1f))
                    )
                }
            }
            Text(
                trf("Next: %s at %s", rest.first().name, TimetableBrain.clock(rest.first().startMin)),
                color = ink.copy(alpha = 0.7f),
                fontSize = 12.sp,
            )
        }
        Text(
            tr("Open timetable"),
            color = ink.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** The kind's colour as a small dot, so a list can be scanned without reading. */
@Composable
fun KindDot(kind: BlockKind, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color(NowLogic.colorInt(kind))))
}

/** One-row reminder strip: the three gentle nudges, each an answerable chip. */
@Composable
fun ReminderRow(ink: Color, onWater: () -> Unit, onStretch: () -> Unit, onEyes: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        listOf(
            tr("Water") to onWater,
            tr("Stretch") to onStretch,
            tr("Eyes rest") to onEyes,
        ).forEach { (label, action) ->
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ink.copy(alpha = 0.14f))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = action,
                    ),
                )
            }
        }
    }
}

/** Tiny label used under headings on the Now screen, so the screen has one rhythm. */
@Composable
fun NowLabel(text: String, ink: Color) {
    Text(text, color = ink.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
}

/** A soft pill button, used instead of Material buttons on the coloured Now background. */
@Composable
fun SoftPill(text: String, ink: Color, bg: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        )
    }
}
