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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.barq.focus.data.Store
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import com.barq.focus.service.Shared
import com.barq.focus.service.SoundCue
import com.barq.focus.service.SoundCueManager
import com.barq.focus.ui.theme.neonBoxModifier

data class RewardCelebration(
    val title: String,
    val rewardMin: Int,
    val nextSubject: String? = null,
    val nextTaskTitle: String? = null,
)

/**
 * Celebratory interactive reward pop-up shown on task/timer completion:
 * - Plays SoundCue.SUBJECT_CLEARED
 * - Displays earned Treat Bank minutes
 * - Offers 1-tap "Claim 10m Break" and "Next Task" actions
 */
@Composable
fun RewardCelebrationDialog(
    celebration: RewardCelebration,
    store: Store,
    onClaimBreak: () -> Unit = {},
    onNextTask: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val neonPrimary = MaterialTheme.colorScheme.primary
    val neonAccent = MaterialTheme.colorScheme.tertiary

    LaunchedEffect(celebration) {
        SoundCueManager.play(ctx, SoundCue.SUBJECT_CLEARED)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(neonPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.WorkspacePremium, null, tint = neonPrimary, modifier = Modifier.size(30.dp))
            }
        },
        title = {
            Text(celebration.title, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(neonBoxModifier(neonAccent, cornerDp = 16.dp, glow = true, pulsing = false)),
                    shape = RoundedCornerShape(16.dp),
                    color = neonAccent.copy(alpha = 0.14f)
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = neonAccent, modifier = Modifier.size(22.dp))
                        Column {
                            Text(
                                if (celebration.rewardMin > 0) trf("+%d min added to Treat Bank!", celebration.rewardMin)
                                else tr("Task complete! Treat Bank updated."),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = neonAccent
                            )
                            Text(
                                trf("Treat bank: %s min", store.bankText()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!celebration.nextTaskTitle.isNullOrBlank()) {
                    Text(
                        trf(
                            "Up next: %s",
                            if (!celebration.nextSubject.isNullOrBlank()) "${celebration.nextSubject} · ${celebration.nextTaskTitle}"
                            else celebration.nextTaskTitle
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val bankMin = store.bank()
                        if (bankMin > 0) store.spend(minOf(10, bankMin))
                        Shared.treatUntil = maxOf(Shared.treatUntil, System.currentTimeMillis() + 10 * 60_000L)
                        Toast.makeText(ctx, tr("10-minute break started! Enjoy your rest."), Toast.LENGTH_SHORT).show()
                        onClaimBreak()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Rounded.Spa, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Claim 10m Break"), maxLines = 1, softWrap = false)
                }
                if (onNextTask != null) {
                    Button(onClick = {
                        onNextTask()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("Next Task"), maxLines = 1, softWrap = false)
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text(tr("Nice"))
                    }
                }
            }
        }
    )
}
