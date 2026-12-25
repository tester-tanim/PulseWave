package io.github.testertanim.pulsewave.playback

import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import io.github.testertanim.pulsewave.core.model.FailureStreak

/** Moves past a file that cannot be played, but stops after several in a row. */
internal class SkipDamagedFiles(
    private val decks: Decks,
    private val onProblem: (PlaybackProblem) -> Unit,
) : Player.Listener {

    private val player: Player get() = decks.player

    private val streak = FailureStreak()

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY) streak.reset()
    }

    override fun onPlayerError(error: PlaybackException) {
        val title = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        Log.w(TAG, "Could not play \"$title\": ${error.errorCodeName}", error)
        if (streak.recordFailure() && player.hasNextMediaItem()) {
            onProblem(PlaybackProblem.Skipped(title))
            player.seekToNextMediaItem()
            player.prepare()
        } else {
            streak.reset()
            player.pause()
            onProblem(PlaybackProblem.Stopped(title))
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
