package io.github.testertanim.pulsewave.playback

import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Pauses playback when the sleep timer says so. It lives with the player, so it works with
 * the app closed. [handler] must be on the player's thread. [changed] is told whenever the
 * timer is set, cancelled or used up.
 */
@OptIn(UnstableApi::class)
internal class SleepControl(
    private val decks: Decks,
    private val handler: Handler,
    private val changed: (SleepTimer?) -> Unit,
) : Player.Listener {

    private val player: ExoPlayer get() = decks.player

    private var timer: SleepTimer? = null
    private val expire = Runnable { check() }

    fun set(request: SleepRequest?) {
        apply(
            when (request) {
                null -> null
                is SleepRequest.After ->
                    SleepTimer.At(SystemClock.elapsedRealtime() + request.minutes * 60_000L)
                SleepRequest.EndOfSong -> SleepTimer.EndOfSong
            },
        )
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        when (val current = timer) {
            SleepTimer.EndOfSong ->
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) apply(null)
            is SleepTimer.At -> if (playWhenReady) {
                // The time can pass unnoticed while paused, as the processor sleeps. Music
                // started again after that must not be stopped by an old timer.
                if (SystemClock.elapsedRealtime() >= current.endsAtMs) apply(null) else check()
            }
            null -> Unit
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        // The last song in the queue ends without pausing.
        if (timer == SleepTimer.EndOfSong && playbackState == Player.STATE_ENDED) apply(null)
    }

    fun finish() {
        handler.removeCallbacks(expire)
    }

    private fun apply(next: SleepTimer?) {
        handler.removeCallbacks(expire)
        timer = next
        player.pauseAtEndOfMediaItems = next == SleepTimer.EndOfSong
        if (next is SleepTimer.At) check()
        changed(timer)
    }

    /** Pauses if the time has come, and otherwise looks again when it should have. */
    private fun check() {
        handler.removeCallbacks(expire)
        val current = timer as? SleepTimer.At ?: return
        val left = current.endsAtMs - SystemClock.elapsedRealtime()
        if (left > 0) {
            handler.postDelayed(expire, left)
        } else {
            timer = null
            player.pause()
            changed(null)
        }
    }
}
