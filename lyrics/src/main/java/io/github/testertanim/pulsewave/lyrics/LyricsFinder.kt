package io.github.testertanim.pulsewave.lyrics

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.inspector.MetadataRetriever
import java.io.File
import java.io.IOException
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** A file bigger than this is not a lyrics file. */
private const val LARGEST_LRC_BYTES = 512 * 1024L

/** Looks on the device for the words of a song. */
class LyricsFinder(context: Context) {

    private val appContext = context.applicationContext

    /**
     * An `.lrc` file with the song's name wins over words stored inside the song, since
     * someone put it there on purpose. [folder] and [fileName] say where the song is.
     * Throws if a file cannot be read.
     */
    suspend fun find(uri: String, folder: String, fileName: String): Lyrics? =
        withContext(Dispatchers.IO) { besideTheSong(folder, fileName) ?: insideTheSong(uri) }

    /** Android lets an app with access to music open the lyrics files next to it. */
    private fun besideTheSong(folder: String, fileName: String): Lyrics? {
        if (folder.isEmpty()) return null
        val name = fileName.substringBeforeLast('.')
        val file = sequenceOf("$name.lrc", "$name.LRC")
            .map { File(folder, it) }
            .firstOrNull { it.isFile && it.length() <= LARGEST_LRC_BYTES }
            ?: return null
        return parseLyrics(decodeLyricsFile(file.readBytes()))
    }

    @OptIn(UnstableApi::class)
    private suspend fun insideTheSong(uri: String): Lyrics? {
        val groups = MetadataRetriever.Builder(appContext, MediaItem.fromUri(uri)).build()
            .use { retriever -> retriever.retrieveTrackGroups().await() }
        for (group in 0 until groups.length) {
            val tracks = groups[group]
            for (track in 0 until tracks.length) {
                val tags = tracks.getFormat(track).metadata ?: continue
                for (index in 0 until tags.length()) {
                    lyricsIn(tags[index])?.let(::parseLyrics)?.let { return it }
                }
            }
        }
        return null
    }

    @OptIn(UnstableApi::class)
    private suspend fun java.util.concurrent.Future<TrackGroupArray>.await(): TrackGroupArray =
        try {
            runInterruptible { get() }
        } catch (error: ExecutionException) {
            throw IOException("Could not read the tags of the song", error)
        }
}
