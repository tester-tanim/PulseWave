package io.github.testertanim.pulsewave.playback

import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import io.github.testertanim.pulsewave.core.model.ListenTracker
import io.github.testertanim.pulsewave.core.model.SongId

/**
 * Tells the [tracker] what the player is doing, wherever the command came from: the app, the
 * notification or a headset. [handler] must be on the player's thread.
 */
internal class RecordPlays(
    private val decks: Decks,
    private val tracker: ListenTracker,
    private val handler: Handler,
) : Player.Listener {

    private val player: Player get() = decks.player

    private val check = Runnable {
        tracker.check()
        schedule()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        tracker.load(mediaItem?.songId())
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = tracker.setPlaying(isPlaying)

    override fun onPlaybackParametersChanged(parameters: PlaybackParameters) =
        tracker.setSpeed(parameters.speed)

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState != Player.STATE_ENDED) return
        // Playing the last song again later is another play.
        tracker.setPlaying(false)
        tracker.startAgain()
    }

    override fun onEvents(player: Player, events: Player.Events) {
        val duration = player.duration
        if (duration != C.TIME_UNSET) tracker.setDuration(duration)
        schedule()
    }

    /** Records what is left before the player goes away. */
    fun finish() {
        handler.removeCallbacks(check)
        tracker.setPlaying(false)
        tracker.load(null)
    }

    private fun schedule() {
        handler.removeCallbacks(check)
        if (!player.isPlaying) return
        tracker.msUntilCounted()?.let { handler.postDelayed(check, it) }
    }

    private fun MediaItem.songId() = mediaId.takeIf { ':' in it }?.let(::SongId)
}
