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

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.barq.focus.service.Alerts
import kotlinx.coroutines.launch
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.barq.focus.data.Config
import com.barq.focus.data.FocusCard
import com.barq.focus.data.Item
import com.barq.focus.data.Note
import com.barq.focus.data.NotesDb
import com.barq.focus.data.Store
import com.barq.focus.data.minText
import com.barq.focus.data.TaskGroup
import com.barq.focus.data.Voices
import com.barq.focus.data.VoicePlayer
import com.barq.focus.data.Weekly
import com.barq.focus.data.SubTask
import com.barq.focus.data.dayItems
import com.barq.focus.data.weekItems
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import com.barq.focus.data.support
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import com.barq.focus.service.Notifier
import com.barq.focus.service.Shared
import androidx.compose.foundation.shape.RoundedCornerShape
import com.barq.focus.service.TimerAlarm
import com.barq.focus.ui.theme.CardSwatches
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.horizontalScroll
import com.barq.focus.data.FocusPlannerDatabase
import com.barq.focus.data.PlannerEngine
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.ScheduledTaskEntity
import com.barq.focus.data.TaskStatus
import com.barq.focus.service.SoundCue
import com.barq.focus.service.SoundCueManager
import com.barq.focus.ui.theme.AppTheme
import com.barq.focus.ui.theme.neonBoxModifier
import kotlinx.coroutines.delay

