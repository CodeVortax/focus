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

package com.barq.focus.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.barq.focus.data.FocusPlannerDatabase
import com.barq.focus.data.PlannerLogic
import com.barq.focus.data.Store
import com.barq.focus.data.tr
import com.barq.focus.data.trf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class ActivePreNudge(
    val dateIso: String,
    val key: String,
    val kind: String,
    val title: String,
    val subject: String,
    val eventStartMs: Long,
    val notifId: Int,
)

/**
 * Proactive 10-minute pre-event nudger for scheduled blocks (class / focus), timed focus tasks,
 * and daily habit anchors. Backed by AlarmManager (setExactAndAllowWhileIdle + fallback),
 * WorkManager rollover, and WatchService ticks.
 */
object PreEventNudger {
    const val ACTION_PRE_EVENT = "com.barq.focus.PRE_EVENT_FIRE"
    const val ACTION_PRE_SNOOZE = "com.barq.focus.PRE_EVENT_SNOOZE"
    const val EXTRA_KEY = "pre_key"
    const val EXTRA_DATE = "pre_date"
    const val EXTRA_NOTIF_ID = "pre_notif_id"
    private const val CH_PRE_EVENT = "focus_pre_event"
    private const val PREFS = "focus_pre_nudge"
    private const val SNOOZE_MS = 10 * 60_000L

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun notifIdFor(key: String): Int = 4000 + (key.hashCode() and 0x7FFF)

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CH_PRE_EVENT,
                tr("Pre-event nudges"),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
        )
    }

    private fun alarmPending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            ACTION_PRE_EVENT.hashCode(),
            Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_PRE_EVENT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun snoozePending(ctx: Context, dateIso: String, key: String, notifId: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            ("snooze:$dateIso:$key").hashCode(),
            Intent(ctx, ReminderReceiver::class.java)
                .setAction(ACTION_PRE_SNOOZE)
                .putExtra(EXTRA_DATE, dateIso)
                .putExtra(EXTRA_KEY, key)
                .putExtra(EXTRA_NOTIF_ID, notifId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun rescheduleAsync(ctx: Context) {
        val app = ctx.applicationContext
        ioScope.launch {
            checkAndRescheduleBlocking(app)
        }
    }

    fun onAlarmFired(ctx: Context) {
        val app = ctx.applicationContext
        ioScope.launch {
            checkAndRescheduleBlocking(app)
        }
    }

    fun snooze10m(ctx: Context, dateIso: String, key: String, notifId: Int = notifIdFor(key)) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        prefs(app).edit()
            .putBoolean("fired_${dateIso}_$key", false)
            .putLong("snooze_${dateIso}_$key", now + SNOOZE_MS)
            .apply()
        try { app.getSystemService(NotificationManager::class.java).cancel(notifId) } catch (_: Exception) {}
        if (Shared.activePreNudge?.key == key) {
            Shared.activePreNudge = null
            Shared.preNudgeTick++
        }
        Alerts.stop()
        rescheduleAsync(app)
    }

    fun dismiss(ctx: Context, dateIso: String, key: String, notifId: Int = notifIdFor(key)) {
        val app = ctx.applicationContext
        prefs(app).edit()
            .putBoolean("fired_${dateIso}_$key", true)
            .remove("snooze_${dateIso}_$key")
            .apply()
        try { app.getSystemService(NotificationManager::class.java).cancel(notifId) } catch (_: Exception) {}
        if (Shared.activePreNudge?.key == key) {
            Shared.activePreNudge = null
            Shared.preNudgeTick++
        }
    }

    /** Synchronously evaluates due nudges (safe on background/worker threads) and schedules the next exact alarm. */
    suspend fun checkAndRescheduleBlocking(ctx: Context) {
        try {
            val app = ctx.applicationContext
            val store = Store(app)
            val todayIso = PlannerLogic.todayIso(startHour = store.dayStartHour)
            val now = System.currentTimeMillis()
            val db = FocusPlannerDatabase.get(app)
            val tasksToday = db.scheduledTasks().getForDate(todayIso)
            val rules = db.recurringRules().getEnabled()
            val blocks = store.blocks()
            val candidates = PlannerLogic.computePreEventNudges(todayIso, tasksToday, rules, blocks, leadMinutes = 10)
            val sp = prefs(app)

            var nextAt = Long.MAX_VALUE
            for (c in candidates) {
                val firedKey = "fired_${todayIso}_${c.key}"
                val snoozeKey = "snooze_${todayIso}_${c.key}"
                val snoozeAt = sp.getLong(snoozeKey, 0L)
                val fired = sp.getBoolean(firedKey, false)

                val triggerAt = when {
                    snoozeAt > 0L -> snoozeAt
                    !fired -> c.nudgeAtMs
                    else -> continue
                }

                // Fire if we're within the active window before (or slightly past for snooze) event start
                val windowEnd = if (snoozeAt > 0L) c.eventStartMs + SNOOZE_MS else c.eventStartMs
                if (triggerAt <= now + 5_000L && now < windowEnd) {
                    sp.edit()
                        .putBoolean(firedKey, true)
                        .remove(snoozeKey)
                        .apply()
                    fireNudge(app, store, todayIso, c, now)
                } else if (triggerAt > now + 5_000L && triggerAt < nextAt) {
                    nextAt = triggerAt
                }
            }

            scheduleAlarm(app, nextAt.takeIf { it < Long.MAX_VALUE })
        } catch (_: Exception) {}
    }

    private fun fireNudge(
        ctx: Context,
        store: Store,
        todayIso: String,
        c: PlannerLogic.PreEventNudgeCandidate,
        now: Long,
    ) {
        val nid = notifIdFor(c.key)
        val minsLeft = (((c.eventStartMs - now) + 30_000L) / 60_000L).toInt().coerceAtLeast(1)
        val clockStr = Reminders.clock(c.eventStartMs)
        val titleLine = if (c.kind == "habit") {
            trf("%s in %d min", c.title, minsLeft)
        } else {
            trf("%s starts at %s — ready?", c.title, clockStr)
        }
        val bodyLine = if (c.ttsPrompt.isNotBlank()) c.ttsPrompt else trf("Coming up in %d min (%s)", minsLeft, clockStr)

        try {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val startGo = "nudge_start:${todayIso}|${c.key}|${c.subject}|${c.title}"
            val notif = NotificationCompat.Builder(ctx, CH_PRE_EVENT)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(titleLine)
                .setContentText(bodyLine)
                .setStyle(NotificationCompat.BigTextStyle().bigText(bodyLine))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(TimerAlarm.openApp(ctx, startGo))
                .addAction(0, tr("Start Now"), TimerAlarm.openApp(ctx, startGo))
                .addAction(0, tr("Snooze 10m"), snoozePending(ctx, todayIso, c.key, nid))
                .build()
            nm.notify(nid, notif)
        } catch (_: Exception) {}

        SoundCueManager.play(ctx, SoundCue.HABIT_ANCHOR)
        if (store.speak) {
            val spoken = c.ttsPrompt.ifBlank { trf("%s in %d minutes. Ready?", c.title, minsLeft) }
            Alerts.run(ctx, "silent", 0, spoken, speakFirst = true)
        }

        Shared.activePreNudge = ActivePreNudge(
            dateIso = todayIso,
            key = c.key,
            kind = c.kind,
            title = c.title,
            subject = c.subject,
            eventStartMs = c.eventStartMs,
            notifId = nid,
        )
        Shared.preNudgeTick++
    }

    private fun scheduleAlarm(ctx: Context, triggerAtMs: Long?) {
        try {
            val am = ctx.getSystemService(AlarmManager::class.java)
            val pi = alarmPending(ctx)
            am.cancel(pi)
            if (triggerAtMs == null) return
            val safeAt = maxOf(triggerAtMs, System.currentTimeMillis() + 5_000L)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (canExact) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeAt, pi)
                    return
                } catch (_: SecurityException) {
                } catch (_: Exception) {}
            }
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeAt, pi)
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    fun hasOverlayPermission(ctx: Context): Boolean = Settings.canDrawOverlays(ctx)
}
