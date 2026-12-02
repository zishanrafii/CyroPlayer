package com.rafi.cyroplayer.playback

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.rafi.cyroplayer.domain.model.MediaItem as DomainMediaItem

/**
 * Converts our domain model into the androidx.media3.common.MediaItem that
 * ExoPlayer actually plays, carrying enough metadata for the notification
 * and lock-screen controls to show a proper title/artist.
 */
fun DomainMediaItem.toPlayableItem(): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .apply { albumArtUri?.let { setArtworkUri(it.toUri()) } }
        .build()

    return MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(contentUri.toUri())
        .setMediaMetadata(metadata)
        .build()
}
