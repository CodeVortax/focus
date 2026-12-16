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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.barq.focus.data.Block
import com.barq.focus.data.NowLogic
import com.barq.focus.data.TimetableBrain
import com.barq.focus.data.segments

/**
 * Today as one 24-hour strip: every block in its own colour, a bright line where "now" is, and the hours marked.
 * It is the paper timetable, live: you look, you see the colour you are in, you do that.
 */
@Composable
fun DayStrip(
    blocks: List<Block>,
    nowMin: Int,
    todayIso: String,
    dowBit: Int,
    modifier: Modifier = Modifier,
) {
    val today = TimetableBrain.dayBlocks(blocks, todayIso, dowBit)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
        Text(
            com.barq.focus.data.trf("Today · %s", com.barq.focus.data.tr("24 hours")),
            style = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = Color(0xFFE0E0E0),
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f),
            )
            today.forEach { b ->
                val c = Color(NowLogic.colorInt(NowLogic.kindOf(b)))
                b.segments().forEach { seg ->
                    val x1 = w * seg.startMin / 1440f
                    val x2 = w * seg.endMin / 1440f
                    drawRect(color = c, topLeft = Offset(x1, 0f), size = Size((x2 - x1).coerceAtLeast(1f), h))
                }
            }
            // "now" marker
            val nx = w * nowMin / 1440f
            drawRect(color = Color.White, topLeft = Offset(nx - 1.5f, -3f), size = Size(3f, h + 6f))
            drawCircle(color = Color(0xFF1A1C1E), radius = h * 0.16f, center = Offset(nx, 0f))
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
