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

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.barq.focus.MainActivity
import com.barq.focus.data.BlockKind
import com.barq.focus.data.NowLogic
import com.barq.focus.data.Store
import com.barq.focus.data.TimetableBrain
import com.barq.focus.data.tr
import com.barq.focus.data.trf

/**
 * Says "the colour changed" when the timetable moves from one block to the next, and nothing at all when it does not.
 * One quiet notification, replaced (never stacked), no sound beyond the channel's soft default: the point is that you
 * can find your place again after a sudden event, not that you get nagged.
 */
object GateNotifier {
    const val ID = 12
    private const val CH = "focus_gate"
    private const val KEY_LAST_BLOCK = "gate_last_block"      // id of the block the gate last announced (0 = free time)
    private const val KEY_LAST_DAY = "gate_last_day"

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, tr("Timetable"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    /**
     * Call when something may have changed (unlock, timer tick, launcher resume). Announces a new block once.
     * Returns the notification that was posted, or null when nothing changed.
     */
    fun sync(ctx: Context, store: Store, quiet: Boolean = false): String? {
        channel(ctx)
        val blocks = store.blocks()
        if (blocks.isEmpty()) return null
        val nowMin = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        val iso = com.barq.focus.data.PlannerLogic.todayIso(startHour = store.dayStartHour)
        val dow = com.barq.focus.data.PlannerLogic.dowBit(iso)
        val current = TimetableBrain.currentOf(blocks, nowMin, iso, dow)
        val id = current?.id ?: 0L
        val lastId = store.gateLastBlockId
        val lastDay = store.gateLastDay
        if (id == lastId && iso == lastDay) return null
        store.gateLastBlockId = id
        store.gateLastDay = iso
        if (quiet) return null

        val kind = current?.let { NowLogic.kindOf(it) } ?: BlockKind.UNKNOWN
        val title = current?.name ?: tr("Free time")
        val minsLeft = current?.let { NowLogic.minutesLeft(it, nowMin) } ?: 0
        val next = TimetableBrain.nextOf(blocks, nowMin, iso, dow)
        val body = when {
            current == null -> next?.let { trf("Next: %s at %s", it.first.name, TimetableBrain.clock(it.first.startMin)) }
                ?: tr("Nothing else planned.")
            else -> trf("%s left · %s", TimetableBrain.durationText(minsLeft), tr(NowLogic.kindLabel(kind)))
        }

        val go = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).putExtra("go", "now").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body + (next?.let { "\n" + trf("Next: %s at %s", it.first.name, TimetableBrain.clock(it.first.startMin)) } ?: "")))
            .setContentIntent(go)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setColor(NowLogic.colorInt(kind))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(ID, n)
        } catch (_: SecurityException) {
            return null
        }
        return "$title|$body"
    }

    fun cancel(ctx: Context) {
        try { ctx.getSystemService(NotificationManager::class.java).cancel(ID) } catch (_: Exception) {}
    }
}