/** One subject: today's checklist + an extendable, pausable timer with its own alarm sound. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SubjectScreen(store: Store, initial: FocusCard, onExit: () -> Unit, onSettings: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val addRequester = remember { BringIntoViewRequester() }
    var card by remember { mutableStateOf(initial) }
    var msg by remember { mutableStateOf("") }
    var newItem by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var examDlg by remember { mutableStateOf(false) }
    var reviewOffer by remember { mutableStateOf<String?>(null) }
    var classDlg by remember { mutableStateOf(false) }
    var daysDlg by remember { mutableStateOf(false) }
    var showPark by remember { mutableStateOf(false) }
    var rewardText by remember { mutableStateOf(initial.reward.toString()) }
    var compact by remember { mutableStateOf(store.timerCompact) }
    var addWeekly by remember { mutableStateOf(false) }
    var newDue by remember { mutableLongStateOf(0L) }       // 0 = end of this week
    var dueDlg by remember { mutableStateOf<Int?>(null) }   // -1 = the new task, else the task index
    var weekReward by remember { mutableStateOf(Config.WEEKLY_BASE_MIN.toString()) }
    var addGroup by remember { mutableStateOf("") }
    var groupMenu by remember { mutableStateOf(false) }
    var groupDlg by remember { mutableStateOf<GroupDlg?>(null) }
    var recordFor by remember { mutableIntStateOf(-1) }
    var challenge by remember { mutableIntStateOf(-1) }     // index of the task "Challenge me" picked, -1 = none
    var queueExpanded by remember { mutableStateOf(false) }
    var checklistExpanded by remember { mutableStateOf(false) }
    var editPlannedRewardFor by remember { mutableStateOf<ScheduledTaskEntity?>(null) }
    var celebration by remember { mutableStateOf<RewardCelebration?>(null) }

    val todayIso = remember { PlannerLogic.todayIso(startHour = store.dayStartHour) }
    val plannerDb = remember { FocusPlannerDatabase.get(ctx) }
    val todayAllPlanned by plannerDb.scheduledTasks().observeForDate(todayIso).collectAsState(initial = emptyList())
    val backlogAllPlanned by plannerDb.scheduledTasks().observeBacklog().collectAsState(initial = emptyList())
    val subjectPlanned = remember(todayAllPlanned, card.title) {
        todayAllPlanned.filter { !it.isHabitAnchor && it.subject.equals(card.title, ignoreCase = true) }
    }
    val openPlanned = remember(subjectPlanned) { subjectPlanned.filter { it.status != TaskStatus.DONE } }
    val activePlanned = remember(openPlanned) {
        openPlanned.firstOrNull { it.status == TaskStatus.ACTIVE } ?: openPlanned.firstOrNull()
    }
    val queuedPlanned = remember(openPlanned, activePlanned) {
        if (activePlanned == null) emptyList() else openPlanned.filter { it.id != activePlanned.id }
    }
    val subjectBacklog = remember(backlogAllPlanned, card.title) {
        backlogAllPlanned.filter { !it.isHabitAnchor && it.subject.equals(card.title, ignoreCase = true) }
    }

    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var endAt by remember { mutableLongStateOf(0L) }
    var pausedLeft by remember { mutableLongStateOf(0L) }
    val nowState = remember { mutableLongStateOf(System.currentTimeMillis()) }

    // the store is the single source of truth (the alarm receiver can change it too)
    fun sync() {
        val here = store.activeCardId == card.id
        running = here
        paused = here && store.activePaused
        endAt = if (here) store.activeEnd else 0L
        pausedLeft = store.activeRemaining
        nowState.longValue = System.currentTimeMillis()
    }
    fun refresh() { Alerts.stop(); TimerAlarm.reschedule(ctx, store); Notifier.syncTimer(ctx, store); com.barq.focus.service.FocusWidgets.refresh(ctx, true); sync() }

    LaunchedEffect(Unit) { while (true) { sync(); delay(500) } }

    fun stopTimer() { store.stopActive(); refresh() }

    fun commit(items: List<Item>, extraSec: Int = 0) {
        card = card.copy(items = items)
        store.updateCard(card)
        val gained = store.settle(store.cards()) + extraSec
        if (gained > 0) msg = trf("+%s min added to your treat bank", minText(gained))
        else if (gained < 0) msg = trf("-%s min taken back from your treat bank", minText(-gained))
        val day = card.dayItems
        if (day.isNotEmpty() && day.all { it.done } && running) stopTimer()
    }

    val subjStats = remember(card, subjectPlanned) {
        PlannerLogic.unifiedSubjectStats(card, subjectPlanned)
    }
    val total = subjStats.total
    val done = subjStats.done
    val col = Color(card.color)

    /** Ticks a task. A weekly task pays once, scaled by how early in the week you finish it. */
    fun setDone(i: Int, v: Boolean) {
        val x = card.items[i]
        val willClearSubject = v && !x.weekly && (done + 1 >= total)
        var next = x.copy(done = v)
        var award = 0
        if (v && x.weekly && !x.paid) {
            award = Weekly.rewardSec(x, System.currentTimeMillis())
            next = next.copy(paid = true, paidSec = award)
            if (award > 0) { store.earnSec(award); store.touchDay() }
        } else if (!v && x.weekly && x.paid) {
            // un-ticked: take the reward back so it can be earned again (or not at all) when it is really done
            if (x.paidSec > 0) { store.earnSec(-x.paidSec); award = -x.paidSec }
            next = next.copy(paid = false, paidSec = 0)
        }
        if (v && !x.weekly && !x.text.startsWith("\u21BB ")) reviewOffer = x.text
        commit(card.items.toMutableList().also { l -> l[i] = next }, award)
        if (!x.weekly) {
            scope.launch { PlannerEngine.syncManualToggledOnToday(ctx, todayIso, card.title, x.text, v) }
        }
        if (v) {
            SoundCueManager.play(ctx, if (willClearSubject) SoundCue.SUBJECT_CLEARED else SoundCue.TASK_COMPLETE)
            store.support(com.barq.focus.data.Moment.TASK_DONE)?.let { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show() }
            val nextOpen = card.items.firstOrNull { !it.done && it.text != x.text }?.text
            val rewardMin = if (x.weekly) (award / 60).coerceAtLeast(0) else ((card.reward / total.coerceAtLeast(1)).coerceAtLeast(0))
            celebration = RewardCelebration(
                title = if (willClearSubject) tr("Plate cleared!") else tr("Task complete!"),
                rewardMin = rewardMin,
                nextSubject = card.title,
                nextTaskTitle = nextOpen
            )
        }
    }

    fun setSubs(i: Int, l: List<SubTask>) {
        val x = card.items[i]
        commit(card.items.toMutableList().also { it[i] = x.copy(subs = l) })
        if (l.isNotEmpty() && l.all { it.done } && !x.done) setDone(i, true)          // last step ticked: the task is done
        else if (x.done && l.any { !it.done }) commit(card.items.toMutableList().also { it[i] = it[i].copy(done = false) })
    }

    /** A random open task, preferring today's tasks over planned ones, and not [not] when there is another. */
    fun pickChallenge(not: Int): Int {
        val open = card.items.indices.filter { !card.items[it].done && !card.items[it].weekly }
            .ifEmpty { card.items.indices.filter { !card.items[it].done } }
        return open.filter { it != not }.ifEmpty { open }.randomOrNull() ?: -1
    }
    LaunchedEffect(Unit) {
        if (Shared.challengeCard == initial.id) { Shared.challengeCard = -1L; challenge = pickChallenge(-1) }
    }

    fun moveTo(i: Int, g: String) = commit(card.items.toMutableList().also { l -> l[i] = l[i].copy(group = g) })

    fun saveGroups(g: List<TaskGroup>) { card = card.copy(groups = g); store.updateCard(card) }

    fun addMinutes(m: Int) {
        if (running) {
            store.addActiveTime(m * 60_000L); refresh()
        } else {
            card = card.copy(minutes = card.minutes + m)
            store.updateCard(card)
        }
    }

    val aiCtx = androidx.compose.ui.platform.LocalContext.current
    Scaffold(topBar = {
        TopAppBar(
            windowInsets = TopAppBarDefaults.windowInsets.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
            title = { Text(card.title, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)) },
            navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, tr("More")) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(tr("Copy for AI")) }, onClick = { menu = false; com.barq.focus.data.AiShare.copy(aiCtx, com.barq.focus.data.DayExport.subject(store, card)) })
                        DropdownMenuItem(text = { Text(tr("Ask Study Mate")) }, onClick = { menu = false; com.barq.focus.data.AiShare.ask(aiCtx, com.barq.focus.data.DayExport.subject(store, card)) })
                        DropdownMenuItem(text = { Text(tr("Timer sound settings")) }, onClick = { menu = false; onSettings() })
                        DropdownMenuItem(text = { Text(tr("Exam date…")) }, onClick = { menu = false; examDlg = true })
                        DropdownMenuItem(text = { Text(tr("Class days…")) }, onClick = { menu = false; classDlg = true })
                        DropdownMenuItem(text = { Text(tr("Make open tasks last N days…")) }, onClick = { menu = false; daysDlg = true })
                    }
                }
            }
        )
    }, contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)) { pad ->
        Column(
            Modifier.padding(pad).navigationBarsPadding().imePadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(neonBoxModifier(col, cornerDp = 24.dp, glow = running || AppTheme.isNeonOled, pulsing = running && !paused))
                    .clip(RoundedCornerShape(24.dp))
                    .padding(if (AppTheme.isNeonOled) 4.dp else 0.dp)
            ) {
                SubjectTimerCard(
                    running, paused, endAt, pausedLeft, card.minutes * 60_000L, nowState, col, compact,
                    onPlayPause = {
                        when {
                            !running -> {
                                SoundCueManager.play(ctx, SoundCue.SPARK_START)
                                store.startActive(card.id, System.currentTimeMillis() + card.minutes * 60_000L)
                                store.challengeAccepted()
                                refresh()
                            }
                            paused -> { store.resumeActive(); refresh() }
                            else -> { store.pauseActive(); refresh() }
                        }
                    },
                    onStop = { stopTimer() },
                    onToggleCompact = { compact = !compact; store.timerCompact = compact },
                    onDial = { v -> card = card.copy(minutes = v); store.updateCard(card) }
                )
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!running && done < total) {
                            FilledTonalButton(onClick = {
                                SoundCueManager.play(ctx, SoundCue.SPARK_START)
                                store.startActive(card.id, System.currentTimeMillis() + 5 * 60_000L)
                                store.challengeAccepted()
                                refresh()
                            }) {
                                Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("5-min spark"))
                            }
                        }
                        listOf(1, 5, 10).forEach { m -> OutlinedButton(onClick = { addMinutes(m) }) { Text("+${m}m") } }
                    }
                    if (!running) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            rewardText,
                            { s ->
                                rewardText = s.filter(Char::isDigit).take(3)
                                val v = rewardText.toIntOrNull()
                                if (v != null) { card = card.copy(reward = v); store.updateCard(card) }
                            },
                            Modifier.width(170.dp),
                            label = { Text(tr("Reward (min)"), maxLines = 1) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    val spentMin = store.spent(card.id) / 60_000
                    if (spentMin > 0) Text(trf("Logged today: %dm", spentMin), style = MaterialTheme.typography.bodyMedium)
                }
            }

            reviewOffer?.let { t ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(trf("Review \"%s\" again in 1, 3 and 7 days?", t), fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { store.scheduleReviews(card.id, t); reviewOffer = null; msg = tr("Reviews scheduled") }) { Text(tr("Yes")) }
                            TextButton(onClick = { reviewOffer = null }) { Text(tr("No")) }
                        }
                    }
                }
            }
            if (card.examDate > 0L) {
                val daysTo = ((card.examDate - System.currentTimeMillis()).coerceAtLeast(0L) / 86_400_000L).toInt() + 1
                val left = card.dayItems.count { !it.done } + card.weekItems.count { !it.done }
                Text(
                    if (System.currentTimeMillis() > card.examDate) tr("The exam day has passed.")
                    else trf("Exam in %d days  ·  %d tasks left  ·  about %s a day", daysTo, left, String.format(java.util.Locale.US, "%.1f", left / daysTo.toFloat())),
                    style = MaterialTheme.typography.bodyMedium, color = col, fontWeight = FontWeight.SemiBold
                )
            }
            if (card.classDays != 0) Text(
                trf("Class days: %s. Keep the plate empty before them.", dayNames(card.classDays)),
                style = MaterialTheme.typography.bodyMedium, color = col
            )

            TextButton(onClick = { showPark = true }, contentPadding = PaddingValues(0.dp)) { Text(tr("Park a thought (saves to Notes)")) }
            if (showPark) {
                var thought by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showPark = false },
                    title = { Text(tr("Park a thought")) },
                    text = {
                        OutlinedTextField(
                            thought, { thought = it }, minLines = 3,
                            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                            label = { Text(tr("Get it out of your head")) }
                        )
                    },
                    confirmButton = {
                        TextButton(enabled = thought.isNotBlank(), onClick = {
                            NotesDb.get(ctx).save(Note(title = "Parked · ${card.title}", body = thought.trim(), labels = listOf("Parked")))
                            android.widget.Toast.makeText(ctx, tr("Parked. Back to it."), android.widget.Toast.LENGTH_SHORT).show()
                            showPark = false
                        }) { Text(tr("Park it")) }
                    },
                    dismissButton = { TextButton(onClick = { showPark = false }) { Text(tr("Cancel")) } }
                )
            }
            if (msg.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
                    Text(msg, Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                }
            }

            Text(
                when {
                    total == 0 -> tr(Config.freeWord(card.id)) + "  ·  " + tr("no tasks yet")
                    done == total -> trf("Plate cleared (%d/%d)", total, total)
                    else -> trf("%d left on the plate  ·  %d of %d done", total - done, done, total)
                },
                style = MaterialTheme.typography.titleMedium
            )
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else done / total.toFloat() },
                modifier = Modifier.fillMaxWidth(), color = col, trackColor = col.copy(alpha = 0.2f)
            )

            val ch = challenge
            if (ch in card.items.indices && !card.items[ch].done) {
                Card(colors = CardDefaults.cardColors(containerColor = col.copy(alpha = 0.18f)), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("Your challenge"), style = MaterialTheme.typography.labelLarge, color = col)
                        Text(card.items[ch].text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.Bold)
                        Row {
                            TextButton(onClick = { challenge = pickChallenge(ch) }) { Text(tr("Another one")) }
                            if (!running) TextButton(onClick = {
                                SoundCueManager.play(ctx, SoundCue.SPARK_START)
                                store.startActive(card.id, System.currentTimeMillis() + card.minutes * 60_000L); refresh()
                            }) { Text(tr("Start timer")) }
                            TextButton(onClick = { challenge = -1 }) { Text(tr("Dismiss")) }
                        }
                    }
                }
            }

            @Composable
            fun RowFor(i: Int) {
                val x = card.items[i]
                Box(if (i == ch && !x.done) Modifier.border(2.dp, col, RoundedCornerShape(16.dp)) else Modifier) {
                TaskRow(
                    item = x, seed = i, color = col, groups = card.groups,
                    onToggle = { v -> setDone(i, v) },
                    onDelete = {
                        if (VoicePlayer.playing == x.voice) VoicePlayer.stop()
                        Voices.delete(ctx, x.voice)
                        commit(card.items.filterIndexed { j, _ -> j != i })
                        if (!x.weekly) scope.launch { PlannerEngine.syncManualDeletedOnToday(ctx, todayIso, card.title, x.text) }
                    },
                    onSubs = { l -> setSubs(i, l) },
                    onDue = { dueDlg = i },
                    onMoveToGroup = { g -> moveTo(i, g) },
                    onNewGroup = { groupDlg = GroupDlg(null, i) },
                    onRecord = { recordFor = i },
                    onDeleteVoice = {
                        if (VoicePlayer.playing == x.voice) VoicePlayer.stop()
                        Voices.delete(ctx, x.voice)
                        commit(card.items.toMutableList().also { l -> l[i] = x.copy(voice = "", voiceMs = 0L) })
                    }
                )
                }
            }

            val plannedLowerSet = remember(subjectPlanned) { subjectPlanned.map { it.task.trim().lowercase() }.toSet() }
            val dayIdx = card.items.indices.filter {
                val it0 = card.items[it]
                !it0.weekly && (it0.text.trim().lowercase() !in plannedLowerSet || it0.group.isNotEmpty() || it0.subs.isNotEmpty() || it0.voice.isNotEmpty())
            }
            val firstOpenDayIdx = dayIdx.firstOrNull { !card.items[it].done }
            // ADHD One-Task Plate: highlight ONLY 1 active task at a time; queue & backlog remain hidden until tapped.
            if (activePlanned != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(neonBoxModifier(col, cornerDp = 22.dp, glow = true, pulsing = running)),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = col.copy(alpha = if (AppTheme.isNeonOled) 0.14f else 0.12f))
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(tr("Active on plate"), style = MaterialTheme.typography.labelMedium, color = col, fontWeight = FontWeight.Bold)
                            Text("${activePlanned.minutes}m · +${activePlanned.reward}m", style = MaterialTheme.typography.labelMedium, color = col, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            activePlanned.task,
                            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = {
                                val willClear = done + 1 >= total
                                SoundCueManager.play(ctx, if (willClear) SoundCue.SUBJECT_CLEARED else SoundCue.TASK_COMPLETE)
                                scope.launch {
                                    PlannerEngine.completeTask(ctx, activePlanned.id)
                                    card = store.cards().firstOrNull { it.id == card.id } ?: card
                                    if (activePlanned.reward > 0) msg = trf("+%s min added to your treat bank", activePlanned.reward.toString())
                                    celebration = RewardCelebration(
                                        title = if (willClear) tr("Plate cleared!") else tr("Task complete!"),
                                        rewardMin = activePlanned.reward,
                                        nextSubject = card.title,
                                        nextTaskTitle = queuedPlanned.firstOrNull()?.task
                                    )
                                }
                            }) { Text(tr("Done"), maxLines = 1, softWrap = false) }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val d = PlannerEngine.rescheduleTask(ctx, activePlanned.id, toNextFreeSlot = false)
                                    card = store.cards().firstOrNull { it.id == card.id } ?: card
                                    if (d.isNotEmpty()) msg = trf("Moved to %s", d)
                                }
                            }) { Text(tr("Tomorrow"), maxLines = 1, softWrap = false) }
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val d = PlannerEngine.rescheduleTask(ctx, activePlanned.id, toNextFreeSlot = true)
                                    card = store.cards().firstOrNull { it.id == card.id } ?: card
                                    if (d.isNotEmpty()) msg = trf("Moved to %s", d)
                                }
                            }) { Text(tr("Next free"), maxLines = 1, softWrap = false) }
                            TextButton(onClick = { editPlannedRewardFor = activePlanned }) { Text(tr("Reward"), maxLines = 1, softWrap = false) }
                        }
                    }
                }
            } else if (firstOpenDayIdx != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(neonBoxModifier(col, cornerDp = 22.dp, glow = true, pulsing = running)),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = col.copy(alpha = if (AppTheme.isNeonOled) 0.14f else 0.12f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr("Active on plate"), style = MaterialTheme.typography.labelMedium, color = col, fontWeight = FontWeight.Bold)
                        RowFor(firstOpenDayIdx)
                    }
                }
            }

            if (queuedPlanned.isNotEmpty() || subjectBacklog.isNotEmpty()) {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth().then(neonBoxModifier(col.copy(alpha = 0.7f), cornerDp = 18.dp, glow = false)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clickable { queueExpanded = !queueExpanded },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                trf("Queue (%d) · Backlog (%d)", queuedPlanned.size, subjectBacklog.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(if (queueExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                        }
                        if (queueExpanded) {
                            queuedPlanned.forEach { qt ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(qt.task, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.Medium)
                                        Text("${qt.minutes}m · +${qt.reward}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { scope.launch { PlannerEngine.makeActiveOnPlate(ctx, qt.id) } }) {
                                        Text(tr("Focus"))
                                    }
                                }
                            }
                            if (subjectBacklog.isNotEmpty()) {
                                HorizontalDivider()
                                Text(tr("Backlog pool"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                                subjectBacklog.forEach { bt ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(bt.task, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                                            Text("${bt.minutes}m · +${bt.reward}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { scope.launch { PlannerEngine.makeActiveOnPlate(ctx, bt.id) } }) {
                                            Text(tr("Pull today"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val weekIdx = card.items.indices.filter { card.items[it].weekly }
            if (weekIdx.isNotEmpty()) {
                Text(tr("Planned"), style = MaterialTheme.typography.titleMedium)
                Text(tr("Do these any day before the date. The sooner you finish, the bigger the reward."), style = MaterialTheme.typography.bodyMedium)
                weekIdx.forEach { RowFor(it) }
            }

            val secondaryDayCount = dayIdx.count { it != firstOpenDayIdx }
            val known = card.groups.map { it.name }.toSet()
            val showAllChecklist = checklistExpanded || (activePlanned == null && secondaryDayCount == 0)
            if (secondaryDayCount > 0 || (activePlanned != null && dayIdx.isNotEmpty())) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { checklistExpanded = !checklistExpanded }.padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        trf("Queued checklist items (%d)", if (activePlanned == null) secondaryDayCount else dayIdx.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(if (showAllChecklist) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
            }
            if (showAllChecklist) {
                dayIdx.filter { card.items[it].group !in known && (activePlanned != null || it != firstOpenDayIdx) }.forEach { RowFor(it) }
                card.groups.forEach { g ->
                    val idx = dayIdx.filter { card.items[it].group == g.name }
                    GroupHeader(
                        g, idx.count { card.items[it].done }, idx.size,
                        onToggle = { saveGroups(card.groups.map { x -> if (x.name == g.name) x.copy(collapsed = !x.collapsed) else x }) },
                        onEdit = { groupDlg = GroupDlg(g, -1) }
                    )
                    if (!g.collapsed) {
                        Column(
                            Modifier.padding(start = 6.dp).drawBehind {
                                drawRect(Color(g.color), size = Size(3.dp.toPx(), size.height))
                            }.padding(start = 4.dp)
                        ) {
                            if (idx.isEmpty()) Text(tr("Empty. Use the ⋮ menu on a task to move it here."), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
                            idx.forEach { RowFor(it) }
                        }
                    }
                }
            }

            val addTask: () -> Unit = {
                if (newItem.isNotBlank()) {
                    val t = newItem.trim()
                    val x = if (addWeekly) Weekly.make(t, weekReward.toIntOrNull() ?: Config.WEEKLY_BASE_MIN, due = newDue)
                    else Item(t, false, group = if (card.groups.any { g -> g.name == addGroup }) addGroup else "")
                    commit(card.items + x)
                    if (!addWeekly) {
                        scope.launch { PlannerEngine.syncManualAddedToToday(ctx, todayIso, card.title, t, card.minutes) }
                    }
                    newItem = ""; newDue = 0L
                }
            }
            Row(
                Modifier.bringIntoViewRequester(addRequester),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    newItem, { newItem = it },
                    Modifier.weight(1f).onFocusEvent { f ->
                        if (f.isFocused) scope.launch { delay(300); addRequester.bringIntoView() }
                    },
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                    label = { Text(tr(if (addWeekly) "Add a planned task" else "Add a task")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTask() })
                )
                Button(enabled = newItem.isNotBlank(), onClick = addTask) { Text(tr("Add")) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = addWeekly, onClick = { addWeekly = !addWeekly }, label = { Text(tr("Planned")) })
                if (addWeekly) {
                    AssistChip(
                        onClick = { dueDlg = -1 },
                        label = {
                            Text(
                                if (newDue > 0L) java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(newDue - 1L))
                                else tr("End of this week")
                            )
                        }
                    )
                    OutlinedTextField(
                        weekReward, { s2 -> weekReward = s2.filter(Char::isDigit).take(3) },
                        Modifier.width(150.dp), label = { Text(tr("Reward (min)")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                } else {
                    Box {
                        AssistChip(
                            onClick = { groupMenu = true },
                            label = { Text(tr("Group") + ": " + (if (card.groups.any { it.name == addGroup }) addGroup else tr("none"))) }
                        )
                        DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                            DropdownMenuItem(text = { Text(tr("No group")) }, onClick = { groupMenu = false; addGroup = "" })
                            card.groups.forEach { g ->
                                DropdownMenuItem(text = { Text("●  " + g.name, color = Color(g.color)) }, onClick = { groupMenu = false; addGroup = g.name })
                            }
                            DropdownMenuItem(text = { Text(tr("New group…")) }, onClick = { groupMenu = false; groupDlg = GroupDlg(null, -2) })
                        }
                    }
                }
            }
            Text(
                if (total > 0) trf(
                    "Reward: %d min for this subject, split over %d tasks = %s min each. Finish every subject today: +%d min (the episode).",
                    card.reward, total, minText(card.reward * 60 / total), Config.DAY_BONUS
                ) else trf(
                    "Reward: %d min for this subject, split over its tasks. Finish every subject today: +%d min (the episode).",
                    card.reward, Config.DAY_BONUS
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(56.dp))
        }
    }
    dueDlg?.let { di ->
        DueDialog(
            initial = if (di >= 0) card.items[di].deadline else newDue,
            onDismiss = { dueDlg = null },
            onPick = { d -> if (di >= 0) commit(card.items.toMutableList().also { it[di] = it[di].copy(deadline = d) }) else newDue = d; dueDlg = null },
            onEndOfWeek = {
                val e = Weekly.endOfWeek(System.currentTimeMillis())
                if (di >= 0) commit(card.items.toMutableList().also { it[di] = it[di].copy(deadline = e) }) else newDue = 0L
                dueDlg = null
            }
        )
    }
    if (examDlg) DueDialog(
        initial = card.examDate,
        onDismiss = { examDlg = false },
        onPick = { d -> card = card.copy(examDate = d); store.updateCard(card); examDlg = false },
        onEndOfWeek = { card = card.copy(examDate = 0L); store.updateCard(card); examDlg = false },
        endLabel = tr("No exam")
    )
    if (classDlg) {
        var bits by remember { mutableIntStateOf(card.classDays) }
        val names = remember { java.text.DateFormatSymbols.getInstance().shortWeekdays }   // 1 = Sunday
        AlertDialog(
            onDismissRequest = { classDlg = false },
            title = { Text(tr("Class days")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("New work for this subject arrives on these days. Have the plate empty before them, or the piggy bank pays a funny fine."), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (d in 0..6) FilterChip(
                            selected = bits and (1 shl d) != 0,
                            onClick = { bits = bits xor (1 shl d) },
                            label = { Text(names[(d + 1) % 7 + 1]) }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { card = card.copy(classDays = bits); store.updateCard(card); classDlg = false }) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { classDlg = false }) { Text(tr("Cancel")) } }
        )
    }
    if (daysDlg) AlertDialog(
        onDismissRequest = { daysDlg = false },
        title = { Text(tr("Make open tasks last")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Every open day task (not the shaded, finished ones) gets this many days. Past that, it counts as late."), style = MaterialTheme.typography.bodyMedium)
                listOf(1, 2, 3, 5, 7).forEach { n ->
                    TextButton(onClick = {
                        val due = Weekly.endOfDay(System.currentTimeMillis() + (n - 1) * 86_400_000L)
                        commit(card.items.map { if (!it.weekly && !it.done) it.copy(deadline = due) else it })
                        daysDlg = false
                    }) { Text(if (n == 1) tr("Today only") else trf("%d days", n)) }
                }
                TextButton(onClick = {
                    commit(card.items.map { if (!it.weekly && !it.done) it.copy(deadline = 0L) else it }); daysDlg = false
                }) { Text(tr("No limit")) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { daysDlg = false }) { Text(tr("Cancel")) } }
    )
    groupDlg?.let { dlg ->
        val e = dlg.edit
        GroupDialog(
            initial = e,
            defaultColor = CardSwatches[card.groups.size % CardSwatches.size].toArgb(),
            onDismiss = { groupDlg = null },
            onSave = { name, color ->
                if (e == null) {
                    if (card.groups.none { it.name == name }) saveGroups(card.groups + TaskGroup(name, color))
                    if (dlg.moveIndex >= 0 && dlg.moveIndex < card.items.size) moveTo(dlg.moveIndex, name)
                    else if (dlg.moveIndex == -2) addGroup = name
                } else {
                    val newName = if (name != e.name && card.groups.any { it.name == name }) e.name else name
                    saveGroups(card.groups.map { g -> if (g.name == e.name) g.copy(name = newName, color = color) else g })
                    if (newName != e.name) commit(card.items.map { x -> if (x.group == e.name) x.copy(group = newName) else x })
                    if (addGroup == e.name) addGroup = newName
                }
                groupDlg = null
            },
            onDelete = if (e == null) null else ({
                commit(card.items.map { x -> if (x.group == e.name) x.copy(group = "") else x })
                saveGroups(card.groups.filter { g -> g.name != e.name })
                if (addGroup == e.name) addGroup = ""
                groupDlg = null
            })
        )
    }

    if (recordFor >= 0) VoiceRecordDialog(tr("Voice note"), { recordFor = -1 }) { f, ms ->
        val i = recordFor
        if (i in card.items.indices) {
            Voices.delete(ctx, card.items[i].voice)
            commit(card.items.toMutableList().also { l -> l[i] = l[i].copy(voice = f, voiceMs = ms) })
        } else Voices.delete(ctx, f)
    }

    editPlannedRewardFor?.let { t ->
        var draft by remember(t.id) { mutableStateOf(t.reward.toString()) }
        AlertDialog(
            onDismissRequest = { editPlannedRewardFor = null },
            title = { Text(tr("Edit treat reward")) },
            text = {
                OutlinedTextField(
                    draft,
                    { draft = it.filter(Char::isDigit).take(3) },
                    label = { Text(tr("Reward (min)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = draft.toIntOrNull() ?: t.reward
                    scope.launch { PlannerEngine.updateTaskReward(ctx, t.id, v) }
                    editPlannedRewardFor = null
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { editPlannedRewardFor = null }) { Text(tr("Cancel")) } }
        )
    }

    celebration?.let { cel ->
        val hasNext = done < total
        RewardCelebrationDialog(
            celebration = cel,
            store = store,
            onNextTask = if (hasNext) {
                {
                    if (!running) {
                        SoundCueManager.play(ctx, SoundCue.SPARK_START)
                        store.startActive(card.id, System.currentTimeMillis() + card.minutes * 60_000L)
                        refresh()
                    }
                }
            } else null,
            onDismiss = { celebration = null }
        )
    }
}

/** "Mon, Tue" from the class-day bitmask (bit 0 = Monday). */
internal fun dayNames(bits: Int): String {
    val n = java.text.DateFormatSymbols.getInstance().shortWeekdays
    return (0..6).filter { bits and (1 shl it) != 0 }.joinToString(", ") { n[(it + 1) % 7 + 1] }
}

private data class GroupDlg(val edit: TaskGroup?, val moveIndex: Int)

/** Round, filled check circle instead of the stock square checkbox. */
@Composable
fun RoundCheck(checked: Boolean, color: Color, onToggle: (Boolean) -> Unit) {
    Box(
        Modifier.padding(8.dp).size(28.dp).clip(CircleShape)
            .background(if (checked) color else Color.Transparent)
            .border(2.dp, if (checked) color else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable { onToggle(!checked) },
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
