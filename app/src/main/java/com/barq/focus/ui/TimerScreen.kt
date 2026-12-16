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

import com.barq.focus.data.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDirection
import com.barq.companion.compose.CompanionPet
import com.barq.companion.core.CompanionBrain
import com.barq.companion.core.CompanionLines
import com.barq.companion.core.Event as CompanionEvent
import com.barq.focus.data.FocusCard
import com.barq.focus.data.Store
import com.barq.focus.service.Alerts
import com.barq.focus.service.FocusWidgets
import com.barq.focus.service.Notifier
import com.barq.focus.service.SoundCue
import com.barq.focus.service.SoundCueManager
import com.barq.focus.service.TimerAlarm
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerScreen(store: Store, card: FocusCard, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    fun syncTimerOutputs() {
        Alerts.stop()
        TimerAlarm.reschedule(ctx, store)
        Notifier.syncTimer(ctx, store)
        FocusWidgets.refresh(ctx, true)
    }

    val total = card.minutes * 60_000L
    var endAt by remember { mutableLongStateOf(if (store.activeCardId == card.id) store.activeEnd else 0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var done by remember { mutableStateOf(false) }
    var celebration by remember { mutableStateOf<RewardCelebration?>(null) }

    LaunchedEffect(endAt) {
        while (endAt > 0L && !done) {
            now = System.currentTimeMillis()
            if (now >= endAt) {
                done = true
                store.stopActive()
                syncTimerOutputs()
                celebration = RewardCelebration(
                    title = tr("Session complete!"),
                    rewardMin = if (card.type == com.barq.focus.data.CardType.STUDY) card.reward else 0,
                    nextSubject = card.title,
                    nextTaskTitle = null
                )
            }
            delay(500)
        }
    }

    val remaining = when {
        done -> 0L
        endAt == 0L -> total
        else -> (endAt - now).coerceIn(0L, total)
    }
    val secs = (remaining + 999) / 1000
    val col = Color(card.color)

    var compact by remember { mutableStateOf(store.timerCompact) }
    val running = endAt != 0L && !done
    val companionOn = store.companionPetOn
    val brain = remember { CompanionBrain() }
    var companionState by remember {
        mutableStateOf(
            brain.start(System.currentTimeMillis(), store.companionAnimal(), store.companionMode())
                .let { if (running) brain.reduce(it, CompanionEvent.WorkStarted, System.currentTimeMillis()) else it }
        )
    }
    LaunchedEffect(running, done) {
        val nowMs = System.currentTimeMillis()
        companionState = when {
            done -> brain.reduce(companionState, CompanionEvent.BlockCompleted, nowMs)
            running -> brain.reduce(companionState, CompanionEvent.WorkStarted, nowMs)
            else -> brain.reduce(companionState, CompanionEvent.WorkStopped, nowMs)
        }
    }
    LaunchedEffect(companionOn) {
        if (!companionOn) return@LaunchedEffect
        while (true) {
            delay(1_000)
            companionState = brain.reduce(companionState, CompanionEvent.Tick, System.currentTimeMillis())
        }
    }

    val land = isLandscape()
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        topBar = {
            TopAppBar(
                windowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                title = { Text(card.title, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)) },
                navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(if (land) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TimerCardUi(
                timeText = com.barq.focus.data.clockText(secs),
                caption = tr(if (done) "Done." else if (running) "Time left" else "Ready"),
                fraction = if (endAt == 0L) 1f else (remaining.toFloat() / total).coerceIn(0f, 1f),
                over = false, running = running, paused = false, color = col, compact = compact,
                showPlay = !running && !done,
                onPlayPause = {
                    SoundCueManager.play(ctx, SoundCue.SPARK_START)
                    endAt = System.currentTimeMillis() + total
                    now = System.currentTimeMillis()
                    store.startActive(card.id, endAt)
                    syncTimerOutputs()
                },
                onStop = { store.stopActive(); syncTimerOutputs(); onExit() },
                onToggleCompact = { compact = !compact; store.timerCompact = compact }
            )
            if (companionOn) {
                Spacer(Modifier.height(if (land) 8.dp else 16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CompanionPet(
                        state = companionState,
                        size = if (land) 56.dp else 72.dp,
                        onTap = {
                            companionState = brain.reduce(companionState, CompanionEvent.Tap, System.currentTimeMillis())
                        },
                    )
                    Text(
                        text = CompanionLines.lineFor(companionState),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (done) {
                Spacer(Modifier.height(if (land) 12.dp else 24.dp))
                Button(onClick = onExit) { Text(tr("Back")) }
            }
        }
    }

    celebration?.let { cel ->
        RewardCelebrationDialog(
            celebration = cel,
            store = store,
            onNextTask = { onExit() },
            onDismiss = { celebration = null }
        )
    }
}
