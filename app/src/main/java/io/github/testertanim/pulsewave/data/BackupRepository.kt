package io.github.testertanim.pulsewave.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.testertanim.pulsewave.core.database.BackupDao
import io.github.testertanim.pulsewave.core.database.FavouriteEntity
import io.github.testertanim.pulsewave.core.database.PlayEntity
import io.github.testertanim.pulsewave.core.database.RestoredPlaylist
import io.github.testertanim.pulsewave.core.database.SongKeyRow
import io.github.testertanim.pulsewave.core.model.SongKey
import io.github.testertanim.pulsewave.core.model.findSongs
import io.github.testertanim.pulsewave.playback.SoundSettings
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** No backup comes near this size, so anything larger is some other file. */
private const val LARGEST_BYTES = 64 * 1024 * 1024

interface BackupRepository {
    /** Writes a backup to a file the listener chose. Throws if it cannot. */
    suspend fun save(to: Uri)

    /**
     * Adds a backup to the lists and takes over its settings. Returns how many of its songs
     * are not on this phone. Throws [NotABackup] or [BackupTooNew], or if it cannot be read.
     */
    suspend fun restore(from: Uri): Int
}

class DefaultBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: BackupDao,
    private val appSettings: AppSettings,
    private val librarySettings: LibrarySettings,
    private val soundSettings: SoundSettings,
) : BackupRepository {

    override suspend fun save(to: Uri) = withContext(Dispatchers.IO) {
        val bytes = collect().toText().toByteArray()
        // "wt" also shortens a longer file that was there before.
        val output = context.contentResolver.openOutputStream(to, "wt")
            ?: throw IOException("Could not open the chosen file")
        output.use { it.write(bytes) }
    }

    override suspend fun restore(from: Uri): Int = withContext(Dispatchers.IO) {
        val backup = backupFrom(read(from))
        val library = dao.songs().map { it.id to it.key() }
        val ids = findSongs(backup.songs.map { it.key() }, library)
        // A damaged file could name songs that it does not hold.
        fun id(song: Int) = ids.getOrNull(song)
        dao.restore(
            playlists = backup.playlists.map {
                RestoredPlaylist(it.name, it.createdAt, it.songs.mapNotNull(::id))
            },
            favourites = backup.favourites.mapNotNull { saved ->
                id(saved.song)?.let { FavouriteEntity(it, saved.addedAt) }
            },
            plays = backup.plays.mapNotNull { saved ->
                id(saved.song)?.let { PlayEntity(it, saved.at, saved.listenedMs) }
            },
        )
        backup.settings?.let { apply(it) }
        ids.count { it == null }
    }

    private suspend fun collect(): BackupFile {
        val lists = dao.lists()
        // Only the songs that something in the backup names.
        val used = buildSet {
            lists.playlistSongs.mapTo(this) { it.songId }
            lists.favourites.mapTo(this) { it.songId }
            lists.plays.mapTo(this) { it.songId }
        }
        val songs = lists.songs.filter { it.id in used }
        val places = songs.withIndex().associate { (index, song) -> song.id to index }
        val byPlaylist = lists.playlistSongs.groupBy { it.playlistId }
        return BackupFile(
            songs = songs.map {
                SavedSong(it.folder, it.fileName, it.sizeBytes, it.title, it.artist, it.durationMs)
            },
            playlists = lists.playlists.map { playlist ->
                SavedPlaylist(
                    playlist.name,
                    playlist.createdAt,
                    byPlaylist[playlist.id].orEmpty().mapNotNull { places[it.songId] },
                )
            },
            favourites = lists.favourites.mapNotNull { favourite ->
                places[favourite.songId]?.let { SavedFavourite(it, favourite.addedAt) }
            },
            plays = lists.plays.mapNotNull { play ->
                places[play.songId]?.let { SavedPlay(it, play.playedAt, play.listenedMs) }
            },
            settings = SavedSettings.of(
                appSettings.appearance.first(),
                appSettings.checkForUpdates.first(),
                librarySettings.hiddenFolders.first(),
                appSettings.onlineLyrics.first(),
                appSettings.lyricsStyle.first(),
                appSettings.nowPlayingLook.first(),
                librarySettings.sorting.first(),
                soundSettings.sound.first(),
            ),
        )
    }

    private suspend fun apply(settings: SavedSettings) {
        appSettings.setTheme(settings.themeChoice())
        appSettings.setWallpaperColours(settings.wallpaperColours)
        appSettings.setCheckForUpdates(settings.checkForUpdates)
        appSettings.setOnlineLyrics(settings.onlineLyrics)
        appSettings.setLyricsStyle(settings.lyricsStyleChoice())
        appSettings.setNowPlayingLook(settings.nowPlayingLook())
        librarySettings.setHiddenFolders(settings.hiddenFolders.toSet())
        librarySettings.setSorting(settings.sorting())
        soundSettings.set(settings.sound())
    }

    private fun read(from: Uri): String {
        val input = context.contentResolver.openInputStream(from)
            ?: throw IOException("Could not open the chosen file")
        val buffer = ByteArrayOutputStream()
        input.use {
            val chunk = ByteArray(64 * 1024)
            while (true) {
                val count = it.read(chunk)
                if (count < 0) break
                buffer.write(chunk, 0, count)
                if (buffer.size() > LARGEST_BYTES) throw NotABackup()
            }
        }
        return buffer.toString(Charsets.UTF_8.name())
    }

    private fun SongKeyRow.key() = SongKey(folder, fileName, sizeBytes, title, artist, durationMs)
}
