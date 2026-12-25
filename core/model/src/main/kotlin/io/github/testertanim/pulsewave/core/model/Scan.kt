package io.github.testertanim.pulsewave.core.model

/** A file a source has right now. [stamp] changes whenever the file does. */
data class FileStamp(val sourceId: String, val stamp: String)

data class ScannedAlbum(
    val sourceId: String,
    val title: String,
    val albumArtist: String?,
    val year: Int?,
    val coverUri: String?,
)

/** Everything read from one file. */
data class ScannedSong(
    val sourceId: String,
    val stamp: String,
    val title: String,
    val artists: List<String>,
    val album: ScannedAlbum?,
    val genre: String?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val durationMs: Long,
    val uri: String,
    val format: String?,
    val addedAtMs: Long,
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
)
