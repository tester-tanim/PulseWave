package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** The plays that are waiting to be sent to Last.fm. */
@Dao
interface ScrobbleDao {

    /** Last.fm wants an artist, and nothing shorter than half a minute. */
    @Query(
        """
        INSERT OR REPLACE INTO scrobble (playedAt, title, artist, album, durationMs)
        SELECT :playedAt, song.title, song.artist, album.title, song.durationMs
        FROM song LEFT JOIN album ON album.id = song.albumId
        WHERE song.id = :songId AND song.artist IS NOT NULL AND song.durationMs > 30000
        """,
    )
    suspend fun add(songId: String, playedAt: Long)

    @Query("SELECT * FROM scrobble ORDER BY playedAt LIMIT :limit")
    suspend fun oldest(limit: Int): List<ScrobbleEntity>

    @Query("DELETE FROM scrobble WHERE playedAt IN (:playedAt)")
    suspend fun remove(playedAt: List<Long>)

    @Query("SELECT COUNT(*) FROM scrobble")
    fun waiting(): Flow<Int>

    @Query("DELETE FROM scrobble")
    suspend fun clear()
}
