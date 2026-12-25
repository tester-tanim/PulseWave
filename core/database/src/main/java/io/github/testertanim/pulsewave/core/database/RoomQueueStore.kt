package io.github.testertanim.pulsewave.core.database

import android.util.Log
import io.github.testertanim.pulsewave.core.model.QueueStore
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.SavedQueue
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Saves the queue in the database. [scope] should outlive the playback service, so that the
 * last position is still written when the service stops.
 */
class RoomQueueStore(
    private val dao: QueueDao,
    scope: CoroutineScope,
) : QueueStore {

    /** One worker does everything, so reads and writes happen in the order they were asked. */
    private val work = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (task in work) task()
        }
    }

    override suspend fun load(): SavedQueue {
        val result = CompletableDeferred<SavedQueue>()
        work.send {
            try {
                result.complete(read())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                result.completeExceptionally(error)
            }
        }
        return result.await()
    }

    override fun saveQueue(
        songs: List<SongId>,
        originalPositions: List<Int>?,
        current: Int,
        positionMs: Long,
    ) = write {
        dao.replace(
            songs.mapIndexed { index, id ->
                QueueItemEntity(
                    position = index,
                    songId = id.value,
                    isCurrent = index == current,
                    positionMs = if (index == current) positionMs else 0,
                    originalPosition = originalPositions?.get(index),
                )
            },
        )
    }

    override fun savePosition(current: Int, positionMs: Long) = write {
        dao.setCurrent(current, positionMs)
    }

    override fun saveModes(shuffle: Boolean, repeat: RepeatMode) = write {
        dao.setModes(QueueModesEntity(shuffle = shuffle, repeat = repeat.name))
    }

    private fun write(change: suspend () -> Unit) {
        // Cannot fail: the channel has no limit and is never closed.
        work.trySend {
            try {
                change()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // Playing goes on; the queue may come back as it was a little earlier.
                Log.e("PulseWave", "Could not save the queue", error)
            }
        }
    }

    private suspend fun read(): SavedQueue {
        val modes = dao.modes()
        val rows = dao.items()
        val playable = rows.filter { it.song.available }
        val saved = rows.firstOrNull { it.isCurrent }
        // If the current song is gone, carry on with the one after it.
        val current = playable.indexOfFirst { it.position >= (saved?.position ?: 0) }
            .takeIf { it >= 0 }
            ?: playable.lastIndex.coerceAtLeast(0)
        val originals = playable.mapNotNull { it.originalPosition }
        return SavedQueue(
            songs = playable.map { it.toSong() },
            originalPositions = originals.takeIf { it.size == playable.size && it.isNotEmpty() },
            current = current,
            positionMs = playable.getOrNull(current)?.takeIf { it.isCurrent }?.positionMs ?: 0,
            shuffle = modes?.shuffle == true,
            repeat = RepeatMode.entries.find { it.name == modes?.repeat } ?: RepeatMode.Off,
        )
    }

    private fun QueuedRow.toSong() = Song(
        id = SongId(song.id),
        title = song.title,
        artist = song.artist,
        album = albumTitle,
        durationMs = song.durationMs,
        uri = song.uri,
        coverUri = song.coverUri,
        mimeType = song.format,
        trackNo = song.trackNo,
    )
}
