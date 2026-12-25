package io.github.testertanim.pulsewave.core.model

/** What a song file says about itself, as text to edit. Empty means it does not say. */
data class SongTags(
    val title: String = "",
    /** Several are parted by semicolons. */
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val trackNumber: String = "",
    val discNumber: String = "",
)
