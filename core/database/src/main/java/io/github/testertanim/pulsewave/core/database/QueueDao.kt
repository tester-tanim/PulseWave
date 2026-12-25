package io.github.testertanim.pulsewave.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

/** A queued song with everything needed to play it. */
data class QueuedRow(
    @Embedded val song: SongEntity,
    val albumTitle: String?,
    val position: Int,
    val isCurrent: Boolean,
    val positionMs: Long,
    val originalPosition: Int?,
)

@Dao
interface QueueDao {

    @Query(
        """
        SELECT song.*, album.title AS albumTitle, queue_item.position, queue_item.isCurrent,
            queue_item.positionMs, queue_item.originalPosition
        FROM queue_item
        JOIN song ON song.id = queue_item.songId
        LEFT JOIN album ON album.id = song.albumId
        ORDER BY queue_item.position
        """,
    )
    suspend fun items(): List<QueuedRow>

    @Query("DELETE FROM queue_item")
    suspend fun clear()

    @Insert
    suspend fun insert(items: List<QueueItemEntity>)

    @Transaction
    suspend fun replace(items: List<QueueItemEntity>) {
        clear()
        insert(items)
    }

    @Query("UPDATE queue_item SET isCurrent = 0, positionMs = 0 WHERE isCurrent AND position != :current")
    suspend fun leaveOthers(current: Int)

    @Query("UPDATE queue_item SET isCurrent = 1, positionMs = :positionMs WHERE position = :current")
    suspend fun markCurrent(current: Int, positionMs: Long)

    @Transaction
    suspend fun setCurrent(current: Int, positionMs: Long) {
        leaveOthers(current)
        markCurrent(current, positionMs)
    }

    @Query("SELECT * FROM queue_modes WHERE id = 0")
    suspend fun modes(): QueueModesEntity?

    @Upsert
    suspend fun setModes(modes: QueueModesEntity)
}
