package io.github.testertanim.pulsewave.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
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

    private val mutableProblems = MutableSharedFlow<PlaybackProblem>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val problems: Flow<PlaybackProblem> = mutableProblems.asSharedFlow()

    override val positionMs: Long get() = controller?.currentPosition ?: 0

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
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

    override fun play(songs: List<Song>, startIndex: Int) = withController { player ->
        player.setMediaItems(songs.map { it.toMediaItem() }, startIndex, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    /** Also restarts a queue that has ended or stopped on an error. */
    @OptIn(UnstableApi::class)
    override fun togglePlayPause() = withController { Util.handlePlayPauseButtonAction(it) }

    override fun next() = withController { it.seekToNext() }

    override fun previous() = withController { it.seekToPrevious() }

    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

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
                )
            },
            isPlaying = player.playWhenReady &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0,
            hasNext = player.hasNextMediaItem(),
        )
    }

    private fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.value)
        .setUri(uri)
        // Without a type the player works one out from each address, which adds up to
        // seconds when a queue holds thousands of songs.
        .setMimeType(mimeType)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(coverUri?.let(Uri::parse))
                .build(),
        )
        .build()

    private companion object {
        const val TAG = "PulseWave"
    }
}
