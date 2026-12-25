package io.github.testertanim.pulsewave.core.database

import android.util.Log
import io.github.testertanim.pulsewave.core.model.Listen
import io.github.testertanim.pulsewave.core.model.PlayHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Saves plays in the database. [scope] should outlive the playback service, so that the last
 * play is still written when the service stops.
 */
class RoomPlayHistory(
    private val dao: LibraryDao,
    private val scope: CoroutineScope,
) : PlayHistory {

    /** A play is saved twice, and the later, longer one has to win. */
    private val inOrder = Mutex()

    override fun record(listen: Listen) {
        scope.launch {
            inOrder.withLock {
                try {
                    dao.recordPlay(
                        PlayEntity(listen.songId.value, listen.playedAt, listen.listenedMs),
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    // Playing goes on; only this entry in the history is lost.
                    Log.e("PulseWave", "Could not save a play of ${listen.songId.value}", error)
                }
            }
        }
    }
}
