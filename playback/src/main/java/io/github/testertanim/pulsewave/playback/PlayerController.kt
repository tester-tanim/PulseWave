package io.github.testertanim.pulsewave.playback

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
)

data class PlayerState(
    val current: CurrentSong? = null,
    /** True while the player means to be playing, including while it buffers. */
    val isPlaying: Boolean = false,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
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
}
