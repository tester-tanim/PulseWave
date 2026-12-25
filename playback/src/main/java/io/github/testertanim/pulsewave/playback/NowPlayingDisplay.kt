package io.github.testertanim.pulsewave.playback

import androidx.media3.common.Player

/** What is loaded in the player, for showing outside the app. */
data class Shown(
    val title: String,
    val artist: String?,
    val coverUri: String?,
    val isPlaying: Boolean,
)

/** Somewhere outside the app that shows what is playing, such as a home-screen widget. */
interface NowPlayingDisplay {
    /** Null when nothing is loaded. Returns at once. */
    fun show(now: Shown?)
}

/** Keeps [display] up to date for as long as the service runs. */
internal class ShowNowPlaying(private val display: NowPlayingDisplay) : Player.Listener {

    private var last: Shown? = null

    override fun onEvents(player: Player, events: Player.Events) {
        val now = player.currentMediaItem?.mediaMetadata?.let {
            Shown(
                title = it.title?.toString().orEmpty(),
                artist = it.artist?.toString(),
                coverUri = it.artworkUri?.toString(),
                isPlaying = player.playWhenReady &&
                    player.playbackState != Player.STATE_IDLE &&
                    player.playbackState != Player.STATE_ENDED,
            )
        }
        if (now == last) return
        last = now
        display.show(now)
    }

    /** Nothing plays once the service is gone. */
    fun finish() {
        val now = last ?: return
        if (now.isPlaying) display.show(now.copy(isPlaying = false))
    }
}
