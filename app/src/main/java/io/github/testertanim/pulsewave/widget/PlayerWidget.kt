package io.github.testertanim.pulsewave.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import io.github.testertanim.pulsewave.playback.Media3PlayerController
import io.github.testertanim.pulsewave.playback.PlayerController
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long to wait for the player to start and find its saved queue. */
private const val START_MS = 3_000L

/** Long enough for the player to keep itself running after this lets go of it. */
private const val HOLD_MS = 3_000L

/** The home-screen widget. [WidgetDisplay] draws it; this hears its buttons. */
@AndroidEntryPoint
class PlayerWidget : AppWidgetProvider() {

    @Inject
    lateinit var display: WidgetDisplay

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action: (PlayerController) -> Unit = when (intent.action) {
            PLAY_PAUSE -> PlayerController::togglePlayPause
            NEXT -> PlayerController::next
            PREVIOUS -> PlayerController::previous
            else -> return
        }
        inBackground {
            // Its own connection, so that letting go does not cut off the open app.
            val player = Media3PlayerController(context)
            player.connect()
            try {
                withTimeoutOrNull(START_MS) { player.queue.first { it.isNotEmpty() } }
                action(player)
                delay(HOLD_MS)
            } finally {
                player.disconnect()
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgets: IntArray) =
        inBackground { display.redraw() }

    /** Keeps the app alive until [work] is done, which Android allows for ten seconds. */
    private fun inBackground(work: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                work()
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val PLAY_PAUSE = "io.github.testertanim.pulsewave.widget.PLAY_PAUSE"
        const val NEXT = "io.github.testertanim.pulsewave.widget.NEXT"
        const val PREVIOUS = "io.github.testertanim.pulsewave.widget.PREVIOUS"
    }
}
