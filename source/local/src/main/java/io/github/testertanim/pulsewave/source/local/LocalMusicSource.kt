package io.github.testertanim.pulsewave.source.local

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import io.github.testertanim.pulsewave.core.model.FileStamp
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.ScannedSong
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The music files on the device, as listed by MediaStore. */
class LocalMusicSource(private val resolver: ContentResolver) : MusicSource {

    override val name: String = LOCAL_SOURCE

    private val collection: Uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    override suspend fun files(): List<FileStamp> = withContext(Dispatchers.IO) {
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            addAll(STAMP_COLUMNS)
        }
        query(collection, projection, MUSIC_ONLY) { row ->
            FileStamp(row.long(MediaStore.Audio.Media._ID).toString(), row.stamp())
        }
    }

    override suspend fun read(sourceIds: List<String>): List<ScannedSong> {
        if (sourceIds.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            val genres = if (HAS_TAG_COLUMNS) emptyMap() else genresByGenreTables()
            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.ARTIST)
                add(MediaStore.Audio.Media.ALBUM)
                add(MediaStore.Audio.Media.ALBUM_ID)
                add(MediaStore.Audio.Media.YEAR)
                add(MediaStore.Audio.Media.TRACK)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.MIME_TYPE)
                add(MediaStore.Audio.Media.DATE_ADDED)
                addAll(STAMP_COLUMNS)
                if (HAS_TAG_COLUMNS) {
                    add(MediaStore.Audio.Media.ALBUM_ARTIST)
                    add(MediaStore.Audio.Media.GENRE)
                }
            }
            // Old Android versions allow only 999 values in one query.
            sourceIds.chunked(500).flatMap { ids ->
                ensureActive()
                val wanted = ids.joinToString(",") { "?" }
                query(
                    collection,
                    projection,
                    "$MUSIC_ONLY AND ${MediaStore.Audio.Media._ID} IN ($wanted)",
                    ids.toTypedArray(),
                ) { row -> row.toLocalRow(genres).toScannedSong() }
            }
        }
    }

    private fun Cursor.toLocalRow(genres: Map<Long, String>): LocalRow {
        val id = long(MediaStore.Audio.Media._ID)
        val albumId = long(MediaStore.Audio.Media.ALBUM_ID)
        return LocalRow(
            id = id,
            stamp = stamp(),
            title = string(MediaStore.Audio.Media.TITLE),
            artist = string(MediaStore.Audio.Media.ARTIST),
            albumId = albumId,
            album = string(MediaStore.Audio.Media.ALBUM),
            albumArtist = if (HAS_TAG_COLUMNS) string(MediaStore.Audio.Media.ALBUM_ARTIST) else null,
            year = long(MediaStore.Audio.Media.YEAR).toInt(),
            genre = if (HAS_TAG_COLUMNS) string(MediaStore.Audio.Media.GENRE) else genres[id],
            track = long(MediaStore.Audio.Media.TRACK).toInt(),
            durationMs = long(MediaStore.Audio.Media.DURATION),
            uri = ContentUris.withAppendedId(collection, id).toString(),
            coverUri = ContentUris.withAppendedId(ALBUM_ART, albumId).toString(),
            mimeType = string(MediaStore.Audio.Media.MIME_TYPE),
            dateAddedSeconds = long(MediaStore.Audio.Media.DATE_ADDED),
            path = string(MediaStore.MediaColumns.DATA).orEmpty(),
            sizeBytes = long(MediaStore.Audio.Media.SIZE),
        )
    }

    /** Before Android 11, genres live in their own tables. */
    private fun genresByGenreTables(): Map<Long, String> {
        val genres = query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            listOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
        ) { row ->
            row.long(MediaStore.Audio.Genres._ID) to row.string(MediaStore.Audio.Genres.NAME)
        }
        val byAudioId = mutableMapOf<Long, String>()
        genres.forEach { (genreId, genre) ->
            if (genre == null) return@forEach
            query(
                MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                listOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
            ) { row -> row.long(MediaStore.Audio.Genres.Members.AUDIO_ID) }
                .forEach { byAudioId[it] = genre }
        }
        return byAudioId
    }

    private fun <T> query(
        uri: Uri,
        projection: List<String>,
        selection: String? = null,
        arguments: Array<String>? = null,
        map: (Cursor) -> T,
    ): List<T> {
        return resolver.query(uri, projection.toTypedArray(), selection, arguments, null)
            ?.use { cursor ->
                buildList(cursor.count) {
                    while (cursor.moveToNext()) add(map(cursor))
                }
            }
            ?: throw IOException("Android's media library did not answer")
    }

    private fun Cursor.string(column: String): String? = getString(getColumnIndexOrThrow(column))

    private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

    /** Changes when the file is edited, renamed or moved, or Android reads it again. */
    private fun Cursor.stamp(): String = STAMP_COLUMNS.joinToString("|") { string(it).orEmpty() }

    private companion object {
        /** Android 11 added the album artist, genre and generation columns. */
        val HAS_TAG_COLUMNS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

        // DATA is deprecated for opening files, but still the one way to get a path everywhere.
        @Suppress("DEPRECATION")
        val STAMP_COLUMNS = buildList {
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.MediaColumns.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.MediaColumns.GENERATION_MODIFIED)
            }
        }

        const val MUSIC_ONLY = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val ALBUM_ART: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
