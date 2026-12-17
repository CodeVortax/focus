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
package com.barq.focus.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import java.io.File

data class Song(
    val id: Long, val title: String, val artist: String, val album: String, val albumId: Long,
    val durationMs: Long, val track: Int, val year: Int, val folder: String, val fileName: String,
    val size: Long, val mime: String,
    /** Sample rate in Hz from the media store, 0 when unknown. */
    val sampleRate: Int = 0,
    /** 1 = mono, 2 = stereo, 0 = unknown. */
    val channels: Int = 0,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val artUri: Uri get() = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)

    /** The file extension, upper-cased ("AMR", "MP3", "M4A"); falls back to the mime type. */
    val format: String
        get() {
            val ext = fileName.substringAfterLast('.', "").uppercase().trim()
            if (ext.isNotEmpty() && ext.length <= 5) return ext
            return mime.substringAfter('/', "").uppercase().ifEmpty { "AUDIO" }
        }

    /** "44.1 kHz · Stereo", "8 kHz · Mono", or "" when the media store did not say. */
    val quality: String
        get() {
            val parts = ArrayList<String>(2)
            if (sampleRate > 0) parts += "%.1f kHz".format(java.util.Locale.US, sampleRate / 1000f)
            when (channels) {
                1 -> parts += "Mono"
                2 -> parts += "Stereo"
                in 3..8 -> parts += "$channels ch"
            }
            return parts.joinToString(" · ")
        }
}

object MusicLibrary {
    fun load(ctx: Context): List<Song> {
        val out = ArrayList<Song>()
        val a = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        // "samplerate" and "channel_count" are real audio columns but not exposed as constants on every API level,
        // so they are named as plain strings and read by index-or-name.
        val colSample = "samplerate"
        val colChannels = "channel_count"
        val proj = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.YEAR, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DATA,
            colSample,
        )
        // AMR, WAV, FLAC, Opus, OGG, M4A, MP3... all of them are "music" here unless the phone says otherwise, so a
        // recording or an .amr voice memo still shows up and still plays instead of silently missing from the list.
        val where = "${MediaStore.Audio.Media.DURATION} >= 5000 AND " +
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%')"
        try {
            ctx.contentResolver.query(
                a, proj, where, null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { c ->
                val chIdx = c.getColumnIndex("channel_count")
                while (c.moveToNext()) {
                    val data = c.getString(11) ?: ""
                    val name = c.getString(8) ?: ""
                    val mime = c.getString(10) ?: "audio/*"
                    // A phone recording, voice note or .amr often has no usable tag: show the file name, not "Unknown".
                    val title = c.getString(1)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: name.substringBeforeLast('.').ifBlank { "Unknown" }
                    val artist = c.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown artist"
                    val album = c.getString(3)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown album"
                    out.add(
                        Song(
                            c.getLong(0), title, artist, album, c.getLong(4), c.getLong(5),
                            c.getInt(6) % 1000, c.getInt(7), File(data).parent ?: "", name,
                            c.getLong(9), mime,
                            sampleRate = if (c.isNull(12)) 0 else runCatching { c.getInt(12) }.getOrDefault(0),
                            channels = if (chIdx >= 0 && !c.isNull(chIdx)) runCatching { c.getInt(chIdx) }.getOrDefault(0) else 0,
                        )
                    )
                }
            }
        } catch (_: SecurityException) {}
        return out
    }
}
