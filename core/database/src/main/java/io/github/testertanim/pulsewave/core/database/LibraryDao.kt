package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Lists show only available songs that are outside the hidden folders.
 * LOCALIZED is Android's ordering for the device's language.
 */
@Dao
interface LibraryDao {

    @Query(
        """
        SELECT song.*, album.title AS albumTitle FROM song
        LEFT JOIN album ON album.id = song.albumId
        WHERE song.available AND song.folder NOT IN (:hiddenFolders)
        ORDER BY song.title COLLATE LOCALIZED
        """,
    )
    fun songs(hiddenFolders: List<String>): Flow<List<SongRow>>

    /** Every folder with music, hidden or not. */
    @Query(
        """
        SELECT folder AS path, COUNT(*) AS songCount FROM song
        WHERE available GROUP BY folder ORDER BY folder
        """,
    )
    fun folders(): Flow<List<FolderCount>>

    @Query(
        """
        SELECT album.*, COUNT(*) AS songCount FROM album
        JOIN song ON song.albumId = album.id
        WHERE song.available AND song.folder NOT IN (:hiddenFolders)
        GROUP BY album.id
        """,
    )
    fun albums(hiddenFolders: List<String>): Flow<List<AlbumRow>>

    @Query(
        """
        SELECT artist.*, COUNT(*) AS songCount FROM artist
        JOIN song_artist ON song_artist.artistId = artist.id
        JOIN song ON song.id = song_artist.songId
        WHERE song.available AND song.folder NOT IN (:hiddenFolders)
        GROUP BY artist.id
        """,
    )
    fun artists(hiddenFolders: List<String>): Flow<List<ArtistRow>>

    @Query(
        """
        SELECT genre AS name, COUNT(*) AS songCount FROM song
        WHERE genre IS NOT NULL AND available AND folder NOT IN (:hiddenFolders)
        GROUP BY genre
        """,
    )
    fun genres(hiddenFolders: List<String>): Flow<List<GenreCount>>

    @Query(
        """
        SELECT id, sourceId, stamp, available, folder, fileName, sizeBytes, dateAdded
        FROM song WHERE source = :source
        """,
    )
    suspend fun known(source: String): List<KnownRow>

    @Upsert
    suspend fun upsertSongs(songs: List<SongEntity>)

    @Upsert
    suspend fun upsertAlbums(albums: List<AlbumEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addArtists(artists: List<ArtistEntity>)

    @Insert
    suspend fun addSongArtists(links: List<SongArtistEntity>)

    @Query("DELETE FROM song_artist WHERE songId IN (:songIds)")
    suspend fun removeSongArtists(songIds: List<String>)

    @Query("UPDATE song SET available = :available WHERE id IN (:ids)")
    suspend fun setAvailable(ids: List<String>, available: Boolean)

    /** Frees a source ID that now belongs to another file. */
    @Query("UPDATE song SET sourceId = 'retired:' || id, stamp = '' WHERE id IN (:ids)")
    suspend fun retire(ids: List<String>)
}
