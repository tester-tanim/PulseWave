package io.github.testertanim.pulsewave.playback

import android.os.Handler
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import io.github.testertanim.pulsewave.core.model.shuffledFrom
import io.github.testertanim.pulsewave.core.model.unshuffledOrder

/**
 * Shuffling mixes the queue itself, so that what the queue screen shows is what will play.
 * The order from before is kept, to go back to. This works for every controller that can
 * switch shuffle on, such as a car.
 *
 * The player must be set to play its queue from top to bottom even while shuffling, and
 * [handler] must be on the player's thread.
 */
internal class ShuffleQueue(
    private val decks: Decks,
    private val handler: Handler,
) : Player.Listener {

    private val player: Player get() = decks.player

    /** The queue keys in the order they had before shuffling. Null while not shuffled. */
    private var before: List<Long>? = null

    private val rearrange = Runnable { apply() }

    /**
     * Called after shuffle has been switched and the queue rearranged. The order from before
     * changes even when the queue happens to stay as it was, so this is when to save it.
     */
    var onRearranged: () -> Unit = {}

    /** For each song in the queue, where it was before shuffling; null while not shuffled. */
    fun originalPositions(): List<Int>? {
        val order = before ?: return null
        val places = HashMap<Long, Int>(order.size)
        order.forEachIndexed { index, key -> places[key] = index }
        return player.mediaItems().map { places[it.queueKey] ?: order.size }
    }

    /** Loads a saved queue without mixing it again. */
    fun restore(
        items: List<MediaItem>,
        originalPositions: List<Int>?,
        shuffle: Boolean,
        current: Int,
        positionMs: Long,
    ) {
        before = originalPositions?.takeIf { shuffle }?.let { positions ->
            items.indices.sortedBy(positions::get).map { items[it].queueKey }
        }
        player.shuffleModeEnabled = shuffle
        player.setMediaItems(items, current, positionMs)
    }

    /** Call before the player is released. */
    fun finish() = handler.removeCallbacks(rearrange)

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = rearrangeSoon()

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
        val order = before ?: return
        val items = player.mediaItems()
        val keys = items.map { it.queueKey }
        val known = order.toHashSet()
        if (keys.none(known::contains)) {
            // Another queue took this one's place: mix it too.
            before = null
            rearrangeSoon()
        } else {
            val next = items.filter { it.playsNext }.mapTo(HashSet()) { it.queueKey }
            before = unshuffledOrder(order, keys, next::contains)
        }
    }

    /**
     * The queue must not be changed from inside a listener: the media session would pair the
     * old list with the new position, and crash.
     */
    private fun rearrangeSoon() {
        handler.removeCallbacks(rearrange)
        handler.post(rearrange)
    }

    /** Brings the order of the queue in line with whether shuffle is on. */
    private fun apply() {
        val items = player.mediaItems()
        if (player.shuffleModeEnabled) {
            if (before != null) return
            before = items.map { it.queueKey }
            arrange(shuffledFrom(items, player.currentMediaItemIndex))
            onRearranged()
        } else {
            val order = before ?: return
            before = null
            val byKey = items.associateBy { it.queueKey }
            val listed = order.toHashSet()
            arrange(order.mapNotNull(byKey::get) + items.filter { it.queueKey !in listed })
            onRearranged()
        }
    }

    /** Puts the queue into [order] around the current song, which plays on untouched. */
    private fun arrange(order: List<MediaItem>) {
        if (order.size < 2) return
        val current = player.currentMediaItemIndex
        val key = player.currentMediaItem?.queueKey ?: return
        val at = order.indexOfFirst { it.queueKey == key }
        if (at < 0) return
        val position = player.currentPosition
        player.replaceMediaItems(current + 1, player.mediaItemCount, order.subList(at + 1, order.size))
        player.replaceMediaItems(0, current, order.subList(0, at))
        // A player that has not opened its file yet, as after a restart, loses the position.
        if (player.playbackState == Player.STATE_IDLE) {
            player.seekTo(player.currentMediaItemIndex, position)
        }
    }
}
