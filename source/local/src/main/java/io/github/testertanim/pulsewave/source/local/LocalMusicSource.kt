package io.github.testertanim.pulsewave.source.local

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import io.github.testertanim.pulsewave.core.model.MusicSource
import io.github.testertanim.pulsewave.core.model.Song
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The music files on the device, as listed by MediaStore. */
class LocalMusicSource(private val resolver: ContentResolver) : MusicSource {

    override val name: String = LOCAL_SOURCE

    override suspend fun songs(): List<Song> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val cursor = resolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        ) ?: throw IOException("Android's media library did not answer")

        cursor.use {
            val id = it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = it.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val displayName = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artist = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumId = it.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val duration = it.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            buildList {
                while (it.moveToNext()) {
                    val mediaId = it.getLong(id)
                    add(
                        LocalRow(
                            id = mediaId,
                            title = it.getString(title),
                            displayName = it.getString(displayName),
                            artist = it.getString(artist),
                            album = it.getString(album),
                            durationMs = it.getLong(duration),
                            uri = ContentUris.withAppendedId(collection, mediaId).toString(),
                            coverUri = ContentUris.withAppendedId(ALBUM_ART, it.getLong(albumId))
                                .toString(),
                        ).toSong(),
                    )
                }
            }
        }
    }

    private companion object {
        val ALBUM_ART: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
