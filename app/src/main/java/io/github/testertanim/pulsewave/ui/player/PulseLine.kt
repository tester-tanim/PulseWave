package io.github.testertanim.pulsewave.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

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
private const val BEAT_DURATION_MS = 1600

/** The PulseWave line. It drifts while music plays and holds still otherwise. */
@Composable
fun PulseLine(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val phase by rememberTurning(isPlaying, BEAT_DURATION_MS)
    val path = remember { Path() }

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
