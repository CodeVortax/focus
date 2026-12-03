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

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.barq.focus.data.DayClock
import com.barq.focus.data.PlannerEngine
import com.barq.focus.data.Store
import java.util.concurrent.TimeUnit

/**
 * Runs at Focus's day rollover (midnight + DayClock.startHour) via WorkManager:
 * 1. Auto-populates Today from active Weekly Recurring Templates.
 * 2. Moves yesterday's unfinished tasks into the Backlog Pool (zero overload on Today's plate).
 * 3. Feeds max 1 item per subject and schedules Today's habit anchors.
 */
class MidnightRolloverWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val ctx = applicationContext
            Store(ctx).rollover()
            PlannerEngine.runRollover(ctx)
            FocusWidgets.refresh(ctx, true)
            MidnightRolloverScheduler.scheduleNextMidnight(ctx)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object MidnightRolloverScheduler {
    private const val UNIQUE_EXACT = "focus_midnight_rollover_next"
    private const val UNIQUE_PERIODIC = "focus_midnight_rollover_daily"

    fun scheduleAll(ctx: Context) {
        scheduleNextMidnight(ctx)
        ensurePeriodic(ctx)
    }

    fun scheduleNextMidnight(ctx: Context) {
        val now = System.currentTimeMillis()
        val nextDayStart = DayClock.dayStart(-1, now)
        val delayMs = (nextDayStart - now + 2_000L).coerceAtLeast(60_000L)
        val req = OneTimeWorkRequestBuilder<MidnightRolloverWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniqueWork(UNIQUE_EXACT, ExistingWorkPolicy.REPLACE, req)
    }

    fun ensurePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<MidnightRolloverWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
