package io.github.testertanim.pulsewave.ui.player

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/** One beat, as x (share of the beat) and y (share of half the height, up is negative). */
private val BEAT = listOf(
    0f to 0f,
    0.30f to 0f,
    0.38f to -0.35f,
    0.48f to 0.90f,
    0.58f to -0.90f,
    0.66f to 0.25f,
    0.72f to 0f,
    1f to 0f,
)
private const val BEAT_DURATION_MS = 1600f

/** The PulseWave line. It drifts while music plays and holds still otherwise. */
@Composable
fun PulseLine(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val color = MaterialTheme.colorScheme.primary
    var phase by remember { mutableFloatStateOf(0f) }
    val path = remember { Path() }

    if (isPlaying) {
        LaunchedEffect(lifecycleOwner) {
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
                        phase = (phase + (now - previous) / BEAT_DURATION_MS) % 1f
                        previous = now
                    }
                }
            }
        }
    }

    // The phase is read while drawing only, so a new frame does not recompose anything.
    Canvas(modifier.clipToBounds()) {
        val beat = 120.dp.toPx()
        val middle = size.height / 2
        val amplitude = middle - 3.dp.toPx()
        path.reset()
        var start = -phase * beat
        path.moveTo(start, middle)
        while (start < size.width) {
            BEAT.forEach { (x, y) -> path.lineTo(start + x * beat, middle + y * amplitude) }
            start += beat
        }
        drawPath(
            path,
            color,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
