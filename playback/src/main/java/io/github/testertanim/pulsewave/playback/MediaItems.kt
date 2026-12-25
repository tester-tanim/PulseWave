package io.github.testertanim.pulsewave.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import java.util.concurrent.atomic.AtomicLong

private const val KEY_ENTRY = "pulsewave.entry"
private const val KEY_PLAYS_NEXT = "pulsewave.playsNext"

private val lastKey = AtomicLong()

/** Names this place in the queue, also when the same song is queued twice. */
internal val MediaItem.queueKey: Long
    get() = mediaMetadata.extras?.getLong(KEY_ENTRY) ?: 0

/** Whether it was asked to play right after the song before it. */
internal val MediaItem.playsNext: Boolean
    get() = mediaMetadata.extras?.getBoolean(KEY_PLAYS_NEXT) == true

internal fun Song.toMediaItem(playsNext: Boolean = false): MediaItem = MediaItem.Builder()
    .setMediaId(id.value)
    .setUri(uri)
    // Without a type the player works one out from each address, which adds up to seconds
    // when a queue holds thousands of songs.
    .setMimeType(mimeType)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(coverUri?.let(Uri::parse))
            // Known before the file is opened, as after a restart.
            .setDurationMs(durationMs)
            .setExtras(
                Bundle().apply {
                    putLong(KEY_ENTRY, lastKey.incrementAndGet())
                    putBoolean(KEY_PLAYS_NEXT, playsNext)
                },
            )
            .build(),
    )
    .build()

internal fun Player.mediaItems(): List<MediaItem> = List(mediaItemCount, ::getMediaItemAt)

internal fun RepeatMode.toPlayer(): Int = when (this) {
    RepeatMode.Off -> Player.REPEAT_MODE_OFF
    RepeatMode.All -> Player.REPEAT_MODE_ALL
    RepeatMode.One -> Player.REPEAT_MODE_ONE
}

internal fun repeatModeOf(player: Int): RepeatMode = when (player) {
    Player.REPEAT_MODE_ALL -> RepeatMode.All
    Player.REPEAT_MODE_ONE -> RepeatMode.One
    else -> RepeatMode.Off
}
