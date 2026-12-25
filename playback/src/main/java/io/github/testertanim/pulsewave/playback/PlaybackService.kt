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
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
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
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var history: PlayHistory

    @Inject
    lateinit var queueStore: QueueStore

    @Inject
    lateinit var soundSettings: SoundSettings

    @Inject
    lateinit var display: NowPlayingDisplay

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null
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

        val builder = MediaSession.Builder(this, decks.player).setCallback(Callback())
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    @OptIn(UnstableApi::class)
    private fun buildPlayer(processor: SoundProcessor): ExoPlayer =
        ExoPlayer.Builder(this, SoundRenderersFactory(this, processor))
            // Pause for calls and other players, duck for short sounds.
            .setAudioAttributes(MUSIC, true)
            // Pause when headphones are unplugged or Bluetooth drops.
            .setHandleAudioBecomingNoisy(true)
            // Keep the CPU awake while playing with the screen off.
            .setWakeMode(C.WAKE_MODE_LOCAL)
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

    private inner class Callback : MediaSession.Callback {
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
    }
}
