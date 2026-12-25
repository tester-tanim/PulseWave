package io.github.testertanim.pulsewave.core.database

import androidx.room.withTransaction
import io.github.testertanim.pulsewave.core.model.KnownFile
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.ScannedSong
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.core.model.filesToRead
import io.github.testertanim.pulsewave.core.model.matchScan
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ScanSummary(val found: Int, val read: Int, val missing: Int)

/** Old Android versions allow only 999 values in one statement. */
private const val CHUNK = 500

/** Brings the database up to date with a source, reading only what changed. */
class LibraryScanner(private val database: PulseWaveDatabase) {

    /** One for each source, so that a slow server does not hold up the files on the phone. */
    private val oneAtATime = ConcurrentHashMap<String, Mutex>()

    suspend fun scan(source: MusicSource): ScanSummary = oneAtATime.getOrPut(source.name, ::Mutex).withLock {
        withContext(Dispatchers.Default) {
            val dao = database.libraryDao()
            val rows = dao.known(source.name)
            val known = rows.map {
                KnownFile(
                    it.id, it.sourceId, it.stamp, it.available, it.folder, it.fileName, it.sizeBytes,
                )
            }
            val found = source.files()
            val read = source.read(filesToRead(known, found))
            val changes = matchScan(known, found, read)

            database.withTransaction {
                changes.retired.chunked(CHUNK).forEach { dao.retire(it) }
                changes.missing.chunked(CHUNK).forEach { dao.setAvailable(it, false) }
                changes.returned.chunked(CHUNK).forEach { dao.setAvailable(it, true) }
                dao.save(source.name, rows, changes.matched, read)
            }
            ScanSummary(found = found.size, read = read.size, missing = changes.missing.size)
        }
    }

    private suspend fun LibraryDao.save(
        source: String,
        rows: List<KnownRow>,
        matched: Map<String, String>,
        read: List<ScannedSong>,
    ) {
        if (read.isEmpty()) return
        val rowsById = rows.associateBy { it.id }
        val taken = rows.mapTo(mutableSetOf()) { it.id }
        val songs = read.map { file ->
            val row = matched[file.sourceId]?.let(rowsById::get)
            file.toEntity(
                id = row?.id ?: freeId(source, file.sourceId, taken),
                source = source,
                // A song that was here before is not "recently added" again.
                dateAdded = row?.dateAdded ?: file.addedAtMs,
            )
        }

        upsertAlbums(albumsOf(source, read))
        upsertSongs(songs)

        addArtists(
            read.flatMap { it.artists }
                .distinctBy(::artistId)
                .map { ArtistEntity(artistId(it), it, imageUri = null) },
        )
        songs.map { it.id }.chunked(CHUNK).forEach { removeSongArtists(it) }
        addSongArtists(
            songs.zip(read).flatMap { (song, file) ->
                file.artists.map(::artistId).distinct()
                    .mapIndexed { position, artist -> SongArtistEntity(song.id, artist, position) }
            },
        )
    }

    private fun albumsOf(source: String, read: List<ScannedSong>): List<AlbumEntity> =
        read.mapNotNull { it.album }
            .groupBy { it.sourceId }
            .map { (sourceId, tracks) ->
                AlbumEntity(
                    id = "$source:$sourceId",
                    title = tracks.first().title,
                    albumArtist = tracks.firstNotNullOfOrNull { it.albumArtist },
                    year = tracks.firstNotNullOfOrNull { it.year },
                    coverUri = tracks.first().coverUri,
                )
            }

    /** The usual `source:number` ID, unless an older song already holds it. */
    private fun freeId(source: String, sourceId: String, taken: MutableSet<String>): String {
        val usual = SongId.of(source, sourceId).value
        var id = usual
        var suffix = 2
        while (!taken.add(id)) id = "$usual-${suffix++}"
        return id
    }

    private fun artistId(name: String) = name.lowercase(Locale.ROOT)

    private fun ScannedSong.toEntity(id: String, source: String, dateAdded: Long) = SongEntity(
        id = id,
        source = source,
        sourceId = sourceId,
        stamp = stamp,
        title = title,
        artist = artists.joinToString(", ").ifEmpty { null },
        albumId = album?.let { "$source:${it.sourceId}" },
        genre = genre,
        trackNo = trackNumber,
        discNo = discNumber,
        durationMs = durationMs,
        uri = uri,
        coverUri = album?.coverUri,
        format = format,
        dateAdded = dateAdded,
        available = true,
        folder = folder,
        fileName = fileName,
        sizeBytes = sizeBytes,
    )
}
