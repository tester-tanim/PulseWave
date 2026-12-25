package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Where a song's file is. */
data class SongFileRow(val uri: String, val folder: String, val fileName: String)

private const val SONG_ROWS = """
    SELECT song.*, album.title AS albumTitle FROM song
    LEFT JOIN album ON album.id = song.albumId
"""

private const val VISIBLE = "song.available AND song.folder NOT IN (:hiddenFolders)"

/** One row for each album, over its visible songs. Add conditions, then ALBUM_GROUP. */
private const val ALBUM_ROWS = """
    SELECT album.*, COUNT(*) AS songCount, MAX(song.dateAdded) AS newest,
        COUNT(DISTINCT artist.id) AS artistCount,
        COALESCE(
            album.albumArtist,
            CASE WHEN COUNT(DISTINCT artist.id) = 1 THEN MIN(artist.name) END
        ) AS shownArtist
    FROM album
    JOIN song ON song.albumId = album.id
    LEFT JOIN song_artist ON song_artist.songId = song.id AND song_artist.position = 0
    LEFT JOIN artist ON artist.id = song_artist.artistId
    WHERE song.available AND song.folder NOT IN (:hiddenFolders)
"""

private const val ALBUM_GROUP = " GROUP BY album.id"

/**
 * Lists show only available songs that are outside the hidden folders.
 * LOCALIZED is Android's ordering for the device's language.
 *
 * The `sort` arguments take the name of a value of SongSort and its relatives. A CASE that
 * does not apply gives null for every row, so the next term decides.
 */
@Dao
interface LibraryDao {

    @Query(
        SONG_ROWS + "WHERE " + VISIBLE + """
        ORDER BY
            CASE :sort WHEN 'Artist' THEN song.artist IS NULL WHEN 'Album' THEN album.title IS NULL END,
            (CASE :sort WHEN 'Artist' THEN song.artist WHEN 'Album' THEN album.title END)
                COLLATE LOCALIZED,
            CASE :sort
                WHEN 'Album' THEN song.albumId
                WHEN 'DateAdded' THEN -song.dateAdded
                WHEN 'Duration' THEN song.durationMs
            END,
            CASE :sort WHEN 'Album' THEN COALESCE(song.discNo, 1) * 1000 + COALESCE(song.trackNo, 0) END,
            song.title COLLATE LOCALIZED
        """,
    )
    fun songs(hiddenFolders: List<String>, sort: String): Flow<List<SongRow>>

    /** Every folder with music, hidden or not. */
    @Query(
        """
        SELECT folder AS path, COUNT(*) AS songCount FROM song
        WHERE available GROUP BY folder ORDER BY folder
        """,
    )
    fun folders(): Flow<List<FolderCount>>

    @Query(
        "SELECT * FROM (" + ALBUM_ROWS + ALBUM_GROUP + """)
        ORDER BY
            CASE :sort WHEN 'Artist' THEN shownArtist IS NULL WHEN 'Year' THEN year IS NULL END,
            (CASE :sort WHEN 'Artist' THEN shownArtist END) COLLATE LOCALIZED,
            CASE :sort WHEN 'Year' THEN -year WHEN 'DateAdded' THEN -newest END,
            title COLLATE LOCALIZED
        """,
    )
    fun albums(hiddenFolders: List<String>, sort: String): Flow<List<AlbumRow>>

    @Query(ALBUM_ROWS + " AND album.id = :albumId" + ALBUM_GROUP)
    fun album(albumId: String, hiddenFolders: List<String>): Flow<AlbumRow?>

    /** The albums an artist appears on, newest first. */
    @Query(
        "SELECT * FROM (" + ALBUM_ROWS + """
            AND album.id IN (
                SELECT theirs.albumId FROM song AS theirs
                JOIN song_artist AS link ON link.songId = theirs.id
                WHERE link.artistId = :artistId AND theirs.available
                    AND theirs.folder NOT IN (:hiddenFolders)
            )
        """ + ALBUM_GROUP + ") ORDER BY year IS NULL, year DESC, title COLLATE LOCALIZED",
    )
    fun artistAlbums(artistId: String, hiddenFolders: List<String>): Flow<List<AlbumRow>>

