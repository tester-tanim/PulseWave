package io.github.testertanim.pulsewave.playback

import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The song that is loaded in the player. */
data class CurrentSong(
    val id: SongId,
    val title: String,
    val artist: String?,
    val coverUri: String?,
    /** Which place in the queue it holds. */
    val queueKey: Long = 0,
)

data class PlayerState(
    val current: CurrentSong? = null,
    /** True while the player means to be playing, including while it buffers. */
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    /** 1 is normal speed. The pitch stays as it is. */
    val speed: Float = 1f,
    /** Null when no sleep timer is set. */
    val sleep: SleepTimer? = null,
)

/** The sleep timer the listener asks for. */
sealed interface SleepRequest {
    data class After(val minutes: Int) : SleepRequest
    data object EndOfSong : SleepRequest
}

/** When playback will pause by itself. */
sealed interface SleepTimer {
    /** [endsAtMs] is on the `SystemClock.elapsedRealtime` clock. */
    data class At(val endsAtMs: Long) : SleepTimer
    data object EndOfSong : SleepTimer
}

/** One place in the queue. The same song twice has two [key]s. */
data class QueueItem(
    val key: Long,
    val id: SongId,
    val title: String,
    val artist: String?,
    val coverUri: String?,
)

/** Something that went wrong and that the listener should hear about. */
sealed interface PlaybackProblem {
    data class Skipped(val title: String) : PlaybackProblem
    data class Stopped(val title: String) : PlaybackProblem
    data object NotConnected : PlaybackProblem
}

/** The only way screens reach the player. */
interface PlayerController {
    val state: StateFlow<PlayerState>

    /** Everything in the queue, in the order it will play. */
    val queue: StateFlow<List<QueueItem>>

    val problems: Flow<PlaybackProblem>

    /** Read this repeatedly to draw progress. It is not part of [state]. */
    val positionMs: Long

    fun connect()
    fun disconnect()
    fun play(songs: List<Song>, startIndex: Int)
    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)

    /** Puts the songs right after the current one. Starts playing if the queue is empty. */
    fun playNext(songs: List<Song>)

    /** Puts the songs at the end. Starts playing if the queue is empty. */
    fun addToQueue(songs: List<Song>)

    fun playFromQueue(key: Long)
    fun moveInQueue(key: Long, toIndex: Int)
    fun removeFromQueue(key: Long)
    fun setShuffle(on: Boolean)
    fun setRepeat(mode: RepeatMode)
    fun setSpeed(speed: Float)

    /** Sets or replaces the sleep timer. Null cancels it. */
    fun setSleep(request: SleepRequest?)
}
