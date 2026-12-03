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

package com.barq.focus.ui.theme

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Multi-layer glowing neon box stroke around any rounded container.
 * Uses multi-pass outer bloom + a crisp inner neon hairline so OLED dark cards stay razor sharp.
 */
fun Modifier.neonStroke(
    color: Color,
    cornerDp: Dp = 22.dp,
    intensity: Float = 0.85f,
    strokeDp: Dp = 1.6.dp,
    reachDp: Dp = 12.dp,
): Modifier = this.drawBehind {
    val p = intensity.coerceIn(0f, 1.2f)
    val corner = cornerDp.toPx()
    val reach = reachDp.toPx()
    val steps = 6
    for (i in steps downTo 1) {
        val d = reach * i / steps
        drawRoundRect(
            color = color.copy(alpha = (0.30f * p * (1f - (i - 1f) / steps)).coerceIn(0f, 1f)),
            topLeft = Offset(-d, -d),
            size = Size(size.width + 2 * d, size.height + 2 * d),
            cornerRadius = CornerRadius(corner + d),
            style = Stroke(width = reach / steps + 1f)
        )
    }
    drawRoundRect(
        color = color.copy(alpha = (0.92f * p).coerceIn(0f, 1f)),
        size = size,
        cornerRadius = CornerRadius(corner),
        style = Stroke(strokeDp.toPx())
    )
}

@Composable
fun neonBoxModifier(
    color: Color,
    cornerDp: Dp = 22.dp,
    glow: Boolean = true,
    pulsing: Boolean = true,
    strokeDp: Dp = 1.6.dp,
): Modifier {
    val neonTheme = AppTheme.isNeonOled
    if (!glow && !neonTheme) return Modifier
    val pulseState: State<Float> = if (glow && pulsing) {
        rememberInfiniteTransition(label = "neonGlow").animateFloat(
            initialValue = 0.58f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
            label = "neonPulse"
        )
    } else {
        remember(glow, neonTheme) { mutableFloatStateOf(if (glow) 0.90f else 0.55f) }
    }
    return Modifier.neonStroke(
        color = color,
        cornerDp = cornerDp,
        intensity = pulseState.value,
        strokeDp = if (glow) strokeDp else 1.2.dp,
        reachDp = if (glow) 13.dp else 9.dp
    )
}
