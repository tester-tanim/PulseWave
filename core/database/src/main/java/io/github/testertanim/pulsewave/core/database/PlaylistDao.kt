package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class PlaylistRow(val id: Long, val name: String, val songCount: Int)

/**
 * Playlists and favourites. Their songs are listed also while a file is gone or its folder
 * is switched off: the listener put them there.
 */
@Dao
interface PlaylistDao {

    @Query(
        """
        SELECT playlist.id, playlist.name, COUNT(playlist_song.songId) AS songCount
        FROM playlist
        LEFT JOIN playlist_song ON playlist_song.playlistId = playlist.id
        GROUP BY playlist.id
        ORDER BY playlist.name COLLATE LOCALIZED, playlist.createdAt
        """,
    )
    fun playlists(): Flow<List<PlaylistRow>>

    /** Null once the playlist has been deleted. */
    @Query("SELECT name FROM playlist WHERE id = :id")
    fun name(id: Long): Flow<String?>

    @Query(
        """
        SELECT song.*, album.title AS albumTitle FROM playlist_song
        JOIN song ON song.id = playlist_song.songId
        LEFT JOIN album ON album.id = song.albumId
        WHERE playlist_song.playlistId = :id
        ORDER BY playlist_song.position
        """,
    )
    fun songs(id: Long): Flow<List<SongRow>>

    /** The newest favourite first. */
    @Query(
        """
        SELECT song.*, album.title AS albumTitle FROM favourite
        JOIN song ON song.id = favourite.songId
        LEFT JOIN album ON album.id = song.albumId
        ORDER BY favourite.addedAt DESC, song.title COLLATE LOCALIZED
        """,
    )
    fun favourites(): Flow<List<SongRow>>

    @Query("SELECT songId FROM favourite")
    fun favouriteIds(): Flow<List<String>>

    @Insert
    suspend fun create(playlist: PlaylistEntity): Long

    @Query("UPDATE playlist SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlist WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_song WHERE playlistId = :id")
    suspend fun lastPosition(id: Long): Int

    /** Gives -1 for a song that the playlist already holds. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongs(songs: List<PlaylistSongEntity>): List<Long>

    /** Adds the songs that are not there yet to the end, and returns how many that was. */
    @Transaction
    suspend fun add(id: Long, songIds: List<String>): Int {
        var position = lastPosition(id)
        val rows = songIds.distinct().map { PlaylistSongEntity(id, it, ++position) }
        return insertSongs(rows).count { it != -1L }
    }

    @Query("DELETE FROM playlist_song WHERE playlistId = :id AND songId = :songId")
    suspend fun remove(id: Long, songId: String)

    @Query("UPDATE playlist_song SET position = :position WHERE playlistId = :id AND songId = :songId")
    suspend fun setPosition(id: Long, songId: String, position: Int)

    /** Puts the playlist into the order of [songIds], which names all of its songs. */
    @Transaction
    suspend fun reorder(id: Long, songIds: List<String>) {
        songIds.forEachIndexed { position, songId -> setPosition(id, songId, position) }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavourite(favourite: FavouriteEntity)

    @Query("DELETE FROM favourite WHERE songId = :songId")
    suspend fun removeFavourite(songId: String)
}
