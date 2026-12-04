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
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.RawRes
import com.barq.focus.R
import com.barq.focus.data.Store
import java.util.concurrent.ConcurrentHashMap

enum class SoundCue(
    val key: String,
    @RawRes val resId: Int,
    val label: String,
    val desc: String,
) {
    SPARK_START("spark_start", R.raw.cue_spark_start, "Focus spark start", "Soft rising chime when you press Start or 5-min spark"),
    TASK_COMPLETE("task_complete", R.raw.cue_task_complete, "Task completed", "Warm positive tone when you check off a task"),
    SUBJECT_CLEARED("subject_cleared", R.raw.cue_subject_cleared, "Subject cleared", "Uplifting celebration arpeggio when all tasks for a subject are done"),
    HABIT_ANCHOR("habit_anchor", R.raw.cue_habit_anchor, "Habit / routine anchor", "Gentle crystal bell when a daily habit reminder triggers"),
    OVERTIME_NUDGE("overtime_nudge", R.raw.cue_overtime_nudge, "Timer overtime nudge", "Calm low-arousal pulse when a focus session runs past its timer"),
    GATE_WARNING("gate_warning", R.raw.cue_gate_warning, "Gate warning", "Subtle double-tap chime before a distracting-app session expires"),
}

/**
 * Plays brief (<600ms) semantic sound cues with low latency via [SoundPool] for bundled raw WAVs,
 * or [MediaPlayer] for user-picked custom audio URIs stored in [Store].
 */
object SoundCueManager {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pool: SoundPool? = null
    private val sampleIds = ConcurrentHashMap<SoundCue, Int>()
    private val loadedSamples = ConcurrentHashMap<Int, Boolean>()
    private val pendingPlay = ConcurrentHashMap<Int, Boolean>()
    private var customPlayer: MediaPlayer? = null
    private val lastPlayedAt = ConcurrentHashMap<String, Long>()

    @Synchronized
    private fun ensurePool(appCtx: Context): SoundPool {
        pool?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(attrs)
            .build()
        sp.setOnLoadCompleteListener { soundPool, sampleId, status ->
            if (status == 0) {
                loadedSamples[sampleId] = true
                if (pendingPlay.remove(sampleId) == true) {
                    try {
                        soundPool.play(sampleId, 0.85f, 0.85f, 1, 0, 1f)
                    } catch (_: Exception) {}
                }
            } else {
                pendingPlay.remove(sampleId)
            }
        }
        pool = sp
        SoundCue.entries.forEach { cue ->
            if (!sampleIds.containsKey(cue)) {
                try {
                    val id = sp.load(appCtx, cue.resId, 1)
                    if (id > 0) sampleIds[cue] = id
                } catch (_: Exception) {}
            }
        }
        return sp
    }

    fun preload(ctx: Context) {
        try {
            ensurePool(ctx.applicationContext)
        } catch (_: Exception) {}
    }

    fun play(ctx: Context, cue: SoundCue, forcePreview: Boolean = false) {
        val appCtx = ctx.applicationContext
        val store = Store(appCtx)
        if (!forcePreview) {
            if (!store.soundCuesOn || !store.cueEnabled(cue.key)) return
            val now = System.currentTimeMillis()
            val prev = lastPlayedAt[cue.key] ?: 0L
            if (now - prev < 350L) return
            lastPlayedAt[cue.key] = now
        }

        val customUri = store.cueUri(cue.key)
        if (customUri.isNotBlank()) {
            if (playCustomUri(appCtx, customUri)) return
        }
        playBundled(appCtx, cue)
    }

    private fun playBundled(appCtx: Context, cue: SoundCue) {
        try {
            val sp = ensurePool(appCtx)
            val id = sampleIds[cue] ?: sp.load(appCtx, cue.resId, 1).also {
                if (it > 0) sampleIds[cue] = it
            }
            if (id <= 0) return
            if (loadedSamples[id] == true) {
                sp.play(id, 0.85f, 0.85f, 1, 0, 1f)
            } else {
                pendingPlay[id] = true
            }
        } catch (_: Exception) {}
    }

    private fun playCustomUri(appCtx: Context, uriStr: String): Boolean {
        return try {
            mainHandler.post {
                try {
                    customPlayer?.release()
                } catch (_: Exception) {}
                customPlayer = null
                val mp = MediaPlayer()
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                mp.setDataSource(appCtx, Uri.parse(uriStr))
                mp.setOnPreparedListener { it.start() }
                mp.setOnCompletionListener {
                    try { it.release() } catch (_: Exception) {}
                    if (customPlayer === it) customPlayer = null
                }
                mp.setOnErrorListener { player, _, _ ->
                    try { player.release() } catch (_: Exception) {}
                    if (customPlayer === player) customPlayer = null
                    true
                }
                customPlayer = mp
                mp.prepareAsync()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun release() {
        try {
            pool?.release()
        } catch (_: Exception) {}
        pool = null
        sampleIds.clear()
        loadedSamples.clear()
        pendingPlay.clear()
        mainHandler.post {
            try { customPlayer?.release() } catch (_: Exception) {}
            customPlayer = null
        }
    }
}
