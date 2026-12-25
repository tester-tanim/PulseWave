package io.github.testertanim.pulsewave.core.model

data class Playlist(val id: Long, val name: String, val songCount: Int)

/** A song in a playlist or among the favourites. */
data class ListedSong(
    val song: Song,
    /** False while its file is gone, for example with the SD card out. */
    val available: Boolean,
)
