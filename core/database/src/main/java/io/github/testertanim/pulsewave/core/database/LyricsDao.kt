package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** What an online search needs to know about a song. */
data class SongDescription(
    val title: String,
    val artist: String?,
    val albumTitle: String?,
    val durationMs: Long,
)

@Dao
interface LyricsDao {

    @Query(
        """
        SELECT song.title, song.artist, album.title AS albumTitle, song.durationMs
        FROM song LEFT JOIN album ON album.id = song.albumId WHERE song.id = :songId
        """,
    )
    suspend fun describe(songId: String): SongDescription?

    @Query("SELECT * FROM lyrics WHERE songId = :songId")
    fun saved(songId: String): Flow<LyricsEntity?>

    @Upsert
    suspend fun save(lyrics: LyricsEntity)

    @Query("UPDATE lyrics SET offsetMs = :offsetMs WHERE songId = :songId")
    suspend fun changeOffset(songId: String, offsetMs: Long): Int

    /** Also for lyrics that are in the song's own file, of which no copy is saved. */
    @Transaction
    suspend fun setOffset(songId: String, offsetMs: Long) {
        if (changeOffset(songId, offsetMs) == 0) {
            save(LyricsEntity(songId, null, null, offsetMs, null))
        }
    }

    @Query("DELETE FROM lyrics WHERE songId = :songId")
    suspend fun remove(songId: String)
}
