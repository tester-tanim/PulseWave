package io.github.testertanim.pulsewave.playback

import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The next song is opened this long before it is needed. */
private const val OPEN_AHEAD_MS = 6_000L

/** With less than this left there is nothing worth fading. */
private const val SHORTEST_FADE_MS = 500L

/** A fade takes up at most this part of either song. */
private const val LARGEST_SHARE = 3

private const val WATCH_EVERY_MS = 250L
private const val STEP_MS = 40L

/** Music, for which the player pauses at calls and ducks for short sounds. */
internal val MUSIC: AudioAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
    .build()

/**
 * The player, and a second one for crossfading. Near the end of a song the second player
 * opens the next one. When the fade begins it takes over the queue and becomes [player],
 * while the first plays its song out and then waits to be the second.
 *
 * Listeners added here follow along to whichever player holds the queue. [build] makes a
 * player that handles audio focus for [MUSIC], and [handler] must be on its thread.
 */
@OptIn(UnstableApi::class)
internal class Decks(
    private val build: () -> ExoPlayer,
    private val handler: Handler,
) {
    /** The one that holds the queue. */
    var player: ExoPlayer = build()
        private set

    /** Called when another player has become [player]. */
    var onSwitched: (ExoPlayer) -> Unit = {}

    /** 0 switches crossfading off. */
    var fadeMs: Long = 0
        set(value) {
            field = value
            if (value == 0L) closeSpare()
            tick()
        }

    private val listeners = mutableListOf<Player.Listener>()

    private var spare: ExoPlayer? = null
    /** The place in the queue that the spare player has opened. */
    private var opened: Long? = null

    private class Fade(val from: ExoPlayer, val key: Long, val startedMs: Long, val lengthMs: Long)

    private var fade: Fade? = null

    private val ticker = Runnable { tick() }

    init {
        addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    // Not from inside the listener, as a tick can switch players.
                    handler.removeCallbacks(ticker)
                    handler.post(ticker)
                }
            },
        )
    }

    fun addListener(listener: Player.Listener) {
        listeners += listener
        player.addListener(listener)
    }

    fun release() {
        handler.removeCallbacks(ticker)
        fade?.from?.release()
        fade = null
        spare?.release()
        spare = null
        player.release()
    }

    private fun tick() {
        handler.removeCallbacks(ticker)
        val current = fade
        when {
            current != null -> step(current)
            fadeMs > 0 && player.isPlaying -> watch()
            else -> return
        }
        handler.postDelayed(ticker, if (fade != null) STEP_MS else WATCH_EVERY_MS)
    }

    /** Opens the next song in good time, and starts the fade when it is due. */
    private fun watch() {
        val duration = player.duration
        val next = player.nextMediaItemIndex
        val wanted = duration != C.TIME_UNSET && next != C.INDEX_UNSET &&
            player.repeatMode != Player.REPEAT_MODE_ONE &&
            // The sleep timer wants to stop after this song.
            !player.pauseAtEndOfMediaItems
        val speed = player.playbackParameters.speed
        val left = ((duration - player.currentPosition) / speed).toLong()
        var length = minOf(fadeMs, (duration / LARGEST_SHARE / speed).toLong())
        if (!wanted || left > length + OPEN_AHEAD_MS) {
            closeSpare()
            return
        }

        val item = player.getMediaItemAt(next)
        val second = spare ?: build().also { spare = it }
        if (opened != item.queueKey) {
            second.setMediaItem(item)
            second.prepare()
            opened = item.queueKey
        }
        // If it does not open, this song ends as usual and the queue deals with it.
        if (second.playbackState != Player.STATE_READY) return
        second.duration.takeIf { it != C.TIME_UNSET }?.let {
            length = minOf(length, (it / LARGEST_SHARE / speed).toLong())
        }
        if (left in SHORTEST_FADE_MS..length) switchTo(second, next, left)
    }

    private fun switchTo(second: ExoPlayer, index: Int, lengthMs: Long) {
        val first = player
        second.repeatMode = first.repeatMode
        second.shuffleModeEnabled = first.shuffleModeEnabled
        second.playbackParameters = first.playbackParameters
        // The rest of the queue goes around the song that is already open.
        val items = first.mediaItems()
        second.addMediaItems(0, items.subList(0, index))
        second.addMediaItems(items.subList(index + 1, items.size))
        second.volume = 0f

        listeners.forEach(first::removeListener)
        first.pauseAtEndOfMediaItems = true
        // Only one of them can hold the audio focus, or the other would pause.
        first.setAudioAttributes(MUSIC, false)

        player = second
        spare = null
        opened = null
        val item = checkNotNull(second.currentMediaItem)
        fade = Fade(first, item.queueKey, SystemClock.elapsedRealtime(), lengthMs)
        listeners.forEach(second::addListener)
        second.play()
        onSwitched(second)

        // To the listeners this is the queue moving on by itself.
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_MEDIA_ITEM_TRANSITION).build())
        listeners.toList().forEach {
            it.onMediaItemTransition(item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            it.onEvents(second, events)
        }
    }

    private fun step(current: Fade) {
        val done = (SystemClock.elapsedRealtime() - current.startedMs).toDouble() / current.lengthMs
        // Pausing, or choosing another song, ends the fade at once.
        val undisturbed = player.playWhenReady &&
            player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            player.currentMediaItem?.queueKey == current.key
        if (done >= 1 || !undisturbed) {
            finish(current)
            return
        }
        // Together these keep the loudness even.
        player.volume = sin(done * PI / 2).toFloat()
        current.from.volume = cos(done * PI / 2).toFloat()
    }

    private fun finish(current: Fade) {
        fade = null
        player.volume = 1f
        current.from.run {
            stop()
            clearMediaItems()
            volume = 1f
            pauseAtEndOfMediaItems = false
            setAudioAttributes(MUSIC, true)
        }
        spare = current.from
    }

    private fun closeSpare() {
        if (opened == null) return
        opened = null
        spare?.stop()
        spare?.clearMediaItems()
    }
}
