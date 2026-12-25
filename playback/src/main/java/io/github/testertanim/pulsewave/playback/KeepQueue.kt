package io.github.testertanim.pulsewave.playback

import android.os.Handler
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import io.github.testertanim.pulsewave.core.model.QueueStore
import io.github.testertanim.pulsewave.core.model.SongId

/** While playing, a force stop loses at most this much of the position. */
private const val SAVE_EVERY_MS = 5_000L

/**
 * Saves the queue as it changes, so that it survives the app being stopped. Nothing can be
 * relied on to run when that happens, so it is saved all along. [handler] must be on the
 * player's thread.
 */
internal class KeepQueue(
    private val decks: Decks,
    private val shuffle: ShuffleQueue,
    private val store: QueueStore,
    private val handler: Handler,
) : Player.Listener {

    private val player: Player get() = decks.player

    private var started = false
    private var queueChanged = false

    private val tick = object : Runnable {
        override fun run() {
            savePosition()
            handler.postDelayed(this, SAVE_EVERY_MS)
        }
    }

    /**
     * Call once the saved queue has been restored, so that saving cannot overwrite it first.
     * [replaced] says that something else was chosen in the meantime, which is saved now.
     */
    fun start(replaced: Boolean) {
        started = true
        queueChanged = false
        if (replaced) {
            saveQueue()
            saveModes()
        }
    }

    /** The order from before shuffling is part of what is saved with the queue. */
    fun queueRearranged() {
        if (started) saveQueue()
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) queueChanged = true
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        handler.removeCallbacks(tick)
        if (isPlaying) handler.postDelayed(tick, SAVE_EVERY_MS)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (!started) return
        if (queueChanged) {
            queueChanged = false
            saveQueue()
        } else if (
            events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
            )
        ) {
            savePosition()
        }
        if (
            events.containsAny(
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED,
            )
        ) {
            saveModes()
        }
    }

    /** Saves where playback is before the player goes away. */
    fun finish() {
        handler.removeCallbacks(tick)
        if (started) savePosition()
    }

    private fun saveQueue() = store.saveQueue(
        songs = player.mediaItems().map { SongId(it.mediaId) },
        originalPositions = shuffle.originalPositions(),
        current = player.currentMediaItemIndex,
        positionMs = player.currentPosition,
    )

    private fun savePosition() {
        if (player.mediaItemCount == 0) return
        store.savePosition(player.currentMediaItemIndex, player.currentPosition)
    }

    private fun saveModes() =
        store.saveModes(player.shuffleModeEnabled, repeatModeOf(player.repeatMode))
}
