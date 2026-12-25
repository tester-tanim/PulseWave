package io.github.testertanim.pulsewave.source.local

import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId

internal const val LOCAL_SOURCE = "local"

/** What Android reports when a file has no artist or album tag. */
private const val UNKNOWN_TAG = "<unknown>"

/** One MediaStore row, before it becomes a [Song]. */
internal data class LocalRow(
    val id: Long,
    val title: String?,
    val displayName: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val uri: String,
    val coverUri: String?,
)

internal fun LocalRow.toSong() = Song(
    id = SongId.of(LOCAL_SOURCE, id.toString()),
    title = title.tag() ?: displayName?.substringBeforeLast('.').tag() ?: id.toString(),
    artist = artist.tag(),
    album = album.tag(),
    durationMs = durationMs.coerceAtLeast(0),
    uri = uri,
    coverUri = coverUri,
)

private fun String?.tag(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != UNKNOWN_TAG }
