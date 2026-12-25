package io.github.testertanim.pulsewave.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.testertanim.pulsewave.core.model.RepeatMode
import io.github.testertanim.pulsewave.core.model.Song
import io.github.testertanim.pulsewave.core.model.SongId
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Talks to [PlaybackService] through a MediaController. Use it from the main thread only. */
class Media3PlayerController(context: Context) : PlayerController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { mainHandler.post(it) }

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    private val mutableState = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private val mutableQueue = MutableStateFlow(emptyList<QueueItem>())
    override val queue: StateFlow<List<QueueItem>> = mutableQueue.asStateFlow()

    private val mutableProblems = MutableSharedFlow<PlaybackProblem>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val problems: Flow<PlaybackProblem> = mutableProblems.asSharedFlow()

    override val positionMs: Long get() = controller?.currentPosition ?: 0

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) publishQueue(player)
        }
    }

    private val sessionListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (command.customAction == COMMAND_PROBLEM) {
                mutableProblems.tryEmit(args.toPlaybackProblem())
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onExtrasChanged(controller: MediaController, extras: Bundle) =
            publish(controller)

        override fun onDisconnected(controller: MediaController) = disconnect()
    }

    override fun connect() {
        if (future != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val pending = MediaController.Builder(appContext, token)
            .setListener(sessionListener)
            .buildAsync()
        future = pending
        pending.addListener({ onConnected(pending) }, mainExecutor)
    }

    private fun onConnected(pending: ListenableFuture<MediaController>) {
        // disconnect() may have run while the connection was being made.
        if (future !== pending) return
        try {
            val connected = pending.get()
            controller = connected
            connected.addListener(playerListener)
            publish(connected)
            publishQueue(connected)
        } catch (error: ExecutionException) {
            Log.e(TAG, "Could not connect to the playback service", error)
            future = null
            mutableProblems.tryEmit(PlaybackProblem.NotConnected)
        }
    }

    override fun disconnect() {
        val pending = future ?: return
        future = null
        controller?.removeListener(playerListener)
        controller = null
        MediaController.releaseFuture(pending)
    }

    override fun play(songs: List<Song>, startIndex: Int) =
        withController { it.start(songs, startIndex) }

    /** Also restarts a queue that has ended or stopped on an error. */
    @OptIn(UnstableApi::class)
    override fun togglePlayPause() = withController { Util.handlePlayPauseButtonAction(it) }

    override fun next() = withController { it.seekToNext() }

    override fun previous() = withController { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    override fun playNext(songs: List<Song>) = withController { player ->
        if (player.mediaItemCount == 0) {
            player.start(songs, 0)
        } else {
            player.addMediaItems(
                player.currentMediaItemIndex + 1,
                songs.map { it.toMediaItem(playsNext = true) },
            )
        }
    }

    override fun addToQueue(songs: List<Song>) = withController { player ->
        if (player.mediaItemCount == 0) {
            player.start(songs, 0)
        } else {
            player.addMediaItems(songs.map { it.toMediaItem() })
        }
    }

    override fun playFromQueue(key: Long) = withController { player ->
        player.indexOf(key)?.let {
            player.seekTo(it, 0)
            player.prepare()
            player.play()
        }
    }

    override fun moveInQueue(key: Long, toIndex: Int) = withController { player ->
        player.indexOf(key)?.let {
            player.moveMediaItem(it, toIndex.coerceIn(0, player.mediaItemCount - 1))
        }
    }

    override fun removeFromQueue(key: Long) = withController { player ->
        player.indexOf(key)?.let(player::removeMediaItem)
    }

    override fun setShuffle(on: Boolean) = withController { it.shuffleModeEnabled = on }

    override fun setRepeat(mode: RepeatMode) = withController { it.repeatMode = mode.toPlayer() }

    override fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

    override fun setSleep(request: SleepRequest?) = withController {
        it.sendCustomCommand(SessionCommand(COMMAND_SLEEP, Bundle.EMPTY), request.toBundle())
    }

    private fun Player.start(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        setMediaItems(songs.map { it.toMediaItem() }, startIndex, C.TIME_UNSET)
        prepare()
        play()
    }

    private fun Player.indexOf(key: Long): Int? =
        (0 until mediaItemCount).firstOrNull { getMediaItemAt(it).queueKey == key }

    /** Runs [action] now, or as soon as the connection is ready. */
    private fun withController(action: (MediaController) -> Unit) {
        controller?.let {
            action(it)
            return
        }
        connect()
        // Listeners run in the order they were added, so onConnected has already run.
        future?.addListener({ controller?.let(action) }, mainExecutor)
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        mutableState.value = PlayerState(
            current = item?.let {
                CurrentSong(
                    id = SongId(it.mediaId),
                    title = it.mediaMetadata.title?.toString().orEmpty(),
                    artist = it.mediaMetadata.artist?.toString(),
                    coverUri = it.mediaMetadata.artworkUri?.toString(),
                    queueKey = it.queueKey,
                )
            },
            isPlaying = player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED,
            // A restored queue has not opened its file yet, so ask what was saved with it.
            durationMs = player.duration.takeIf { it != C.TIME_UNSET }
                ?: item?.mediaMetadata?.durationMs
                ?: 0,
            hasNext = player.hasNextMediaItem(),
            shuffle = player.shuffleModeEnabled,
            repeat = repeatModeOf(player.repeatMode),
            speed = player.playbackParameters.speed,
            sleep = (player as? MediaController)?.sessionExtras?.toSleepTimer(),
        )
    }

    private fun publishQueue(player: Player) {
        mutableQueue.value = player.mediaItems().map {
            QueueItem(
                key = it.queueKey,
                id = SongId(it.mediaId),
                title = it.mediaMetadata.title?.toString().orEmpty(),
                artist = it.mediaMetadata.artist?.toString(),
                coverUri = it.mediaMetadata.artworkUri?.toString(),
            )
        }
    }

    private companion object {
        const val TAG = "PulseWave"
    }
}
