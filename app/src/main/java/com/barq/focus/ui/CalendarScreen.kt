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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import com.barq.focus.data.CardType
import com.barq.focus.data.DailyLogEntity
import com.barq.focus.data.FocusCard
import com.barq.focus.data.FocusPlannerDatabase
import com.barq.focus.data.PlannerEngine
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.RecurringRuleEntity
import com.barq.focus.data.RuleKind
import com.barq.focus.data.ScheduledTaskEntity
import com.barq.focus.data.Store
import com.barq.focus.data.TaskStatus
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import com.barq.focus.service.Alerts
import com.barq.focus.service.FocusWidgets
import com.barq.focus.service.Notifier
import com.barq.focus.service.SoundCue
import com.barq.focus.service.SoundCueManager
import com.barq.focus.service.TimerAlarm
import com.barq.focus.ui.theme.AppTheme
import com.barq.focus.ui.theme.neonBoxModifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale

/**
 * Hybrid Calendar & Daily Path Timeline screen:
 * - Date horizon strip with Free/Low-commitment day flags
 * - Collapsible compact horizontal One-Task Plate carousel
 * - Interactive Visual vertical timeline (fixed blocks, commute buffers, habit anchors, open focus gaps -> slot picker, timed tasks)
 * - Live glowing "Now" marker with auto-scroll on Today
 * - One-Tap Reschedule ("Tomorrow" or "Next Free Slot") and quick Treat reward celebration
 * - Weekly Recurring Templates builder (MON..SUN)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    store: Store,
    onBack: () -> Unit,
    onOpenSubject: (FocusCard) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { FocusPlannerDatabase.get(ctx) }
    val todayIso = remember { PlannerLogic.todayIso(startHour = store.dayStartHour) }
    var selectedDate by remember { mutableStateOf(todayIso) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Daily Path, 1 = Backlog Pool, 2 = Templates

    LaunchedEffect(Unit) {
        PlannerEngine.runRollover(ctx, todayIso)
    }

    val dateTasks by db.scheduledTasks().observeForDate(selectedDate).collectAsState(initial = emptyList())
    val backlogTasks by db.scheduledTasks().observeBacklog().collectAsState(initial = emptyList())
    val allRules by db.recurringRules().observeAll().collectAsState(initial = emptyList())
    val projectedTasks = remember(selectedDate, dateTasks, allRules) {
        PlannerLogic.projectTasksForDate(selectedDate, dateTasks, allRules)
    }
    val logsList by db.dailyLogs().observeFrom(todayIso).collectAsState(initial = emptyList())
    val logsMap = remember(logsList) { logsList.associateBy { it.date } }

    val blocks = remember(selectedDate) { store.blocks() }
    val existingSubjects = remember(dateTasks, allRules) {
        (store.cards().filter { it.type == CardType.STUDY }.map { it.title } +
            allRules.map { it.subject } +
            dateTasks.map { it.subject })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }
    val horizonDates = remember(todayIso) { (0..13).map { PlannerLogic.addDays(todayIso, it) } }

    var showAddTask by remember { mutableStateOf(false) }
    var prefillTime by remember { mutableStateOf("") }
    var showAddRule by remember { mutableStateOf(false) }
    var editRewardFor by remember { mutableStateOf<ScheduledTaskEntity?>(null) }
    var showQueueForSubject by remember { mutableStateOf<String?>(null) }
    var slotPickerTarget by remember { mutableStateOf<PlannerLogic.TimelineSlot?>(null) }
    var celebration by remember { mutableStateOf<RewardCelebration?>(null) }

    val neonPrimary = MaterialTheme.colorScheme.primary
    val neonAccent = MaterialTheme.colorScheme.tertiary
    val isNeon = AppTheme.isNeonOled

    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

    fun startTimerNow(subject: String, minutes: Int, reward: Int) {
        val card = PlannerEngine.ensureCardForSubject(ctx, subject, minutes, reward) ?: return
        SoundCueManager.play(ctx, SoundCue.SPARK_START)
        store.startActive(card.id, System.currentTimeMillis() + minutes.coerceIn(5, 600) * 60_000L)
        store.challengeAccepted()
        Alerts.stop()
        TimerAlarm.reschedule(ctx, store)
        Notifier.syncTimer(ctx, store)
        FocusWidgets.refresh(ctx, true)
        onOpenSubject(card)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Calendar & Daily Path")) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back")) }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            val fed = PlannerEngine.runRollover(ctx, todayIso)
                            toast(if (fed > 0) trf("Synced day (%d from backlog)", fed) else tr("Schedule synced"))
                        }
                    }) {
                        Icon(Icons.Rounded.AutoAwesome, tr("Sync"))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (tab == 2) showAddRule = true else {
                        prefillTime = ""
                        showAddTask = true
                    }
                },
                containerColor = neonPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, tr("Add"))
            }
        },
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime)
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
        ) {
            // Horizon 14-day strip
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                horizonDates.forEach { dIso ->
                    val parsed = PlannerLogic.parseDate(dIso)
                    val selected = dIso == selectedDate
                    val isToday = dIso == todayIso
                    val log = logsMap[dIso]
                    val isFree = log?.isFreeDay == true
                    val dayName = parsed?.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: ""
                    val dayNum = parsed?.dayOfMonth?.toString() ?: ""

                    Column(
                        Modifier
                            .width(56.dp)
                            .then(
                                neonBoxModifier(
                                    color = if (isFree) neonAccent else neonPrimary,
                                    cornerDp = 16.dp,
                                    glow = selected || (isNeon && isFree),
                                    pulsing = selected
                                )
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                when {
                                    selected -> neonPrimary.copy(alpha = 0.22f)
                                    isFree -> neonAccent.copy(alpha = 0.14f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            )
                            .clickable { selectedDate = dIso }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            if (isToday) tr("Today") else dayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) neonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Text(
                            dayNum,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isFree -> neonAccent
                                        selected -> neonPrimary
                                        else -> Color.Transparent
                                    }
                                )
                        )
                    }
                }
            }

            // Selected Day Controls & Daily Log strip
            val selectedLog = logsMap[selectedDate]
            val selectedFree = selectedLog?.isFreeDay == true
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFree,
                    onClick = {
                        scope.launch {
                            val nowFree = PlannerEngine.toggleFreeDay(ctx, selectedDate)
                            toast(if (nowFree) tr("Marked as free / low-commitment day") else tr("Free day marker removed"))
                        }
                    },
                    leadingIcon = { Icon(Icons.Rounded.Spa, null, Modifier.size(16.dp)) },
                    label = { Text(if (selectedFree) tr("Free Day ✓") else tr("Mark Free Day")) }
                )
                Spacer(Modifier.weight(1f))
                if (selectedLog != null) {
                    Text(
                        trf("%d done · +%dm", selectedLog.completedCount, selectedLog.treatEarnedMin),
                        style = MaterialTheme.typography.labelMedium,
                        color = neonAccent
                    )
                }
            }

            // Tabs
            TabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(tr("Daily Path")) },
                    icon = { Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp)) }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(trf("Backlog (%d)", backlogTasks.size)) },
                    icon = { Icon(Icons.Rounded.Inventory2, null, Modifier.size(18.dp)) }
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(tr("Templates")) },
                    icon = { Icon(Icons.Rounded.EventRepeat, null, Modifier.size(18.dp)) }
                )
            }

            when (tab) {
                0 -> DailyPathTab(
                    selectedDate = selectedDate,
                    todayIso = todayIso,
                    tasks = projectedTasks,
                    rules = allRules,
                    blocks = blocks,
                    onComplete = { t ->
                        scope.launch {
                            val real = PlannerEngine.materializeTaskIfProjected(ctx, t)
                            PlannerEngine.completeTask(ctx, real.id)
                            val nextOpen = projectedTasks.firstOrNull { !it.isHabitAnchor && it.status != TaskStatus.DONE && it.id != t.id }
                            celebration = RewardCelebration(
                                title = if (nextOpen == null) tr("Plate cleared!") else tr("Task complete!"),
                                rewardMin = real.reward,
                                nextSubject = nextOpen?.subject,
                                nextTaskTitle = nextOpen?.task
                            )
                        }
                    },
                    onReschedule = { t, toFree ->
                        scope.launch {
                            val real = PlannerEngine.materializeTaskIfProjected(ctx, t)
                            val nextDate = PlannerEngine.rescheduleTask(ctx, real.id, toFree)
                            toast(trf("Moved to %s", nextDate))
                        }
                    },
                    onEditReward = { t ->
                        if (t.id > 0L) editRewardFor = t
                        else scope.launch {
                            editRewardFor = PlannerEngine.materializeTaskIfProjected(ctx, t)
                        }
                    },
                    onPlanSlot = { slot ->
                        slotPickerTarget = slot
                    },
                    onStartTaskTimer = { t ->
                        startTimerNow(t.subject, t.minutes, t.reward)
                    },
                    onInspectQueue = { subj -> showQueueForSubject = subj }
                )
                1 -> BacklogPoolTab(
                    backlog = backlogTasks,
                    onMoveOneToPlate = { t ->
                        scope.launch {
                            PlannerEngine.makeActiveOnPlate(ctx, t.id)
                            toast(trf("Moved \"%s\" to Today's active plate", t.task))
                        }
                    },
                    onReschedule = { t, toFree ->
                        scope.launch {
                            val d = PlannerEngine.rescheduleTask(ctx, t.id, toFree)
                            toast(trf("Scheduled for %s", d))
                        }
                    },
                    onEditReward = { editRewardFor = it },
                    onDelete = { t -> scope.launch(Dispatchers.IO) { db.scheduledTasks().delete(t) } }
                )
                2 -> RecurringTemplatesTab(
                    rules = allRules,
                    onToggle = { r ->
                        scope.launch(Dispatchers.IO) { db.recurringRules().setEnabled(r.id, !r.enabled) }
                    },
                    onDelete = { r ->
                        scope.launch(Dispatchers.IO) { db.recurringRules().deleteById(r.id) }
                    },
                    onApplyToday = {
                        scope.launch {
                            PlannerEngine.runRollover(ctx, todayIso)
                            toast(tr("Templates applied to Today"))
                        }
                    }
                )
            }
        }
    }

    // Dialog: Inspect Subject Queue & swap active task
    showQueueForSubject?.let { subj ->
        val subjTasks = projectedTasks.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE && it.subject.equals(subj, true) }
        AlertDialog(
            onDismissRequest = { showQueueForSubject = null },
            title = { Text(trf("%s Queue", subj), style = LocalTextStyle.current.copy(textDirection = TextDirection.Content)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("Only 1 task stays on your main plate. Tap any queued task to make it your active task."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    subjTasks.forEach { t ->
                        val active = t.status == TaskStatus.ACTIVE
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) neonPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = !active) {
                                    scope.launch {
                                        val real = PlannerEngine.materializeTaskIfProjected(ctx, t)
                                        PlannerEngine.makeActiveOnPlate(ctx, real.id)
                                        showQueueForSubject = null
                                    }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t.task, style = LocalTextStyle.current.copy(textDirection = TextDirection.Content), fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                                Text(
                                    (if (active) tr("ACTIVE ON PLATE") else tr("Queued")) + " · ${t.minutes}m · +${t.reward}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) neonPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (active) Icon(Icons.Rounded.Bolt, null, tint = neonPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQueueForSubject = null }) { Text(tr("Close")) } }
        )
    }

    // Dialog: Edit Treat Reward inline
    editRewardFor?.let { taskItem ->
        var rText by remember(taskItem.id) { mutableStateOf(taskItem.reward.toString()) }
        AlertDialog(
            onDismissRequest = { editRewardFor = null },
            title = { Text(tr("Edit treat reward")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(taskItem.task, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        rText,
                        { rText = it.filter(Char::isDigit).take(3) },
                        label = { Text(tr("Reward (treat minutes)")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = rText.toIntOrNull() ?: taskItem.reward
                    scope.launch {
                        PlannerEngine.updateTaskReward(ctx, taskItem.id, v)
                        editRewardFor = null
                    }
                }) { Text(tr("Save")) }
            },
            dismissButton = { TextButton(onClick = { editRewardFor = null }) { Text(tr("Cancel")) } }
        )
    }

    // Dialog: Schedule Task / Habit Anchor for selectedDate
    if (showAddTask) {
        var subject by remember { mutableStateOf(existingSubjects.firstOrNull() ?: "") }
        var task by remember { mutableStateOf("") }
        var minutes by remember { mutableStateOf("60") }
        var reward by remember { mutableStateOf("10") }
        var timeHm by remember { mutableStateOf(prefillTime) }
        var buffer by remember { mutableStateOf("0") }
        var isHabit by remember { mutableStateOf(false) }
        var ttsPrompt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddTask = false },
            title = { Text(trf("Schedule for %s", selectedDate)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (existingSubjects.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            existingSubjects.forEach { sName ->
                                FilterChip(selected = subject.equals(sName, true), onClick = { subject = sName }, label = { Text(sName) })
                            }
                        }
                    }
                    OutlinedTextField(subject, { subject = it }, label = { Text(tr("Subject")) }, singleLine = true, textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content))
                    OutlinedTextField(task, { task = it }, label = { Text(tr(if (isHabit) "Habit / medication" else "Task")) }, singleLine = true, textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            minutes, { minutes = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Minutes")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            reward, { reward = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Reward (min)")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(timeHm, { timeHm = it.take(5) }, Modifier.weight(1f), label = { Text(tr("Time (HH:mm opt)")) }, singleLine = true)
                        OutlinedTextField(
                            buffer, { buffer = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Buffer min")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Habit anchor (TTS / audio alert)"), Modifier.weight(1f))
                        Switch(checked = isHabit, onCheckedChange = { isHabit = it; if (it && subject.isBlank()) subject = "Habit" })
                    }
                    if (isHabit) {
                        OutlinedTextField(ttsPrompt, { ttsPrompt = it }, label = { Text(tr("Custom TTS spoken prompt")) }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = subject.isNotBlank() && task.isNotBlank(),
                    onClick = {
                        scope.launch {
                            PlannerEngine.addScheduledTask(
                                ctx = ctx,
                                date = selectedDate,
                                subject = subject.trim(),
                                task = task.trim(),
                                minutes = minutes.toIntOrNull() ?: 60,
                                reward = reward.toIntOrNull() ?: 10,
                                timeHm = timeHm.trim().takeIf { PlannerLogic.parseHmMinutes(it) != null } ?: "",
                                bufferMin = buffer.toIntOrNull() ?: 0,
                                isHabitAnchor = isHabit,
                                ttsPrompt = ttsPrompt.trim()
                            )
                            showAddTask = false
                        }
                    }
                ) { Text(tr("Add")) }
            },
            dismissButton = { TextButton(onClick = { showAddTask = false }) { Text(tr("Cancel")) } }
        )
    }

    // Dialog: Add Weekly Recurring Template
    if (showAddRule) {
        var subject by remember { mutableStateOf(existingSubjects.firstOrNull() ?: "") }
        var task by remember { mutableStateOf("") }
        var daysMask by remember { mutableIntStateOf(0b0011111) } // Mon..Fri default
        var timeHm by remember { mutableStateOf("") }
        var buffer by remember { mutableStateOf("0") }
        var minutes by remember { mutableStateOf("60") }
        var reward by remember { mutableStateOf("10") }
        var kind by remember { mutableStateOf(RuleKind.STUDY) }
        var ttsPrompt by remember { mutableStateOf("") }
        val dayLabels = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text(tr("New weekly template")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(RuleKind.STUDY to "Study", RuleKind.FIXED to "Fixed / Class", RuleKind.HABIT to "Habit Anchor").forEach { (k, lbl) ->
                            FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(tr(lbl)) })
                        }
                    }
                    OutlinedTextField(subject, { subject = it }, label = { Text(tr("Subject / Label")) }, singleLine = true, textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content))
                    OutlinedTextField(task, { task = it }, label = { Text(tr("Task or session name")) }, singleLine = true, textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        dayLabels.forEachIndexed { idx, d ->
                            FilterChip(
                                selected = daysMask and (1 shl idx) != 0,
                                onClick = { daysMask = daysMask xor (1 shl idx) },
                                label = { Text(tr(d)) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(timeHm, { timeHm = it.take(5) }, Modifier.weight(1f), label = { Text(tr("Time (HH:mm)")) }, singleLine = true)
                        OutlinedTextField(
                            buffer, { buffer = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Commute min")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            minutes, { minutes = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Minutes")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        OutlinedTextField(
                            reward, { reward = it.filter(Char::isDigit).take(3) },
                            Modifier.weight(1f), label = { Text(tr("Reward (min)")) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    if (kind == RuleKind.HABIT) {
                        OutlinedTextField(ttsPrompt, { ttsPrompt = it }, label = { Text(tr("Custom TTS spoken prompt")) }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = subject.isNotBlank() && task.isNotBlank(),
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            db.recurringRules().upsert(
                                RecurringRuleEntity(
                                    subject = subject.trim(),
                                    daysCsv = PlannerLogic.maskToCsv(daysMask),
                                    daysMask = daysMask,
                                    task = task.trim(),
                                    minutes = minutes.toIntOrNull() ?: 60,
                                    reward = reward.toIntOrNull() ?: 10,
                                    timeHm = timeHm.trim().takeIf { PlannerLogic.parseHmMinutes(it) != null } ?: "",
                                    bufferMin = buffer.toIntOrNull() ?: 0,
                                    kind = kind,
                                    ttsPrompt = ttsPrompt.trim(),
                                    enabled = true
                                )
                            )
                            PlannerEngine.runRollover(ctx, todayIso)
                        }
                        showAddRule = false
                    }
                ) { Text(tr("Save template")) }
            },
            dismissButton = { TextButton(onClick = { showAddRule = false }) { Text(tr("Cancel")) } }
        )
    }

    // ModalBottomSheet: Interactive Task-to-Slot Picker for "Open focus window"
    slotPickerTarget?.let { slot ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val slotStartHm = PlannerLogic.formatHm(slot.startMin)
        val slotLenMin = (slot.endMin - slot.startMin).coerceAtLeast(25)
        val currentNowMin = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
        val isWindowActive = selectedDate == todayIso && currentNowMin in slot.startMin until slot.endMin

        val plateCandidates = remember(projectedTasks, slotStartHm) {
            projectedTasks.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE && it.timeHm != slotStartHm }
        }
        val backlogCandidates = remember(backlogTasks) {
            backlogTasks.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE }
        }

        var customSubject by remember(slot) { mutableStateOf(existingSubjects.firstOrNull() ?: "") }
        var customTask by remember(slot) { mutableStateOf("") }
        var customMinutes by remember(slot) { mutableStateOf(minOf(60, slotLenMin).coerceAtLeast(15).toString()) }
        var customReward by remember(slot) { mutableStateOf("10") }

        ModalBottomSheet(
            onDismissRequest = { slotPickerTarget = null },
            sheetState = sheetState
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Assign Task to Window"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${slotStartHm} – ${PlannerLogic.formatHm(slot.endMin)} · " + trf("%dm available", slotLenMin),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF4ADE80),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (isWindowActive) {
                        val quickTarget = plateCandidates.firstOrNull { it.status == TaskStatus.ACTIVE }
                            ?: plateCandidates.firstOrNull()
                            ?: backlogCandidates.firstOrNull()
                        if (quickTarget != null) {
                            Button(onClick = {
                                scope.launch {
                                    val assigned = PlannerEngine.assignTaskToWindow(ctx, selectedDate, quickTarget, slotStartHm)
                                    slotPickerTarget = null
                                    val t = assigned ?: quickTarget
                                    startTimerNow(t.subject, t.minutes, t.reward)
                                }
                            }) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("Start Timer Now"), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                if (plateCandidates.isNotEmpty() || backlogCandidates.isNotEmpty()) {
                    Text(
                        tr("Available tasks (tap to assign into this window)"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    plateCandidates.forEach { t ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        PlannerEngine.assignTaskToWindow(ctx, selectedDate, t, slotStartHm)
                                        toast(trf("Scheduled at %s", slotStartHm))
                                        slotPickerTarget = null
                                    }
                                },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(t.subject, style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content), color = neonPrimary, fontWeight = FontWeight.Bold)
                                    Text(t.task, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${t.minutes}m · +${t.reward}m", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (isWindowActive) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            val assigned = PlannerEngine.assignTaskToWindow(ctx, selectedDate, t, slotStartHm)
                                            slotPickerTarget = null
                                            val target = assigned ?: t
                                            startTimerNow(target.subject, target.minutes, target.reward)
                                        }
                                    }) {
                                        Icon(Icons.Rounded.PlayArrow, tr("Start Timer Now"), tint = Color(0xFF4ADE80))
                                    }
                                }
                            }
                        }
                    }
                    backlogCandidates.forEach { t ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    scope.launch {
                                        PlannerEngine.assignTaskToWindow(ctx, selectedDate, t, slotStartHm)
                                        toast(trf("Scheduled at %s", slotStartHm))
                                        slotPickerTarget = null
                                    }
                                },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${t.subject} · ${tr("Backlog")}", style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content), color = neonAccent, fontWeight = FontWeight.Bold)
                                    Text(t.task, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${t.minutes}m · +${t.reward}m", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (isWindowActive) {
                                    IconButton(onClick = {
                                        scope.launch {
                                            val assigned = PlannerEngine.assignTaskToWindow(ctx, selectedDate, t, slotStartHm)
                                            slotPickerTarget = null
                                            val target = assigned ?: t
                                            startTimerNow(target.subject, target.minutes, target.reward)
                                        }
                                    }) {
                                        Icon(Icons.Rounded.PlayArrow, tr("Start Timer Now"), tint = Color(0xFF4ADE80))
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(tr("+ Add custom task for this slot"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (existingSubjects.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        existingSubjects.forEach { sName ->
                            FilterChip(selected = customSubject.equals(sName, true), onClick = { customSubject = sName }, label = { Text(sName) })
                        }
                    }
                }
                OutlinedTextField(
                    customSubject, { customSubject = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(tr("Subject")) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
                )
                OutlinedTextField(
                    customTask, { customTask = it },
                    Modifier.fillMaxWidth(),
                    label = { Text(tr("Task")) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        customMinutes, { customMinutes = it.filter(Char::isDigit).take(3) },
                        Modifier.weight(1f), label = { Text(tr("Minutes")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        customReward, { customReward = it.filter(Char::isDigit).take(3) },
                        Modifier.weight(1f), label = { Text(tr("Reward (min)")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = customSubject.isNotBlank() && customTask.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val mins = (customMinutes.toIntOrNull() ?: 60).coerceIn(5, 600)
                            val rew = (customReward.toIntOrNull() ?: 10).coerceIn(0, 600)
                            scope.launch {
                                PlannerEngine.addScheduledTask(
                                    ctx = ctx,
                                    date = selectedDate,
                                    subject = customSubject.trim(),
                                    task = customTask.trim(),
                                    minutes = mins,
                                    reward = rew,
                                    timeHm = slotStartHm,
                                )
                                toast(trf("Scheduled at %s", slotStartHm))
                                slotPickerTarget = null
                            }
                        }
                    ) { Text(tr("Assign to slot"), maxLines = 1, softWrap = false) }
                    if (isWindowActive) {
                        OutlinedButton(
                            enabled = customSubject.isNotBlank() && customTask.isNotBlank(),
                            onClick = {
                                val mins = (customMinutes.toIntOrNull() ?: 60).coerceIn(5, 600)
                                val rew = (customReward.toIntOrNull() ?: 10).coerceIn(0, 600)
                                val subj = customSubject.trim()
                                scope.launch {
                                    PlannerEngine.addScheduledTask(
                                        ctx = ctx,
                                        date = selectedDate,
                                        subject = subj,
                                        task = customTask.trim(),
                                        minutes = mins,
                                        reward = rew,
                                        timeHm = slotStartHm,
                                    )
                                    slotPickerTarget = null
                                    startTimerNow(subj, mins, rew)
                                }
                            }
                        ) { Text(tr("Start Timer Now"), maxLines = 1, softWrap = false) }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Celebratory Reward Pop-up on task completion
    celebration?.let { cel ->
        val nextOpen = projectedTasks.firstOrNull { !it.isHabitAnchor && it.status != TaskStatus.DONE }
        RewardCelebrationDialog(
            celebration = cel,
            store = store,
            onNextTask = if (nextOpen != null) {
                { startTimerNow(nextOpen.subject, nextOpen.minutes, nextOpen.reward) }
            } else null,
            onDismiss = { celebration = null }
        )
    }
}

@Composable
private fun DailyPathTab(
    selectedDate: String,
    todayIso: String,
    tasks: List<ScheduledTaskEntity>,
    rules: List<RecurringRuleEntity>,
    blocks: List<com.barq.focus.data.Block>,
    onComplete: (ScheduledTaskEntity) -> Unit,
    onReschedule: (ScheduledTaskEntity, Boolean) -> Unit,
    onEditReward: (ScheduledTaskEntity) -> Unit,
    onPlanSlot: (PlannerLogic.TimelineSlot) -> Unit,
    onStartTaskTimer: (ScheduledTaskEntity) -> Unit,
    onInspectQueue: (String) -> Unit,
) {
    val nowMin = if (selectedDate == todayIso) {
        Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    } else null
    val timeline = remember(selectedDate, tasks, rules, blocks, nowMin) {
        PlannerLogic.buildDailyPath(selectedDate, tasks, rules, blocks, nowMin = nowMin)
    }
    val nowInsertIdx = remember(timeline, nowMin) {
        if (nowMin == null) -1
        else timeline.indexOfFirst { it.startMin >= nowMin }.let { if (it == -1) timeline.size else it }
    }

    // One-Task Plate per subject: show ONLY 1 active task per subject in a compact horizontal carousel; secondary items sit in queue.
    val openTasks = tasks.filter { !it.isHabitAnchor && it.status != TaskStatus.DONE }
    val groupedBySubject = openTasks.groupBy { it.subject }
    var plateExpanded by remember(selectedDate) { mutableStateOf(true) }
    val listState = rememberLazyListState()

    // Auto-scroll Daily Path Timeline to "Now" when viewing Today
    LaunchedEffect(selectedDate, nowInsertIdx) {
        if (selectedDate == todayIso && nowInsertIdx >= 0) {
            val targetIdx = (2 + nowInsertIdx - 1).coerceAtLeast(0)
            listState.animateScrollToItem(targetIdx)
        }
    }

    val neonPrimary = MaterialTheme.colorScheme.primary
    val neonSecondary = MaterialTheme.colorScheme.secondary
    val neonAccent = MaterialTheme.colorScheme.tertiary

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Collapsible "Today's Plate (N)" Pill Bar + Compact Horizontal Carousel
        item(key = "compact_plate_carousel") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { plateExpanded = !plateExpanded },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, tint = neonPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            if (selectedDate == todayIso) trf("Today's Plate (%d)", groupedBySubject.size)
                            else trf("Focus Plate (%d)", groupedBySubject.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (plateExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (plateExpanded) {
                    if (groupedBySubject.isEmpty()) {
                        Card(
                            Modifier
                                .fillMaxWidth()
                                .then(neonBoxModifier(neonAccent, cornerDp = 16.dp, glow = false)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                tr("No open study tasks for this day. Tap + or an open window below."),
                                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            groupedBySubject.forEach { (subject, list) ->
                                val active = list.firstOrNull { it.status == TaskStatus.ACTIVE } ?: list.first()
                                val queueCount = (list.size - 1).coerceAtLeast(0)
                                item(key = "plate_${subject}_${active.id}") {
                                    Card(
                                        Modifier
                                            .width(248.dp)
                                            .then(neonBoxModifier(neonPrimary, cornerDp = 18.dp, glow = true, pulsing = active.status == TaskStatus.ACTIVE)),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                                    ) {
                                        Column(
                                            Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = neonPrimary.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        subject,
                                                        Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content),
                                                        color = neonPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(Modifier.weight(1f))
                                                if (queueCount > 0) {
                                                    Surface(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable { onInspectQueue(subject) },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer
                                                    ) {
                                                        Text(
                                                            "+$queueCount",
                                                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                active.task,
                                                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Content),
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.height(40.dp)
                                            )
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Surface(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { onEditReward(active) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                                                ) {
                                                    Text(
                                                        "${active.minutes}m · +${active.reward}m",
                                                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                                Spacer(Modifier.weight(1f))
                                                if (selectedDate == todayIso) {
                                                    IconButton(onClick = { onStartTaskTimer(active) }, Modifier.size(30.dp)) {
                                                        Icon(Icons.Rounded.PlayArrow, tr("Start Timer Now"), tint = neonAccent, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                                IconButton(onClick = { onReschedule(active, false) }, Modifier.size(30.dp)) {
                                                    Icon(Icons.Rounded.FastForward, tr("Next"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(onClick = { onComplete(active) }, Modifier.size(30.dp)) {
                                                    Icon(Icons.Default.Check, tr("Done"), tint = neonPrimary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "timeline_header") {
            Text(tr("Daily Path Timeline"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        timeline.forEachIndexed { idx, slot ->
            if (idx == nowInsertIdx && nowMin != null) {
                item(key = "now_marker_$nowMin") {
                    NowTimelineMarker(nowMin = nowMin, color = neonPrimary)
                }
            }
            item(key = "slot_${idx}_${slot.kind}_${slot.startMin}_${slot.title}") {
                val slotColor = when (slot.kind) {
                    PlannerLogic.TimelineSlotKind.FIXED_COMMITMENT -> neonSecondary
                    PlannerLogic.TimelineSlotKind.BLOCK_WINDOW -> if (slot.locked) MaterialTheme.colorScheme.error else Color(0xFF4285F4)
                    PlannerLogic.TimelineSlotKind.HABIT_ANCHOR -> neonAccent
                    PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW -> Color(0xFF4ADE80)
                    PlannerLogic.TimelineSlotKind.BUFFER -> MaterialTheme.colorScheme.onSurfaceVariant
                    PlannerLogic.TimelineSlotKind.STUDY_TASK -> neonPrimary
                }
                val slotIcon = when (slot.kind) {
                    PlannerLogic.TimelineSlotKind.FIXED_COMMITMENT -> Icons.Rounded.EventRepeat
                    PlannerLogic.TimelineSlotKind.BLOCK_WINDOW -> if (slot.locked) Icons.Rounded.LockClock else Icons.Rounded.Schedule
                    PlannerLogic.TimelineSlotKind.HABIT_ANCHOR -> Icons.Rounded.NotificationsActive
                    PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW -> Icons.Rounded.Spa
                    PlannerLogic.TimelineSlotKind.BUFFER -> Icons.Rounded.FastForward
                    PlannerLogic.TimelineSlotKind.STUDY_TASK -> Icons.Rounded.Bolt
                }

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.width(56.dp), horizontalAlignment = Alignment.End) {
                        Text(
                            PlannerLogic.formatHm(slot.startMin),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = slotColor
                        )
                        Text(
                            PlannerLogic.formatHm(slot.endMin),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(slotColor)
                    )

                    val isOpen = slot.kind == PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW
                    Box(
                        Modifier
                            .weight(1f)
                            .then(
                                neonBoxModifier(
                                    color = slotColor,
                                    cornerDp = 14.dp,
                                    glow = slot.isActive || slot.kind == PlannerLogic.TimelineSlotKind.HABIT_ANCHOR,
                                    pulsing = slot.isActive
                                )
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(slotColor.copy(alpha = if (isOpen) 0.08f else 0.14f))
                            .let { m ->
                                if (isOpen) m.clickable { onPlanSlot(slot) }
                                else m
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(slotIcon, null, tint = slotColor, modifier = Modifier.size(18.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    tr(slot.title),
                                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (slot.subtitle.isNotBlank()) {
                                    val subText = when (slot.kind) {
                                        PlannerLogic.TimelineSlotKind.OPEN_FOCUS_WINDOW -> trf("%dm available", slot.endMin - slot.startMin)
                                        PlannerLogic.TimelineSlotKind.BLOCK_WINDOW -> tr(slot.subtitle)
                                        else -> slot.subtitle
                                    }
                                    Text(
                                        subText,
                                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Content),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isOpen) {
                                Text(tr("+ Plan"), style = MaterialTheme.typography.labelMedium, color = slotColor, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }
        if (nowInsertIdx == timeline.size && nowMin != null) {
            item(key = "now_marker_end_$nowMin") {
                NowTimelineMarker(nowMin = nowMin, color = neonPrimary)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun NowTimelineMarker(nowMin: Int, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            PlannerLogic.formatHm(nowMin),
            Modifier.width(56.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Box(
            Modifier
                .size(12.dp)
                .then(neonBoxModifier(color, cornerDp = 6.dp, glow = true, pulsing = true))
                .clip(CircleShape)
                .background(color)
        )
        Box(
            Modifier
                .weight(1f)
                .height(3.dp)
                .then(neonBoxModifier(color, cornerDp = 2.dp, glow = true, pulsing = false))
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = color.copy(alpha = 0.18f)
        ) {
            Text(
                tr("Now"),
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BacklogPoolTab(
    backlog: List<ScheduledTaskEntity>,
    onMoveOneToPlate: (ScheduledTaskEntity) -> Unit,
    onReschedule: (ScheduledTaskEntity, Boolean) -> Unit,
    onEditReward: (ScheduledTaskEntity) -> Unit,
    onDelete: (ScheduledTaskEntity) -> Unit,
) {
    val neonSecondary = MaterialTheme.colorScheme.secondary
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                tr("Unfinished tasks from past days live here safely so Today never feels overwhelming. Feed one task at a time whenever you're ready."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (backlog.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(tr("Backlog Pool is clean and empty."), Modifier.padding(16.dp))
                }
            }
        } else {
            items(backlog, key = { it.id }) { t ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .then(neonBoxModifier(neonSecondary, cornerDp = 18.dp, glow = false)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.subject, style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Content), color = neonSecondary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text(
                                trf("From %s · rolled %dx", t.date, t.rolloverCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(t.task, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(onClick = { onMoveOneToPlate(t) }, label = { Text(tr("Put on Today's plate"), maxLines = 1, softWrap = false) })
                            AssistChip(onClick = { onReschedule(t, false) }, label = { Text(tr("Tomorrow"), maxLines = 1, softWrap = false) })
                            AssistChip(onClick = { onReschedule(t, true) }, label = { Text(tr("Next free"), maxLines = 1, softWrap = false) })
                            AssistChip(onClick = { onEditReward(t) }, label = { Text("+${t.reward}m", maxLines = 1, softWrap = false) })
                            IconButton(onClick = { onDelete(t) }, Modifier.size(36.dp)) {
                                Icon(Icons.Default.Delete, tr("Delete"), Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun RecurringTemplatesTab(
    rules: List<RecurringRuleEntity>,
    onToggle: (RecurringRuleEntity) -> Unit,
    onDelete: (RecurringRuleEntity) -> Unit,
    onApplyToday: () -> Unit,
) {
    val neonPrimary = MaterialTheme.colorScheme.primary
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tr("Weekly rules auto-populate Today at midnight via WorkManager."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onApplyToday) { Text(tr("Populate now")) }
            }
        }
        if (rules.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(tr("No recurring templates yet. Tap + or import a Plan .foc file."), Modifier.padding(16.dp))
                }
            }
        } else {
            items(rules, key = { it.id }) { r ->
                val daysText = if (r.daysMask == 0) tr("Every day") else PlannerLogic.maskToDaysList(r.daysMask).joinToString(" · ")
                Card(
                    Modifier
                        .fillMaxWidth()
                        .then(neonBoxModifier(neonPrimary, cornerDp = 18.dp, glow = r.enabled, pulsing = false)),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val kindLabel = when (r.kind) {
                                RuleKind.FIXED -> tr("Fixed / Class")
                                RuleKind.HABIT -> tr("Habit Anchor")
                                else -> tr("Study")
                            }
                            Text("${r.subject} · $kindLabel", style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Content), color = neonPrimary, fontWeight = FontWeight.Bold)
                            Text(r.task, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content), fontWeight = FontWeight.SemiBold)
                            Text(
                                buildString {
                                    append(daysText)
                                    if (r.timeHm.isNotBlank()) append(" · ${r.timeHm}")
                                    if (r.bufferMin > 0) append(" (${trf("%dm prep", r.bufferMin)})")
                                    append(" · ${r.minutes}m · +${r.reward}m")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = r.enabled, onCheckedChange = { onToggle(r) })
                        IconButton(onClick = { onDelete(r) }) {
                            Icon(Icons.Default.Delete, tr("Delete"))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}
