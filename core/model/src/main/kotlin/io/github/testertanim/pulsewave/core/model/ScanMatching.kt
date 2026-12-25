package io.github.testertanim.pulsewave.core.model

/** A song the library already holds. */
data class KnownFile(
    val id: String,
    val sourceId: String,
    val stamp: String,
    val available: Boolean,
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
)

data class ScanChanges(
    /** Read files that are an existing song: the file's source ID to the song's ID. */
    val matched: Map<String, String>,
    /** Songs that are back, unchanged. */
    val returned: List<String>,
    /** Songs whose file is gone. They are kept, marked unavailable. */
    val missing: List<String>,
    /** Unavailable songs whose source ID now belongs to a different file. */
    val retired: List<String>,
)

/** The files that must be read: new ones and changed ones. */
fun filesToRead(known: List<KnownFile>, found: List<FileStamp>): List<String> {
    val stamps = known.associate { it.sourceId to it.stamp }
    return found.filter { stamps[it.sourceId] != it.stamp }.map { it.sourceId }
}

/**
 * Works out which song each read file is, so that a song keeps its ID (and with it
 * its playlists) even when its source gives it a new number.
 */
fun matchScan(known: List<KnownFile>, found: List<FileStamp>, read: List<ScannedSong>): ScanChanges {
    val stamps = found.associate { it.sourceId to it.stamp }
    val (unchanged, open) = known.partition { stamps[it.sourceId] == it.stamp }
    val matched = mutableMapOf<String, String>()
    val claimed = mutableSetOf<String>()

    fun match(song: ScannedSong, file: KnownFile) {
        matched[song.sourceId] = file.id
        claimed += file.id
    }

    // The same number counts if the file also kept its name (tags edited) or size (renamed).
    val openBySourceId = open.associateBy { it.sourceId }
    read.forEach { song ->
        val file = openBySourceId[song.sourceId] ?: return@forEach
        if (file.fileName == song.fileName || file.sizeBytes == song.sizeBytes) match(song, file)
    }

    // A new number for a file seen before, for example after an SD card returns.
    val openByPlace = open.filter { it.id !in claimed }
        .groupByTo(mutableMapOf()) { Triple(it.folder, it.fileName, it.sizeBytes) }
    read.filter { it.sourceId !in matched }.forEach { song ->
        val place = Triple(song.folder, song.fileName, song.sizeBytes)
        openByPlace[place]?.removeFirstOrNull()?.let { match(song, it) }
    }

    val unmatched = open.filter { it.id !in claimed }
    return ScanChanges(
        matched = matched,
        returned = unchanged.filter { !it.available }.map { it.id },
        missing = unmatched.filter { it.available }.map { it.id },
        retired = unmatched.filter { it.sourceId in stamps }.map { it.id },
    )
}
