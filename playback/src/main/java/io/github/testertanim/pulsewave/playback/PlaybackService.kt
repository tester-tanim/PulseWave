package io.github.testertanim.pulsewave.playback

import android.app.PendingIntent
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import io.github.testertanim.pulsewave.core.model.ListenTracker
import io.github.testertanim.pulsewave.core.model.PlayHistory
import javax.inject.Inject

/** Owns the player and the queue, so music continues with the screen off or the app closed. */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var history: PlayHistory

    private var session: MediaSession? = null
    private var recorder: RecordPlays? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                // Pause for calls and other players, duck for short sounds.
                true,
            )
            // Pause when headphones are unplugged or Bluetooth drops.
            .setHandleAudioBecomingNoisy(true)
            // Keep the CPU awake while playing with the screen off.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val builder = MediaSession.Builder(this, player).setCallback(Callback())
        openAppIntent()?.let(builder::setSessionActivity)
        val newSession = builder.build()
        session = newSession

        player.addListener(
            SkipDamagedFiles(player) { problem ->
                newSession.broadcastCustomCommand(
                    SessionCommand(COMMAND_PROBLEM, Bundle.EMPTY),
                    problem.toBundle(),
                )
            },
        )

        recorder = RecordPlays(
            player,
            ListenTracker(history, SystemClock::elapsedRealtime, System::currentTimeMillis),
            Handler(player.applicationLooper),
        ).also(player::addListener)

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        recorder?.finish()
        recorder = null
        session?.run {
            player.release()
            release()
        }
        session = null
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
                return super.onConnect(session, controller)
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
