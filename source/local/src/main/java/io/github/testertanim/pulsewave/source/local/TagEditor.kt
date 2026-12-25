package io.github.testertanim.pulsewave.source.local

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.kyant.taglib.TagLib
import io.github.testertanim.pulsewave.core.model.SongTags
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How long to wait for Android to read a changed file. */
private const val RESCAN_MS = 10_000L

/** Reads and writes the details inside song files. */
class TagEditor(context: Context) {

    private val appContext = context.applicationContext

    /** Throws an IOException if the file cannot be opened or is of a kind that has no tags. */
    suspend fun read(uri: String): SongTags = withContext(Dispatchers.IO) {
        open(uri, "r").use { properties(it) }.toSongTags()
    }

    /**
     * Writes [tags] into the song and has Android read it again. Other tags stay. Android
     * must have allowed the app to change the file. [path] says where the file is.
     *
     * The change is first tried on a copy. If it then fails on the song itself, the copy is
     * put in its place, so that a song is never left half written by an error.
     */
    suspend fun write(uri: String, path: String, tags: SongTags) =
        // Leaving the screen must not stop this halfway.
        withContext(Dispatchers.IO + NonCancellable) {
            val copy = File.createTempFile("tags", null, appContext.cacheDir)
            try {
                open(uri, "r").use { source ->
                    ParcelFileDescriptor.AutoCloseInputStream(source.dup()).use { input ->
                        copy.outputStream().use(input::copyTo)
                    }
                }
                ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_WRITE).use {
                    save(it, tags)
                }
                open(uri, "rw").use { song ->
                    try {
                        save(song, tags)
                    } catch (error: IOException) {
                        Log.w("PulseWave", "Writing in place failed, so using the copy", error)
                        replace(uri, copy)
                    }
                }
            } finally {
                copy.delete()
            }
            rescan(path)
        }

    private fun save(file: ParcelFileDescriptor, tags: SongTags) {
        val properties = properties(file)
        val changed = properties.changedTo(tags)
        // TagLib closes the descriptor it is given.
        if (!TagLib.savePropertyMap(file.dup().detachFd(), HashMap(changed))) {
            throw IOException("TagLib could not save the tags")
        }
        // Throws if the file can no longer be read. The values are not compared, as some
        // kinds of file store a year or a genre in their own way.
        properties(file)
    }

    private fun properties(file: ParcelFileDescriptor): Map<String, Array<String>> =
        TagLib.getMetadata(file.dup().detachFd(), false)?.propertyMap
            ?: throw IOException("TagLib cannot read this file")

    private fun replace(uri: String, copy: File) {
        val output = appContext.contentResolver.openOutputStream(Uri.parse(uri), "rwt")
            ?: throw IOException("Could not open the song for writing")
        output.use { copy.inputStream().use { input -> input.copyTo(it) } }
    }

    private fun open(uri: String, mode: String): ParcelFileDescriptor =
        appContext.contentResolver.openFileDescriptor(Uri.parse(uri), mode)
            ?: throw IOException("Could not open the song")

    private suspend fun rescan(path: String) {
        val scanned = withTimeoutOrNull(RESCAN_MS) {
            suspendCancellableCoroutine { waiting ->
                MediaScannerConnection.scanFile(appContext, arrayOf(path), null) { _, _ ->
                    if (waiting.isActive) waiting.resume(Unit)
                }
            }
        }
        if (scanned == null) Log.w("PulseWave", "Android took too long to read the changed song")
    }
}

private const val TITLE = "TITLE"
private const val ARTIST = "ARTIST"
private const val ALBUM = "ALBUM"
private const val ALBUM_ARTIST = "ALBUMARTIST"
private const val DATE = "DATE"
private const val GENRE = "GENRE"
private const val TRACK = "TRACKNUMBER"
private const val DISC = "DISCNUMBER"

internal fun Map<String, Array<String>>.toSongTags(): SongTags {
    fun text(name: String) = this[name].orEmpty().joinToString("; ") { it.trim() }
    return SongTags(
        title = text(TITLE),
        artist = text(ARTIST),
        album = text(ALBUM),
        albumArtist = text(ALBUM_ARTIST),
        year = text(DATE),
        genre = text(GENRE),
        trackNumber = text(TRACK),
        discNumber = text(DISC),
    )
}

/** The same tags with the edited ones replaced. What was not edited stays exactly as it was. */
internal fun Map<String, Array<String>>.changedTo(tags: SongTags): Map<String, Array<String>> {
    val before = toSongTags()
    val result = toMutableMap()
    fun put(name: String, old: String, new: String, several: Boolean = false) {
        if (old == new) return
        val values = (if (several) new.split(';') else listOf(new))
            .map { it.trim() }.filter { it.isNotEmpty() }
        if (values.isEmpty()) result.remove(name) else result[name] = values.toTypedArray()
    }
    put(TITLE, before.title, tags.title)
    put(ARTIST, before.artist, tags.artist, several = true)
    put(ALBUM, before.album, tags.album)
    put(ALBUM_ARTIST, before.albumArtist, tags.albumArtist, several = true)
    put(DATE, before.year, tags.year)
    put(GENRE, before.genre, tags.genre, several = true)
    put(TRACK, before.trackNumber, tags.trackNumber)
    put(DISC, before.discNumber, tags.discNumber)
    return result
}
