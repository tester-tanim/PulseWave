package io.github.testertanim.pulsewave.source.local

import io.github.testertanim.pulsewave.core.model.ScannedAlbum
import io.github.testertanim.pulsewave.core.model.ScannedSong

internal const val LOCAL_SOURCE = "local"

/** What Android reports when a file has no artist or album tag. */
private const val UNKNOWN_TAG = "<unknown>"

/** One MediaStore row, as Android gives it. */
internal data class LocalRow(
    val id: Long,
    val stamp: String,
    val title: String?,
    val artist: String?,
    val albumId: Long,
    val album: String?,
    val albumArtist: String?,
    val year: Int,
    val genre: String?,
    /** MediaStore packs the disc into the thousands: 2005 is disc 2, track 5. */
    val track: Int,
    val durationMs: Long,
    val uri: String,
    val coverUri: String,
    val mimeType: String?,
    val dateAddedSeconds: Long,
    val path: String,
    val sizeBytes: Long,
)

internal fun LocalRow.toScannedSong(): ScannedSong {
    val fileName = path.substringAfterLast('/')
    return ScannedSong(
        sourceId = id.toString(),
        stamp = stamp,
        title = title.tag() ?: fileName.substringBeforeLast('.').tag() ?: id.toString(),
        // Only ";" separates several artists: "," and "/" also occur inside names.
        artists = artist.tag()?.split(';')?.mapNotNull { it.tag() }?.distinct().orEmpty(),
        album = album.tag()?.let {
            ScannedAlbum(
                sourceId = albumId.toString(),
                title = it,
                albumArtist = albumArtist.tag(),
                year = year.takeIf { value -> value > 0 },
                coverUri = coverUri,
            )
        },
        genre = genre.tag(),
        trackNumber = (track % 1000).takeIf { it > 0 },
        discNumber = (track / 1000).takeIf { it > 0 },
        durationMs = durationMs.coerceAtLeast(0),
        uri = uri,
        format = mimeType,
        addedAtMs = dateAddedSeconds * 1000,
        folder = path.substringBeforeLast('/', ""),
        fileName = fileName,
        sizeBytes = sizeBytes,
    )
}

private fun String?.tag(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != UNKNOWN_TAG }
