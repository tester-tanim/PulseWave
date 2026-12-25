package io.github.testertanim.pulsewave.core.model

import java.util.Locale
import kotlin.math.abs

/** How far apart two readings of the length of the same song can be. */
private const val SAME_LENGTH_MS = 2_000L

/** Enough about a song to find it again, also on another phone. */
data class SongKey(
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
    val title: String,
    val artist: String?,
    val durationMs: Long,
)

/**
 * Finds the songs of a backup in the library: by where the file is, else by its name and
 * size, else by title, artist and length. Gives the ID of each, or null.
 */
fun findSongs(wanted: List<SongKey>, library: List<Pair<String, SongKey>>): List<String?> {
    val byPlace = library.associateBy({ it.second.folder to it.second.fileName }, { it.first })
    val byFile = library.groupBy { it.second.fileName to it.second.sizeBytes }
    val byName = library.groupBy { it.second.names() }
    return wanted.map { song ->
        byPlace[song.folder to song.fileName]
            ?: byFile[song.fileName to song.sizeBytes]?.first()?.first
            ?: byName[song.names()]
                ?.filter { abs(it.second.durationMs - song.durationMs) <= SAME_LENGTH_MS }
                ?.minByOrNull { abs(it.second.durationMs - song.durationMs) }
                ?.first
    }
}

private fun SongKey.names() =
    title.trim().lowercase(Locale.ROOT) to artist?.trim()?.lowercase(Locale.ROOT)
