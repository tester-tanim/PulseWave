package io.github.testertanim.pulsewave.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.github.testertanim.pulsewave.core.model.Song

/** A line in the lists that a car shows. */
data class TreeItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val coverUri: String? = null,
    /** A list to open, rather than a song to play. */
    val isFolder: Boolean,
)

/** Songs to play, starting with the one at [start]. */
data class Choice(val songs: List<Song>, val start: Int)

/** The library as Android Auto walks through it. */
interface MediaTree {
    /** False when the listener has switched this off. */
    suspend fun isOn(): Boolean

    fun root(): TreeItem

    /** Null if there is no such list. */
    suspend fun children(id: String): List<TreeItem>?

    /** Null if there is no such line. */
    suspend fun item(id: String): TreeItem?

    /** What choosing a song means: the list it is in, from there on. */
    suspend fun choice(id: String): Choice?

    suspend fun search(query: String): List<TreeItem>

    /** What to play for something said aloud. An empty [query] means anything at all. */
    suspend fun choiceFor(query: String): Choice?
}

internal fun TreeItem.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setArtist(subtitle)
            .setArtworkUri(coverUri?.let(Uri::parse))
            .setIsBrowsable(isFolder)
            .setIsPlayable(!isFolder)
            .setMediaType(
                if (isFolder) MediaMetadata.MEDIA_TYPE_FOLDER_MIXED else MediaMetadata.MEDIA_TYPE_MUSIC,
            )
            .build(),
    )
    .build()
