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
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource

/**
 * A data source that tells the player how long the file is, even when the URI does not.
 *
 * Why: recorder output (`recording.amr`, `.3gp`) arrives as a MediaStore `content://` URI, and the content resolver
 * reports no length for it. The AMR extractor needs the length to build its constant-bitrate seek map; with no length
 * the track is marked unseekable, and every "back 10 s" restarts the clip from the beginning.
 *
 * Reporting the length the media store already knows fixes that without touching the media item, the extractor or the
 * player: the player asks "how many bytes from here?", gets a real number, and can seek.
 */
@OptIn(UnstableApi::class)
internal class SizedDataSource(
    private val upstream: DataSource,
    private val size: Long,
) : BaseDataSource(/* isNetwork= */ true) {

    override fun open(dataSpec: DataSpec): Long {
        transferStarted(dataSpec)
        val reported = upstream.open(dataSpec)
        if (reported != C.LENGTH_UNSET.toLong() || size <= 0L) return reported
        // remaining bytes, like FileDataSource does
        return (size - dataSpec.position).coerceAtLeast(0L)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read == C.RESULT_END_OF_INPUT) transferEnded() else bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun close() {
        try {
            upstream.close()
        } finally {
            transferEnded()
        }
    }
}

/**
 * Media-source factory for playback. Files whose URI already reports a length go straight to the normal factory;
 * recordings that do not get a data source that supplies the size from MediaStore, which is what makes them seekable.
 */
@OptIn(UnstableApi::class)
internal class SeekingMediaSourceFactory(
    private val ctx: Context,
    /** Bytes for a URI, or 0 when unknown. */
    private val sizeOf: (Uri) -> Long,
) : MediaSource.Factory {

    private val base: DataSource.Factory = DefaultDataSource.Factory(ctx)
    private val plain = DefaultMediaSourceFactory(base)

    override fun getSupportedTypes(): IntArray = plain.supportedTypes

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: androidx.media3.exoplayer.drm.DrmSessionManagerProvider,
    ): MediaSource.Factory = apply { plain.setDrmSessionManagerProvider(drmSessionManagerProvider) }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy,
    ): MediaSource.Factory = apply { plain.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy) }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
        val size = uri?.let(sizeOf) ?: 0L
        if (size <= 0L) return plain.createMediaSource(mediaItem)
        // a factory that knows this one file's length
        val sized = DefaultMediaSourceFactory(
            DataSource.Factory { SizedDataSource(base.createDataSource(), size) }
        )
        return sized.createMediaSource(mediaItem)
    }
}
