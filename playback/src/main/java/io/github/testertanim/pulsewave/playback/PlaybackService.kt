package io.github.testertanim.pulsewave.playback

import android.app.PendingIntent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import io.github.testertanim.pulsewave.core.model.ListenTracker
import io.github.testertanim.pulsewave.core.model.PlayHistory
import io.github.testertanim.pulsewave.core.model.QueueStore
import io.github.testertanim.pulsewave.core.model.Sound
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Owns the player and the queue, so music continues with the screen off or the app closed. */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var history: PlayHistory

    @Inject
    lateinit var queueStore: QueueStore

    @Inject
    lateinit var soundSettings: SoundSettings

    @Inject
    lateinit var display: NowPlayingDisplay

    @Inject
    lateinit var streams: StreamAddresses

    @Inject
    lateinit var tree: MediaTree

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private var recorder: RecordPlays? = null
    private var keeper: KeepQueue? = null
    private var shuffler: ShuffleQueue? = null
    private var sleeper: SleepControl? = null
    private var decks: Decks? = null
    private var shower: ShowNowPlaying? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val handler = Handler(Looper.getMainLooper())
        val processors = mutableListOf<SoundProcessor>()
        var chosen = Sound()
        val decks = Decks(
            build = {
                val processor = SoundProcessor()
                processor.sound = chosen
                processors += processor
                buildPlayer(processor)
            },
            handler = handler,
        )
        this.decks = decks
        // First, so that the listeners below see the queue as it ends up.
        val shuffle = ShuffleQueue(decks, handler)
        shuffler = shuffle
        decks.addListener(shuffle)

        val builder = MediaLibrarySession.Builder(this, decks.player, Callback())
            .setBitmapLoader(CoverLoader(this))
        openAppIntent()?.let(builder::setSessionActivity)
        val newSession = builder.build()
        session = newSession
        decks.onSwitched = { newSession.player = it }

        decks.addListener(
            SkipDamagedFiles(decks) { problem ->
                newSession.broadcastCustomCommand(
                    SessionCommand(COMMAND_PROBLEM, Bundle.EMPTY),
                    problem.toBundle(),
                )
            },
        )

        recorder = RecordPlays(
            decks,
            ListenTracker(history, SystemClock::elapsedRealtime, System::currentTimeMillis),
            handler,
        ).also(decks::addListener)

        val keep = KeepQueue(decks, shuffle, queueStore, handler)
        keeper = keep
        decks.addListener(keep)
        shuffle.onRearranged = keep::queueRearranged
        scope.launch { keep.start(replaced = restore(decks.player, shuffle)) }

        val sleep = SleepControl(decks, handler) { timer ->
            newSession.setSessionExtras(timer.toExtras())
        }
        sleeper = sleep
        decks.addListener(sleep)
        keepSpeed(decks)

        shower = ShowNowPlaying(display).also(decks::addListener)
        scope.launch {
            soundSettings.sound.collect { sound ->
                chosen = sound
                processors.forEach { it.sound = sound }
                decks.fadeMs = sound.crossfadeSeconds * 1_000L
            }
        }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    @OptIn(UnstableApi::class)
    private fun buildPlayer(processor: SoundProcessor): ExoPlayer =
        ExoPlayer.Builder(this, SoundRenderersFactory(this, processor))
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(this).setDataSourceFactory(
                    ResolvingDataSource.Factory(
                        DefaultDataSource.Factory(this),
                        FindStream(streams),
                    ),
                ),
            )
            // Pause for calls and other players, duck for short sounds.
            .setAudioAttributes(MUSIC, true)
            // Pause when headphones are unplugged or Bluetooth drops.
            .setHandleAudioBecomingNoisy(true)
            // Keep the CPU and Wi-Fi awake while playing with the screen off.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            // The queue plays from top to bottom; shuffling rearranges the queue instead.
            .apply { setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(0)) }

    /** Brings back the chosen speed, then saves it whenever it changes. */
    private fun keepSpeed(decks: Decks) {
        val prefs = PlaybackPrefs(applicationContext)
        scope.launch {
            val saved = prefs.speed()
            // Unless one was chosen while this was being read.
            if (decks.player.playbackParameters.speed == 1f) decks.player.setPlaybackSpeed(saved)
            decks.addListener(
                object : Player.Listener {
                    override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
                        scope.launch { prefs.setSpeed(parameters.speed) }
                    }
                },
            )
        }
    }

    /**
     * Brings back the saved queue, paused where it was. Returns true if something else had
     * been chosen before it could.
     */
    private suspend fun restore(player: Player, shuffle: ShuffleQueue): Boolean {
        val saved = try {
            queueStore.load()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e("PulseWave", "Could not read the saved queue", error)
            return player.mediaItemCount > 0
        }
        player.repeatMode = saved.repeat.toPlayer()
        if (player.mediaItemCount > 0) {
            player.shuffleModeEnabled = saved.shuffle
            return true
        }
        // Not prepared, so no file is opened and no notification shows until Play.
        shuffle.restore(
            saved.songs.map { it.toMediaItem() },
            saved.originalPositions,
            saved.shuffle,
            saved.current,
            saved.positionMs,
        )
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        keeper?.finish()
        keeper = null
        shuffler?.finish()
        shuffler = null
        sleeper?.finish()
        sleeper = null
        recorder?.finish()
        recorder = null
        shower?.finish()
        shower = null
        session?.release()
        session = null
        decks?.release()
        decks = null
        super.onDestroy()
    }

    /** Tapping the notification opens the app. */
    private fun openAppIntent(): PendingIntent? {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    @OptIn(UnstableApi::class)
    private inner class Callback : MediaLibrarySession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            if (!session.isMediaNotificationController(controller)) {
                if (controller.packageName != packageName) {
                    return super.onConnect(session, controller)
                }
                // Only PulseWave may set the sleep timer.
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(
                        MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                            .add(SessionCommand(COMMAND_SLEEP, Bundle.EMPTY))
                            .build(),
                    )
                    .build()
            }
            // This controller decides what Android's own media session sees. Without the
            // timeline, Media3 does not copy the whole queue to it, which it would do again
            // at every change and which froze the app with a few thousand songs.
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_GET_TIMELINE)
                        .build(),
                )
                .build()
        }

        @OptIn(UnstableApi::class)
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction != COMMAND_SLEEP || controller.packageName != packageName) {
                return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
            sleeper?.set(args.toSleepRequest())
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            // Other apps may control playback, but only PulseWave chooses what is opened.
            if (controller.packageName != packageName) {
                return Futures.immediateFailedFuture(UnsupportedOperationException())
            }
            // Our controller sends each item complete, address included.
            return Futures.immediateFuture(mediaItems)
        }

        /** A car sends only the name of what was chosen, or the words that were said. */
        @OptIn(UnstableApi::class)
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (controller.packageName == packageName) {
                return super.onSetMediaItems(
                    mediaSession, controller, mediaItems, startIndex, startPositionMs,
                )
            }
            val asked = mediaItems.singleOrNull()
            if (asked == null || !mayBrowse(controller)) {
                return Futures.immediateFailedFuture(UnsupportedOperationException())
            }
            return answer {
                val words = asked.requestMetadata.searchQuery
                val choice = when {
                    !tree.isOn() -> null
                    words != null -> tree.choiceFor(words)
                    else -> tree.choice(asked.mediaId)
                }
                    ?: throw UnsupportedOperationException("Nothing to play for ${asked.mediaId}")
                MediaSession.MediaItemsWithStartPosition(
                    choice.songs.map { it.toMediaItem() },
                    choice.start,
                    C.TIME_UNSET,
                )
            }
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            browse(browser) { LibraryResult.ofItem(tree.root().toMediaItem(), params) }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = browse(browser) {
            tree.item(mediaId)?.let { LibraryResult.ofItem(it.toMediaItem(), null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = browse(browser) {
            tree.children(parentId)
                ?.let { LibraryResult.ofItemList(it.page(page, pageSize), params) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = browse(browser) {
            session.notifySearchResultChanged(browser, query, tree.search(query).size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = browse(browser) {
            LibraryResult.ofItemList(tree.search(query).page(page, pageSize), params)
        }

        /** The library is shown to cars and to the system, not to any app that asks. */
        @OptIn(UnstableApi::class)
        private fun mayBrowse(browser: MediaSession.ControllerInfo): Boolean {
            val session = session ?: return false
            return browser.packageName == packageName || browser.isTrusted ||
                session.isAutoCompanionController(browser) || session.isAutomotiveController(browser)
        }

        private fun <T : Any> browse(
            browser: MediaSession.ControllerInfo,
            find: suspend () -> LibraryResult<T>,
        ): ListenableFuture<LibraryResult<T>> {
            if (!mayBrowse(browser)) {
                return Futures.immediateFuture(
                    LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED),
                )
            }
            return answer {
                try {
                    if (tree.isOn()) find() else LibraryResult.ofError(SessionError.ERROR_NOT_SUPPORTED)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.e("PulseWave", "Could not read the library for the car", error)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                }
            }
        }

        private fun <T : Any> answer(find: suspend () -> T): ListenableFuture<T> {
            val future = SettableFuture.create<T>()
            scope.launch {
                try {
                    future.set(find())
                } catch (error: CancellationException) {
                    future.cancel(false)
                    throw error
                } catch (error: Exception) {
                    Log.w("PulseWave", "Could not answer another app", error)
                    future.setException(error)
                }
            }
            return future
        }

        private fun List<TreeItem>.page(page: Int, size: Int): List<MediaItem> {
            val from = page.toLong() * size
            if (from >= this.size) return emptyList()
            return subList(from.toInt(), minOf(from + size, this.size.toLong()).toInt())
                .map { it.toMediaItem() }
        }
    }
}
