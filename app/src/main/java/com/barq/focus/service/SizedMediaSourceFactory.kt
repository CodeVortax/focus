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

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.MediaSource

/**
 * Wraps the player's normal media-source factory and gives it the length of the file.
 *
 * Why this exists: Voice recorder output (`recording.amr`, `.3gp`) usually comes out of a `content://` URI that does
 * not report its size. ExoPlayer needs a length to build a seek map; without one it marks the track
 * "unseekable", which is exactly the symptom of "back 10 s restarts from 0". Handing it the size that
 * MediaStore already knows (`MediaStore.Audio.Media.SIZE`) lets it build the constant-bitrate seek map AMR
 * supports — so scrubbing and skip work.
 *
 * Files that already report a length are completely unaffected: their item is handed to the delegate untouched.
 */
@OptIn(UnstableApi::class)
internal class SizedMediaSourceFactory(
    private val delegate: MediaSource.Factory,
    private val bytes: (android.net.Uri) -> Long,
) : MediaSource.Factory {

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: androidx.media3.exoplayer.drm.DrmSessionManagerProvider,
    ): MediaSource.Factory = apply { delegate.setDrmSessionManagerProvider(drmSessionManagerProvider) }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy,
    ): MediaSource.Factory = apply { delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy) }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val local = mediaItem.localConfiguration
        val uri = local?.uri
        val size = uri?.let(bytes) ?: 0L
        // MediaItem.Builder.setUri(Uri, long) is the documented way to pass a known byte length to the player.
        val withLength = if (size > 0L && uri != null) {
            val b = MediaItem.Builder()
                .setMediaId(mediaItem.mediaId)
                .setUri(uri, size)
                .setMimeType(local?.mimeType)
                .setMediaMetadata(mediaItem.mediaMetadata)
            if (mediaItem.requestMetadata.mediaUri != null) b.setRequestMetadata(mediaItem.requestMetadata)
            b.build()
        } else {
            mediaItem
        }
        return delegate.createMediaSource(withLength)
    }
}
