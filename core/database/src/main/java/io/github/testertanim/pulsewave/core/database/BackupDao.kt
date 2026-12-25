package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** What identifies a song in a backup. */
data class SongKeyRow(
    val id: String,
    val folder: String,
    val fileName: String,
    val sizeBytes: Long,
    val title: String,
    val artist: String?,
    val durationMs: Long,
)

/** A playlist from a backup, with its songs already found in this library. */
data class RestoredPlaylist(val name: String, val createdAt: Long, val songIds: List<String>)

/** Everything that a backup saves. */
data class SavedLists(
    val songs: List<SongKeyRow>,
    val playlists: List<PlaylistEntity>,
    val playlistSongs: List<PlaylistSongEntity>,
    val favourites: List<FavouriteEntity>,
    val plays: List<PlayEntity>,
)

@Dao
interface BackupDao {

    @Query("SELECT id, folder, fileName, sizeBytes, title, artist, durationMs FROM song")
    suspend fun songs(): List<SongKeyRow>

    @Query("SELECT * FROM playlist ORDER BY createdAt, id")
    suspend fun playlists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_song ORDER BY playlistId, position")
    suspend fun playlistSongs(): List<PlaylistSongEntity>

    @Query("SELECT * FROM favourite ORDER BY addedAt")
    suspend fun favourites(): List<FavouriteEntity>

    @Query("SELECT * FROM play_history ORDER BY playedAt")
    suspend fun plays(): List<PlayEntity>

    /** Everything at one moment. */
    @Transaction
    suspend fun lists() = SavedLists(songs(), playlists(), playlistSongs(), favourites(), plays())

    @Query("SELECT id FROM playlist WHERE name = :name ORDER BY createdAt LIMIT 1")
    suspend fun playlistNamed(name: String): Long?

    @Insert
    suspend fun addPlaylist(playlist: PlaylistEntity): Long

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_song WHERE playlistId = :id")
    suspend fun lastPosition(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSongs(songs: List<PlaylistSongEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavourites(favourites: List<FavouriteEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPlays(plays: List<PlayEntity>)

    /**
     * Adds a backup to what is here. A playlist joins one of the same name. Restoring the
     * same backup again changes nothing. It happens completely or not at all.
     */
    @Transaction
    suspend fun restore(
        playlists: List<RestoredPlaylist>,
        favourites: List<FavouriteEntity>,
        plays: List<PlayEntity>,
    ) {
        playlists.forEach { playlist ->
            val id = playlistNamed(playlist.name)
                ?: addPlaylist(PlaylistEntity(name = playlist.name, createdAt = playlist.createdAt))
            val start = lastPosition(id) + 1
            addSongs(
                playlist.songIds.distinct()
                    .mapIndexed { index, song -> PlaylistSongEntity(id, song, start + index) },
            )
        }
        addFavourites(favourites)
        addPlays(plays)
    }
}
