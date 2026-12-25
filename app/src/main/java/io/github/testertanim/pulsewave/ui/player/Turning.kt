package io.github.testertanim.pulsewave.ui.player

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/**
 * Runs from 0 to 1 every [periodMs] while music plays, and holds still otherwise, also when
 * the screen is not visible or the system's animations are off. Read it only while drawing
 * or in a graphics layer, so that a new frame does not recompose anything.
 */
@Composable
internal fun rememberTurning(isPlaying: Boolean, periodMs: Int): FloatState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val phase = remember { mutableFloatStateOf(0f) }
    if (isPlaying) {
        LaunchedEffect(lifecycleOwner, periodMs) {
            // Cancelled whenever the screen is not visible.
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val scale = Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                )
                // The system's "remove animations" setting.
                if (scale == 0f) return@repeatOnLifecycle
                var previous = withFrameMillis { it }
                while (true) {
                    withFrameMillis { now ->
                        phase.floatValue =
                            (phase.floatValue + (now - previous) / periodMs.toFloat()) % 1f
                        previous = now
                    }
                }
            }
        }
    }
    return phase
}