    @Query(
        SONG_ROWS + "WHERE " + VISIBLE + """ AND song.albumId = :albumId
        ORDER BY COALESCE(song.discNo, 1), song.trackNo IS NULL, song.trackNo,
            song.title COLLATE LOCALIZED
        """,
    )
    fun albumSongs(albumId: String, hiddenFolders: List<String>): Flow<List<SongRow>>

    /** An artist's songs, album by album. */
    @Query(
        SONG_ROWS + """
        JOIN song_artist ON song_artist.songId = song.id AND song_artist.artistId = :artistId
        WHERE """ + VISIBLE + """
        ORDER BY album.title IS NULL, album.title COLLATE LOCALIZED, song.albumId,
            COALESCE(song.discNo, 1), song.trackNo, song.title COLLATE LOCALIZED
        """,
    )
    fun artistSongs(artistId: String, hiddenFolders: List<String>): Flow<List<SongRow>>

    @Query("SELECT name FROM artist WHERE id = :artistId")
    fun artistName(artistId: String): Flow<String?>

    @Query(
        SONG_ROWS + "WHERE " + VISIBLE + """ AND song.genre = :genre
        ORDER BY song.title COLLATE LOCALIZED
        """,
    )
    fun genreSongs(genre: String, hiddenFolders: List<String>): Flow<List<SongRow>>

    @Query(
        """
        SELECT artist.*, COUNT(*) AS songCount FROM artist
        JOIN song_artist ON song_artist.artistId = artist.id
        JOIN song ON song.id = song_artist.songId
        WHERE song.available AND song.folder NOT IN (:hiddenFolders)
        GROUP BY artist.id
        ORDER BY CASE :sort WHEN 'SongCount' THEN -COUNT(*) END, artist.name COLLATE LOCALIZED
        """,
    )
    fun artists(hiddenFolders: List<String>, sort: String): Flow<List<ArtistRow>>

    @Query(
        """
        SELECT genre AS name, COUNT(*) AS songCount FROM song
        WHERE genre IS NOT NULL AND available AND folder NOT IN (:hiddenFolders)
        GROUP BY genre
        ORDER BY CASE :sort WHEN 'SongCount' THEN -COUNT(*) END, genre COLLATE LOCALIZED
        """,
    )
    fun genres(hiddenFolders: List<String>, sort: String): Flow<List<GenreCount>>

    @Query(
        SONG_ROWS + "WHERE " + VISIBLE + """
        ORDER BY song.dateAdded DESC, song.title COLLATE LOCALIZED LIMIT :limit
        """,
    )
    fun recentlyAdded(hiddenFolders: List<String>, limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_ROWS + """
        JOIN (SELECT songId, MAX(playedAt) AS lastPlayed FROM play_history GROUP BY songId) AS plays
            ON plays.songId = song.id
        WHERE """ + VISIBLE + " ORDER BY plays.lastPlayed DESC LIMIT :limit",
    )
    fun recentlyPlayed(hiddenFolders: List<String>, limit: Int): Flow<List<SongRow>>

    @Query(
        SONG_ROWS + """
        JOIN (
            SELECT songId, COUNT(*) AS times, MAX(playedAt) AS lastPlayed
            FROM play_history GROUP BY songId
        ) AS plays ON plays.songId = song.id
        WHERE """ + VISIBLE + " ORDER BY plays.times DESC, plays.lastPlayed DESC LIMIT :limit",
    )
    fun mostPlayed(hiddenFolders: List<String>, limit: Int): Flow<List<SongRow>>

    @Upsert
    suspend fun recordPlay(play: PlayEntity)

    @Query("SELECT uri, folder, fileName FROM song WHERE id = :id AND available")
    suspend fun fileOf(id: String): SongFileRow?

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
